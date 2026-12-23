# Customer membership

- Customers may continue browsing and booking as guests with Supabase Anonymous Sign-Ins.
- Registration links the current anonymous Auth user to a permanent password-based login identity on the same Auth UUID. Existing bookings and payment rows stay attached to that UUID.
- The mobile number is the member's login username. An internal synthetic email identity is generated server-side for Supabase Email/Password Auth; the app never displays or stores that email alias.
- Passwords are held by Supabase Auth. The application stores only non-secret member profile attributes in `public.app_profiles`.
- Optional profile fields: `age_years`, `sex`, and `height_cm`. They can be left blank and updated after login.
- `member_since` identifies a permanent member profile. `customer_addresses`, `bookings`, `booking_items`, and `payments` remain in Supabase and are returned according to the signed-in user's RLS ownership policies.
- Customer authentication is implemented by the `customer-member-register` and `customer-member-password-login` Edge Functions. Both enforce a database-backed limit of six attempts per 15-minute window per mobile/IP pair.
- The registration function requires a current anonymous guest session, so it preserves the same Auth UID. A pre-existing anonymous guest account that was lost before membership registration cannot safely be recovered or reassigned using a mobile number alone.
- Mobile numbers are used as usernames but are not SMS/OTP-verified in this password flow. Do not treat the number as independently verified contact information until a separate verification method is added.
- Customer membership remains password-based and does not use SMS OTP. Supabase Phone Auth is used separately by the Admin-only SMS login option; enabling that provider does not change the customer registration or password-login flow.
