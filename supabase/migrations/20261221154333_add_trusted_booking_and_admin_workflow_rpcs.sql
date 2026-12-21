-- Secure Postgres RPC equivalents for the old callable business workflows.
-- Private SECURITY DEFINER implementations validate the JWT identity/Admin allowlist.
-- Public PostgREST wrappers are SECURITY INVOKER and only execute for authenticated users.

create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;
revoke all on all functions in schema private from public, anon;
grant execute on function private.create_booking_request(text,text,date,text,text,text,text,text,bigint,bigint,jsonb) to authenticated;
grant execute on function private.admin_review_booking(uuid,text,text,timestamptz) to authenticated;
grant execute on function private.customer_submit_utr(uuid,text) to authenticated;
grant execute on function private.admin_verify_advance(uuid,bigint,text) to authenticated;
grant execute on function private.admin_assign_staff(uuid,uuid) to authenticated;
grant execute on function private.admin_record_balance_settlement(uuid,bigint,text) to authenticated;
grant execute on function private.admin_create_expense(text,text,bigint,date,text,text,text,boolean,text,text) to authenticated;
revoke all on function public.create_booking_request(text,text,date,text,text,text,text,text,bigint,bigint,jsonb) from public, anon;
revoke all on function public.admin_review_booking(uuid,text,text,timestamptz) from public, anon;
revoke all on function public.customer_submit_utr(uuid,text) from public, anon;
revoke all on function public.admin_verify_advance(uuid,bigint,text) from public, anon;
revoke all on function public.admin_assign_staff(uuid,uuid) from public, anon;
revoke all on function public.admin_record_balance_settlement(uuid,bigint,text) from public, anon;
revoke all on function public.admin_create_expense(text,text,bigint,date,text,text,text,boolean,text,text) from public, anon;
grant execute on function public.create_booking_request(text,text,date,text,text,text,text,text,bigint,bigint,jsonb) to authenticated;
grant execute on function public.admin_review_booking(uuid,text,text,timestamptz) to authenticated;
grant execute on function public.customer_submit_utr(uuid,text) to authenticated;
grant execute on function public.admin_verify_advance(uuid,bigint,text) to authenticated;
grant execute on function public.admin_assign_staff(uuid,uuid) to authenticated;
grant execute on function public.admin_record_balance_settlement(uuid,bigint,text) to authenticated;
grant execute on function public.admin_create_expense(text,text,bigint,date,text,text,text,boolean,text,text) to authenticated;

