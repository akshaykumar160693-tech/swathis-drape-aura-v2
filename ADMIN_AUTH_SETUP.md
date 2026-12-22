# Supabase Auth and production setup

The Android app now uses Supabase Auth and the existing Supabase project for the media backend and business data. Firebase Auth, Firestore and Firebase Functions are no longer used by this app.

## Admin authentication

The Admin login supports:
- **Phone OTP:** send an SMS to the registered Admin phone; the request uses `createUser = false`, so the login screen cannot create new phone accounts.
- **Phone + password:** Supabase Auth verifies the password for that same phone identity.
- **Admin allowlist:** after authentication, the app verifies the signed-in Auth user's UUID against `public.media_admins`. Admin access is not controlled by user-editable profile metadata.

### First-time phone linking for the existing Admin Auth user

The existing Admin account may initially be an email/password Auth identity. The Android app includes a one-time **First-time Admin phone setup** flow for this migration:

1. In the app, open Profile → Admin Login and enter the Admin's 10-digit Indian mobile number.
2. Expand **First-time Admin phone setup**.
3. Enter the email address and current password already associated with the existing Admin Auth account.
4. The app signs in with those existing credentials and checks that the resulting Auth UUID is already present in `public.media_admins`.
5. Only after that allowlist check passes does the app request a phone change on that same Auth user. Supabase sends the phone-change verification OTP to the new mobile number.
6. Enter the six-digit OTP before the five-minute app timer expires. Supabase verifies the phone change on the same Auth UUID; the account is not deleted or recreated.
7. After setup, use either **Phone OTP** or **Phone + password** with the linked mobile number.

**Do not create a second Admin user, edit `auth.users` directly with SQL, or add the mobile number as a new user.** Preserve the existing UUID in `media_admins`. The app continues to deny Admin access unless the signed-in UUID is on this server-controlled allowlist.

The first-time setup asks for the existing Admin email/password only to prove control of that already-authorised Auth account. It does not store the password in the app or send it to a separate backend. Supabase handles password verification and phone-change verification.

## Configure SMS OTP

In Supabase Dashboard → Authentication → Providers → Phone:

1. Enable Phone Auth.
2. Enable **Phone confirmations** before running first-time phone linking; Supabase must require verification for phone changes.
3. Keep public phone sign-ups disabled. Admin OTP requests use `createUser = false`; first-time setup signs into the existing account and changes its phone instead of creating a user.
4. Configure a supported SMS provider (for example Twilio, Vonage, MessageBird or a provider with Indian SMS routes) and add credentials only in Supabase's protected dashboard settings.
5. Set OTP expiry to **300 seconds** where the hosted project/provider configuration supports it.
6. Review send and verify rate limits.
7. Complete the provider's Indian sender ID, DLT registration and approved message-template requirements before live delivery testing.

The app displays a five-minute countdown, but Supabase is authoritative for code expiry. The countdown alone does not invalidate a code on the server.

SMS provider fees are separate from the Android SDK.

## Guest checkout / anonymous customer sessions

Guest browsing and checkout use Supabase Anonymous Sign-Ins. This lets a guest create a customer-scoped profile, address and booking without having to create a password or sign in with a phone number first.

Before using guest checkout, open Supabase Dashboard → Authentication → Providers and enable **Anonymous Sign-Ins**. Review and tighten Auth rate limits before public use. CAPTCHA is recommended by Supabase, but this Android client does not yet collect and pass a CAPTCHA token to the anonymous sign-in or OTP request; do not make CAPTCHA mandatory for these flows until that token integration is implemented. Anonymous Auth uses the `authenticated` Postgres role; the database RLS policies scope profile, address and booking access to the current Auth user.

**Guest-account limitation:** an anonymous user is a real Auth identity. The guest's bookings and profile remain tied to that identity. If the user signs out, clears app data/reinstalls, or switches devices before a permanent sign-in/linking flow is added, they cannot recover that anonymous account through the current app. The app does not yet provide account conversion/linking or a customer phone-login recovery flow. Do not promise cross-device booking recovery for guest accounts until that is implemented.

## Android project configuration

The app uses the stable Supabase Kotlin SDK 3.2.3 with the current Android toolchain.

Create or update root `local.properties` (do not commit it):

~~~properties
SUPABASE_URL=https://ysxveppqyxqawlwfpvvr.supabase.co
SUPABASE_PUBLISHABLE_KEY=YOUR_SUPABASE_PUBLISHABLE_KEY
~~~

Use the publishable key from Supabase Dashboard → Project Settings → API Keys. A publishable key is designed for client apps. Never put a Supabase secret/service-role key in the APK, Git or this chat. The Gradle build also accepts the same values as CI environment variables.

## Customer-facing UPI and support details

After Admin sign-in, open **Settings** and enter the actual UPI ID and customer support mobile number, then tap **Save payment & support details**. Only the UPI ID and support number are exposed to guest/customer sessions through the restricted `get_customer_business_settings()` RPC; private settings such as slot capacity remain Admin-only.

The app does not collect funds or verify UPI transactions automatically. Customers pay externally, submit a UTR and Admin manually verifies it. The payment ledger records verified advances, balances and refund entries. The in-app payment summary is not a GST/tax invoice.

## Security and database

- Keep RLS enabled on `media_admins` and all operational tables.
- Keep Admin membership writes restricted to trusted dashboard/server workflows.
- Never use `user_metadata` as an Admin authorization source.
- Enable Supabase leaked-password protection before production.
- Direct customer inserts/updates on booking rows are denied; customer booking creation uses the server-validated `create_booking_request` RPC.
- The booking RPC reads authoritative service prices, applies configured home-service travel charges, validates selected active offers and serializes time-slot capacity checks.

## Build and device test

~~~bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
~~~

The Admin phone-auth rule tests cover Indian E.164 formatting, invalid mobile numbers, six-digit OTP validation, OTP-window expiry, Admin allowlist requirements and the `otp_disabled` recovery guidance.

Test on a real Android device after completing the setup above:

1. Open the app and browse without creating a password.
2. Complete customer name and mobile details in My Account; save an address.
3. Create a booking and verify it appears in My Bookings and the Admin booking list.
4. Approve the booking in Admin, submit a UTR as the customer and verify it as Admin.
5. Assign a team member, mark the appointment started/completed and settle the balance.
6. Test cancellation, reschedule, feedback, offers, service changes, expenses, content updates and audit history.
7. Sign out and sign in to Admin using both OTP and password.
8. Try an unrelated phone number and verify it cannot access the Admin workspace.

## Still not production-complete

Customer/Admin data reads and core booking, payment, team, expense, service, offer, content, settings and audit workflows are connected to Supabase. The following still need completion/verification: phone/SMS and anonymous Auth provider setup, CAPTCHA configuration, guest-account linking/recovery, receipt and payment-screenshot uploads to Storage, WhatsApp notifications, final cancellation/refund policy settings, dynamic BI analytics, full Android CI/device regression tests and production release review.

Firebase Messaging remains for Android push notifications. Crashlytics and Analytics are optional diagnostics/measurement SDKs.
