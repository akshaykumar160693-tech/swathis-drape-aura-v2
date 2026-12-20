-- Finalize the initial 29 media records to use Supabase Storage.
-- Apply only after all 23 objects have been uploaded to bucket sda-media.
-- The migration intentionally allows Gallery and Services records to share
-- the same six gallery objects without storing duplicate files.

do $$
declare
    missing_paths text[];
    affected_rows integer;
begin
    with expected(path) as (
        values
            ('banners/banner_1.png'),
            ('banners/banner_2.png'),
            ('banners/banner_3.png'),
            ('banners/banner_4.png'),
            ('banners/banner_5.png'),
            ('banners/banner_6.png'),
            ('banners/banner_7.png'),
            ('banners/banner_8.png'),
            ('branding/swathi_drape_aura_logo.webp'),
            ('editorial/photo_hero.jpg'),
            ('editorial/photo_bridal.jpg'),
            ('editorial/photo_promo.jpg'),
            ('editorial/photo_saree_detail.jpg'),
            ('gallery/bridal_draping.png'),
            ('gallery/madisar_draping.png'),
            ('gallery/bridesmaid_draping.png'),
            ('gallery/prepleated_saree.png'),
            ('gallery/lpressed_pleats.png'),
            ('gallery/fluffy_pleats.png'),
            ('services/drape.png'),
            ('services/press_pleat.png'),
            ('services/bridal_look.png'),
            ('services/our_work.png')
    )
    select array_agg(expected.path order by expected.path)
      into missing_paths
      from expected
     where not exists (
         select 1
           from storage.objects
          where bucket_id = 'sda-media'
            and name = expected.path
     );

    if missing_paths is not null then
        raise exception 'Cannot finalize media records; missing Storage objects: %',
            array_to_string(missing_paths, ', ');
    end if;

    with mappings(collection, id, storage_path) as (
        values
            ('banners', 'banner_1', 'banners/banner_1.png'),
            ('banners', 'banner_2', 'banners/banner_2.png'),
            ('banners', 'banner_3', 'banners/banner_3.png'),
            ('banners', 'banner_4', 'banners/banner_4.png'),
            ('banners', 'banner_5', 'banners/banner_5.png'),
            ('banners', 'banner_6', 'banners/banner_6.png'),
            ('banners', 'banner_7', 'banners/banner_7.png'),
            ('banners', 'banner_8', 'banners/banner_8.png'),
            ('branding', 'swathi_drape_aura_logo', 'branding/swathi_drape_aura_logo.webp'),
            ('editorial', 'photo_hero', 'editorial/photo_hero.jpg'),
            ('editorial', 'photo_bridal', 'editorial/photo_bridal.jpg'),
            ('editorial', 'photo_promo', 'editorial/photo_promo.jpg'),
            ('editorial', 'photo_saree_detail', 'editorial/photo_saree_detail.jpg'),
            ('gallery', 'bridal_draping', 'gallery/bridal_draping.png'),
            ('gallery', 'madisar_draping', 'gallery/madisar_draping.png'),
            ('gallery', 'bridesmaid_draping', 'gallery/bridesmaid_draping.png'),
            ('gallery', 'prepleated_saree', 'gallery/prepleated_saree.png'),
            ('gallery', 'lpressed_pleats', 'gallery/lpressed_pleats.png'),
            ('gallery', 'fluffy_pleats', 'gallery/fluffy_pleats.png'),
            ('services', 'draping', 'services/drape.png'),
            ('services', 'prepleating', 'services/press_pleat.png'),
            ('services', 'bridal_looks', 'services/bridal_look.png'),
            ('services', 'our_work', 'services/our_work.png'),
            ('services', 'bridal_draping', 'gallery/bridal_draping.png'),
            ('services', 'madisar_draping', 'gallery/madisar_draping.png'),
            ('services', 'bridesmaid_draping', 'gallery/bridesmaid_draping.png'),
            ('services', 'prepleated_saree', 'gallery/prepleated_saree.png'),
            ('services', 'lpressed_pleats', 'gallery/lpressed_pleats.png'),
            ('services', 'fluffy_pleats', 'gallery/fluffy_pleats.png')
    )
    update public.media_assets as asset
       set storage_path = mappings.storage_path,
           source_url = null,
           updated_at = now()
      from mappings
     where asset.collection = mappings.collection
       and asset.id = mappings.id;

    get diagnostics affected_rows = row_count;

    if affected_rows <> 29 then
        raise exception 'Expected to update 29 media records; updated %.', affected_rows;
    end if;
end;
$$;
