# Supabase Auth and production setup

The existing Supabase project is the single backend for media and Swathi's Drape Aura business data. The Android app uses Supabase Auth, Postgres/RLS, trusted Postgres RPCs and Edge Functions. No Firebase SDK or Firebase backend is required by this app.

## Admin authentication: mobile number + password, no SMS

The Admin uses the **existing Supabase Auth user and password**. The mobile number is a private login alias, not a Supabase Phone Auth identity.

- Supabase **Email/Password Auth stays enabled** for the existing Admin account.
- Supabase **Phone Auth stays disabled**. Do not enable it or configure any SMS provider for this flow.
- The configured mobile alias is stored in `public.media_admins.login_phone_e164`. The column has a unique constraint and is not selectable by the Android `authenticated` role; only trusted server code can read it.
- The app does not create a second Auth user, change the existing password, edit `auth.users` directly, trust user metadata, or contain a service-role/secret key.
- After login, the app imports a normal Supabase Auth session for the existing user and checks that the resulting Auth UUID matches the server-controlled `media_admins` allowlist.
- The one-time mobile alias setup has already been completed for the existing Admin account. The app therefore exposes **only normal mobile-number/password sign-in**.

### Normal Admin sign-in

The app sends the mobile number and password to the `admin-phone-password-login` Edge Function. This endpoint:

1. Resolves the number against the unique private alias for the one existing Admin UUID.
2. Applies database-backed per-IP throttling (eight attempts per 15-minute window).
3. Uses the matching Auth user's confirmed email to verify the submitted password through Supabase's normal Email/Password token endpoint.
4. Confirms the returned Auth session belongs to the same fixed Admin UUID and returns only the access/refresh token pair and expiry data.
5. The Android app imports that session into the Supabase Kotlin Auth client and checks `media_admins` before opening Admin screens.

The login function is intentionally callable before a JWT exists, but it does not accept a user ID or arbitrary email. It only supports the one fixed Admin identity and configured alias. Wrong credentials return a generic error. Keep the `admin-phone-password-login` Edge Function active with JWT verification disabled because it performs its own credential verification and is called before a session exists. Never expose its service-role key or change its implementation/security settings without reviewing the flow.

The obsolete `migrate-admin-phone` setup endpoint has been retired. Do not re-enable or recreate it; the app no longer contains migration UI or client code. The mobile alias in `media_admins` must remain intact for normal login.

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
- Keep all service-role use server-side only.
- Direct customer inserts/updates on booking rows are denied; customer booking creation uses the server-validated `create_booking_request` RPC.
- The booking RPC reads authoritative service prices, applies configured home-service travel charges, validates selected active offers and serializes time-slot capacity checks.

## Build and device test

~~~bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
~~~

The Admin login rule tests cover Indian E.164 formatting, invalid mobile numbers, login-button eligibility, Admin session allowlisting and session exit behaviour.

Test on a real Android device:

1. Open Admin Login and sign in with the configured mobile number and existing Admin password.
2. Confirm the Admin dashboard, bookings and Media Management open under the existing account.
3. Sign out, then verify an unrelated mobile number cannot access Admin.
4. Verify customer browsing and guest checkout still work after Admin sign-out.

## Remaining production boundaries

The following still need completion/verification: anonymous customer account linking/recovery, CAPTCHA token handoff, receipt and payment-screenshot uploads to Storage, WhatsApp Business notifications, final cancellation/refund policy settings, dynamic BI analytics, full Android CI/device regression and production release review. BI charts remain illustrative until their data queries are completed.
