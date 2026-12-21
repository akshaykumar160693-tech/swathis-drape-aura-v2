-- Close direct customer writes until a trusted booking RPC/Edge Function
-- validates catalogue prices, slot capacity, customer identity and lifecycle transitions.
drop policy if exists "Customers submit own booking requests" on public.bookings;
drop policy if exists "Customers add items to own pending bookings" on public.booking_items;
create policy "Admins manage bookings" on public.bookings for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
grant select, insert, update, delete on public.staff_members to authenticated;
