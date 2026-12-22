# Supabase backend

The existing `swathis-drape-aura-media` project is the single Supabase backend for the media and Swathi's Drape Aura business application.

## Existing media backend (preserved)

- `media_assets`: published banner/gallery/service media manifest records.
- `media_admins`: trusted Admin allowlist; the Android Admin workspace requires the current Auth user UUID to exist here.
- `migrate-media-assets`: existing media migration Edge Function.
- `migrate-admin-phone`: protected one-time migration for the existing allowlisted Admin identity. Requires that user's valid existing email/password session, checks the exact Auth UUID and `media_admins` row, and sets phone + `phone_confirm: true` only when the Auth phone is empty. It never creates a new Auth user and cannot overwrite an existing phone. Disable/remove it after successful migration.
- Existing Storage paths, media RLS and Admin membership are preserved.

## Operational tables

`app_profiles`, `customer_addresses`, `service_catalog`, `offers`, `staff_members`, `bookings`, `booking_items`, `booking_assignments`, `payments`, `expenses`, `content_items`, `business_settings` and `audit_events`.

Every new table has RLS enabled. Profiles and addresses are scoped to the current Auth user. Booking and payment reads use customer ownership or the Admin allowlist. Service/offer/content reads are limited to active/published rows. Admin writes are allowlisted. The Android data source also filters profiles and addresses by the current UID, so an Admin does not load other customers' profile/address rows.

## Trusted Postgres RPCs

The private implementations are in the non-exposed `private` schema. Public functions are invoker wrappers granted only to authenticated users, except the narrow public settings function below.

- `create_booking_request`: verifies signed-in user, active service IDs and server-side catalogue prices, derives travel fee from business settings, validates eligible active offers, enforces capacity under an advisory transaction lock, and creates booking and line items atomically.
- `customer_submit_utr`: owning customer submits a UTR while the booking awaits advance.
- `admin_review_booking`: Admin approval/rejection.
- `admin_verify_advance` / `admin_reject_advance`: manual UTR verification/correction.
- `admin_assign_staff`: assigns an active and available team member.
- `admin_start_service` / `admin_complete_service`: controls the Assigned → In Progress → Completed Awaiting Balance service lifecycle.
- `admin_record_balance_settlement`: records verified Cash/UPI balance and marks the booking complete.
- `admin_create_expense`: validates and records new expenses.
- `customer_request_cancellation`, `admin_review_cancellation`, `admin_process_refund`: customer request, Admin refund approval and refund ledger entry.
- `customer_request_reschedule`, `admin_review_reschedule`: request/review with slot capacity rechecked under an advisory transaction lock.
- `customer_submit_feedback`: customer rating/comment after service completion.
- `admin_replace_content_section`: atomically replaces the requested Admin-managed copy section (carousel, banner, gallery titles, testimonials or FAQs).
- `get_customer_business_settings`: SECURITY DEFINER read-only RPC returns only the configured UPI ID and support phone; it does not expose slot capacity or private business settings.

Direct customer booking inserts/updates are denied; the approved customer booking path is `create_booking_request`. No Supabase secret/service-role key is embedded in the Android app.

## Android integration

- `SupabaseAdminAuth` owns the shared Supabase client, Admin phone/password sign-in, anonymous guest session and Admin allowlist check.
- `SupabaseBusinessDataSource` supplies live service/offer/booking/staff/expense/payment/content/settings reads and RPC/CRUD operations.
- Existing Compose UI models are populated by `SupabaseUiMappers`; screen layouts are retained.
- Core customer booking, profile/address, UTR, Admin review, payment verification/settlement, team assignment and service lifecycle, cancellation/reschedule/refund/feedback, expenses, services, offers, text content and business settings are wired to Supabase.
- BI chart datasets are still illustrative and not accounting data. Expense receipt and customer payment screenshot uploads are not yet connected to Supabase Storage.
- Add `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` through local.properties or CI environment variables. Never put a secret/service-role key in the Android app.

## Auth setup and limitations

Admin access requires the same Supabase Auth UUID already in `media_admins`, with the Admin phone confirmed and a password set on that account. For first-time setup, use the in-app email migration screen; it authenticates the existing email/password identity and calls the protected `migrate-admin-phone` Edge Function. The function verifies the caller JWT, exact Admin UUID and allowlist row, then attaches a phone only if the Auth phone field is empty. It does not change the password or send SMS/OTP. Enable the Phone provider after migration. The service-role key remains server-only; never expose it in the APK.

Guest booking uses Supabase Anonymous Sign-Ins. Enable anonymous sign-ins in Auth Providers and add CAPTCHA/rate limiting before public launch. Anonymous users use the `authenticated` Postgres role; RLS ownership checks restrict their records. Anonymous identities cannot be recovered across sign-out, app-data clearing/reinstall or another device until an account-linking/recovery flow is built.

For phone-number/password login, enable MFA as an additional protection against recycled phone numbers. Enable leaked-password protection. Admin SMS delivery is not part of this login flow.

## Migrations

Applied project migrations are tracked under `supabase/migrations/`. They are additive and preserve media functionality. The operational schema was applied to the existing project; do not replay it manually against that already-migrated project. Use new timestamped migrations for future schema changes.
