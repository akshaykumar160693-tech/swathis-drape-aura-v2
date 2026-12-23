-- Customer booking lifecycle, cancellation, reschedule, refund and feedback workflows.
alter table public.bookings drop constraint if exists bookings_status_check;
alter table public.bookings add constraint bookings_status_check check (status in (
 'REQUESTED','APPROVED_AWAITING_ADVANCE','REJECTED','UTR_SUBMITTED','ADVANCE_VERIFIED_CONFIRMED',
 'ASSIGNED','IN_PROGRESS','COMPLETED','COMPLETED_AWAITING_BALANCE','CANCELLED','REFUND_PENDING',
 'REFUNDED','CANCELLATION_REQUESTED','RESCHEDULE_REQUESTED'
));
alter table public.bookings
 add column if not exists reschedule_requested_event_date date,
 add column if not exists reschedule_requested_time_slot text,
 add column if not exists status_before_request text,
 add column if not exists feedback_rating integer check (feedback_rating is null or feedback_rating between 1 and 5),
 add column if not exists feedback_text text;

CREATE OR REPLACE FUNCTION private.admin_process_refund(p_booking_id uuid, p_method text DEFAULT 'MANUAL'::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status<>'REFUND_PENDING' then raise exception 'No approved refund is awaiting processing' using errcode='P0001'; end if;
  if v_booking.refund_amount_paise<=0 then raise exception 'Refund amount must be positive' using errcode='22023'; end if;
  insert into public.payments(booking_id,customer_id,amount_paise,payment_type,method,verified_by)
    values(p_booking_id,v_booking.customer_id,v_booking.refund_amount_paise,'REFUND',coalesce(p_method,'MANUAL'),auth.uid());
  update public.bookings set status='REFUNDED',updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),'REFUND_PROCESSED','booking',p_booking_id::text,jsonb_build_object('amountPaise',v_booking.refund_amount_paise));
  return jsonb_build_object('status','REFUNDED');
end $function$


CREATE OR REPLACE FUNCTION private.admin_reject_advance(p_booking_id uuid, p_reason text DEFAULT ''::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status<>'UTR_SUBMITTED' then raise exception 'No submitted UTR to reject' using errcode='P0001'; end if;
  update public.bookings set status='APPROVED_AWAITING_ADVANCE',utr=null,admin_reason=coalesce(p_reason,''),updated_at=now()
    where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),'ADVANCE_REJECTED','booking',p_booking_id::text,jsonb_build_object('reason',coalesce(p_reason,'')));
  return jsonb_build_object('status','APPROVED_AWAITING_ADVANCE');
end $function$


CREATE OR REPLACE FUNCTION private.admin_review_cancellation(p_booking_id uuid, p_refund_amount_paise bigint)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype; v_paid bigint; v_status text;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  if p_refund_amount_paise is null or p_refund_amount_paise<0 then raise exception 'Refund amount cannot be negative' using errcode='22023'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status<>'CANCELLATION_REQUESTED' then raise exception 'No cancellation is awaiting review' using errcode='P0001'; end if;
  select coalesce(sum(amount_paise),0) into v_paid from public.payments
    where booking_id=p_booking_id and payment_type in ('ADVANCE','BALANCE');
  if p_refund_amount_paise>v_paid then raise exception 'Refund cannot exceed the verified amount received' using errcode='22023'; end if;
  v_status:=case when p_refund_amount_paise>0 then 'REFUND_PENDING' else 'CANCELLED' end;
  update public.bookings set status=v_status,refund_amount_paise=p_refund_amount_paise,updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),'CANCELLATION_REVIEWED','booking',p_booking_id::text,
      jsonb_build_object('refundAmountPaise',p_refund_amount_paise,'status',v_status));
  return jsonb_build_object('status',v_status);
