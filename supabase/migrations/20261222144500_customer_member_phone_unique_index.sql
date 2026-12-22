-- Enforce one customer account per normalized mobile username.
-- The partial index preserves nullable guest profiles without a phone number.
create unique index if not exists app_profiles_phone_unique_idx
    on public.app_profiles (phone)
    where phone is not null;
