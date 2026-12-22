-- Fix the server-side membership API grants and keep public read policies callable
-- by the anon role without evaluating the authenticated Admin helper.
--
-- The membership Edge Functions use service_role to look up and upsert profiles.
grant select, insert, update on table public.app_profiles to service_role;

-- Admin-only visibility is evaluated for authenticated sessions only.
-- Anonymous visitors need only active/published rows and must not execute
-- is_media_admin(), which is not granted to the anon role.
drop policy if exists "Active offers are public" on public.offers;
create policy "Active offers are public"
  on public.offers for select to anon
  using (active = true);
create policy "Active offers and admins can view all"
  on public.offers for select to authenticated
  using (active = true or (select public.is_media_admin()));

drop policy if exists "Published content is public" on public.content_items;
create policy "Published content is public"
  on public.content_items for select to anon
  using (published = true);
create policy "Published content and admins can view all"
  on public.content_items for select to authenticated
  using (published = true or (select public.is_media_admin()));

drop policy if exists "Public can read payment and support settings; admins read all"
  on public.business_settings;
create policy "Public can read payment and support settings"
  on public.business_settings for select to anon
  using (setting_key in ('payment_upi', 'support_phone'));
create policy "Customers can read payment and support settings; admins read all"
  on public.business_settings for select to authenticated
  using (
    setting_key in ('payment_upi', 'support_phone')
    or (select public.is_media_admin())
  );
