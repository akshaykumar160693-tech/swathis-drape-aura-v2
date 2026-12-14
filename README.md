# Swathi's Drape Aura — Fresh Application Foundation

This is a clean, greenfield implementation. It intentionally does not reuse code from the previously uploaded ZIP.

## Applications
- Customer Android app: `com.swathisdrapeaura.app`
- Admin Android app: `com.swathisdrapeaura.admin`
- Shared Compose design system: `:core:designsystem`
- Shared Firebase project: Firestore + callable Cloud Functions

## Brand system
- Plum `#380D2E`
- Burgundy `#7A2E44`
- Champagne `#D5B17D`
- Ivory `#F8EFE7`
- Blush `#E6C1C9`
- Typography direction: Manrope for functional UI and Playfair Display for editorial brand headings. Font assets still need to be added to `res/font` before final typography wiring.

## Business rules encoded in backend foundation
- Advance is 20% of the total, calculated in integer paise.
- Customer submits a UPI reference; this is only a claim, not payment proof.
- Booking moves to `CONFIRMED` only after an admin with Firebase custom claim `admin=true` calls `reviewPayment` and approves.
- UPI reference is unique via a deterministic document ID.
- Slot capacity is reserved transactionally during booking creation.
- Unpaid booking holds expire after 15 minutes; scheduled function releases capacity.
- Customer clients cannot directly write bookings, payment references, audit logs or notification records.
- Admin state transitions are callable functions and create audit log entries.

## Setup
1. Create a new Firebase project for Swathi's Drape Aura.
2. Register Android apps with the exact application IDs above. Download each app's `google-services.json` into its module only when Firebase Android configuration is ready.
3. Add the Google Services Gradle plugin to each app module and root plugin declaration if using Firebase Android SDK initialization from generated config. It is deliberately not applied in this starter so a missing config file does not block the initial Gradle sync.
4. Install Node.js 20, then run `cd functions && npm install && npm run build`.
5. Deploy Firestore rules and functions after reviewing them in the Firebase Emulator Suite.
6. Create the first admin account out-of-band using a trusted Firebase Admin SDK environment; set custom claim `{ admin: true }`. Do not expose an admin-promotion endpoint to ordinary clients.
7. Add Firebase App Check providers and enforce them after configuring valid app registrations.
8. Add production UPI VPA and QR configuration from the business owner. Do not hard-code the illustrative UPI value from mockups.

## Important implementation status
This repository is a **fresh starter foundation**, not a completed production app. Customer and admin screens are initial Compose shells. Authentication/OTP UI, full navigation, service CRUD UI, booking UI, UPI intent/QR display, customer tracking, notifications, reports, and admin workflows still require implementation and end-to-end testing. Firebase backend functions cover core booking/payment transitions but should be tested and hardened with Emulator tests before deployment.

## Known backend follow-ups before production
- Implement reschedule/cancel policy and refund handling.
- Ensure expired hold cleanup also reconciles pending payment-reference docs and notification events.
- Add idempotency keys for callable retries and rate limiting/abuse controls.
- Add App Check enforcement rollout and automated rules tests.
- Add server-side slot date/time validation, business hours, lead-time, timezone and capacity invariants.
- Add payment amount evidence/reconciliation workflow and record remaining balance.
- Add role granularity (owner/admin/staff) if multiple operators are needed.
- Add notification fan-out and FCM token lifecycle.
- Add indexes required by compound queries.
- Add automated unit, integration, UI and real-device tests.

## Build
Open this directory in Android Studio with JDK 17 and Android SDK 35. Sync Gradle, then build `:customer:assembleDebug` and `:admin:assembleDebug`. A Gradle wrapper is not included in this generated starter; use Android Studio's Gradle integration or add the wrapper from a trusted local Gradle installation.
