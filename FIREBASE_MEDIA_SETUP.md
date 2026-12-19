# Free GitHub media management

The app loads optional public marketing images from `media/media.json` in this repository. It does not use Firebase Storage, Firestore media documents, Firebase Hosting, a paid image CDN, or a paid subscription for image delivery.

## Update images from an Android phone

1. Open the repository in the GitHub app or browser.
2. Upload an optimized JPG, PNG or WebP image to `media/images/`. Keep marketing images public and avoid customer/private images.
3. Use a new filename when replacing an image (for example, `banner_1-v2.webp`) so image caches cannot keep showing the previous file.
4. Open `media/media.json` and add or update the matching object in the `assets` array.
5. Commit the image and manifest changes to the `main` branch. The app will use the new image the next time it fetches the manifest; no APK release is required.

## Manifest format

Each entry has these fields:

- `id`: stable image identifier used by the app.
- `collection`: one of `banners`, `services`, `gallery`, or `offers`.
- `title`: accessible/display title.
- `url`: full HTTPS URL to the image, normally the raw.githubusercontent.com URL for the file in this repository.
- `sortOrder`: ascending display order.
- `published`: set to `true` to show the image; `false` to hide it.

Example:

```json
{
  "version": 1,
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

## Supported image IDs

- Homepage banners: `banner_1` through `banner_8`. The remote carousel is used once at least five published banners exist; otherwise the existing eight bundled banners remain active.
- Service-category tiles: `draping`, `prepleating`, `bridal_looks`, `our_work` (collection: `services`).
- Service catalogue: `bridal_draping`, `madisar_draping`, `bridesmaid_draping`, `prepleated_saree`, `lpressed_pleats`, `fluffy_pleats` (collection: `services`).
- Gallery: the same six service IDs (collection: `gallery`).

Keep the launcher icon and core app branding bundled locally. Every remote image has its existing local drawable as an offline/error fallback.

## Cost and limitations

This uses the existing public GitHub repository, so there is no additional hosting subscription or Firebase Storage billing. Public repository contents and image URLs are visible to anyone. GitHub raw URLs are convenient for a small, low-traffic app but are not a dedicated image CDN and do not promise unlimited bandwidth; optimize images and keep file sizes reasonable. For higher traffic, move to a proper CDN only if the business later needs it.

The app caches the media manifest for five minutes in memory. Use new image filenames when replacing files to avoid stale image cache entries.
