-- Tighten media-admin RLS without SECURITY DEFINER execution.
-- The helper reads only the caller's own allowlist row; SECURITY INVOKER makes
-- that lookup subject to media_admins RLS instead of bypassing it.
create or replace function public.is_media_admin()
returns boolean
language sql
stable
security invoker
set search_path = public, auth
as $$
    select exists (
        select 1
        from public.media_admins
        where user_id = (select auth.uid())
    );
$$;

revoke all on function public.is_media_admin() from public;
revoke all on function public.is_media_admin() from anon;
grant execute on function public.is_media_admin() to authenticated;

-- Evaluate auth.uid() once per statement and keep membership rows private.
drop policy if exists "Media admins can read their own membership" on public.media_admins;
create policy "Media admins can read their own membership"
on public.media_admins
for select
to authenticated
using (user_id = (select auth.uid()));

-- Separate anonymous public reads from authenticated reads. Signed-in customers
-- see published media; allowlisted admins can also see hidden/draft records.
drop policy if exists "Published media is readable by everyone" on public.media_assets;
drop policy if exists "Media admins can read all media" on public.media_assets;

create policy "Published media is readable by anonymous users"
on public.media_assets
for select
to anon
using (published = true);

create policy "Authenticated users can read published and admin media"
on public.media_assets
for select
to authenticated
using (published = true or (select public.is_media_admin()));

-- Wrap stable admin checks in scalar subqueries so PostgreSQL can evaluate
-- them once per statement. These rules continue to protect both metadata and
-- the Storage bucket, including all write/delete operations.
drop policy if exists "Media admins can insert media" on public.media_assets;
create policy "Media admins can insert media"
on public.media_assets
for insert
to authenticated
with check ((select public.is_media_admin()));

drop policy if exists "Media admins can update media" on public.media_assets;
create policy "Media admins can update media"
on public.media_assets
for update
to authenticated
using ((select public.is_media_admin()))
with check ((select public.is_media_admin()));

drop policy if exists "Media admins can delete media" on public.media_assets;
create policy "Media admins can delete media"
on public.media_assets
for delete
to authenticated
using ((select public.is_media_admin()));

drop policy if exists "Media admins can upload media files" on storage.objects;
create policy "Media admins can upload media files"
on storage.objects
for insert
to authenticated
with check (bucket_id = 'sda-media' and (select public.is_media_admin()));

drop policy if exists "Media admins can update media files" on storage.objects;
create policy "Media admins can update media files"
on storage.objects
for update
to authenticated
using (bucket_id = 'sda-media' and (select public.is_media_admin()))
with check (bucket_id = 'sda-media' and (select public.is_media_admin()));

drop policy if exists "Media admins can delete media files" on storage.objects;
create policy "Media admins can delete media files"
on storage.objects
for delete
to authenticated
using (bucket_id = 'sda-media' and (select public.is_media_admin()));
