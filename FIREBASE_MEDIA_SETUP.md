# GitHub-hosted media management

All marketing photography and the in-app business logo are loaded from the public GitHub media manifest at `media/media.json`. These files are not packaged in the APK. The Android launcher icon remains local because Android requires an installed app icon.

The app uses Coil to load public HTTPS image URLs. It does not use Firebase Storage, Firestore media documents, Firebase Hosting, a paid image CDN, or a paid subscription for image delivery.

## Update images from an Android phone

1. Open the repository in the GitHub app or browser.
2. Upload an optimized JPG, PNG or WebP image to `media/images/`. Keep marketing images public and never upload customer/private images.
3. Use a new filename when replacing an image (for example, `banner_1-v2.webp`) so caches cannot keep showing the previous file.
4. Open `media/media.json` and update the matching asset's `url`, title and sort order if needed.
5. Commit the image and manifest changes to `main`. The app loads the updated manifest without requiring an APK release.

## Manifest format

Each entry has these fields:

- `id`: stable image identifier used by the app.
- `collection`: `banners`, `services`, `gallery`, `offers`, `branding` or `editorial`.
- `title`: accessible/display title.
- `url`: full HTTPS URL to the image, normally the raw.githubusercontent.com URL for the file in this repository.
- `sortOrder`: ascending display order within a collection.
- `published`: set to `true` to show it; `false` to hide it.

Example:

```json
{
  "version": 2,
  "assets": [
    {
      "id": "banner_1",
      "collection": "banners",
      "title": "Homepage banner 1",
      "url": "https://raw.githubusercontent.com/akshaykumar160693-tech/swathis-drape-aura-v2/main/media/images/banner_1-v2.webp",
      "sortOrder": 1,
      "published": true
    }
  ]
}
```

## Migrated image collections

- Homepage banners: `banner_1` through `banner_8`.
- Service-category tiles: `draping`, `prepleating`, `bridal_looks`, `our_work`.
- Service catalogue: `bridal_draping`, `madisar_draping`, `bridesmaid_draping`, `prepleated_saree`, `lpressed_pleats`, `fluffy_pleats`.
- Gallery: the same six service photographs.
- Branding: `swathi_drape_aura_logo`.
- Editorial thumbnails: `photo_hero`, `photo_bridal`, `photo_promo`, `photo_saree_detail`.

The initial migrated files are referenced by immutable Git commit URLs so they continue to load after the original drawable files are removed from the current app source. New uploads should go into `media/images/` and use the same stable IDs in the manifest.

## Offline behavior and limitations

Marketing images and the business logo are remote-only. If the device is offline or GitHub is unreachable, image areas retain their dimensions and show a neutral branded surface instead of a bundled photograph. The launcher icon and essential Android UI resources remain local.

The repository is public, so all hosted images and their URLs are visible to anyone. GitHub raw URLs are suitable for a small, low-traffic app but are not a dedicated image CDN and do not promise unlimited bandwidth. Compress large images to WebP before uploading; use a dedicated CDN only if traffic later requires it.

The app caches the manifest in memory for five minutes. Use new image filenames when replacing images to avoid stale image cache entries.
