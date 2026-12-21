# Swathi's Drape Aura — Android design & flow preview

**Package:** `com.swathisdrapeaura.app`  
**Version:** `1.2.0-design-preview`  
**Stack:** Kotlin · Jetpack Compose · Material 3  
**Build:** Android Gradle Plugin 8.9.2 · Gradle 8.11.1 wrapper · compile/target SDK 35 · min SDK 26

This repository contains a single-APK Android **design and workflow preview** for the approved Swathi's Drape Aura screens. Customer, Admin and BI journeys still use local illustrative data. Owner Admin sign-in now uses Supabase Phone OTP or phone/password authentication; the Supabase operational schema is in place, while screen-to-database repository integration remains a separate step.

The approved design boards supplied by the owner are retained unchanged in `design-reference/approved-originals/`. They are the visual acceptance references, not live data sources.

## What is included in this preview

### Customer workspace

Splash, onboarding and guest entry, home with a five-slide auto-advancing carousel, service catalogue with sample saree imagery, search and categories, service detail, style discovery, image-led sample gallery, configurable local offers, FAQ, wishlist, profile, saved addresses, multi-saree booking cart, date and slot selection, home/studio location, address and instructions, offer selection and itemised booking summary, policy acceptance, request submission, booking history and details, approval state, demo UPI instructions, UTR submission with optional local image picker, timeline, cancellation request, reschedule request, feedback and rating.

### Owner / Admin workspace

Dashboard, booking list and filters, booking detail, approve/reject, calendar and slot capacity, staff assignment/reassignment, UTR verification/rejection, payment ledger and Cash/UPI balance settlement, refund review and recording, expenses add/edit/delete, category/date/vendor/payment method/recurring flag/receipt picker and Paid/Pending status, customer directory and history, services/pricing add/adjust/enable, discount-configurable offers, editable five-slide carousel, local banner/gallery/testimonial/FAQ content lists, staff create/activate/leave availability, booking CSV file export, reports, BI, settings and audit history.

### Business Intelligence

Overview, Revenue, Bookings, Services, Customers, Marketing, Staff, Expenses, Forecast and Alerts tabs. BI figures shown on the approved BI board are illustrative, kept separate from the operational demo booking list.

## Demo journeys to try

Open `PREVIEW_GUIDE.md` for a click-by-click walkthrough. A ready-to-use customer booking (`SDA-2026-0848`) is seeded in **Approved – Awaiting Advance** so you can try the advance/UTR flow immediately. An admin UTR-verification example (`SDA-2026-0841`), an admin request awaiting approval (`SDA-2026-0845`) and an assigned appointment (`SDA-2026-0847`) are also seeded for Admin booking-management preview.

All demo state lives in Compose memory. Changes are lost when the app process is stopped or the app is reinstalled.

## Confirmed service prices in the preview

| Service | Price |
|---|---:|
| Bridal Draping | ₹1,200 |
| Madisar Draping | ₹1,500 |
| Bridesmaid Draping | ₹600 |
| Pre-pleated Saree Draping | ₹500 |
| Pressed Pleats | ₹500 |
| Fluffy Pleats | ₹800 |

Home travel charge (₹150) and seeded sample discounts are illustrative demo values. The demo offer editor supports percentage/flat discounts and minimum saree counts. Confirm all values before production use.

## Build in GitHub Codespaces

The project includes a pinned Gradle wrapper. In the Codespace terminal, from the repository root:

```bash
chmod +x ./gradlew
./gradlew --version
./gradlew --no-daemon :app:assembleDebug
```

The Codespace needs **JDK 17 and Android SDK Platform 35 / Build Tools 35.0.0**. If the SDK is not installed in the Codespace, the included GitHub Actions workflow installs Java 17, Android SDK and Gradle 8.11.1 on `push`, pull request and manual dispatch. Push the project to the repository and open **Actions → Android CI → Run workflow**; download the `swathi-drape-aura-debug-apk` artifact after the workflow succeeds.

Expected APK path after a successful local build:

`app/build/outputs/apk/debug/app-debug.apk`

This is a **debug APK**, not a signed production release.

## Important boundaries — read before using

This deliverable is a local-data design/flow preview, **not a production-connected app**:

