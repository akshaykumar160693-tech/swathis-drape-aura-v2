-- Expose only UPI and support details to guest/customer sessions.
create or replace function public.get_customer_business_settings()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(jsonb_object_agg(setting_key,setting_value),'{}'::jsonb)
  from public.business_settings
  where setting_key in ('payment_upi','support_phone');
$$;
revoke all on function public.get_customer_business_settings() from public;
grant execute on function public.get_customer_business_settings() to anon, authenticated;
