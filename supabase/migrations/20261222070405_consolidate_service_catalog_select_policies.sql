-- Avoid duplicate permissive SELECT policies for authenticated service catalogue reads.
-- Anonymous customers see active services; authenticated customers see active services;
-- the allowlisted Admin can also see inactive rows for editing.

drop policy if exists "Active services are public" on public.service_catalog;
drop policy if exists "Admins can view all services" on public.service_catalog;

create policy "Active services are public"
on public.service_catalog
for select
to anon
using (active = true);

create policy "Active services and admins can view all"
on public.service_catalog
for select
to authenticated
using (
  active = true
  or (select public.is_media_admin())
);
