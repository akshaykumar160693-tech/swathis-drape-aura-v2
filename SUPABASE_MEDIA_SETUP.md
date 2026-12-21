# Supabase media backend setup

Project: `swathis-drape-aura-media` (Mumbai / `ap-south-1`)

## 1. Create the schema and Storage bucket

Run the SQL migrations in order:

1. Open Supabase **SQL Editor**.
2. Run `supabase/migrations/001_media_backend.sql`. This creates the media tables, public Storage bucket, RLS policies and seeds the 29 stable media records with their original GitHub image URLs.
3. Run `supabase/migrations/002_shared_storage_paths_and_backend_grants.sql`. This allows multiple collection records to reference the same physical image and grants the trusted backend role the required metadata access. Do not put backend secret keys in the Android app.
4. Open **Storage → sda-media** and upload the 23 unique files from `media/images/` using these exact object paths:

| Storage folder | Files |
| --- | --- |
| `banners/` | `banner_1.png` through `banner_8.png` |
| `branding/` | `swathi_drape_aura_logo.webp` |
| `editorial/` | `photo_hero.jpg`, `photo_bridal.jpg`, `photo_promo.jpg`, `photo_saree_detail.jpg` |
| `gallery/` | `bridal_draping.png`, `madisar_draping.png`, `bridesmaid_draping.png`, `prepleated_saree.png`, `lpressed_pleats.png`, `fluffy_pleats.png` |
| `services/` | `drape.png`, `press_pleat.png`, `bridal_look.png`, `our_work.png` |

   The six Gallery photos are also referenced by Services records. Upload each of those files once under `gallery/`; the records share the same object path.
5. Only after all 23 objects are uploaded, run `supabase/migrations/003_finalize_media_storage_paths.sql`. It checks that every required object exists before switching all 29 records from GitHub URLs to Supabase Storage paths.
6. Run `supabase/migrations/004_harden_media_admin_rls.sql`. It changes the admin-check helper to `SECURITY INVOKER`, restricts its execution to signed-in users, and optimizes the RLS policies without changing the admin allowlist.

The completed inventory is **29 database records backed by 23 unique Storage objects** (approximately 34.9 MB). For this project, all 23 objects have already been uploaded and checksum-verified, and all 29 records now point to Storage.

## 2. Create and configure the owner login

1. Open **Authentication → Users**.
2. Choose **Add user** / **Create new user** and create the owner's account using the email address that should receive admin OTPs.
3. Confirm the email address for this Auth user. The Android app requests OTP with user creation disabled, so an unknown email cannot create a new account or become an admin.
4. Open **Authentication → Email Templates**.
5. Update both the **Magic Link or OTP** template and the **Confirm Sign Up** template to include the six-digit code variable `{{ .Token }}` (instead of relying only on `{{ .ConfirmationURL }}`). The Android app expects the owner to type this code into the app.
6. Ensure Auth email delivery is configured. For production, configure a custom SMTP provider under the project's Auth email settings and verify the sender domain.

The Android app does not store or require the owner's Supabase password. It uses email OTP and then checks the signed-in Auth UID against `public.media_admins`.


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
