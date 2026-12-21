# Supabase Admin Authentication Setup

The Android app now uses Supabase Auth for Admin sign-in. Firebase Authentication and Firebase callable functions are no longer used by the Android Admin login flow.

The app supports:
- **Phone OTP:** Supabase sends an SMS OTP to the registered Admin phone number. OTP requests use `createUser = false`; an unknown phone cannot self-register through this screen.
- **Password:** Supabase Auth verifies the same registered phone number and its password. The app does not send passwords to a custom function or store password hashes itself.
- **Admin authorization:** After either sign-in method, the app checks the authenticated user's UUID against the existing `public.media_admins` allowlist. The app cannot insert or edit this allowlist. Existing Admin media permissions and the media backend are retained.

## 1. Configure the Android app

Create or update the root `local.properties` file (do not commit it):

~~~properties
SUPABASE_URL=https://ysxveppqyxqawlwfpvvr.supabase.co
SUPABASE_PUBLISHABLE_KEY=YOUR_SUPABASE_PUBLISHABLE_KEY
~~~

Use the publishable key from Supabase Dashboard → Project Settings → API Keys. A publishable key is designed for client apps; never put a Supabase secret/service-role key in the APK.

The Gradle build also accepts `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` environment variables for CI. If they are absent, the project still compiles in preview mode, but the Supabase login screen cannot authenticate.

## 2. Prepare the existing Admin Auth user

**Keep the same Auth user UUID that is already present in `public.media_admins`.** Admin authorization is tied to that UUID. Do not delete the current user and create a replacement without migrating the allowlist membership.

In Supabase Dashboard → Authentication → Users:

1. Locate the existing user associated with the current `media_admins` membership.
2. Add/confirm the Admin's E.164 phone number (`+91` followed by the 10-digit mobile number).
3. Set a strong password on that same Auth user.
4. Confirm the phone number as verified through the supported Auth Admin workflow.
5. Confirm that the user's UUID remains present in `public.media_admins`.

Do not put the Admin password, access token, refresh token, service-role key or SMS provider credentials in Git, the APK, or this chat.

## 3. Enable phone OTP delivery

In Supabase Dashboard → Authentication → Providers → Phone:

1. Enable phone authentication.
2. Configure an SMS provider (for example Twilio, Vonage, MessageBird, or a supported local provider).
3. Add the provider credentials in the Supabase dashboard's protected provider settings.
4. Configure the OTP expiration to **300 seconds** if the setting is available for the selected provider/project version, so it matches the app's five-minute entry timer.
5. Review the OTP request rate limit and configure a sensible resend policy.

For Indian SMS delivery, complete the provider's required sender ID, DLT registration and approved message-template setup before production testing. Provider configuration and SMS charges are separate from the Supabase SDK.

The app timer is a user-interface countdown. Supabase Auth remains authoritative for whether a code is valid or expired; do not treat the timer alone as proof of server-side expiry.

## 4. Protect the Admin allowlist

The app reads `media_admins` under the existing RLS policy that only permits an authenticated user to read their own membership. The Admin UUID is maintained through a trusted dashboard/server workflow, not from the Android client.

Keep RLS enabled on `media_admins` and do not grant `anon` insert/update/delete access. Never use user-editable `user_metadata` as an authorization source.

Enable Supabase leaked-password protection in Authentication → Security / Password settings before production use.

## 5. Build and test

~~~bash
./gradlew --no-daemon :app:assembleDebug
~~~

Test on a real Android device:

1. Open **My Account → Login as Admin**.
2. Enter fewer than 10 digits and confirm Send OTP remains disabled.
3. Enter the registered 10-digit number and request an OTP.
4. Confirm the OTP field and five-minute countdown appear.
5. Verify the SMS code and confirm the Admin Dashboard opens.
6. Sign out and test the same phone number with its password.
7. Try a different phone number and confirm it cannot enter the Admin workspace.
8. Confirm Dashboard, Bookings, Calendar, Staff Management, Services & Pricing, Payments, Expenses, BI, Reports, Settings and Media Management remain available to Admin.

## Backend boundaries

The existing Supabase project now has additive operational tables for profiles, customer addresses, service catalogue, offers, staff directory, bookings, booking items, assignments, payments, expenses, content, business settings and audit events. All new tables have RLS enabled. The existing `media_assets` and `media_admins` tables and media migration function are preserved.

This schema is the backend foundation, not a claim that every Compose screen is already connected to live data. The current app still has preview/local state in several customer and Admin workflows. The trusted booking and Admin state-transition RPCs are now deployed. The next integration stage must connect the Compose screens to those RPCs and add the remaining read/query repositories before production use.

Firebase Messaging is retained for Android push notifications. Crashlytics and Analytics are optional diagnostics/measurement SDKs; Firebase Auth, Firestore and Firebase Functions are not the target data/auth architecture.
