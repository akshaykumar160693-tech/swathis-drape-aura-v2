-- Reorder the customer-facing service catalogue atomically.
-- Only an allowlisted Owner Admin can reorder the complete current catalogue.
create or replace function public.admin_reorder_service_catalog(
  p_ordered_service_ids uuid[]
)
returns integer
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_existing_count integer;
  v_updated_count integer;
begin
  if auth.uid() is null or not public.is_media_admin() then
    raise exception 'Admin access required' using errcode = '42501';
  end if;

  if p_ordered_service_ids is null then
    raise exception 'The complete service order is required' using errcode = '22023';
  end if;

  -- Serialize collection writes so uploads/deletes or another reorder cannot
  -- invalidate the complete list between validation and update.
  lock table public.service_catalog in share row exclusive mode;

  select count(*)::integer
    into v_existing_count
  from public.service_catalog;

  if cardinality(p_ordered_service_ids) <> v_existing_count then
    raise exception 'The service list changed. Refresh the catalogue and try again'
      using errcode = '40001';
  end if;

  if cardinality(array(
    select distinct requested.service_id
    from unnest(p_ordered_service_ids) as requested(service_id)
  )) <> v_existing_count then
    raise exception 'The service order contains duplicate IDs'
      using errcode = '22023';
  end if;

  if exists (
    select 1
    from unnest(p_ordered_service_ids) as requested(service_id)
    where not exists (
      select 1
      from public.service_catalog as service
      where service.id = requested.service_id
    )
  ) or exists (
    select 1
    from public.service_catalog as service
    where not (service.id = any(p_ordered_service_ids))
  ) then
    raise exception 'The service list is stale or contains an unknown service'
      using errcode = '40001';
  end if;

  update public.service_catalog as service
  set sort_order = (requested.position - 1)::integer,
      updated_at = now()
  from unnest(p_ordered_service_ids) with ordinality as requested(service_id, position)
  where service.id = requested.service_id;

  get diagnostics v_updated_count = row_count;
  if v_updated_count <> v_existing_count then
    raise exception 'Not all service priorities were updated'
      using errcode = '40001';
  end if;

  insert into public.audit_events(actor_user_id, action, entity_type, entity_id, details)
  values (
    auth.uid(),
    'SERVICE_CATALOG_REORDERED',
    'service_catalog',
    'catalogue',
    jsonb_build_object('count', v_updated_count)
  );

  return v_updated_count;
end;
$function$;

revoke all on function public.admin_reorder_service_catalog(uuid[]) from public, anon;
grant execute on function public.admin_reorder_service_catalog(uuid[]) to authenticated;