- All marketing photography and the in-app business logo load from the public GitHub `media/media.json` manifest and are excluded from the APK. Offline image areas show a neutral placeholder; the launcher icon remains local. Images can be updated from GitHub without releasing a new APK. GitHub raw URLs are suitable for low traffic, not a guaranteed CDN. Booking, payments and most Admin operations remain local preview data. Supabase Postgres RPCs now replace the former Firebase callable operations for booking creation, UTR submission, Admin review, advance verification, team assignment, balance settlement and expense creation. See `FIREBASE_MEDIA_SETUP.md` for the separate GitHub media manifest workflow.
- Admin login uses Supabase Auth Phone OTP or phone/password authentication and checks the existing server-controlled `media_admins` allowlist. Configure the Supabase phone provider, SMS sender and the existing Auth user by following `ADMIN_AUTH_SETUP.md`. Firebase Auth, Firestore and Firebase Functions have been removed from the Android app and repository. Firebase Messaging remains available for push notifications; Crashlytics and Analytics remain optional diagnostics.
- Customer WhatsApp messages are represented in screen copy only. No WhatsApp provider is configured and no message is sent.
- The UPI ID and QR on the advance screen are explicitly demo placeholders. Do not send money to them.
- UTR and completion images are selected locally for the preview; they are not uploaded to Storage.
- The home, service-detail, gallery and BI-service tiles use small image crops extracted from the owner-provided approved visual boards. These are low-resolution visual placeholders, not original camera photographs. Replace them with the business’s high-resolution portfolio photos before publishing.
- Playfair Display and Manrope are represented with system serif/sans fallbacks; font files were not supplied.
- The Compose layouts have been revised to more closely follow the approved boards: editorial serif headings, plum/burgundy shell and system bars, ivory surface, champagne accents, photo-led cards, image-based service rows, a five-slide hero, a revenue line chart, donut charts, a booking funnel and BI service thumbnails. The root hamburger now opens workspace-specific navigation. Admin edits to the banner headline/caption, gallery titles, testimonials and FAQs feed the corresponding customer preview screens. The configured demo travel charge is reflected in the location and booking summary screens. Services can be renamed, repriced, enabled and disabled in the admin preview. Exact pixel equivalence is still not certified: no Android emulator/device screenshot comparison could be run in this environment, and source font files / original photo assets were not supplied.
- BI figures are fixed sample data from the approved BI board; operational summary figures are calculated from local demo bookings. These are separate datasets and must not be used for accounting.
- Cancellation time windows and refund percentages are deliberately not hard-coded; the owner must configure the final policy.
- The expense editor, content editor, service editor, travel-charge setting and booking CSV save path are local-device demo functions; no server persistence is active. No actual payment processing, availability transaction, WhatsApp messaging, production booking transitions, historical BI or production audit persistence is active.

## Production work still required

Connect the remaining Compose screens to Supabase read/write repositories and the trusted RPCs; implement remaining customer/profile, calendar, payment-history, BI and content query flows; add WhatsApp Business provider/templates; upload the real brand photos and approved font assets; persist UTR/completion/expense receipt images; complete pixel-level comparison and device QA; expand automated UI/security/end-to-end tests; confirm UPI, travel charges, discounts and cancellation/refund policy; configure release signing and perform a production security review.

## Design references

- `design-reference/approved-originals/approved-complete-mobile-application.png`
- `design-reference/approved-originals/approved-bi-dashboard.png`

Palette: Plum `#380D2E`, Burgundy `#7A2E44`, Champagne `#D5B17D`, Ivory `#F8EFE7`, Blush `#E6C1C9`.


## Free image management

See [FIREBASE_MEDIA_SETUP.md](FIREBASE_MEDIA_SETUP.md) for the GitHub-hosted image workflow. Firebase Storage is not used for marketing images.

## Supabase backend

The existing `swathis-drape-aura-media` project remains the single Supabase project for media and the app backend. The additive operational schema includes profiles, customer addresses, services, offers, staff, bookings, booking items, assignments, payments, expenses, content, business settings and audit events. RLS is enabled on every new public table. See [ADMIN_AUTH_SETUP.md](ADMIN_AUTH_SETUP.md) for Admin Auth and SMS setup.

The app uses Supabase Auth for Admin phone OTP/password login and checks the existing `media_admins` allowlist before opening Admin screens. `SupabaseBusinessDataSource` provides typed RPC calls for booking and Admin workflows; several screens still use local preview state until their repositories are connected.
