-- Allow unauthenticated customers to read active catalogue rows without
-- requiring permission to execute the Admin membership helper.
drop policy if exists "Active services are public" on public.service_catalog;

create policy "Active services are public"
on public.service_catalog
for select
to anon, authenticated
using (active = true);

-- Authenticated Admins may also read inactive rows in the Admin editor.
create policy "Admins can view all services"
on public.service_catalog
for select
to authenticated
using (public.is_media_admin());
