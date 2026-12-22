# Swathi's Drape Aura — Android design & flow preview

**Package:** `com.swathisdrapeaura.app`  
**Version:** `1.2.0-design-preview`  
**Stack:** Kotlin · Jetpack Compose · Material 3  
**Build:** Android Gradle Plugin 8.9.2 · Gradle 8.11.1 wrapper · compile/target SDK 35 · min SDK 26

This repository contains the approved single-APK Android application screens with a Supabase-connected customer and Admin workflow. Customer guest sessions, profiles, saved addresses, bookings, UTR submissions, approvals, payment ledger, team assignments, expenses, services, offers, homepage text content, business settings and audit history use the existing Supabase project. BI charts remain illustrative until their data queries are completed.

The approved design boards supplied by the owner are retained unchanged in `design-reference/approved-originals/`. They are the visual acceptance references, not live data sources.

## What is included in this preview

### Customer workspace

Splash, onboarding and guest entry, home with published carousel/banner text, service catalogue and offers, service detail, style discovery, portfolio gallery, FAQ, wishlist, Supabase-backed profile and saved addresses, multi-saree booking cart, date and slot selection, home/studio location, address and instructions, offer selection and server-priced booking summary, request submission, booking history and details, Admin approval, configured UPI instructions, UTR submission (screenshot selection remains local-only), timeline, cancellation/reschedule requests, feedback and rating.

### Owner / Admin workspace

Supabase-backed dashboard, booking list and filters, booking detail, approve/reject, live appointment calendar and slot capacity, staff assignment/reassignment, service start/completion, UTR verification/rejection, payment ledger and Cash/UPI balance settlement, cancellation/reschedule review and refund recording, expenses add/edit/delete, customer directory and history, services/pricing add/adjust/enable, discount-configurable offers, editable carousel/banner/gallery/testimonial/FAQ copy, staff create/activate/leave availability, booking CSV export, reports, BI, settings and server audit history. Receipt images and expense receipt uploads remain local-only.

### Business Intelligence

Overview, Revenue, Bookings, Services, Customers, Marketing, Staff, Expenses, Forecast and Alerts tabs. BI figures shown on the approved BI board are illustrative, kept separate from the operational demo booking list.

## Demo journeys to try

Open `PREVIEW_GUIDE.md` for a click-by-click tour of the existing layouts. Business data is loaded from Supabase. Guest bookings are attached to an anonymous Auth identity; that identity is not recoverable across app reinstall, data clearing or device changes until customer account linking is implemented.

## Confirmed service prices in the preview

| Service | Price |
|---|---:|
| Bridal Draping | ₹1,200 |
| Madisar Draping | ₹1,400 |
| Bridesmaid Draping | ₹600 |
| Pre-pleated Saree Draping | ₹500 |
| Pressed Pleats | ₹500 |
| Fluffy Pleats | ₹800 |

Seeded catalogue prices and home-service travel charge are stored in Supabase (travel default ₹150). Active offers and their minimum-saree/discount rules are read from the database. Confirm final prices, offer dates and travel rules before launch.

## Build in GitHub Codespaces

The project includes a pinned Gradle wrapper. In the Codespace terminal, from the repository root:

```bash
chmod +x ./gradlew
./gradlew --version
./gradlew --no-daemon :app:assembleDebug
```

The Codespace needs **JDK 17 and Android SDK Platform 35 / Build Tools 35.0.0**. If the SDK is not installed in the Codespace, the included GitHub Actions workflow installs Java 17, Android SDK and Gradle 8.11.1 on `push`, pull request and manual dispatch. Push the project to the repository and open **Actions → Android CI → Run workflow**; download the `swathi-drape-aura-apks` artifact after the workflow succeeds.

Expected APK path after a successful local build:

`app/build/outputs/apk/debug/app-debug.apk`

This is a **debug APK**, not a signed production release.

## Important boundaries — read before using

This build is partially production-connected. Core operational data and booking/finance workflows use Supabase, but the following boundaries still apply:

