# Swathi's Drape Aura — locked implementation contract

This document is the acceptance baseline. Existing requirements are preserved; this file does not authorize scope or policy changes.

## Approved visual references
- `design-reference/approved-originals/approved-complete-mobile-application.png` — approved customer, admin, staff, booking lifecycle and design-system board.
- `design-reference/approved-originals/approved-bi-dashboard.png` — approved BI dashboard board.

Brand tokens: Plum `#380D2E`, Burgundy `#7A2E44`, Champagne `#D5B17D`, Ivory `#F8EFE7`, Blush `#E6C1C9`; Playfair Display for editorial headings and Manrope for UI/body/forms/data. Match the reference screen structure, spacing, component hierarchy, typography and visual density. Reference images are visual targets; any placeholder data visible in them is not business data.

## Locked business rules
- One Android APK, package `com.swathisdrapeaura.app`; Customer and Owner Admin workspaces only. There is no separate Staff sign-in or Staff workspace. Admin-facing team management and booking assignment controls remain available.
- Initial prices: Bridal Draping ₹1,200; Madisar Draping ₹1,500; Bridesmaid Draping ₹600; Pre-pleated Saree Draping ₹500; Pressed Pleats ₹500; Fluffy Pleats ₹800.
- Customer can add multiple saree/service line items to one appointment.
- Booking is a request first. Admin approval is mandatory before advance payment.
- Advance is 20%. Customer submits UTR; UTR is a claim only. Admin manually verifies it. Only then does the booking become confirmed and become eligible for staff assignment.
- Remaining 80% is paid directly to Swathi in cash or UPI. Admin records settlement. No Staff workspace or Staff financial access is provided.
- Customer notifications are WhatsApp only. Customer in-app booking status is allowed. Do not introduce customer push/email/SMS as alternative notification channels.
- UPI ID `rishir.santhosh@okicici` is unverified and must remain a configurable setting pending owner confirmation.
- Cancellation/refund windows and slot-hold duration are configurable; no fixed duration or policy may be hard-coded without approval.
- Expenses and BI must distinguish booking value, recognized revenue, advance/balance cash collected, refunds, operating expenses and net operating result. Never infer revenue from booking value alone.
- No physical-product shopping cart in the initial release. Membership is future-facing only. No AI recommendations; use rules-based suggestions only.

## Acceptance inventory
### Customer
- Guest browsing and optional mobile OTP account; consent; profile and saved addresses.
- Home carousel (minimum five admin-managed slides, automatic 5-second rotation), offers, featured services, gallery, testimonials and FAQs.
- Service catalogue, search/categories, service detail, style/occasion discovery, before-after gallery, wishlist and share.
- Multi-saree booking; each item can use a different service; date, slot, home/studio, address, instructions and reference image upload.
- Availability view; itemized quote with travel/discount; policy version acceptance; booking request.
- Admin approval/rejection; approved booking shows advance instructions; UTR submission; admin verification result; booking tracking/history; invoice/receipt.
- Cancellation/reschedule requests, policy display, help/contact/support and post-completion review.
- WhatsApp is the only outbound customer notification channel.

### Owner Admin
- Protected owner login using mobile-number alias + password against the existing Supabase Email/Password Auth identity; no public Admin registration, Phone Auth provider, OTP or SMS. The authenticated UUID must match the server-controlled `media_admins` allowlist.
- Dashboard; booking search/filter/detail; approve/reject; availability revalidation; payment/UTR verification; staff assignment/reassignment.
- Service/pricing CRUD; slot capacity, blocked dates, staff schedules/leave; travel charge/discount configuration.
- Homepage carousel/banner/featured content, offers/coupons, gallery, testimonials, FAQs.
- Customer directory/CRM; staff account provisioning/activation/deactivation; reports; WhatsApp template/provider status and delivery logs.
- Business settings (UPI, policies, support); cancellation/refund workflow; audit logs.
- Expense ledger: one-time/recurring, categories, amount/date/vendor/payment method/description/receipt, paid/pending, edit/cancel/audit, filters/export and optional booking/service/staff/branch allocation.
- BI workspace: time-based revenue, advance/balance/outstanding, booking funnel, service performance, new/repeat/LTV/frequency, campaign/source conversion, staff workload/utilization/ratings, discounts/refunds/travel/expenses, peak demand, labelled forecasts and threshold alerts.

## Technical baseline
- Kotlin, Jetpack Compose and Material 3, using the existing page-state navigation and repository/data-source layers.
- Supabase Auth, Postgres with RLS and trusted RPCs, Supabase Storage and Edge Functions. The current Android app contains no Firebase SDK or Firebase backend, Room, DataStore, WorkManager, or Navigation Compose.
- Server-authoritative pricing, role checks, idempotent payment records, transactional slot capacity, immutable audit events and Firestore security rules.
- One signed release APK after automated tests, emulator/security review and owner configuration.

## Current deliverable status — design/flow preview
- [x] Approved original reference boards retained in the project.
- [x] Kotlin money/service/booking domain models use paise for exact payment calculations.
- [x] Client workflow contract and initial domain tests are included.
- [x] Customer, Owner Admin and 10-section BI Compose preview routes are implemented. The separate Staff role/workspace and Staff-only task routes are removed.
- [x] Local demo data supports customer approval/payment/UTR, Admin verification/assignment and Admin balance settlement walkthroughs.
- [x] Preview supports cancellation/refund review, reschedule review, reference photo selection, completion photo selection, receipt preview, offers and expenses demo interactions.
- [x] Pinned Gradle wrapper and GitHub Actions debug-APK workflow are included.
- [ ] Exact pixel-level comparison against each approved screen on target devices.
- [ ] Supply the real boutique photo library and Playfair Display / Manrope font assets.
- [x] Supabase Admin mobile-alias + password authentication and the `media_admins` UUID allowlist are implemented. One-time setup attaches the alias to the existing account after email/password authentication; no phone provider or SMS is involved.
- [ ] WhatsApp Business provider and approved templates.
- [ ] Production server-side slot capacity, payment reconciliation, cancellation/refund and audit persistence.
- [ ] Complete CRUD for all content, expenses, staff schedules/leave, campaigns and exports.
- [ ] BI historical event ledger, real calculations, filters, forecasts and alerts.
- [ ] Full Android build, emulator/device QA, UI/security/end-to-end tests and signed release.
- [ ] Confirm real UPI ID, travel charges, offer rules and cancellation/refund policy with the owner.

The ZIP is a local-data design/flow preview. It does not claim the production integrations or pixel-perfect comparison items above are complete.
