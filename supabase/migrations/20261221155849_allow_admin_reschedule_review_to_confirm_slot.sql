
CREATE OR REPLACE FUNCTION private.admin_review_reschedule(p_booking_id uuid, p_approved boolean, p_event_date date DEFAULT NULL::date, p_time_slot text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_booking public.bookings%rowtype;
  v_event_date date;
  v_time_slot text;
  v_capacity integer;
  v_existing integer;
  v_status text;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status<>'RESCHEDULE_REQUESTED' then raise exception 'No reschedule request is awaiting review' using errcode='P0001'; end if;


CREATE OR REPLACE FUNCTION public.admin_review_reschedule(p_booking_id uuid, p_approved boolean, p_event_date date DEFAULT NULL::date, p_time_slot text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_review_reschedule(p_booking_id,p_approved,p_event_date,p_time_slot);
$function$