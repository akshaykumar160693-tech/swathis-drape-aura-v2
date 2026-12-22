# Screen and flow acceptance — updated design preview

Approved visual sources:
- `approved-originals/approved-complete-mobile-application.png`
- `approved-originals/approved-bi-dashboard.png`

This checklist audits the native Compose preview currently in this project. It distinguishes implemented local demo behavior from backend production work and device-level visual acceptance.

## Customer workspace

| Approved page / flow | Current preview implementation | Remaining limitation |
|---|---|---|
| Splash, onboarding, authentication | Guest customer entry; Admin login from My Account using a private mobile alias + the existing password and a protected Supabase Edge Function; the same Auth UUID is retained | First-time alias setup requires the existing confirmed Admin email/password and the owner to attest control of the mobile number; no Phone Auth provider or SMS service is used |
| Home | Greeting, five-slide carousel (5-second auto-advance), editable slide headings, image-led shortcuts, service tiles, offers, testimonials | Hero imagery is low-resolution crop from supplied board; content is local |
| Service catalogue and detail | Search, category filters, wishlist, price and description, sample photography, add to booking | Original high-resolution portfolio photos not supplied |
| Style discovery and work gallery | Style routes and image-led gallery cards | Gallery image crops are temporary samples |
| Offers | Active offer selection and booking-summary discount | Demo offer editor changes local preview only |
| Multi-saree booking | Each saree gets its own service; add/remove; itemized subtotal | Local memory only |
| Date and slot | December 2026 calendar, time chips and preferred slot | Not live inventory; admin revalidation is illustrative |
| Service location | Studio/home selection, addresses, instructions, reference-photo picker | Address validation and cloud upload not connected |
| Summary and request | Selected active offer, calculated discount, travel sample, 20% advance preview, cancellation policy consent and submit | ₹150 travel amount is illustrative; policy version isn't server-persisted |
| Approval and advance | Request pending; admin-first approval; payment instructions only after approval | Demo UPI QR/ID; no payment gateway |
| UTR and verification | Local UTR submission and screenshot selection; admin verify/reject flow | Manual state is in memory; no bank/UPI verification |
| Tracking, history and receipt | Status timeline, filters, itemized receipt preview | No tax invoice or notification delivery |
| Cancellation/reschedule/refund | Customer request, admin review, owner-entered refund amount and processed state | Final cancellation windows and percentages remain unconfigured |
| Feedback | Rating and feedback text | Not sent to server |
| Profile, address, FAQs | Editable preview profile/address and FAQ surface | No authentication/profile persistence |

## Admin workspace

| Approved page / flow | Current preview implementation | Remaining limitation |
|---|---|---|
| Dashboard and booking management | KPI cards, request list, filters, details, approve/reject | Demo records only |
| Calendar and availability | Appointment list and adjustable capacity | No transactional slot locks, blocked dates or persisted calendar |
| Admin team assignment | Admin selects an active/available team member; leave state prevents assignment | Admin-side assignment preview remains local; no separate Staff login or task workspace is provided |
| Payment verification and ledger | Verify/reject UTR, advance status, Cash/UPI balance settlement | No real payment data or bank reconciliation |
| Refund management | Record refund amount and mark processed | No refund gateway or audit backend |
| Expenses | Add/edit/delete, date, category, vendor, payment method, recurring flag, local receipt selection, Paid/Pending state | Receipt not uploaded; no recurring schedule or booking allocation |
| Customer CRM | Directory, history and detail | Limited demo profile attributes |
| Services and pricing | Add, rename, reprice and activate/deactivate service entries | Advanced inclusions, image CRUD and pricing history not connected |
| Offers and campaigns | Create percentage/flat offer; set minimum sarees; activate/pause; booking summary uses values | Coupon codes, limits and channel attribution are not backend-enforced |
| Homepage content | Five editable carousel headings; local banner/gallery/testimonial/FAQ lists | Image upload and publishing are not shared with customer catalogue except carousel headings |
| Admin team management | Admin can create profiles, activate/deactivate and toggle Available / On Leave | These are Admin-only preview controls; staff authentication and Staff workspace are not included |
| Reports and exports | Financial summary and Android document-picker CSV export | CSV is a demo booking ledger, not statutory accounting output |
| BI | Ten tabs: Overview, Revenue, Bookings, Services, Customers, Marketing, Staff, Expenses, Forecast, Alerts; line chart, donut charts, booking funnel, bars | Board figures are fixed illustrative data; selected date filter changes label, not historical aggregation |
| Settings and audit | UPI/support/capacity fields, configurable demo travel charge, policy preview, local audit list | No server-side configuration or immutable audit log |

## Staff workspace

Removed from the application. There is no Staff login, dashboard, task detail, task progression or Staff schedule screen. Admin-owned team management and booking assignment remain available under the Admin workspace.

## Visual audit against approved boards

Implemented improvements in this revision:
- Custom champagne line-art brand mark replaces the generic sparkle icon.
- System status and navigation bars use the plum brand tone; the root hamburger opens role-specific navigation destinations.
- Plum/burgundy header and bottom navigation; ivory page surface; champagne/blush accents.
- Serif editorial headings and compact sans-serif supporting text.
- Photo-led home carousel, service catalogue tiles, service detail and gallery cards using approved-board image crops.
- BI line chart, donut charts, funnel display, bars and photo-led service rows.
- Five-slide carousel heading edits are connected to the customer home screen.

Still not certified:
- Pixel-perfect device comparison has not been run because this workspace has no Android SDK/emulator and cannot download Gradle dependencies.
- Playfair Display / Manrope font files were not supplied; system serif/sans fallbacks remain.
- The source visual boards contain small embedded photos; original high-resolution Swathi portfolio images are still needed.
- Screens are authored in Compose but there is no device screenshot baseline/golden test yet.

## Production and integration boundaries

Core profiles/addresses, service catalogue, offers, booking requests and line items, UTR claims, payment ledger, expenses, content/settings, team assignment and audit operations are connected to the existing Supabase project. Trusted Postgres RPCs validate authoritative prices and booking/payment transitions; Supabase Storage is the only runtime media source. Remaining boundaries include anonymous guest recovery/account linking, receipt and payment-screenshot uploads, WhatsApp delivery, final owner cancellation/refund policy configuration, production BI aggregation and full device/end-to-end security review. No Firebase SDK, Firebase Functions, Phone Auth provider or SMS service is part of the current implementation.
