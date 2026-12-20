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
    id text not null default gen_random_uuid()::text,
    collection text not null check (collection in ('banners', 'offers', 'services', 'gallery', 'branding', 'editorial')),
    title text not null,
    storage_path text unique,
    source_url text,
    sort_order integer not null default 0,
    published boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint media_assets_has_source check (storage_path is not null or source_url is not null),
    primary key (collection, id)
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


-- Import current media using the same stable IDs used by existing app screens.
insert into public.media_assets (id, collection, title, storage_path, source_url, sort_order, published)
values
('banner_1', 'banners', 'Homepage banner 1', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_1.png', 1, true),
('banner_2', 'banners', 'Homepage banner 2', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_2.png', 2, true),
('banner_3', 'banners', 'Homepage banner 3', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_3.png', 3, true),
('banner_4', 'banners', 'Homepage banner 4', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_4.png', 4, true),
('banner_5', 'banners', 'Homepage banner 5', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_5.png', 5, true),
('banner_6', 'banners', 'Homepage banner 6', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_6.png', 6, true),
('banner_7', 'banners', 'Homepage banner 7', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_7.png', 7, true),
('banner_8', 'banners', 'Homepage banner 8', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_8.png', 8, true),
('draping', 'services', 'Draping category', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/drape.png', 1, true),
('prepleating', 'services', 'Pre-pleating category', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/press_pleat.png', 2, true),
('bridal_looks', 'services', 'Bridal looks category', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/bridal_look.png', 3, true),
('our_work', 'services', 'Our work category', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/our_work.png', 4, true),
('bridal_draping', 'services', 'Bridal draping', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/bridal_draping.png', 5, true),
('madisar_draping', 'services', 'Madisar draping', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/madisar_draping.png', 6, true),
('bridesmaid_draping', 'services', 'Bridesmaid draping', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/bridesmaid_draping.png', 7, true),
('prepleated_saree', 'services', 'Pre-pleated saree', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/prepleated_saree.png', 8, true),
('lpressed_pleats', 'services', 'Pressed pleats', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/lpressed_pleats.png', 9, true),
('fluffy_pleats', 'services', 'Fluffy pleats', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/fluffy_pleats.png', 10, true),
('bridal_draping', 'gallery', 'Bridal draping', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/bridal_draping.png', 1, true),
('madisar_draping', 'gallery', 'Madisar draping', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/madisar_draping.png', 2, true),
('bridesmaid_draping', 'gallery', 'Bridesmaid draping', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/bridesmaid_draping.png', 3, true),
('prepleated_saree', 'gallery', 'Pre-pleated saree', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/prepleated_saree.png', 4, true),
('lpressed_pleats', 'gallery', 'Pressed pleats', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/lpressed_pleats.png', 5, true),
('fluffy_pleats', 'gallery', 'Fluffy pleats', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/fluffy_pleats.png', 6, true),
('swathi_drape_aura_logo', 'branding', 'Swathi’s Drape Aura logo', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/swathi_drape_aura_logo.webp', 1, true),
('photo_hero', 'editorial', 'Saree styling inspiration', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/photo_hero.jpg', 1, true),
('photo_bridal', 'editorial', 'Bridal editorial photo', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/photo_bridal.jpg', 2, true),
('photo_promo', 'editorial', 'Promotional editorial photo', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/photo_promo.jpg', 3, true),
('photo_saree_detail', 'editorial', 'Saree detail photo', null, 'https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/photo_saree_detail.jpg', 4, true)
on conflict (collection, id) do nothing;
