# NOIR Android

NOIR is a native Android media discovery and streaming app built with Kotlin, Jetpack Compose, and Material 3. The Android project is in `android/`.

## Build and test

Requirements: Android Studio, JDK 17, and Android SDK 35.

Open the `android/` directory in Android Studio and allow Gradle sync to finish. In the Gradle tool window, run `app > Tasks > verification > testDebugUnitTest`, then `app > Tasks > build > assembleDebug`.

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.

## Firebase

For Firebase Auth and cloud sync, place the Android app's `google-services.json` at `android/app/google-services.json`. See [ANDROID_SETUP.md](./ANDROID_SETUP.md) and [FIREBASE_SETUP.md](./FIREBASE_SETUP.md) for setup details. Do not commit Firebase configuration files or signing keys.

The repository root retains the Firestore rules, indexes, and shared schema used by the Android app.


USB run - adb install -r .\app\build\outputs\apk\debug\app-debug.apk