-- Seed the live service catalogue and authoritative booking pricing.
insert into public.service_catalog(id,name,category,description,price_paise,active,sort_order)
values
 ('10000000-0000-4000-8000-000000000001','Bridal Draping','Draping','Traditional and contemporary bridal draping with secure pleats and refined finishing.',120000,true,1),
 ('10000000-0000-4000-8000-000000000002','Madisar Draping','Draping','Authentic Madisar styling with careful, comfortable pleating.',140000,true,2),
 ('10000000-0000-4000-8000-000000000003','Bridesmaid Draping','Draping','Coordinated saree draping for bridesmaids, family and special guests.',60000,true,3),
 ('10000000-0000-4000-8000-000000000004','Pre-pleated Saree Draping','Draping','A neat and polished drape for pre-pleated sarees.',50000,true,4),
 ('10000000-0000-4000-8000-000000000005','Pressed Pleats','Pre-pleating','Crisp pressed pleats, prepared for easy wearing.',50000,true,5),
 ('10000000-0000-4000-8000-000000000006','Fluffy Pleats','Pre-pleating','Soft, voluminous pleats with a graceful finish.',80000,true,6)
on conflict (id) do update set name=excluded.name,category=excluded.category,description=excluded.description,
 price_paise=excluded.price_paise,active=excluded.active,sort_order=excluded.sort_order,updated_at=now();

insert into public.business_settings(setting_key,setting_value)
values ('booking_slot_capacity',jsonb_build_object('capacity',4)),
       ('travel_charge_paise',jsonb_build_object('amountPaise',15000))
on conflict (setting_key) do nothing;

CREATE OR REPLACE FUNCTION private.create_booking_request(p_customer_name text, p_customer_phone text, p_event_date date, p_time_slot text, p_location_type text, p_address text, p_instructions text, p_source text, p_travel_fee_paise bigint, p_discount_paise bigint, p_items jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_customer_id uuid := auth.uid();
  v_item_lines integer;
  v_saree_count integer;
  v_subtotal bigint;
  v_total bigint;
  v_advance bigint;
  v_capacity integer := 4;
  v_booking_id uuid;
  v_booking_code text;
  v_existing integer;
  v_travel_fee bigint := 0;
  v_max_discount bigint := 0;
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

  select count(*),coalesce(sum(s.price_paise*q.quantity),0),coalesce(sum(q.quantity),0)
    into v_item_lines,v_subtotal,v_saree_count
  from jsonb_array_elements(p_items) as e(value)
  cross join lateral (select coalesce((e.value->>'quantity')::integer,1) as quantity) q
  join public.service_catalog s on s.id=(e.value->>'service_id')::uuid and s.active=true
  where q.quantity between 1 and 20;

  if v_item_lines<>jsonb_array_length(p_items) then raise exception 'One or more selected services are unavailable or invalid' using errcode = '22023'; end if;

  if p_location_type='HOME_SERVICE' then
    select coalesce((setting_value->>'amountPaise')::bigint,15000) into v_travel_fee
      from public.business_settings where setting_key='travel_charge_paise';
    v_travel_fee:=coalesce(v_travel_fee,15000);
  else
    v_travel_fee:=0;
  end if;

  select coalesce(max(case
      when discount_type='PERCENTAGE' then floor(v_subtotal * discount_value / 100.0)::bigint
      else least(discount_value::bigint*100,v_subtotal)
    end),0)
    into v_max_discount
  from public.offers
  where active=true and minimum_sarees<=v_saree_count
    and (starts_at is null or starts_at<=now())
    and (ends_at is null or ends_at>=now());

  if coalesce(p_discount_paise,0)<0 or coalesce(p_discount_paise,0)>v_max_discount then
    raise exception 'Selected offer is no longer valid. Refresh offers and try again.' using errcode = '22023';
  end if;

  v_total:=v_subtotal+v_travel_fee-coalesce(p_discount_paise,0);
  if v_total<0 then raise exception 'Discount exceeds the booking value' using errcode = '22023'; end if;
  v_advance:=ceil(v_total*0.20);

  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_event_date::text||':'||p_time_slot,0));
  select coalesce((setting_value->>'capacity')::integer,4) into v_capacity
    from public.business_settings where setting_key='booking_slot_capacity';
  select count(*) into v_existing from public.bookings
    where event_date=p_event_date and time_slot=p_time_slot
      and status not in ('REJECTED','CANCELLED','REFUNDED');
  if v_existing>=coalesce(v_capacity,4) then raise exception 'This time slot is full. Please choose another slot.' using errcode = 'P0001'; end if;

  v_booking_code:='SDA-'||to_char(current_date,'YYMMDD')||'-'||upper(substr(replace(gen_random_uuid()::text,'-',''),1,6));
  insert into public.bookings(booking_code,customer_id,customer_name,customer_phone,event_date,time_slot,location_type,address,
    instructions,source,status,subtotal_paise,travel_fee_paise,discount_paise,total_paise,advance_due_paise,balance_due_paise)
  values(v_booking_code,v_customer_id,trim(p_customer_name),trim(p_customer_phone),p_event_date,p_time_slot,p_location_type,
    coalesce(p_address,''),coalesce(p_instructions,''),coalesce(p_source,'DIRECT'),'REQUESTED',v_subtotal,
    v_travel_fee,coalesce(p_discount_paise,0),v_total,v_advance,v_total) returning id into v_booking_id;

  insert into public.booking_items(booking_id,service_id,service_name,saree_label,unit_price_paise,quantity)
  select v_booking_id,s.id,s.name,coalesce(nullif(e.value->>'saree_label',''),'Saree'),s.price_paise,q.quantity
  from jsonb_array_elements(p_items) as e(value)
  cross join lateral (select coalesce((e.value->>'quantity')::integer,1) as quantity) q
  join public.service_catalog s on s.id=(e.value->>'service_id')::uuid and s.active=true;

  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
  values(v_customer_id,'BOOKING_REQUESTED','booking',v_booking_id::text,jsonb_build_object('booking_code',v_booking_code));

  return jsonb_build_object('bookingId',v_booking_id,'bookingCode',v_booking_code,'status','REQUESTED',
    'subtotalPaise',v_subtotal,'travelFeePaise',v_travel_fee,'discountPaise',coalesce(p_discount_paise,0),
    'totalPaise',v_total,'advanceDuePaise',v_advance);
end $function$

