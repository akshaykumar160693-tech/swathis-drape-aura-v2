-- Admin-controlled service progression used by the existing Admin booking detail screen.
create or replace function private.admin_start_service(p_booking_id uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status<>'ASSIGNED' then
    raise exception 'Only an assigned booking can be started' using errcode='P0001';
  end if;
  update public.bookings set status='IN_PROGRESS',updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
    values(auth.uid(),'SERVICE_STARTED','booking',p_booking_id::text);
  return jsonb_build_object('status','IN_PROGRESS');
end $$;

create or replace function private.admin_complete_service(p_booking_id uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status not in ('ASSIGNED','IN_PROGRESS') then
    raise exception 'Only an assigned or in-progress booking can be completed' using errcode='P0001';
  end if;
  update public.bookings set status='COMPLETED_AWAITING_BALANCE',updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
    values(auth.uid(),'SERVICE_COMPLETED','booking',p_booking_id::text);
  return jsonb_build_object('status','COMPLETED_AWAITING_BALANCE');
end $$;

create or replace function public.admin_start_service(p_booking_id uuid)
returns jsonb language sql set search_path = '' as $$ select private.admin_start_service(p_booking_id); $$;
create or replace function public.admin_complete_service(p_booking_id uuid)
returns jsonb language sql set search_path = '' as $$ select private.admin_complete_service(p_booking_id); $$;

revoke all on function public.admin_start_service(uuid) from public,anon;
revoke all on function public.admin_complete_service(uuid) from public,anon;
grant execute on function public.admin_start_service(uuid) to authenticated;
grant execute on function public.admin_complete_service(uuid) to authenticated;
revoke all on function private.admin_start_service(uuid) from public,anon;
revoke all on function private.admin_complete_service(uuid) from public,anon;
grant execute on function private.admin_start_service(uuid) to authenticated;
grant execute on function private.admin_complete_service(uuid) to authenticated;
