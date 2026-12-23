-- Reorder all media assets in one collection atomically.
-- The Admin allowlist is checked inside the database function, and the caller
-- must provide the complete current collection order exactly once.
create or replace function public.admin_reorder_media_collection(
  p_collection text,
  p_ordered_asset_ids text[]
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

  if p_collection not in ('banners','offers','services','gallery','branding','editorial') then
    raise exception 'Unsupported media collection' using errcode = '22023';
  end if;

  if p_ordered_asset_ids is null then
    raise exception 'The complete media order is required' using errcode = '22023';
  end if;

  -- Lock in a deterministic order so concurrent Admin reorders cannot deadlock
  -- by taking the same collection rows in opposite order.
  perform media.id
  from public.media_assets as media
  where media.collection = p_collection
  order by media.id
  for update;

  select count(*)::integer
    into v_existing_count
  from public.media_assets as media
  where media.collection = p_collection;

  if cardinality(p_ordered_asset_ids) <> v_existing_count then
    raise exception 'The media list changed. Refresh the collection and try again'
      using errcode = '40001';
  end if;

  if cardinality(array(
    select distinct requested.asset_id
    from unnest(p_ordered_asset_ids) as requested(asset_id)
  )) <> v_existing_count then
    raise exception 'The media order contains duplicate asset IDs'
      using errcode = '22023';
  end if;

  if exists (
    select 1
    from unnest(p_ordered_asset_ids) as requested(asset_id)
    where not exists (
      select 1
      from public.media_assets as media
      where media.collection = p_collection
        and media.id = requested.asset_id
    )
  ) or exists (
    select 1
    from public.media_assets as media
    where media.collection = p_collection
      and not (media.id = any(p_ordered_asset_ids))
  ) then
    raise exception 'The media list is stale or belongs to another collection'
      using errcode = '40001';
  end if;

  update public.media_assets as media
  set sort_order = (requested.position - 1)::integer,
      updated_at = now()
  from unnest(p_ordered_asset_ids) with ordinality as requested(asset_id, position)
  where media.collection = p_collection
    and media.id = requested.asset_id;

  get diagnostics v_updated_count = row_count;
  if v_updated_count <> v_existing_count then
    raise exception 'Not all media priorities were updated'
      using errcode = '40001';
  end if;

  return v_updated_count;
end;
$function$;

revoke all on function public.admin_reorder_media_collection(text,text[]) from public, anon;
grant execute on function public.admin_reorder_media_collection(text,text[]) to authenticated;
