-- Allow a single physical Storage object to be referenced by more than one
-- media collection (for example, Gallery and Services can share the same photo).
alter table public.media_assets
    drop constraint if exists media_assets_storage_path_key;

create index if not exists media_assets_storage_path_idx
    on public.media_assets (storage_path)
    where storage_path is not null;

-- Trusted backend functions use service_role for controlled storage migration
-- and metadata maintenance. Never put these elevated credentials in Android.
grant select, update on table public.media_assets to service_role;
