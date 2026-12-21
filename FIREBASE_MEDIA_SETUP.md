# Legacy Firebase media setup note

Firebase is not required for Admin mobile authentication or marketing-media storage in this app.

- Admin SMS OTP and phone/password authentication use Supabase Auth.
- Admin permission is checked against the existing RLS-protected `public.media_admins` allowlist.
- Marketing images and media metadata use Supabase Storage and Postgres.

Use [SUPABASE_MEDIA_SETUP.md](SUPABASE_MEDIA_SETUP.md) for current setup instructions. Do not add Firebase service-account credentials, Firebase service-role credentials, or Supabase secret keys to the Android app or GitHub repository.

The Firebase Functions and Firestore rules that remain in this repository are starter scaffolding for the separate booking workflow; they are not part of the Admin mobile authentication flow.
