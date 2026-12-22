# Supabase Auth and production setup

The Android app now uses Supabase Auth and the existing Supabase project for the media backend and business data. Firebase Auth, Firestore and Firebase Functions are no longer used by this app.

## Admin authentication

The Admin login is **mobile number + password only**. There is no Admin OTP flow, SMS delivery or passwordless login. A one-time existing-account migration screen is provided only to attach the phone to the already-established email/password Admin identity.

- The app signs in to Supabase Auth using the registered Indian mobile number and password.
- The phone Auth provider must be enabled in Supabase.
- No SMS provider is needed for the password sign-in itself. Do not configure Twilio, MSG91 or another SMS vendor solely for this login flow.
- After successful authentication, the app checks the signed-in Auth user's UUID against `public.media_admins`. A valid password without an allowlist row does not grant Admin access.
- The app never creates an Admin account and never trusts user-editable metadata for authorization.
- Customer guest sign-in remains unchanged and continues to use Supabase Anonymous Sign-Ins.

### Existing Admin account migration (one time)

The existing email/password Auth identity must be retained. Do not create a second Auth user or edit `auth.users` directly with SQL.

1. Open the Admin login screen and choose **First-time setup? Link existing Admin account**.
2. Enter the intended 10-digit mobile number, the email used by the current Admin account, and its existing email password.
3. The Android app signs in using the existing email identity, checks its UUID against `public.media_admins`, and calls the protected `migrate-admin-phone` Edge Function with that user's short-lived access token.
4. The Edge Function independently verifies the caller's JWT, requires the exact existing Admin UUID and exactly one matching `media_admins` row, and only attaches a phone if the Auth user's phone field is still empty. It sets `phone_confirm: true` through the server-side Auth Admin API. It does not accept an arbitrary user ID and cannot replace a phone that is already set.
5. The existing email and password remain unchanged. The function sends no OTP/SMS. Because this deliberately bypasses an SMS ownership check, complete it only for a mobile number the Admin owner controls. After setup, sign in through the normal mobile-number + password form.
6. Confirm the Auth UUID remains unchanged and that the same UUID is still in `media_admins`.

The function is deployed with JWT verification enabled. Its service-role credential is used only inside the Supabase Edge Function and is never put in Android, Git, `local.properties`, or this chat. Disable or remove the migration function after the owner has completed and tested the one-time setup.

Supabase supports phone/password authentication when Phone Auth is enabled. Supabase's Auth Admin API can update a user and mark a phone as confirmed, but this privileged operation is server-only. See the official Supabase documentation:
- [Phone + password authentication](https://supabase.com/docs/guides/auth/passwords)
- [Admin update user by ID](https://supabase.com/docs/reference/javascript/auth-admin-updateuserbyid)

Supabase warns that phone identifiers can be recycled by mobile carriers. Keep the Admin password strong and restrict access to the Admin number. Consider enabling MFA in a later security-hardening step.

## Guest checkout / anonymous customer sessions

Guest browsing and checkout use Supabase Anonymous Sign-Ins. This lets a guest create a customer-scoped profile, address and booking without having to create a password or sign in with a phone number first.

Before using guest checkout, open Supabase Dashboard → Authentication → Providers and enable **Anonymous Sign-Ins**. Review and tighten Auth rate limits before public use. CAPTCHA is recommended by Supabase, but this Android client does not yet collect and pass a CAPTCHA token to anonymous sign-in; do not make CAPTCHA mandatory for guest sign-in until that token integration is implemented. Anonymous Auth uses the `authenticated` Postgres role; the database RLS policies scope profile, address and booking access to the current Auth user.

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

The Admin login rule tests cover Indian E.164 formatting, invalid mobile numbers, phone/password login eligibility, existing-account migration eligibility, and Admin allowlist requirements.

Test on a real Android device after completing the setup above:

1. Open the app and browse without creating a password.
2. Complete customer name and mobile details in My Account; save an address.
3. Create a booking and verify it appears in My Bookings and the Admin booking list.
4. Approve the booking in Admin, submit a UTR as the customer and verify it as Admin.
5. Assign a team member, mark the appointment started/completed and settle the balance.
6. Test cancellation, reschedule, feedback, offers, service changes, expenses, content updates and audit history.
7. Sign out and sign in to Admin using the registered mobile number and password.
8. Try an unrelated mobile number and verify it cannot access the Admin workspace.

## Still not production-complete

Customer/Admin data reads and core booking, payment, team, expense, service, offer, content, settings and audit workflows are connected to Supabase. The following still need completion/verification: confirmed Admin phone identity and Phone Auth provider setup, anonymous Auth provider setup, CAPTCHA configuration, guest-account linking/recovery, receipt and payment-screenshot uploads to Storage, WhatsApp notifications, final cancellation/refund policy settings, dynamic BI analytics, full Android CI/device regression tests and production release review.

Firebase Messaging remains for Android push notifications. Crashlytics and Analytics are optional diagnostics/measurement SDKs.