CREATE OR REPLACE FUNCTION private.admin_assign_staff(p_booking_id uuid, p_staff_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode = '42501'; end if;
  if not exists(select 1 from public.staff_members where id=p_staff_id and active=true and availability_status='AVAILABLE') then
    raise exception 'Active and available team member required' using errcode = 'P0001';
  end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found or v_booking.status <> 'ADVANCE_VERIFIED_CONFIRMED' then
    raise exception 'Only confirmed bookings can be assigned' using errcode = 'P0001';
  end if;
  update public.booking_assignments set active=false where booking_id=p_booking_id and active=true;
  insert into public.booking_assignments(booking_id,staff_id,assigned_by) values(p_booking_id,p_staff_id,auth.uid());
  update public.bookings set status='ASSIGNED',updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
  values(auth.uid(),'STAFF_ASSIGNED','booking',p_booking_id::text,jsonb_build_object('staffId',p_staff_id));
  return jsonb_build_object('status','ASSIGNED');
end $function$


CREATE OR REPLACE FUNCTION private.admin_create_expense(p_title text, p_category text, p_amount_paise bigint, p_expense_date date, p_status text, p_vendor text, p_payment_method text, p_recurring boolean, p_receipt_path text, p_notes text)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_id uuid;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode = '42501'; end if;
  if coalesce(length(trim(p_title)),0)=0 or coalesce(length(trim(p_category)),0)=0 or p_amount_paise is null or p_amount_paise<=0 then
    raise exception 'Expense title, category and positive amount are required' using errcode = '22023';
  end if;
  if coalesce(p_status,'PAID') not in ('PAID','PENDING') then raise exception 'Invalid expense status' using errcode = '22023'; end if;
  insert into public.expenses(title,category,expense_date,amount_paise,status,vendor,payment_method,recurring,receipt_path,notes,created_by)
  values(trim(p_title),trim(p_category),coalesce(p_expense_date,current_date),p_amount_paise,coalesce(p_status,'PAID'),
    coalesce(p_vendor,''),coalesce(p_payment_method,'UPI'),coalesce(p_recurring,false),p_receipt_path,p_notes,auth.uid())
  returning id into v_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
  values(auth.uid(),'EXPENSE_CREATED','expense',v_id::text);
  return v_id;
end $function$


CREATE OR REPLACE FUNCTION private.admin_record_balance_settlement(p_booking_id uuid, p_amount_paise bigint, p_method text DEFAULT 'UPI_OR_CASH'::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode = '42501'; end if;
  if p_amount_paise is null or p_amount_paise <= 0 then raise exception 'Settlement amount required' using errcode = '22023'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found then raise exception 'Booking not found' using errcode = 'P0002'; end if;
  if v_booking.status not in ('ASSIGNED','IN_PROGRESS','COMPLETED_AWAITING_BALANCE') then
    raise exception 'Booking is not ready for balance settlement' using errcode = 'P0001';
  end if;
  if p_amount_paise < v_booking.balance_due_paise then raise exception 'Settlement does not cover outstanding balance' using errcode = 'P0001'; end if;
  update public.bookings set status='COMPLETED',balance_due_paise=0,settled_by=auth.uid(),settled_at=now(),
    balance_method=coalesce(p_method,'UPI_OR_CASH'),updated_at=now() where id=p_booking_id;
  insert into public.payments(booking_id,customer_id,amount_paise,payment_type,method,verified_by)
  values(p_booking_id,v_booking.customer_id,p_amount_paise,'BALANCE',coalesce(p_method,'UPI_OR_CASH'),auth.uid());
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
  values(auth.uid(),'BALANCE_SETTLED','booking',p_booking_id::text);
  return jsonb_build_object('status','COMPLETED');
end $function$


CREATE OR REPLACE FUNCTION private.admin_review_booking(p_booking_id uuid, p_decision text, p_reason text DEFAULT ''::text, p_hold_until timestamp with time zone DEFAULT NULL::timestamp with time zone)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype; v_status text;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode = '42501'; end if;
  if p_decision is null or p_decision not in ('APPROVE','REJECT') then raise exception 'Invalid decision' using errcode = '22023'; end if;
  select * into v_booking from public.bookings where id=p_booking_id for update;
  if not found then raise exception 'Booking not found' using errcode = 'P0002'; end if;
  if v_booking.status<>'REQUESTED' then raise exception 'Booking is no longer awaiting review' using errcode = 'P0001'; end if;
  v_status:=case when p_decision='APPROVE' then 'APPROVED_AWAITING_ADVANCE' else 'REJECTED' end;
  update public.bookings set status=v_status,admin_reason=coalesce(p_reason,''),slot_hold_until=case when p_decision='APPROVE' then p_hold_until else null end,
    reviewed_by=auth.uid(),reviewed_at=now(),updated_at=now() where id=p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
  values(auth.uid(),'BOOKING_'||p_decision,'booking',p_booking_id::text,jsonb_build_object('reason',coalesce(p_reason,'')));
  return jsonb_build_object('status',v_status);
end $function$


CREATE OR REPLACE FUNCTION private.admin_verify_advance(p_booking_id uuid, p_amount_paise bigint, p_payment_method text DEFAULT 'UPI'::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode = '42501'; end if;
  if p_amount_paise is null or p_amount_paise <= 0 then raise exception 'Verified amount is required' using errcode = '22023'; end if;
  select * into v_booking from public.bookings where id = p_booking_id for update;
  if not found or v_booking.status <> 'UTR_SUBMITTED' then raise exception 'No UTR awaiting verification' using errcode = 'P0001'; end if;
  if p_amount_paise < v_booking.advance_due_paise then raise exception 'Verified advance is below required amount' using errcode = 'P0001'; end if;
  update public.bookings set status = 'ADVANCE_VERIFIED_CONFIRMED', advance_paid_paise = p_amount_paise,
    balance_due_paise = greatest(0,total_paise-p_amount_paise), advance_verified_by = auth.uid(),
    advance_verified_at = now(), updated_at = now() where id = p_booking_id;
  insert into public.payments(booking_id,customer_id,amount_paise,payment_type,method,verified_by)
  values(p_booking_id,v_booking.customer_id,p_amount_paise,'ADVANCE',coalesce(p_payment_method,'UPI'),auth.uid());
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
  values(auth.uid(),'ADVANCE_VERIFIED','booking',p_booking_id::text);
  return jsonb_build_object('status','ADVANCE_VERIFIED_CONFIRMED');
end $function$


CREATE OR REPLACE FUNCTION private.create_booking_request(p_customer_name text, p_customer_phone text, p_event_date date, p_time_slot text, p_location_type text, p_address text, p_instructions text, p_source text, p_travel_fee_paise bigint, p_discount_paise bigint, p_items jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_customer_id uuid := auth.uid(); v_item_count integer; v_subtotal bigint; v_total bigint;
  v_advance bigint; v_capacity integer := 4; v_booking_id uuid; v_booking_code text; v_existing integer;
begin
  if v_customer_id is null then raise exception 'Customer sign-in required' using errcode = '28000'; end if;
  if coalesce(length(trim(p_customer_name)),0)=0 or coalesce(length(trim(p_customer_phone)),0)<10 then
    raise exception 'Customer name and valid phone are required' using errcode = '22023';
  end if;
  if p_event_date is null or p_event_date < current_date then raise exception 'Event date must not be in the past' using errcode = '22023'; end if;
  if coalesce(length(trim(p_time_slot)),0)=0 then raise exception 'Select a time slot' using errcode = '22023'; end if;
  if p_location_type is null or p_location_type not in ('HOME_SERVICE','STUDIO_VISIT') then raise exception 'Invalid booking location' using errcode = '22023'; end if;
  if p_items is null or jsonb_typeof(p_items)<>'array' or jsonb_array_length(p_items)<1 or jsonb_array_length(p_items)>20 then
    raise exception 'Select between 1 and 20 saree services' using errcode = '22023';
  end if;
  if coalesce(p_travel_fee_paise,0)<0 or coalesce(p_discount_paise,0)<0 then raise exception 'Travel and discount amounts cannot be negative' using errcode = '22023'; end if;
  select count(*),coalesce(sum(s.price_paise*q.quantity),0) into v_item_count,v_subtotal
  from jsonb_array_elements(p_items) as e(value)
  cross join lateral (select coalesce((e.value->>'quantity')::integer,1) as quantity) q
  join public.service_catalog s on s.id=(e.value->>'service_id')::uuid and s.active=true
  where q.quantity between 1 and 20;
  if v_item_count<>jsonb_array_length(p_items) then raise exception 'One or more selected services are unavailable or invalid' using errcode = '22023'; end if;
  v_total:=v_subtotal+coalesce(p_travel_fee_paise,0)-coalesce(p_discount_paise,0);
  if v_total<0 then raise exception 'Discount exceeds the booking value' using errcode = '22023'; end if;
  v_advance:=ceil(v_total*0.20);
  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_event_date::text||':'||p_time_slot,0));
  select coalesce((setting_value->>'capacity')::integer,4) into v_capacity from public.business_settings where setting_key='booking_slot_capacity';
  select count(*) into v_existing from public.bookings where event_date=p_event_date and time_slot=p_time_slot
    and status not in ('REJECTED','CANCELLED','REFUNDED');
  if v_existing>=coalesce(v_capacity,4) then raise exception 'This time slot is full. Please choose another slot.' using errcode = 'P0001'; end if;
  v_booking_code:='SDA-'||to_char(current_date,'YYMMDD')||'-'||upper(substr(replace(gen_random_uuid()::text,'-',''),1,6));
  insert into public.bookings(booking_code,customer_id,customer_name,customer_phone,event_date,time_slot,location_type,address,
    instructions,source,status,subtotal_paise,travel_fee_paise,discount_paise,total_paise,advance_due_paise,balance_due_paise)
  values(v_booking_code,v_customer_id,trim(p_customer_name),trim(p_customer_phone),p_event_date,p_time_slot,p_location_type,
    coalesce(p_address,''),coalesce(p_instructions,''),coalesce(p_source,'DIRECT'),'REQUESTED',v_subtotal,
    coalesce(p_travel_fee_paise,0),coalesce(p_discount_paise,0),v_total,v_advance,v_total) returning id into v_booking_id;
  insert into public.booking_items(booking_id,service_id,service_name,saree_label,unit_price_paise,quantity)
  select v_booking_id,s.id,s.name,coalesce(nullif(e.value->>'saree_label',''),'Saree'),s.price_paise,q.quantity
  from jsonb_array_elements(p_items) as e(value)
  cross join lateral (select coalesce((e.value->>'quantity')::integer,1) as quantity) q
  join public.service_catalog s on s.id=(e.value->>'service_id')::uuid and s.active=true;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
  values(v_customer_id,'BOOKING_REQUESTED','booking',v_booking_id::text,jsonb_build_object('booking_code',v_booking_code));
  return jsonb_build_object('bookingId',v_booking_id,'bookingCode',v_booking_code,'status','REQUESTED',
    'subtotalPaise',v_subtotal,'totalPaise',v_total,'advanceDuePaise',v_advance);
end $function$


CREATE OR REPLACE FUNCTION private.customer_submit_utr(p_booking_id uuid, p_utr text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking public.bookings%rowtype;
begin
  if auth.uid() is null then raise exception 'Customer sign-in required' using errcode = '28000'; end if;
  if p_utr is null or length(trim(p_utr)) < 8 or length(trim(p_utr)) > 40 then
    raise exception 'Enter a valid UTR reference' using errcode = '22023';
  end if;
  select * into v_booking from public.bookings where id = p_booking_id and customer_id = auth.uid() for update;
  if not found then raise exception 'Booking not found' using errcode = 'P0002'; end if;
  if v_booking.status <> 'APPROVED_AWAITING_ADVANCE' then raise exception 'Booking is not awaiting advance' using errcode = 'P0001'; end if;
  update public.bookings set utr = trim(p_utr), status = 'UTR_SUBMITTED', updated_at = now() where id = p_booking_id;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id)
  values(auth.uid(),'UTR_SUBMITTED','booking',p_booking_id::text);
  return jsonb_build_object('status','UTR_SUBMITTED');
end $function$


CREATE OR REPLACE FUNCTION public.admin_assign_staff(p_booking_id uuid, p_staff_id uuid)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_assign_staff(p_booking_id,p_staff_id);
$function$


CREATE OR REPLACE FUNCTION public.admin_create_expense(p_title text, p_category text, p_amount_paise bigint, p_expense_date date, p_status text, p_vendor text, p_payment_method text, p_recurring boolean, p_receipt_path text, p_notes text)
 RETURNS uuid
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_create_expense(p_title,p_category,p_amount_paise,p_expense_date,p_status,p_vendor,p_payment_method,p_recurring,p_receipt_path,p_notes);
$function$


CREATE OR REPLACE FUNCTION public.admin_record_balance_settlement(p_booking_id uuid, p_amount_paise bigint, p_method text DEFAULT 'UPI_OR_CASH'::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_record_balance_settlement(p_booking_id,p_amount_paise,p_method);
$function$


CREATE OR REPLACE FUNCTION public.admin_review_booking(p_booking_id uuid, p_decision text, p_reason text DEFAULT ''::text, p_hold_until timestamp with time zone DEFAULT NULL::timestamp with time zone)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_review_booking(p_booking_id,p_decision,p_reason,p_hold_until);
$function$


CREATE OR REPLACE FUNCTION public.admin_verify_advance(p_booking_id uuid, p_amount_paise bigint, p_payment_method text DEFAULT 'UPI'::text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_verify_advance(p_booking_id,p_amount_paise,p_payment_method);
$function$


CREATE OR REPLACE FUNCTION public.create_booking_request(p_customer_name text, p_customer_phone text, p_event_date date, p_time_slot text, p_location_type text, p_address text, p_instructions text, p_source text, p_travel_fee_paise bigint, p_discount_paise bigint, p_items jsonb)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.create_booking_request(p_customer_name,p_customer_phone,p_event_date,p_time_slot,p_location_type,
    p_address,p_instructions,p_source,p_travel_fee_paise,p_discount_paise,p_items);
$function$


CREATE OR REPLACE FUNCTION public.customer_submit_utr(p_booking_id uuid, p_utr text)
 RETURNS jsonb
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.customer_submit_utr(p_booking_id,p_utr);
$function$

