# Android release signing

The Android release variant is signed with a dedicated keystore only when all four
GitHub Actions repository secrets are configured. Without them, CI continues to
build the existing unsigned release APK and the signed debug APK; the unsigned
release APK is not suitable for installation.

## Configure repository secrets

First review and merge this pull request into `main`. Then:

1. Open the repository on GitHub.
2. Go to **Settings → Secrets and variables → Actions**.
3. Select **New repository secret** and add each of the four values from the private
   signing kit. Use the exact names below:
   - `ANDROID_KEYSTORE_BASE64`
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_ALIAS`
   - `ANDROID_KEY_PASSWORD`
4. After all four secrets are saved, open **Actions → Android CI** on `main` and run
   the workflow manually, or push a new commit. The artifact should then contain
   `app/build/outputs/apk/release/app-release.apk` (signed).

The secret values are not part of the repository or build logs. The workflow decodes
the keystore into the runner's temporary directory and validates its alias before
building.

## Protect the signing key

- Keep the original `.jks` file and the secret values in secure backups controlled
  by the app owner. Do not commit or upload them to this public repository.
- Back up the keystore in at least two secure locations. Losing it can prevent future
  updates from installing over the signed app.
- Use the same keystore for every future release of this application.
- Do not rotate the key just to resolve an installation issue.

## First installation / update

Android accepts an update only when it is signed by the same key as the installed
version. If a previously installed copy was signed with a different debug key, Android
may reject the new release as an update. Uninstall that older copy before the first
install of this newly signed release; uninstalling removes that app's local data.