end $function$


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

  if p_approved then
    v_event_date:=coalesce(p_event_date,v_booking.reschedule_requested_event_date);
    v_time_slot:=coalesce(nullif(trim(p_time_slot),''),v_booking.reschedule_requested_time_slot);
    if v_event_date is null or v_event_date<current_date or v_time_slot is null then
      raise exception 'Choose a valid future appointment date and time' using errcode='22023';
    end if;

    perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(v_event_date::text||':'||v_time_slot,0));
    select coalesce((setting_value->>'capacity')::integer,4) into v_capacity
      from public.business_settings where setting_key='booking_slot_capacity';
    select count(*) into v_existing from public.bookings
      where event_date=v_event_date and time_slot=v_time_slot
        and id<>p_booking_id and status not in ('REJECTED','CANCELLED','REFUNDED');
    if v_existing>=coalesce(v_capacity,4) then raise exception 'Selected time slot is full' using errcode='P0001'; end if;

    v_status:=coalesce(v_booking.status_before_request,'APPROVED_AWAITING_ADVANCE');
    update public.bookings set event_date=v_event_date,time_slot=v_time_slot,status=v_status,
      reschedule_requested_event_date=null,reschedule_requested_time_slot=null,
      status_before_request=null,updated_at=now() where id=p_booking_id;
  else
    v_status:=coalesce(v_booking.status_before_request,'APPROVED_AWAITING_ADVANCE');
    update public.bookings set status=v_status,reschedule_requested_event_date=null,
      reschedule_requested_time_slot=null,status_before_request=null,updated_at=now() where id=p_booking_id;
  end if;

  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),case when p_approved then 'RESCHEDULE_APPROVED' else 'RESCHEDULE_REJECTED' end,
      'booking',p_booking_id::text,jsonb_build_object('status',v_status,'eventDate',v_event_date,'timeSlot',v_time_slot));
  return jsonb_build_object('status',v_status,'eventDate',v_event_date,'timeSlot',v_time_slot);
end $function$


CREATE OR REPLACE FUNCTION private.customer_request_cancellation(p_booking_id uuid, p_reason text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if auth.uid() is null then raise exception 'Customer sign-in required' using errcode='28000'; end if;
  if coalesce(length(trim(p_reason)),0)=0 then raise exception 'Enter a cancellation reason' using errcode='22023'; end if;
  select * into v_booking from public.bookings where id=p_booking_id and customer_id=auth.uid() for update;
  if not found then raise exception 'Booking not found' using errcode='P0002'; end if;
  if v_booking.status not in ('REQUESTED','APPROVED_AWAITING_ADVANCE','UTR_SUBMITTED','ADVANCE_VERIFIED_CONFIRMED','ASSIGNED','IN_PROGRESS','COMPLETED_AWAITING_BALANCE') then
    raise exception 'This booking cannot be cancelled in its current state' using errcode='P0001';
  end if;
  update public.bookings set status='CANCELLATION_REQUESTED',cancellation_reason=trim(p_reason),
    status_before_request=v_booking.status,updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),'CANCELLATION_REQUESTED','booking',p_booking_id::text,jsonb_build_object('reason',trim(p_reason)));
  return jsonb_build_object('status','CANCELLATION_REQUESTED');
end $function$


