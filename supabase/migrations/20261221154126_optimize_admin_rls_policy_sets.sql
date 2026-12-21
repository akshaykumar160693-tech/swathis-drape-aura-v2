-- Avoid redundant permissive SELECT policies by separating Admin write actions.
drop policy if exists "Admins manage services" on public.service_catalog;
create policy "Admins insert services" on public.service_catalog for insert to authenticated with check ((select public.is_media_admin()));
create policy "Admins update services" on public.service_catalog for update to authenticated using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins delete services" on public.service_catalog for delete to authenticated using ((select public.is_media_admin()));
drop policy if exists "Admins manage offers" on public.offers;
create policy "Admins insert offers" on public.offers for insert to authenticated with check ((select public.is_media_admin()));
create policy "Admins update offers" on public.offers for update to authenticated using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins delete offers" on public.offers for delete to authenticated using ((select public.is_media_admin()));
drop policy if exists "Admins manage content" on public.content_items;
create policy "Admins insert content" on public.content_items for insert to authenticated with check ((select public.is_media_admin()));
create policy "Admins update content" on public.content_items for update to authenticated using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins delete content" on public.content_items for delete to authenticated using ((select public.is_media_admin()));
drop policy if exists "Admins manage bookings" on public.bookings;
create policy "Admins insert bookings" on public.bookings for insert to authenticated with check ((select public.is_media_admin()));
create policy "Admins update bookings" on public.bookings for update to authenticated using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins delete bookings" on public.bookings for delete to authenticated using ((select public.is_media_admin()));
create policy "Admins insert booking items" on public.booking_items for insert to authenticated with check ((select public.is_media_admin()));
