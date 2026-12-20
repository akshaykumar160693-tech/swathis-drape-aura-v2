# Media hosting migration note

This document describes the earlier GitHub-manifest media workflow. It is retained only to explain the temporary fallback used during migration.

The active media backend is now **Supabase Storage + Postgres metadata + Supabase Auth**, configured in:
- `supabase/migrations/001_media_backend.sql`
- `SUPABASE_MEDIA_SETUP.md`

After the Supabase migration is applied and the app update is released:
- The customer app reads published media metadata from Supabase.
- The existing 29 images are initially seeded as legacy GitHub URLs so the current screens keep their stable image IDs.
- New uploads are stored in the Supabase `sda-media` bucket.
- Only users explicitly added to `public.media_admins` can upload, publish, reorder, hide or delete media.
- GitHub manifest loading remains only as a temporary fallback if the Supabase media endpoint is unavailable.

Do not follow the old GitHub upload/manifest editing instructions for new media changes. Use the in-app Image Management screen instead.
