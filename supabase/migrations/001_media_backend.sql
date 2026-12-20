-- Swathi's Drape Aura: Supabase media backend
-- Run once in Supabase Dashboard > SQL Editor.
-- Public images are served from one public bucket; writes require an Auth user
-- explicitly listed in public.media_admins.

create extension if not exists pgcrypto;

create table if not exists public.media_admins (
    user_id uuid primary key references auth.users(id) on delete cascade,
    created_at timestamptz not null default now()
);

alter table public.media_admins enable row level security;

drop policy if exists "Media admins can read their own membership" on public.media_admins;
create policy "Media admins can read their own membership"
on public.media_admins
for select
to authenticated
using (user_id = auth.uid());

grant select on public.media_admins to authenticated;

create or replace function public.is_media_admin()
returns boolean
language sql
stable
security definer
set search_path = public, auth
as $$
    select exists (
        select 1
        from public.media_admins
        where user_id = auth.uid()
    );
$$;

revoke all on function public.is_media_admin() from public;
grant execute on function public.is_media_admin() to anon, authenticated;

create table if not exists public.media_assets (
    id uuid primary key default gen_random_uuid(),
    collection text not null check (collection in ('banners', 'offers', 'services', 'gallery', 'branding', 'editorial')),
    title text not null,
    storage_path text not null unique,
    sort_order integer not null default 0,
    published boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists media_assets_public_order_idx
on public.media_assets (collection, sort_order, created_at)
where published = true;

alter table public.media_assets enable row level security;

drop policy if exists "Published media is readable by everyone" on public.media_assets;
create policy "Published media is readable by everyone"
on public.media_assets
for select
to anon, authenticated
using (published = true);

drop policy if exists "Media admins can read all media" on public.media_assets;
create policy "Media admins can read all media"
on public.media_assets
for select
to authenticated
using (public.is_media_admin());

drop policy if exists "Media admins can insert media" on public.media_assets;
create policy "Media admins can insert media"
on public.media_assets
for insert
to authenticated
with check (public.is_media_admin());

drop policy if exists "Media admins can update media" on public.media_assets;
create policy "Media admins can update media"
on public.media_assets
for update
to authenticated
using (public.is_media_admin())
with check (public.is_media_admin());

drop policy if exists "Media admins can delete media" on public.media_assets;
create policy "Media admins can delete media"
on public.media_assets
for delete
to authenticated
using (public.is_media_admin());

grant select on public.media_assets to anon, authenticated;
grant insert, update, delete on public.media_assets to authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'sda-media',
    'sda-media',
    true,
    8388608,
    array['image/jpeg', 'image/png', 'image/webp']
)
on conflict (id) do update
set public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "Media admins can upload media files" on storage.objects;
create policy "Media admins can upload media files"
on storage.objects
for insert
to authenticated
with check (bucket_id = 'sda-media' and public.is_media_admin());

drop policy if exists "Media admins can update media files" on storage.objects;
create policy "Media admins can update media files"
on storage.objects
for update
to authenticated
using (bucket_id = 'sda-media' and public.is_media_admin())
with check (bucket_id = 'sda-media' and public.is_media_admin());

drop policy if exists "Media admins can delete media files" on storage.objects;
create policy "Media admins can delete media files"
on storage.objects
for delete
to authenticated
using (bucket_id = 'sda-media' and public.is_media_admin());

-- No public INSERT/UPDATE/DELETE policy is created.
-- Public bucket URLs allow customers to display published images without signing in.
