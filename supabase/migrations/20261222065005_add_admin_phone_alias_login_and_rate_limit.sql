-- Store the owner's mobile number as a private login alias for the existing Admin Auth identity.
-- Phone Auth remains disabled; the app authenticates the existing email/password identity
-- through a server-side Edge Function and imports the resulting ordinary Supabase session.

alter table public.media_admins
  add column if not exists login_phone_e164 text;

do $$
begin
  if not exists (
    select 1
    from pg_constraint
    where conname = 'media_admins_login_phone_e164_format_check'
      and conrelid = 'public.media_admins'::regclass
  ) then
    alter table public.media_admins
      add constraint media_admins_login_phone_e164_format_check
      check (
        login_phone_e164 is null
        or login_phone_e164 ~ '^\+91[6-9][0-9]{9}$'
      );
  end if;
end $$;

create unique index if not exists media_admins_login_phone_e164_uidx
  on public.media_admins (login_phone_e164)
  where login_phone_e164 is not null;

-- Keep the login alias hidden from Android clients. The app needs only the UUID
-- to confirm membership; trusted Edge Functions use service_role for mapping.
revoke select on table public.media_admins from anon, authenticated;
grant select (user_id) on table public.media_admins to authenticated;
grant select, update on table public.media_admins to service_role;

-- Persist per-IP throttling for the unauthenticated password-login endpoint.
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table if not exists private.admin_login_rate_limits (
  user_id uuid not null references auth.users(id) on delete cascade,
  ip_hash text not null check (ip_hash ~ '^[a-f0-9]{64}$'),
  window_started_at timestamptz not null default now(),
  attempts integer not null default 0 check (attempts >= 0),
  primary key (user_id, ip_hash)
);

alter table private.admin_login_rate_limits enable row level security;
revoke all on table private.admin_login_rate_limits from public, anon, authenticated, service_role;

create or replace function public.consume_admin_login_rate_limit(
  p_user_id uuid,
  p_ip_hash text
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_attempts integer;
  v_window_started_at timestamptz;
  v_allowed boolean;
  v_retry_after integer;
begin
  if coalesce((select auth.jwt() ->> 'role'), '') <> 'service_role' then
    raise exception 'Service role required' using errcode = '42501';
  end if;

  if p_user_id <> '8e7c6697-4829-43a6-82fc-388b3aa15a4c'::uuid
     or p_ip_hash !~ '^[a-f0-9]{64}$'
     or not exists (
       select 1
       from public.media_admins
       where user_id = p_user_id
         and login_phone_e164 is not null
     ) then
    raise exception 'Invalid Admin rate-limit key' using errcode = '22023';
  end if;

  insert into private.admin_login_rate_limits (user_id, ip_hash, window_started_at, attempts)
  values (p_user_id, p_ip_hash, now(), 1)
  on conflict (user_id, ip_hash) do update
    set window_started_at = case
          when private.admin_login_rate_limits.window_started_at <= now() - interval '15 minutes'
            then now()
          else private.admin_login_rate_limits.window_started_at
        end,
        attempts = case
          when private.admin_login_rate_limits.window_started_at <= now() - interval '15 minutes'
            then 1
          else private.admin_login_rate_limits.attempts + 1
        end
  returning attempts, window_started_at
    into v_attempts, v_window_started_at;

  v_allowed := v_attempts <= 8;
  v_retry_after := greatest(
    1,
    ceil(extract(epoch from (v_window_started_at + interval '15 minutes' - now())))::integer
  );

  return jsonb_build_object(
    'allowed', v_allowed,
    'retry_after_seconds', case when v_allowed then 0 else v_retry_after end
  );
end;
$$;

create or replace function public.reset_admin_login_rate_limit(
  p_user_id uuid,
  p_ip_hash text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if coalesce((select auth.jwt() ->> 'role'), '') <> 'service_role' then
    raise exception 'Service role required' using errcode = '42501';
  end if;

  if p_user_id <> '8e7c6697-4829-43a6-82fc-388b3aa15a4c'::uuid
     or p_ip_hash !~ '^[a-f0-9]{64}$' then
    raise exception 'Invalid Admin rate-limit key' using errcode = '22023';
  end if;

  delete from private.admin_login_rate_limits
  where user_id = p_user_id
    and ip_hash = p_ip_hash;
end;
$$;

revoke all on function public.consume_admin_login_rate_limit(uuid, text) from public, anon, authenticated;
grant execute on function public.consume_admin_login_rate_limit(uuid, text) to service_role;

revoke all on function public.reset_admin_login_rate_limit(uuid, text) from public, anon, authenticated;
grant execute on function public.reset_admin_login_rate_limit(uuid, text) to service_role;