- Marketing photography and the in-app business logo are excluded from the APK and load from Supabase Storage through the published media manifest in Supabase Postgres. Supabase is the only runtime media source; the Android app no longer falls back to the GitHub manifest. Offline areas show a neutral placeholder, while the launcher icon remains bundled. Owners can add, publish, reorder or hide images through Admin → Image Management without releasing a new APK. Supabase also stores the authoritative service catalogue, offers, profiles, addresses, bookings, line items, assignments, payments, expenses, text content, business settings and audit events. Trusted Postgres RPCs enforce booking prices, slot-capacity checks and booking/payment status transitions. See `supabase/README.md` and `SUPABASE_MEDIA_SETUP.md`.
- Admin login supports SMS OTP and password fallback for the same existing Supabase Auth identity. SMS OTP uses Supabase Phone Auth, a six-digit code and a five-minute in-app countdown; password sign-in continues through the protected `admin-phone-password-login` Edge Function using the private mobile alias. Both routes enforce the fixed `media_admins` UUID allowlist. No second Admin account or client-side secret is used. Phone Auth and a configured SMS provider are required for the OTP option; see `ADMIN_AUTH_SETUP.md`.
- Guest checkout requires Supabase Anonymous Sign-Ins to be enabled. An anonymous guest account cannot be recovered after sign-out, app-data clearing/reinstall or switching devices until account linking/customer recovery is implemented. Enable CAPTCHA/rate-limit protections before public release.
- Customer UPI details are read from the restricted `get_customer_business_settings()` RPC and must be configured by Admin in Settings. The app does not process or automatically verify funds; UTR claims are manually verified and written to the payment ledger.
- UTR and completion images are selected locally for the preview; they are not uploaded to Storage.
- The home, service-detail, gallery and BI-service tiles use small image crops extracted from the owner-provided approved visual boards. These are low-resolution visual placeholders, not original camera photographs. Replace them with the business’s high-resolution portfolio photos before publishing.
- Playfair Display and Manrope are represented with system serif/sans fallbacks; font files were not supplied.
- The Compose layouts have been revised to more closely follow the approved boards: editorial serif headings, plum/burgundy shell and system bars, ivory surface, champagne accents, photo-led cards, image-based service rows, a five-slide hero, a revenue line chart, donut charts, a booking funnel and BI service thumbnails. The root hamburger now opens workspace-specific navigation. Admin edits to the banner headline/caption, gallery titles, testimonials and FAQs feed the corresponding customer preview screens. The configured demo travel charge is reflected in the location and booking summary screens. Services can be renamed, repriced, enabled and disabled in the admin preview. Exact pixel equivalence is still not certified: no Android emulator/device screenshot comparison could be run in this environment, and source font files / original photo assets were not supplied.
- BI charts are fixed illustrative figures from the approved BI board; they are not yet computed from a historical Supabase analytics/event model and must not be used for accounting. Operational booking/payment views load the current Supabase business snapshot.
- Cancellation time windows and refund percentages are deliberately not hard-coded; the owner must configure the final policy.
- Service, offer, staff, booking, UTR, payment ledger, expense records, textual homepage content, slot/travel settings and audit events persist in Supabase. UPI transfer itself is external/manual. Expense receipt and payment screenshot URIs are not uploaded to Storage; portfolio photography still uses the existing media pipeline. BI charts are still sample data and must not be used for accounting. WhatsApp notifications are not configured.

## Production work still required

Complete remaining production integrations: WhatsApp Business provider/templates; upload UTR, completion and expense receipt images to Supabase Storage; build historical BI aggregation/forecast queries; finish anonymous guest account linking/recovery; confirm final UPI, travel-charge, offer and cancellation/refund policy values; add full-device UI/security/end-to-end regression tests, pixel-level comparison and original brand photos/fonts; configure release signing and perform a production security review.

## Design references

- `design-reference/approved-originals/approved-complete-mobile-application.png`
- `design-reference/approved-originals/approved-bi-dashboard.png`

Palette: Plum `#380D2E`, Burgundy `#7A2E44`, Champagne `#D5B17D`, Ivory `#F8EFE7`, Blush `#E6C1C9`.


## Free image management

See [MEDIA_BACKEND_MIGRATION.md](MEDIA_BACKEND_MIGRATION.md) for the earlier GitHub-manifest fallback and current Supabase media pipeline.

## Supabase backend

The existing `swathis-drape-aura-media` project remains the single Supabase project for media and the app backend. The additive operational schema includes profiles, customer addresses, services, offers, staff, bookings, booking items, assignments, payments, expenses, content, business settings and audit events. RLS is enabled on every new public table. See [ADMIN_AUTH_SETUP.md](ADMIN_AUTH_SETUP.md) for Admin authentication setup.

The app uses Supabase Auth for Admin mobile-alias/password login and checks the existing `media_admins` allowlist. `SupabaseBusinessDataSource` supplies live read/query and RPC access for core customer and Admin operations. Guest checkout uses an anonymous Supabase Auth session.
