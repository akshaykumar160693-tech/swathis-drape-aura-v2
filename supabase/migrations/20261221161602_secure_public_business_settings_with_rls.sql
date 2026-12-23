-- Expose payment/support settings without a SECURITY DEFINER API function.
-- Admins retain full access; guests/customers can read only these two whitelisted keys.
drop policy if exists "Admins manage business settings" on public.business_settings;
drop policy if exists "Public can read payment and support settings; admins read all" on public.business_settings;
drop policy if exists "Admins insert business settings" on public.business_settings;
drop policy if exists "Admins update business settings" on public.business_settings;
drop policy if exists "Admins delete business settings" on public.business_settings;

create policy "Public can read payment and support settings; admins read all"
on public.business_settings for select to anon, authenticated
using (
  setting_key in ('payment_upi','support_phone')
  or (select public.is_media_admin())
);
create policy "Admins insert business settings"
on public.business_settings for insert to authenticated
with check ((select public.is_media_admin()));
create policy "Admins update business settings"
on public.business_settings for update to authenticated
using ((select public.is_media_admin()))
with check ((select public.is_media_admin()));
create policy "Admins delete business settings"
on public.business_settings for delete to authenticated
using ((select public.is_media_admin()));

grant select on public.business_settings to anon, authenticated;
grant insert,update,delete on public.business_settings to authenticated;

create or replace function public.get_customer_business_settings()
returns jsonb
language sql
stable
security invoker
set search_path = ''
as $$
  select coalesce(jsonb_object_agg(setting_key,setting_value),'{}'::jsonb)
  from public.business_settings
  where setting_key in ('payment_upi','support_phone');
$$;
revoke all on function public.get_customer_business_settings() from public;
grant execute on function public.get_customer_business_settings() to anon, authenticated;
