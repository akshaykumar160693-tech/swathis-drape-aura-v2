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

## 2. Configure the existing Admin account for mobile authentication

The Android app supports two sign-in methods for the same Supabase Auth user:

- **SMS OTP:** Supabase sends an SMS code. The app provides a five-minute countdown for entering it; Supabase's Auth OTP expiry and resend limits remain controlled by the project configuration and SMS provider.
- **Phone + password:** Supabase Auth verifies the phone number and password using its native password flow. Supabase stores and verifies the password hash; the Android app does not keep a copy.

Configure the account once before testing:

1. Open **Authentication → Users** and locate the existing owner account that is already authorised in `public.media_admins`. Do not create a second Auth user for the same owner; the allowlist is keyed by the Auth user ID.
2. Add the owner's mobile number to that existing user in international format (`+91` followed by the 10-digit Indian mobile number). Verify/confirm that phone number through the configured SMS flow before using OTP sign-in.
3. Open **Authentication → Sign In / Providers → Phone** and enable phone authentication. Configure a supported SMS provider and its credentials in the Supabase Dashboard. SMS delivery can incur provider charges and is subject to provider and Supabase rate limits. For an Indian sender, complete the applicable TRAI DLT registration for the sender/header and message template with your SMS provider before live delivery.
4. Set a strong, unique password on the same Auth user. Use a new password that has not been shared in messages or committed to source control. Supabase Auth manages password hashing and verification.
5. Keep the existing owner Auth user's UID in `public.media_admins`. After either sign-in method returns a session, the app checks that UID against this allowlist before opening the Admin workspace. An authenticated but non-allowlisted user is signed out and denied access.

The app sends OTP requests with user creation disabled (`create_user = false`), so an unknown phone number cannot create a new owner account. The app disables OTP entry after five minutes. Supabase's hosted Auth OTP lifetime is configured separately; the hosted default is one hour. To make the server-side OTP lifetime five minutes too, set the project's OTP expiry to **300 seconds** in **Authentication → Sign In / Providers**. Supabase applies that expiry setting to other confirmation/recovery/change/invitation codes as well, so check those flows before changing it. The password is sent only to Supabase Auth over HTTPS; it is never written to Firestore, Postgres application tables, local preferences, source code, or the APK.

Official configuration references: [Supabase Phone Login](https://supabase.com/docs/guides/auth/phone-login), [Password-based Auth](https://supabase.com/docs/guides/auth/passwords), and [Production Security Checklist](https://supabase.com/docs/guides/security/production-checklist).

## 3. Grant media-admin access

In SQL Editor, run this separately after replacing the placeholder with the Auth user's UID:

```sql
insert into public.media_admins (user_id)
values ('PASTE_AUTH_USER_UID_HERE')
on conflict (user_id) do nothing;
```

Only users explicitly added to `media_admins` can manage media. Do not grant admin access using user-editable metadata.

## 4. Client configuration

The Android app's Supabase client uses only:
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
