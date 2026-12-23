-- Let the Admin change the assigned team member after a booking is confirmed.

create or replace function private.admin_assign_staff(p_booking_id uuid, p_staff_id uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode = '42501'; end if;
  if not exists (
    select 1 from public.staff_members
    where id = p_staff_id and active = true and availability_status = 'AVAILABLE'
  ) then
    raise exception 'Active and available team member required' using errcode = 'P0001';
  end if;

  select * into v_booking from public.bookings where id = p_booking_id for update;
  if not found or v_booking.status not in ('ADVANCE_VERIFIED_CONFIRMED','ASSIGNED') then
    raise exception 'Only confirmed bookings can be assigned or reassigned' using errcode = 'P0001';
  end if;

  update public.booking_assignments set active = false
    where booking_id = p_booking_id and active = true;
  insert into public.booking_assignments(booking_id,staff_id,assigned_by)
    values(p_booking_id,p_staff_id,auth.uid());
  update public.bookings set status = 'ASSIGNED',updated_at = now()
    where id = p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),'STAFF_ASSIGNED','booking',p_booking_id::text,jsonb_build_object('staffId',p_staff_id));
  return jsonb_build_object('status','ASSIGNED');
end $$;
