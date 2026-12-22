# Media hosting migration note

This document records the earlier GitHub-manifest media workflow. The GitHub manifest is no longer used as a runtime fallback; Supabase Postgres and Supabase Storage are the single published-media source.

The active media backend is now **Supabase Storage + Postgres metadata + Supabase Auth**, configured in:
- `supabase/migrations/001_media_backend.sql`
- `SUPABASE_MEDIA_SETUP.md`

After the Supabase migration is applied and the app update is released:
- The customer app reads published media metadata from Supabase.
- The existing 29 media records retain their stable IDs and now point to Supabase Storage objects.
- New uploads are stored in the Supabase `sda-media` bucket.
- Only users explicitly added to `public.media_admins` can upload, publish, reorder, hide or delete media.
- If Supabase is unavailable on a cold start, remote image areas show the neutral placeholder. A last successful manifest snapshot is kept in memory for short transient refresh failures.

Do not follow the old GitHub upload/manifest editing instructions for new media changes. Use the in-app Image Management screen instead.
