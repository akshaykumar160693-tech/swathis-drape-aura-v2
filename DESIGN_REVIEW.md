# Design and interaction review

Review basis: the two approved owner-provided boards retained under `design-reference/approved-originals/`.

## Corrections implemented in this review pass

- Added an actionable workspace navigation menu for Customer and Admin destinations. The standalone Staff workspace has since been removed.
- Connected Admin homepage-content edits to the Customer preview: carousel headings, promotional headline/caption, gallery titles, testimonials and FAQ entries.
- Added configurable demo home-service travel charges in Admin Settings and connected the saved amount to the Customer location screen, booking summary and created booking.
- Added exact service display-name and price editing, plus add/enable/disable service actions.
- Retained photo-led image crops sourced only from the approved user-provided boards; no unrelated stock imagery was introduced.
- Retained the five-slide carousel with five-second automatic transition and BI visual components (line chart, donut charts, funnel, bars and service-performance rows).
- Kept the Admin booking sequence in the demo: booking request → Admin approval → 20% advance instructions → UTR submission → manual Admin verification → Admin-managed team assignment → Admin records balance → feedback/receipt. Staff-only task progression screens are removed.

## Static checks performed

- All 53 `Page` enum values have an explicit branch in the page router.
- All referenced drawable resource names exist.
- Android XML resource files parse successfully.
- No empty `onClick = {}` callback was found in the main Compose source.
- Pure Kotlin booking models, workflow and demo fixtures compile with the locally available Kotlin compiler.
- ZIP integrity is checked after packaging.

## Verification not possible in this environment

- The Android Gradle wrapper attempted to download Gradle 8.11.1, but the environment could not resolve `services.gradle.org` (`UnknownHostException`).
- No Android SDK / emulator is installed here, so a native Compose compile, APK build, runtime walkthrough and screenshot/golden comparison could not be executed.
- Exact pixel equivalence remains unverified. The supplied boards are composite design sheets rather than separate screen assets; only small preview image crops could be extracted from them. Original high-resolution saree photos and the Playfair Display / Manrope font files were not supplied.

## Still deliberately outside this design-preview build

- Supabase Auth, the fixed `media_admins` Admin allowlist, private phone-alias/password login, operational Postgres tables/RLS, trusted booking/payment RPCs, Supabase media Storage and Admin content/service management are connected. BI charts remain illustrative; WhatsApp notifications, receipt/payment screenshot uploads, guest-account recovery, final cancellation/refund policy configuration and end-to-end production review remain outstanding.
- WhatsApp Business API messages and real payment collection / bank verification.
- Live slot availability and transactional capacity holds.
- Production BI aggregation over immutable finance/payment/expense events.
- Production cancellation policy values, tax receipts, release signing and security review.

This app is partially production-connected. The documented Supabase-backed workflows persist to the existing project. BI charts and selected local-only image pickers remain illustrative; do not treat sample BI figures as accounting data.
