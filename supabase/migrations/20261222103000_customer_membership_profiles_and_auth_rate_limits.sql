-- Customer membership details and server-side login throttling.
alter table public.app_profiles
  add column if not exists age_years smallint,
  add column if not exists sex text,
  add column if not exists height_cm numeric(5,1);

alter table public.app_profiles
  drop constraint if exists app_profiles_age_years_check,
  add constraint app_profiles_age_years_check check (age_years is null or age_years between 1 and 120),
  drop constraint if exists app_profiles_sex_check,
  add constraint app_profiles_sex_check check (sex is null or sex in ('Male','Female','Other','Prefer not to say')),
  drop constraint if exists app_profiles_height_cm_check,
  add constraint app_profiles_height_cm_check check (height_cm is null or height_cm between 50 and 250);

update public.app_profiles
set phone = case
  when regexp_replace(phone, '[^0-9]', '', 'g') ~ '^91[6-9][0-9]{9}$'
    then '+' || regexp_replace(phone, '[^0-9]', '', 'g')
  when regexp_replace(phone, '[^0-9]', '', 'g') ~ '^[6-9][0-9]{9}$'
    then '+91' || regexp_replace(phone, '[^0-9]', '', 'g')
  else phone
end
where phone is not null;

create unique index if not exists app_profiles_unique_phone_idx
  on public.app_profiles (phone)
  where phone is not null and btrim(phone) <> '';

create schema if not exists private;
create table if not exists private.customer_member_login_attempts (
  subject_hash text not null,
  ip_hash text not null,
  window_started_at timestamptz not null default now(),
  attempt_count integer not null default 0,
  primary key (subject_hash, ip_hash)
);
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to service_role;
revoke all on private.customer_member_login_attempts from public, anon, authenticated;
grant select, insert, update, delete on private.customer_member_login_attempts to service_role;

create or replace function public.consume_customer_member_auth_attempt(
  p_subject_hash text, p_ip_hash text
) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_attempts integer;
  v_window_started_at timestamptz;
  v_now timestamptz := pg_catalog.now();
  v_retry integer;
begin
  if p_subject_hash is null or p_subject_hash = '' or p_ip_hash is null or p_ip_hash = '' then
    raise exception 'Invalid rate-limit key';
  end if;
  insert into private.customer_member_login_attempts
    (subject_hash, ip_hash, window_started_at, attempt_count)
  values (p_subject_hash, p_ip_hash, v_now, 1)
  on conflict (subject_hash, ip_hash) do update
  set window_started_at = case
        when private.customer_member_login_attempts.window_started_at <= v_now - interval '15 minutes'
          then v_now else private.customer_member_login_attempts.window_started_at end,
      attempt_count = case
        when private.customer_member_login_attempts.window_started_at <= v_now - interval '15 minutes'
          then 1 else private.customer_member_login_attempts.attempt_count + 1 end
  returning attempt_count, window_started_at into v_attempts, v_window_started_at;
  v_retry := greatest(1, ceil(extract(epoch from
    (v_window_started_at + interval '15 minutes' - v_now)))::integer);
  return pg_catalog.jsonb_build_object(
    'allowed', v_attempts <= 6,
    'retry_after_seconds', case when v_attempts <= 6 then 0 else v_retry end
  );
end;
$$;

create or replace function public.reset_customer_member_auth_attempt(
  p_subject_hash text, p_ip_hash text
) returns void
language sql security definer set search_path = ''
as $$
  delete from private.customer_member_login_attempts
  where subject_hash = p_subject_hash and ip_hash = p_ip_hash;
$$;
revoke all on function public.consume_customer_member_auth_attempt(text,text) from public, anon, authenticated;
revoke all on function public.reset_customer_member_auth_attempt(text,text) from public, anon, authenticated;
grant execute on function public.consume_customer_member_auth_attempt(text,text) to service_role;
grant execute on function public.reset_customer_member_auth_attempt(text,text) to service_role;
