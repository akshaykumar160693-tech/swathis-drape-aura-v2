# Supabase Auth and production setup

The existing Supabase project is the single backend for media and Swathi's Drape Aura business data. The Android app uses Supabase Auth, Postgres/RLS, trusted Postgres RPCs and Edge Functions. No Firebase SDK or Firebase backend is required by this app.

## Admin authentication: registered mobile + SMS OTP or password

Admin authentication uses the existing Supabase Auth user and the same fixed public.media_admins allowlist identity. The app supports two sign-in methods for that one account:

- SMS OTP: Supabase Phone Auth sends a six-digit code to the phone number already attached to the existing Admin Auth user. The app starts a five-minute entry countdown and verifies the code through Supabase Auth.
- Password: the app calls the admin-phone-password-login Edge Function, which resolves the private mobile alias to that same existing Admin Auth user and verifies the submitted password through Supabase Email/Password Auth.

Both methods import a normal Supabase Auth session, retrieve the authenticated user, and verify the exact Admin UUID against public.media_admins before showing any Admin screen. An authenticated but non-allowlisted account is signed out. No second Admin identity is created and the app never stores a password, service-role key or Supabase secret.

### Required one-time Supabase configuration

1. Keep the existing Admin Auth user and its public.media_admins row. Do not create a second Admin account.
2. Keep Email/Password Auth enabled for the password fallback.
3. Enable Phone Auth in Supabase Dashboard → Authentication → Sign In / Providers.
4. Add and verify the owner's mobile number on the same existing Admin Auth user whose UUID is already allowlisted. The verified Auth phone and the private media_admins.login_phone_e164 alias must refer to that same identity.
5. Configure a supported SMS provider. For Indian delivery, complete the provider's required DLT sender ID, entity and template registration before expecting SMS delivery.
6. Set the Supabase Auth SMS OTP expiry to 300 seconds (five minutes), and retain the app-side five-minute timer. Supabase provider rate limits still apply.
7. Keep the admin-phone-password-login Edge Function active with JWT verification disabled. It is called before a session exists and performs its own credential verification and fixed-identity checks.

The app requests SMS OTP with account creation disabled. It does not accept a newly created or arbitrary Auth user as Admin. After OTP verification it checks the returned Auth UUID against the server-controlled Admin allowlist. The password fallback continues to use the private mobile alias and the existing confirmed email/password identity. Keep the alias unique and private; authenticated clients may read only media_admins.user_id.

### Sign-in and authorization checks

- Enter the registered 10-digit Indian mobile number.
- Choose Send SMS OTP and enter the six-digit code before the five-minute timer expires, or choose Use password instead and enter the existing Admin password.
- Both routes must land on the same allowlisted Auth UUID.
- An unrelated mobile number or authenticated non-admin user must not gain access; non-allowlisted sessions are signed out.
- Admin sign-out must not sign out the customer's anonymous/member identity.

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

The Admin login rule tests cover Indian E.164 formatting, invalid mobile numbers, password-button eligibility, six-digit SMS OTP validation, OTP request/verification eligibility, Admin session allowlisting and session exit behaviour.

Test on a real Android device:

1. Open Admin Login and verify the registered 10-digit mobile number is required before either sign-in method is enabled.
2. Test SMS OTP delivery, the six-digit input validation, the five-minute countdown, expiry, resend and successful verification.
3. Sign out and test the password fallback with the existing Admin password.
4. Confirm both successful methods reach the same Admin dashboard and that bookings, team management and Media Management remain available.
5. Verify an unrelated/non-allowlisted Auth user is rejected and signed out.
6. Verify customer browsing, member sign-in and guest checkout remain functional after Admin sign-out.

## Remaining production boundaries

The following still need completion/verification: anonymous customer account linking/recovery, CAPTCHA token handoff, receipt and payment-screenshot uploads to Storage, WhatsApp Business notifications, final cancellation/refund policy settings, dynamic BI analytics, full Android CI/device regression and production release review. BI charts remain illustrative until their data queries are completed.
