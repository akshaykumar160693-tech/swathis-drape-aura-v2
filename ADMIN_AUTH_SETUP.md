# Supabase Auth and production setup

The existing Supabase project is the single backend for media and Swathi's Drape Aura business data. The Android app uses Supabase Auth, Postgres/RLS, trusted Postgres RPCs and Edge Functions. No Firebase SDK or Firebase backend is required by this app.

## Admin authentication: mobile number + password, no SMS

The Admin uses the **same existing Supabase Auth user and password**. The mobile number is a private login alias, not a Supabase Phone Auth identity.

- Supabase **Email/Password Auth stays enabled** for the existing Admin account.
- Supabase **Phone Auth stays disabled**. Do not enable it or configure Twilio, MSG91, Vonage, WhatsApp OTP or any other SMS provider for this flow.
- The mobile alias is stored in `public.media_admins.login_phone_e164`. The column has a unique constraint and is not selectable by the Android `authenticated` role; only the trusted Edge Functions can read/write it.
- The app never creates a second Auth user, changes the existing password, edits `auth.users` directly, trusts user metadata, or contains a service-role/secret key.
- After login, the app imports a normal Supabase Auth session for the existing user and checks that the resulting Auth UUID matches the server-controlled `media_admins` allowlist.

### One-time setup for the existing Admin account

1. On the Admin Login screen, choose **First-time setup? Link existing Admin account**.
2. Enter the owner-controlled 10-digit mobile number, the email used by the current Admin account, and its existing email password.
3. The app signs in through the existing Email/Password Auth provider. It does not change the app's current guest/customer session.
4. The protected `migrate-admin-phone` Edge Function verifies the confirmed email session, requires the exact existing Admin Auth UUID and exactly one allowlist row, and stores the phone as a private alias on that same `media_admins` row.
5. The Auth UUID and password remain unchanged. No phone Auth field is changed and no OTP/SMS is sent.
6. Return to the normal Admin Login screen and sign in with the mobile number and the same existing password.

This one-time setup does **not** prove phone ownership through an SMS challenge. It relies on the existing confirmed email/password login and the Admin owner's explicit confirmation that they control the mobile number. Complete it only with a number the owner controls. A phone number by itself is not sufficient to sign in; the existing password is still required.

### Normal Admin sign-in

The app sends the mobile number and password to the `admin-phone-password-login` Edge Function. This endpoint:

1. Resolves the number against the unique private alias for the one existing Admin UUID.
2. Applies database-backed per-IP throttling (eight attempts per 15-minute window).
3. Uses the matching Auth user's confirmed email to verify the submitted password through Supabase's normal Email/Password token endpoint.
4. Confirms the returned Auth session belongs to the same fixed Admin UUID and returns only the access/refresh token pair and expiry data.
5. The Android app imports that session into the Supabase Kotlin Auth client and checks `media_admins` before opening Admin screens.

The login function is intentionally callable before a JWT exists, but it does not accept a user ID or arbitrary email. It only supports the one fixed Admin identity and the configured alias. Wrong credentials return a generic error. Do not expose the service-role key or change either Edge Function's security settings without reviewing this flow.

After successful migration and a real device login test, the one-time `migrate-admin-phone` function can be removed. The `admin-phone-password-login` function must remain because it performs mobile-alias password sign-in.

## Guest checkout / anonymous customer sessions

Guest browsing and checkout use Supabase Anonymous Sign-Ins. Enable **Anonymous Sign-Ins** in Supabase Dashboard → Authentication → Sign In / Providers. Review Auth rate limits and add CAPTCHA integration before enabling mandatory CAPTCHA for the Android guest flow; the current client does not yet submit a CAPTCHA token.

Anonymous users use the Postgres `authenticated` role. RLS policies scope profiles, addresses and bookings to the current Auth UID. Guest identities cannot be recovered after sign-out, app-data clearing/reinstall or switching devices until account linking/customer recovery is implemented.

## Android project configuration

Create or update root `local.properties` (do not commit it):

~~~properties
SUPABASE_URL=https://ysxveppqyxqawlwfpvvr.supabase.co
SUPABASE_PUBLISHABLE_KEY=YOUR_SUPABASE_PUBLISHABLE_KEY
~~~

Use the publishable key from Supabase Dashboard → Project Settings → API Keys. A publishable key is designed for client apps. Never put a Supabase secret/service-role key in the APK, Git, `local.properties` or this chat.

## Customer-facing UPI and support details

After Admin sign-in, open **Settings** and enter the actual UPI ID and customer support mobile number, then tap **Save payment & support details**. Only the UPI ID and support number are exposed to guest/customer sessions through the restricted `get_customer_business_settings()` RPC; private settings such as slot capacity remain Admin-only.

The app does not collect funds or verify UPI transactions automatically. Customers pay externally, submit a UTR and Admin manually verifies it. The payment ledger records verified advances, balances and refund entries. The in-app payment summary is not a GST/tax invoice.

## Security and database

- Keep RLS enabled on `media_admins` and all operational tables.
- Keep `login_phone_e164` private: authenticated clients may read only `media_admins.user_id`; trusted server functions manage the alias.
- Keep Admin membership writes restricted to trusted dashboard/server workflows.
- Never use `user_metadata` as an Admin authorization source.
- Enable Supabase leaked-password protection before production.
- Keep the two Admin Edge Functions' service-role use server-side only.
- Direct customer inserts/updates on booking rows are denied; customer booking creation uses the server-validated `create_booking_request` RPC.
- The booking RPC reads authoritative service prices, applies configured home-service travel charges, validates selected active offers and serializes time-slot capacity checks.

## Build and device test

~~~bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
~~~

The Admin login rule tests cover Indian E.164 formatting, invalid mobile numbers, login-button eligibility, existing-account migration eligibility and allowlist requirements.

Test on a real Android device after completing setup:

1. Continue as a guest and verify browsing, services and images still load.
2. Open Admin Login and complete the one-time mobile-alias setup with the existing Admin email/password.
3. Return to Admin Login and sign in using the mobile number and the same password.
4. Confirm the Admin dashboard, bookings and Media Management open under the existing account.
5. Sign out, then verify an unrelated mobile number cannot access Admin.
6. Verify customer browsing and guest checkout still work after Admin sign-out.

## Remaining production boundaries

The following still need completion/verification: anonymous customer account linking/recovery, CAPTCHA token handoff, receipt and payment-screenshot uploads to Storage, WhatsApp Business notifications, final cancellation/refund policy settings, dynamic BI analytics, full Android CI/device regression and production release review. BI charts remain illustrative until their data queries are completed.
