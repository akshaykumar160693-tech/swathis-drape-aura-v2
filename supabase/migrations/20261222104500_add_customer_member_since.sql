-- Marks customer Auth identities that have been upgraded from anonymous guest sessions.
-- A member_since value distinguishes permanent member accounts from guest profiles.
alter table public.app_profiles
  add column if not exists member_since timestamptz;
