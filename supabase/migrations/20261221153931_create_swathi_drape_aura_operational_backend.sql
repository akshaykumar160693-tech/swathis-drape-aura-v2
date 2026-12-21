-- Swathi's Drape Aura operational backend foundation.
-- Additive only: existing media_assets and media_admins tables/policies are retained.
create table if not exists public.app_profiles (
 user_id uuid primary key references auth.users(id) on delete cascade,
 full_name text not null default '', phone text,
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table if not exists public.customer_addresses (
 id uuid primary key default gen_random_uuid(), customer_id uuid not null references auth.users(id) on delete cascade,
 label text not null default 'Home', recipient_name text not null default '', phone text not null default '',
 address_line text not null, locality text, city text not null default 'Chennai',
 state text not null default 'Tamil Nadu', postal_code text, instructions text,
 is_default boolean not null default false, created_at timestamptz not null default now(),
 updated_at timestamptz not null default now()
);
create table if not exists public.service_catalog (
 id uuid primary key default gen_random_uuid(), name text not null, category text not null,
 description text not null default '', price_paise bigint not null check (price_paise >= 0),
 active boolean not null default true, sort_order integer not null default 0,
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table if not exists public.offers (
 id uuid primary key default gen_random_uuid(), name text not null, description text not null default '',
 discount_type text not null check (discount_type in ('PERCENTAGE','FLAT')),
 discount_value integer not null check (discount_value >= 0),
 minimum_sarees integer not null default 1 check (minimum_sarees > 0),
 starts_at timestamptz, ends_at timestamptz, active boolean not null default true,
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table if not exists public.staff_members (
 id uuid primary key default gen_random_uuid(), full_name text not null,
 role_title text not null default 'Draper', phone text, active boolean not null default true,
 availability_status text not null default 'AVAILABLE'
 check (availability_status in ('AVAILABLE','ON_LEAVE','UNAVAILABLE')),
 notes text, created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table if not exists public.bookings (
 id uuid primary key default gen_random_uuid(), booking_code text not null unique,
 customer_id uuid references auth.users(id) on delete set null,
 customer_name text not null, customer_phone text not null, event_date date not null, time_slot text not null,
 location_type text not null check (location_type in ('HOME_SERVICE','STUDIO_VISIT')),
 address text not null default '', instructions text not null default '', source text not null default 'DIRECT',
 status text not null default 'REQUESTED' check (status in (
 'REQUESTED','APPROVED_AWAITING_ADVANCE','REJECTED','UTR_SUBMITTED','ADVANCE_VERIFIED_CONFIRMED',
 'ASSIGNED','IN_PROGRESS','COMPLETED','COMPLETED_AWAITING_BALANCE','CANCELLED','REFUND_PENDING','REFUNDED')),
 subtotal_paise bigint not null default 0 check (subtotal_paise >= 0),
 travel_fee_paise bigint not null default 0 check (travel_fee_paise >= 0),
 discount_paise bigint not null default 0 check (discount_paise >= 0),
 total_paise bigint not null default 0 check (total_paise >= 0),
 advance_due_paise bigint not null default 0 check (advance_due_paise >= 0),
 advance_paid_paise bigint not null default 0 check (advance_paid_paise >= 0),
 balance_due_paise bigint not null default 0 check (balance_due_paise >= 0),
 utr text, admin_reason text, slot_hold_until timestamptz,
 reviewed_by uuid references auth.users(id), reviewed_at timestamptz,
 advance_verified_by uuid references auth.users(id), advance_verified_at timestamptz,
 settled_by uuid references auth.users(id), settled_at timestamptz, balance_method text,
 cancellation_reason text, refund_amount_paise bigint not null default 0 check (refund_amount_paise >= 0),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table if not exists public.booking_items (
 id uuid primary key default gen_random_uuid(), booking_id uuid not null references public.bookings(id) on delete cascade,
 service_id uuid references public.service_catalog(id) on delete set null, service_name text not null,
 saree_label text not null default 'Saree', unit_price_paise bigint not null check (unit_price_paise >= 0),
 quantity integer not null default 1 check (quantity > 0), created_at timestamptz not null default now()
);
create table if not exists public.booking_assignments (
 id uuid primary key default gen_random_uuid(), booking_id uuid not null references public.bookings(id) on delete cascade,
 staff_id uuid not null references public.staff_members(id), assigned_by uuid references auth.users(id),
 assigned_at timestamptz not null default now(), active boolean not null default true
);
create table if not exists public.payments (
 id uuid primary key default gen_random_uuid(), booking_id uuid not null references public.bookings(id) on delete restrict,
 customer_id uuid references auth.users(id) on delete set null, amount_paise bigint not null check (amount_paise > 0),
 payment_type text not null check (payment_type in ('ADVANCE','BALANCE','REFUND')),
 method text not null default 'UPI', reference text, verified_by uuid references auth.users(id),
 created_at timestamptz not null default now()
);
create table if not exists public.expenses (
 id uuid primary key default gen_random_uuid(), title text not null, category text not null,
 expense_date date not null default current_date, amount_paise bigint not null check (amount_paise > 0),
 status text not null default 'PAID' check (status in ('PAID','PENDING')),
 vendor text not null default '', payment_method text not null default 'UPI', recurring boolean not null default false,
 receipt_path text, notes text, created_by uuid references auth.users(id),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create table if not exists public.content_items (
 id uuid primary key default gen_random_uuid(), section text not null, content_key text not null,
 title text not null default '', body text not null default '', media_asset_id text,
 payload jsonb not null default '{}'::jsonb, published boolean not null default false,
 sort_order integer not null default 0, created_at timestamptz not null default now(),
 updated_at timestamptz not null default now(), unique(section, content_key)
);
create table if not exists public.business_settings (
 setting_key text primary key, setting_value jsonb not null default '{}'::jsonb,
 updated_by uuid references auth.users(id), updated_at timestamptz not null default now()
);
create table if not exists public.audit_events (
 id bigint generated always as identity primary key, actor_user_id uuid references auth.users(id) on delete set null,
 action text not null, entity_type text not null, entity_id text,
 details jsonb not null default '{}'::jsonb, created_at timestamptz not null default now()
);
create index if not exists bookings_customer_date_idx on public.bookings(customer_id, event_date desc);
create index if not exists bookings_status_date_idx on public.bookings(status, event_date);
create index if not exists booking_items_booking_idx on public.booking_items(booking_id);
create index if not exists assignments_booking_active_idx on public.booking_assignments(booking_id) where active;
create index if not exists payments_booking_idx on public.payments(booking_id, created_at desc);
create index if not exists expenses_date_idx on public.expenses(expense_date desc);
create index if not exists content_items_section_sort_idx on public.content_items(section, sort_order);
alter table public.app_profiles enable row level security;
alter table public.customer_addresses enable row level security;
alter table public.service_catalog enable row level security;
alter table public.offers enable row level security;
alter table public.staff_members enable row level security;
alter table public.bookings enable row level security;
alter table public.booking_items enable row level security;
alter table public.booking_assignments enable row level security;
alter table public.payments enable row level security;
alter table public.expenses enable row level security;
alter table public.content_items enable row level security;
alter table public.business_settings enable row level security;
alter table public.audit_events enable row level security;
create policy "Users read own profile or admins read all" on public.app_profiles for select to authenticated
using (user_id = (select auth.uid()) or (select public.is_media_admin()));
create policy "Users create own profile" on public.app_profiles for insert to authenticated
with check (user_id = (select auth.uid()));
create policy "Users update own profile or admins update all" on public.app_profiles for update to authenticated
using (user_id = (select auth.uid()) or (select public.is_media_admin()))
with check (user_id = (select auth.uid()) or (select public.is_media_admin()));
create policy "Customers manage own addresses" on public.customer_addresses for all to authenticated
using (customer_id = (select auth.uid()) or (select public.is_media_admin()))
with check (customer_id = (select auth.uid()) or (select public.is_media_admin()));
create policy "Active services are public" on public.service_catalog for select to anon, authenticated
using (active = true or (select public.is_media_admin()));
create policy "Admins manage services" on public.service_catalog for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Active offers are public" on public.offers for select to anon, authenticated
using (active = true or (select public.is_media_admin()));
create policy "Admins manage offers" on public.offers for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins manage staff directory" on public.staff_members for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Customers read own bookings and admins read all" on public.bookings for select to authenticated
using (customer_id = (select auth.uid()) or (select public.is_media_admin()));
create policy "Customers submit own booking requests" on public.bookings for insert to authenticated
with check (customer_id = (select auth.uid()) and status = 'REQUESTED');
create policy "Booking items visible to booking owner or admin" on public.booking_items for select to authenticated
using (exists (select 1 from public.bookings b where b.id = booking_id
and (b.customer_id = (select auth.uid()) or (select public.is_media_admin()))));
create policy "Customers add items to own pending bookings" on public.booking_items for insert to authenticated
with check (exists (select 1 from public.bookings b where b.id = booking_id
and b.customer_id = (select auth.uid()) and b.status = 'REQUESTED') or (select public.is_media_admin()));
create policy "Admins update booking items" on public.booking_items for update to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins delete booking items" on public.booking_items for delete to authenticated
using ((select public.is_media_admin()));
create policy "Admins manage booking assignments" on public.booking_assignments for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Customers read own payments and admins read all" on public.payments for select to authenticated
using (customer_id = (select auth.uid()) or (select public.is_media_admin()));
create policy "Admins manage expenses" on public.expenses for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Published content is public" on public.content_items for select to anon, authenticated
using (published = true or (select public.is_media_admin()));
create policy "Admins manage content" on public.content_items for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins manage business settings" on public.business_settings for all to authenticated
using ((select public.is_media_admin())) with check ((select public.is_media_admin()));
create policy "Admins read audit events" on public.audit_events for select to authenticated
using ((select public.is_media_admin()));
grant select on public.service_catalog, public.offers, public.content_items to anon, authenticated;
grant select, insert, update on public.app_profiles to authenticated;
grant select, insert, update, delete on public.customer_addresses to authenticated;
grant insert, update, delete on public.service_catalog, public.offers, public.staff_members to authenticated;
grant select, insert, update, delete on public.bookings, public.booking_items, public.booking_assignments to authenticated;
grant select on public.payments to authenticated;
grant select, insert, update, delete on public.expenses, public.content_items, public.business_settings to authenticated;
grant select on public.audit_events to authenticated;
