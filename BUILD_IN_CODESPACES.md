# Build in GitHub Codespaces

## Recommended: GitHub Actions (SDK provisioned automatically)

1. Upload/extract this project into the root of `swathis-drape-aura-v2` and commit to `main`.
2. Open the repository's **Actions** tab.
3. Select **Android CI** and choose **Run workflow** (or wait for the automatic push workflow).
4. When successful, open the workflow run and download artifact `swathi-drape-aura-debug-apk`.

The workflow installs Temurin JDK 17, Android SDK and Gradle 8.11.1, then runs `:app:assembleDebug`.

## Build directly in the Codespace

The terminal needs JDK 17 and Android SDK Platform 35 / Build Tools 35.0.0. Verify tools first:

```bash
java -version
./gradlew --version
printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$ANDROID_HOME" "$ANDROID_SDK_ROOT"
```

If the Android SDK is already installed and configured:

```bash
./gradlew --no-daemon :app:assembleDebug
```

APK:

`app/build/outputs/apk/debug/app-debug.apk`

The wrapper is pinned to Gradle 8.11.1 for Android Gradle Plugin 8.9.2 compatibility. The first wrapper run downloads that Gradle distribution, so network access is required.

## Build limitations

This repository currently has no `google-services.json`, Firebase project binding, or release signing key. They are intentionally excluded. The preview app does not call Firebase, so Firebase setup is not needed to run the local design preview. Do not deploy the Firebase rules/functions as production infrastructure without a separate security and integration review.
