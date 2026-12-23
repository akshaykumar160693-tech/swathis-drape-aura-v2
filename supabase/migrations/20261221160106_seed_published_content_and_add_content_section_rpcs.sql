-- Publish the initial approved copy and expose Admin-managed content replacement.
insert into public.content_items(section,content_key,title,body,published,sort_order)
values
 ('carousel','slide_1','Celebrate every occasion in style','',true,1),
 ('carousel','slide_2','Grace in every fold','',true,2),
 ('carousel','slide_3','Your special day, beautifully draped','',true,3),
 ('carousel','slide_4','Traditional elegance, modern finish','',true,4),
 ('carousel','slide_5','Make every moment memorable','',true,5),
 ('carousel','slide_6','Beautifully styled for every celebration','',true,6),
 ('carousel','slide_7','Elegance in every detail','',true,7),
 ('carousel','slide_8','The art of graceful draping','',true,8),
 ('banner','home_promo','DECEMBER DRAPING OFFERS','Book 2+ sarees and explore seasonal offers.',true,1),
 ('gallery','work_1','Bridal Draping','',true,1),
 ('gallery','work_2','Traditional Madisar','',true,2),
 ('gallery','work_3','Bridesmaid Styling','',true,3),
 ('gallery','work_4','Pre-pleated Sarees','',true,4),
 ('gallery','work_5','Pressed Pleats','',true,5),
 ('gallery','work_6','Fluffy Pleats','',true,6),
 ('testimonial','review_1','Priya R','Beautiful pleats and a graceful finish.',true,1),
 ('testimonial','review_2','Meena S','Very patient, professional and punctual.',true,2),
 ('testimonial','review_3','Kavitha M','Loved the traditional draping style.',true,3),
 ('faq','question_1','When is my booking confirmed?','Only after admin approval and manual verification of the 20% advance payment.',true,1),
 ('faq','question_2','Can I book multiple sarees?','Yes. Add each saree separately and choose its service.',true,2),
 ('faq','question_3','Are home service charges applicable?','Travel charges may apply and are confirmed by the admin.',true,3),
 ('faq','question_4','How do I pay the balance?','The remaining balance is paid directly to Swathi in cash or UPI.',true,4),
 ('faq','question_5','How will I receive updates?','Customer updates are sent through WhatsApp after the provider is configured.',true,5)
on conflict (section,content_key) do update
set title=excluded.title,body=excluded.body,published=excluded.published,sort_order=excluded.sort_order,updated_at=now();

insert into public.business_settings(setting_key,setting_value)
values ('payment_upi',jsonb_build_object('value','UPI details to be confirmed')),
       ('support_phone',jsonb_build_object('value','+91 98765 43210'))
on conflict (setting_key) do nothing;

CREATE OR REPLACE FUNCTION private.admin_replace_content_section(p_section text, p_items jsonb)
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_count integer;
begin
  if not public.is_media_admin() then raise exception 'Admin access required' using errcode='42501'; end if;
  if p_section not in ('carousel','banner','gallery','testimonial','faq') then
    raise exception 'Unsupported content section' using errcode='22023';
  end if;
  if p_items is null or jsonb_typeof(p_items)<>'array' or jsonb_array_length(p_items)>100 then
    raise exception 'Invalid content item list' using errcode='22023';
  end if;
  if exists (
    select 1 from jsonb_array_elements(p_items) as item(value)
    where coalesce(length(trim(item.value->>'content_key')),0)=0
       or coalesce(length(trim(item.value->>'title')),0)=0
       or length(coalesce(item.value->>'title',''))>160
       or length(coalesce(item.value->>'body',''))>6000
  ) then raise exception 'Content item title or body is invalid' using errcode='22023'; end if;

  delete from public.content_items where section=p_section;
  insert into public.content_items(section,content_key,title,body,payload,published,sort_order)
  select p_section,item.value->>'content_key',trim(item.value->>'title'),
    coalesce(item.value->>'body',''),coalesce(item.value->'payload','{}'::jsonb),
    coalesce((item.value->>'published')::boolean,true),
    coalesce((item.value->>'sort_order')::integer,0)
  from jsonb_array_elements(p_items) as item(value);

  get diagnostics v_count = row_count;
  insert into public.audit_events(actor_user_id,action,entity_type,entity_id,details)
  values(auth.uid(),'CONTENT_SECTION_REPLACED','content',p_section,jsonb_build_object('count',v_count));
  return v_count;
end $function$


CREATE OR REPLACE FUNCTION public.admin_replace_content_section(p_section text, p_items jsonb)
 RETURNS integer
 LANGUAGE sql
 SET search_path TO ''
AS $function$
  select private.admin_replace_content_section(p_section,p_items);
$function$

revoke all on all functions in schema private from public,anon;
grant usage on schema private to authenticated;
grant execute on function private.admin_replace_content_section(text,jsonb) to authenticated;
revoke all on function public.admin_replace_content_section(text,jsonb) from public,anon;
grant execute on function public.admin_replace_content_section(text,jsonb) to authenticated;
