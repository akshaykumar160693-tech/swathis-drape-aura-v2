# Firebase media management setup

This feature adds Firebase-backed media delivery and an Owner Admin media manager. The repository intentionally does not contain `google-services.json`; the file is ignored by Git.

## Firebase project requirements

1. In Firebase Console, confirm that the Android app is registered with package name `com.swathisdrapeaura.app`.
2. Download the matching `google-services.json` and place it at `app/google-services.json` for local builds.
3. Enable **Authentication → Email/Password** and provision the Owner Admin account using your trusted process. Do not add public admin registration.
4. Ensure the Owner Admin account has a server-issued Firebase custom claim: `role: "admin"`. The app checks this claim after sign-in; the UI's demo Admin switch is not an authorization mechanism.
5. Create/enable Cloud Firestore and the default Cloud Storage bucket in the existing Firebase project.
6. Confirm the project is on the **Blaze pay-as-you-go plan**. Firebase currently requires Blaze to provision or continue accessing Cloud Storage for Firebase; eligible no-cost usage quotas still apply, but usage beyond them can incur charges. Set budget alerts before publishing images.
7. Deploy both `firestore.rules` and `storage.rules` using the Firebase CLI.

## GitHub Actions configuration

To let CI build the Firebase-enabled variant without committing the config file:

1. Convert the downloaded file to a one-line Base64 value. On macOS/Linux: `base64 < app/google-services.json | tr -d '\n'`.
2. In GitHub repository Settings → Secrets and variables → Actions, create `GOOGLE_SERVICES_JSON_BASE64` with that value.
3. The Android workflow restores the ignored file on the runner before Gradle starts. Without this secret, CI deliberately tests the local-fallback preview build.

The Firebase config file contains app/project identifiers rather than service-account credentials, but it is still kept out of Git to separate environments and avoid accidental project changes.

## Media data layout

- Firestore: `media/{banners|services|gallery|offers}/items/{assetId}`
- Storage: `public/{collection}/{assetId}/v{version}.{jpg|png|webp}`

Firestore stores the active download URL, storage path, display title, sort order, publication state and version. Storage holds the binary image.

## Owner Admin claim

Only trusted Admin SDK code should assign custom claims. After verifying the Owner Admin's identity and Firebase Auth UID, a trusted environment can set the claim with Firebase Admin SDK:

```ts
const user = await getAuth().getUser(ownerUid);
await getAuth().setCustomUserClaims(ownerUid, {
  ...(user.customClaims ?? {}),
  role: "admin"
});
```

The account must sign in again (or refresh its ID token) before the new claim is visible. Do not expose an endpoint that lets a user set their own role.

## Publishing behavior

The Android media manager:
- validates JPG, PNG and WebP files and limits uploads to 12 MiB;
- uploads a new versioned Storage object first;
- publishes its Firestore document only after upload succeeds;
- leaves the previous published document unchanged if the new upload/publish fails;
- supports hide/show and reordering for each collection;
- requires the verified `role=admin` token before any management write.

Customer-facing images are read from published Firestore documents and loaded through Coil with the existing drawable kept as the placeholder/error fallback.

## Initial content migration

The existing images remain in the APK until each matching asset is uploaded and published from the Admin media screen. Use these stable IDs:
- Banners: `banner_1` … `banner_8`
- Service-category tiles: `draping`, `prepleating`, `bridal_looks`, `our_work`
- Service catalogue: `bridal_draping`, `madisar_draping`, `bridesmaid_draping`, `prepleated_saree`, `lpressed_pleats`, `fluffy_pleats`
- Gallery: the same six service IDs above

Keep the launcher icon and main app logo bundled locally.