CREATE OR REPLACE FUNCTION private.customer_request_reschedule(p_booking_id uuid, p_event_date date, p_time_slot text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if auth.uid() is null then raise exception 'Customer sign-in required' using errcode='28000'; end if;
  if p_event_date is null or p_event_date<current_date or coalesce(length(trim(p_time_slot)),0)=0 then
    raise exception 'Choose a valid future date and time slot' using errcode='22023';
  end if;
  select * into v_booking from public.bookings where id=p_booking_id and customer_id=auth.uid() for update;
  if not found then raise exception 'Booking not found' using errcode='P0002'; end if;
  if v_booking.status not in ('APPROVED_AWAITING_ADVANCE','UTR_SUBMITTED','ADVANCE_VERIFIED_CONFIRMED','ASSIGNED','IN_PROGRESS') then
    raise exception 'This booking cannot be rescheduled in its current state' using errcode='P0001';
  end if;
  update public.bookings set status='RESCHEDULE_REQUESTED',status_before_request=v_booking.status,
    reschedule_requested_event_date=p_event_date,reschedule_requested_time_slot=trim(p_time_slot),updated_at=now()
    where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
    values(auth.uid(),'RESCHEDULE_REQUESTED','booking',p_booking_id::text,
      jsonb_build_object('eventDate',p_event_date,'timeSlot',trim(p_time_slot)));
  return jsonb_build_object('status','RESCHEDULE_REQUESTED');
end $function$


CREATE OR REPLACE FUNCTION private.customer_submit_feedback(p_booking_id uuid, p_rating integer, p_feedback_text text DEFAULT ''::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if auth.uid() is null then raise exception 'Customer sign-in required' using errcode='28000'; end if;
  if p_rating is null or p_rating<1 or p_rating>5 then raise exception 'Choose a rating from 1 to 5' using errcode='22023'; end if;
  select * into v_booking from public.bookings where id=p_booking_id and customer_id=auth.uid() for update;
  if not found then raise exception 'Booking not found' using errcode='P0002'; end if;
  if v_booking.status not in ('COMPLETED','COMPLETED_AWAITING_BALANCE') then
    raise exception 'Feedback is available after the appointment is completed' using errcode='P0001';
  end if;
  update public.bookings set feedback_rating=p_rating,feedback_text=coalesce(p_feedback_text,''),updated_at=now()
    where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
    values(auth.uid(),'CUSTOMER_FEEDBACK_SUBMITTED','booking',p_booking_id::text);
  return jsonb_build_object('saved',true);
end $function$


CREATE OR REPLACE FUNCTION public.admin_process_refund(p_booking_id uuid, p_method text DEFAULT 'MANUAL'::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$ select private.admin_process_refund(p_booking_id,p_method); $function$


CREATE OR REPLACE FUNCTION public.admin_reject_advance(p_booking_id uuid, p_reason text DEFAULT ''::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$ select private.admin_reject_advance(p_booking_id,p_reason); $function$


CREATE OR REPLACE FUNCTION public.admin_review_cancellation(p_booking_id uuid, p_refund_amount_paise bigint)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$ select private.admin_review_cancellation(p_booking_id,p_refund_amount_paise); $function$


CREATE OR REPLACE FUNCTION public.admin_review_reschedule(p_booking_id uuid, p_approved boolean, p_event_date date DEFAULT NULL::date, p_time_slot text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_review_reschedule(p_booking_id,p_approved,p_event_date,p_time_slot);
$function$


CREATE OR REPLACE FUNCTION public.customer_request_cancellation(p_booking_id uuid, p_reason text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$ select private.customer_request_cancellation(p_booking_id,p_reason); $function$


CREATE OR REPLACE FUNCTION public.customer_request_reschedule(p_booking_id uuid, p_event_date date, p_time_slot text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$ select private.customer_request_reschedule(p_booking_id,p_event_date,p_time_slot); $function$


CREATE OR REPLACE FUNCTION public.customer_submit_feedback(p_booking_id uuid, p_rating integer, p_feedback_text text DEFAULT ''::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$ select private.customer_submit_feedback(p_booking_id,p_rating,p_feedback_text); $function$


revoke all on all functions in schema private from public,anon;
grant usage on schema private to authenticated;
grant execute on function private.admin_reject_advance(uuid,text) to authenticated;
grant execute on function private.customer_request_cancellation(uuid,text) to authenticated;
grant execute on function private.admin_review_cancellation(uuid,bigint) to authenticated;
grant execute on function private.admin_process_refund(uuid,text) to authenticated;
grant execute on function private.customer_request_reschedule(uuid,date,text) to authenticated;
grant execute on function private.admin_review_reschedule(uuid,boolean,date,text) to authenticated;
grant execute on function private.customer_submit_feedback(uuid,integer,text) to authenticated;
revoke all on function public.admin_reject_advance(uuid,text) from public,anon;
revoke all on function public.customer_request_cancellation(uuid,text) from public,anon;
revoke all on function public.admin_review_cancellation(uuid,bigint) from public,anon;
revoke all on function public.admin_process_refund(uuid,text) from public,anon;
revoke all on function public.customer_request_reschedule(uuid,date,text) from public,anon;
revoke all on function public.admin_review_reschedule(uuid,boolean,date,text) from public,anon;
revoke all on function public.customer_submit_feedback(uuid,integer,text) from public,anon;
grant execute on function public.admin_reject_advance(uuid,text) to authenticated;
grant execute on function public.customer_request_cancellation(uuid,text) to authenticated;
grant execute on function public.admin_review_cancellation(uuid,bigint) to authenticated;
grant execute on function public.admin_process_refund(uuid,text) to authenticated;
grant execute on function public.customer_request_reschedule(uuid,date,text) to authenticated;
grant execute on function public.admin_review_reschedule(uuid,boolean,date,text) to authenticated;
grant execute on function public.customer_submit_feedback(uuid,integer,text) to authenticated;
