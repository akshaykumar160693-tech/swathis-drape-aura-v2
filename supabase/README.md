# Supabase backend

The single project `swathis-drape-aura-media` hosts both the existing marketing-media backend and the Swathi's Drape Aura operational backend.

## Existing media backend (preserved)

- `media_assets`: published banner/gallery/service media manifest records.
- `media_admins`: trusted Admin allowlist used by media RLS and the Android Admin session check.
- `migrate-media-assets`: existing media migration Edge Function.
- Existing Storage paths, media RLS and media admin membership are retained.

## Operational tables

| Table | Purpose |
|---|---|
| `app_profiles` | Auth user profile |
| `customer_addresses` | Customer saved addresses |
| `service_catalog` | Service descriptions and authoritative prices (stored in paise) |
| `offers` | Published discount rules |
| `staff_members` | Admin-managed team directory and availability |
| `bookings` | Booking lifecycle, schedule, totals and payment state |
| `booking_items` | Service and saree snapshots for each booking |
| `booking_assignments` | Current and historical team assignments |
| `payments` | Advance, balance and refund ledger |
| `expenses` | Business expenses and receipt references |
| `content_items` | Published/editable app content sections |
| `business_settings` | Server-owned configuration |
| `audit_events` | Append-only operational audit trail |

Every new table has RLS enabled. Admin access is based on the existing `media_admins` user UUID allowlist. Public catalogue/content reads are limited to active/published records. Customer address/profile and booking reads are scoped to the authenticated owner. Financial and Admin write operations are restricted to Admin workflows.

## Trusted Postgres RPCs

The former Firebase callable-function operations are represented by PostgREST RPCs:

- `create_booking_request`: validates active service IDs and authoritative catalogue prices, calculates totals/advance, serializes slot-capacity checks and creates booking plus line items atomically.
- `customer_submit_utr`: permits only the owning customer to submit a UTR while an approved booking awaits advance.
- `admin_review_booking`: approve/reject a requested booking and record the review.
- `admin_verify_advance`: verify the submitted advance, create a payment ledger entry and update the outstanding balance.
- `admin_assign_staff`: assign an active/available team member to a confirmed booking.
- `admin_record_balance_settlement`: record the balance payment and complete the booking.
- `admin_create_expense`: create a validated expense record.

Each public RPC is an invoker wrapper around a restricted implementation in the non-exposed `private` schema. The private implementation validates `auth.uid()` or Admin membership and performs its writes atomically. The private functions are not exposed through the Data API. Direct customer inserts/updates on booking tables are intentionally denied; the RPC is the approved booking creation path.

## Android integration

- `SupabaseAdminAuth` owns the shared Supabase client, phone OTP/password sign-in, persistent session and Admin allowlist check.
- `SupabaseBusinessDataSource` provides typed RPC calls for booking creation, UTR submission, booking review, advance verification, assignment, balance settlement and expense creation.
- Add `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` to local.properties or CI environment variables.
- Never put a Supabase secret/service-role key in the Android app.

The existing Compose UI remains a design/flow preview in several areas. The next implementation stage is to connect screen state to these repositories and add Supabase read/query repositories for bookings, customers, services, offers, payments, expenses, calendar and BI. Do not treat the backend foundation as proof that every screen is already live.

## Migrations

Applied migrations are tracked under `supabase/migrations/`. They are additive and preserve the media backend. Do not reapply them manually to the already-migrated project; use new timestamped migrations for subsequent changes.
