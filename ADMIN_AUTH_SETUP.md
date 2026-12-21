# Admin Firebase Authentication Setup

This repository supports one Owner/Admin account. The separate Staff login and Staff workspace are removed. Admin-facing management screens (including Staff Management and booking assignment) remain in the Admin workspace to avoid removing existing Admin functionality.

## Authentication behaviour

- **Phone OTP:** The Android app uses Firebase Phone Authentication. After Firebase verifies the SMS code, a callable Cloud Function checks the verified E.164 phone number against the configured owner number and grants the admin custom claim.
- **Password:** The Android app sends the mobile number and password to the adminPasswordLogin callable function. The function validates the owner number and compares a salted scrypt hash stored in Firebase Secret Manager. It then returns a Firebase custom token with the admin claim.
- **Authorization:** Firestore rules and existing Admin Cloud Functions require the server-issued admin claim. The password and its hash are never placed in the Android APK or Firestore. The callable also limits password attempts to five per owner number in a 15-minute window.

The configured Admin number defaults to **+919790924803** in functions/src/index.ts. Change that configuration only through a reviewed server-side deployment change.

## 1. Configure Firebase Android app

1. Open Firebase Console and select the Firebase project linked to this repository.
2. In **Authentication → Sign-in method**, enable **Phone**.
3. In **Project settings → Your apps → Android**, confirm the package name is **com.swathisdrapeaura.app**.
4. Add the SHA-1 and SHA-256 signing fingerprints for the debug and release certificates. Generate local fingerprints with:

~~~bash
./gradlew signingReport
~~~

5. Download the matching google-services.json and place it at app/google-services.json. This file is intentionally not committed to the repository.
6. Confirm the Firebase Functions SDK and Firebase Auth SDK are enabled in the project.

For development, Firebase Console supports configured test phone numbers and fixed test codes. Use those only in development; do not use test numbers for the live owner account.

## 2. Set the Admin password in Firebase Secret Manager

Do not put the password in Kotlin, TypeScript, Firestore documents, GitHub Actions variables that are exposed to build logs, or a committed environment file.

From an interactive terminal:

~~~bash
cd functions
npm install
npm run hash-admin-password
~~~

The script asks for the password with terminal echo disabled and prints a salted scrypt hash. It does not print the password.

Copy the generated salt:hash value, then run from the repository root:

~~~bash
firebase functions:secrets:set ADMIN_PASSWORD_HASH
~~~

Paste the generated hash when the Firebase CLI prompts for the secret value. The secret is stored in Google Secret Manager and is only mounted into the password-login Cloud Function.

Choose a strong, unique password before setting the secret. If the password previously shared in a chat is still in use, rotate it to a new one before production.

## 3. Deploy the authentication and Firestore security changes

Make sure the Firebase CLI is authenticated and the correct Firebase project is selected:

~~~bash
firebase login
firebase use --add
~~~

Deploy the Admin authentication functions and Firestore rules:

~~~bash
firebase deploy --only functions:validateAdminPhone,functions:ensureAdminAccess,functions:adminPasswordLogin
firebase deploy --only firestore:rules
~~~

The Functions runtime parameter defaults the Admin phone number to +919790924803. The password hash is read from the Secret Manager version configured above.

## 4. Build and test

Build the Android debug APK:

~~~bash
./gradlew --no-daemon :app:assembleDebug
~~~

Test these flows on a real Android device:

1. Open **My Account → Login as Admin**.
2. Enter fewer than 10 digits: **Send OTP** must remain disabled.
3. Enter the registered 10-digit owner number and send an SMS code.
4. Confirm the OTP field appears and the five-minute entry countdown starts.
5. Enter a valid SMS code and confirm the Admin Dashboard opens.
6. Sign out of Firebase Auth (or clear app data), then test the password path using the same owner mobile number.
7. Try a different mobile number and confirm both OTP authorization and password login are denied.
8. Confirm a signed-in Admin can still access Dashboard, Bookings, Calendar, Staff Management, Services & Pricing, Payments, Expenses, BI, Reports and Settings.

## Important OTP timer detail

The app displays a five-minute OTP entry window and disables its Verify button when that countdown ends. Firebase Phone Authentication controls the actual SMS verification-code lifetime and automatic SMS retrieval timeout; the Android SDK does not expose a setting that guarantees the provider's code itself expires at exactly five minutes. The app therefore treats five minutes as the requested UI entry window, while Firebase remains the authority for whether a submitted code is valid.

## Deployment boundaries

This change activates Admin authentication only. The repository's booking, payment, service, content, reporting and Admin management data still include local preview/demo state until their Firestore repositories and server workflows are connected and tested. Do not treat the full business application as production-persisted solely because Admin authentication is active.
