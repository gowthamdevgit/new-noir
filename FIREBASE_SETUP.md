# NOIR Android Firebase Setup

Firebase Auth and cloud sync are optional. The app remains usable in local guest mode without Firebase configuration.

## Configure the Android app

1. In Firebase Console, register an Android app with package name `com.company.noir`.
2. Download its `google-services.json` and place it at `android/app/google-services.json`. This file is ignored by Git; do not commit it.
3. For Google Sign-In, add the debug and release SHA-1/SHA-256 fingerprints in Firebase Console, then download the updated configuration file.
4. Enable the authentication providers you plan to use. Email/password accounts must verify their email before cloud writes are accepted by the Firestore rules.
5. Add the generated Web Client ID to `android/app/src/main/res/values/strings.xml` as `default_web_client_id` when Google Sign-In is enabled.

The Android Gradle configuration detects `google-services.json` and applies the Google Services and Crashlytics plugins when present.

## Deploy Firestore rules and indexes

The repository root contains `firebase.json`, `firestore.rules`, and `firestore.indexes.json`. Authenticate with Firebase CLI and deploy them to the Firebase project registered for the Android app:

```powershell
firebase login
firebase deploy --project <firebase-project-id> --only firestore:rules,firestore:indexes
```

Admins are validated by the existence of `/admins/{uid}`. Create that document in Firestore Console; client SDKs cannot write to the collection.

## App Check and emulators

- Enable Play Integrity for release builds and the Debug provider for local testing.
- The Firebase emulator ports are configured in `firebase.json`. Start Auth and Firestore with `firebase emulators:start --only auth,firestore`.
- Check `security_spec.md` for the expected Firestore authorization behavior.

For detailed Android build and sign-in instructions, see [ANDROID_SETUP.md](./ANDROID_SETUP.md).
