# Supabase media backend setup

Project: `swathis-drape-aura-media` (Mumbai / `ap-south-1`)

## 1. Create the schema and Storage bucket

1. Open the Supabase project.
2. Open **SQL Editor**.
3. Create a new query.
4. Paste the complete contents of `supabase/migrations/001_media_backend.sql`.
5. Run it and confirm it completes successfully.

This creates:
- `public.media_assets` — image metadata and publishing order. The migration imports the existing 29 manifest entries with their stable IDs and GitHub URLs, so existing app imagery remains visible during the transition.
- `public.media_admins` — explicit allowlist of admin Auth user IDs.
- `sda-media` — public image delivery bucket, limited to JPEG, PNG and WebP, 8 MiB per file.
- RLS policies: public users can read published metadata; only allowlisted authenticated users can create, update or delete metadata and upload/delete files.

## 2. Create the owner login

1. Open **Authentication → Users**.
2. Choose **Add user** / **Create new user**.
3. Enter the owner's email address and a strong password.
4. Confirm/create the user.
5. Copy the user's **UID**.

Do not send the password to anyone or commit it to GitHub.

## 3. Grant media-admin access

In SQL Editor, run this separately after replacing the placeholder with the Auth user's UID:

```sql
insert into public.media_admins (user_id)
values ('PASTE_AUTH_USER_UID_HERE')
on conflict (user_id) do nothing;
```

Only users explicitly added to `media_admins` can manage media. Do not grant admin access using user-editable metadata.

## 4. Client configuration

The Android app uses only:
- Project URL: `https://ysxveppqyxqawlwfpvvr.supabase.co`
- Publishable key: the `sb_publishable_...` value from **Settings → API Keys**.

Never place a Supabase Secret key in Android code, GitHub, an APK, or a client-side configuration file.

## 5. Media behavior

- Collections: `banners`, `offers`, `services`, `gallery`, `branding`, `editorial`.
- Only `published = true` rows are returned to customer screens.
- `sort_order` controls the order within each collection. Existing gallery/service/logo IDs are preserved so current screens continue to resolve their images.
- Uploads use unique object paths. Replacements should upload a new path, update the row, and only then remove the old object.
- Public image delivery means anyone who obtains an image URL can view that image. Do not store private/customer images in this bucket.

## 6. Free-plan notes

The free tier has usage limits and project pausing rules. Monitor Storage, egress and database usage in Supabase. This is a free-tier design, not unlimited free hosting.
