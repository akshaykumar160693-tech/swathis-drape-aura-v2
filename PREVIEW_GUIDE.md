# Preview walkthrough

All credentials and records are sample data. Do not make real payments or use the demo UPI placeholder.

## 1. Open the app

1. Launch **Swathi's Drape Aura**.
2. Tap **Get started** → **Next** or **Continue as guest** to enter the customer home screen. Admin sign-in is opened separately from **Profile → Login as Admin**.
3. Customer guest browsing is available without an account. Admin business access requires the approved Supabase account.

## 2. Customer booking → advance → UTR

A prepared booking is available for the default demo customer:

1. Open **Bookings** from the bottom navigation.
2. Open `SDA-2026-0848` (`Approved – Awaiting Advance`).
3. Tap **Pay 20% Advance**. The QR/UPI ID are fake demo placeholders.
4. Tap **I have paid — submit UTR**.
5. Enter a sample reference such as `DEMO-UTR-TEST-1001`; optionally select a sample image.
6. Submit for verification. The booking becomes **UTR Submitted – Awaiting Verification** in local preview state.

## 3. Admin approval and payment verification

1. Open **Profile → Login as Admin**. Enter the registered 10-digit mobile number and verify by SMS OTP or choose the password alternative. The user must already be authorised in `public.media_admins`.
2. Open **Bookings**. `SDA-2026-0845` is waiting for approval; open it and approve or reject.
3. Open **More → Payment Verification**. `SDA-2026-0841` and any UTR you just submitted appear here.
4. Tap **Verify** to mark the advance as verified, or reject the UTR to return the booking to **Approved – Awaiting Advance**.
5. Open **Bookings** and confirm the booking status has changed to **Advance Verified – Confirmed**.

## 4. Admin balance settlement and customer feedback

1. Switch back to **Admin**.
2. Open **More → Payment Ledger**.
3. Select Cash or UPI, then record settlement for a booking marked **Completed – Awaiting Balance**.
4. Switch to the customer workspace, open the completed booking and submit feedback.

## 5. Cancellation and rescheduling

1. In Customer **Bookings**, open a booking that is not completed/cancelled.
2. Submit a cancellation or reschedule request.
3. Switch to Admin, open **Bookings**, then open that booking.
4. Use **Review cancellation request** or **Review reschedule request**. For cancellation, enter the owner-authorised refund amount; for rescheduling, approve or reject the new date/slot.

## 6. Admin content, offers, expenses and export

1. Open **Admin → More → Offers & Campaigns**. Create a percentage or flat-amount offer and set its minimum saree count. Active offers appear in the customer booking summary and the preview discount is calculated from those settings.
2. Use the Admin top-bar hamburger to open any workspace destination directly. Open **More → Homepage Content**. Edit the five-slide carousel headings and the active promotional banner headline/caption. Gallery titles, testimonials and FAQs added/removed here are reflected on the corresponding Customer screens during the same demo session.
3. Open **More → Expenses**. Add an expense with category, date, vendor, payment method, recurring flag and an optional receipt image. Use Edit, Mark paid/pending and Delete in the local ledger.
4. Open **More → Services & Pricing** to add a service, rename/reprice an existing service and enable/disable it.
5. Open **More → Settings** to update the demo default travel charge; the customer location and booking summary screens reflect the saved value. Open **More → Reports & Exports** and tap **Export CSV**. Android’s document picker lets you save a demo booking ledger as a CSV file.

## 7. Other screens

- Customer: Services, Service Detail, Style Discovery, Work Gallery, Offers, Wishlist, Saved Addresses and FAQs.
- Admin: Dashboard, Calendar, Customers, Services & Pricing, Offers & Campaigns, Homepage Content, Expenses, Reports, BI, Settings, Refund Management and Audit History.
- BI has nine tabs: Overview, Revenue, Bookings, Services, Customers, Marketing, Expenses, Forecast and Alerts.

## 8. Reset

Force-stop/reopen the app or clear app data to return to the seeded demo dataset. All interaction state is local and ephemeral.
