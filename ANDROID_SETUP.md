# NOIR Native Android Setup Guide

This repository contains the native Kotlin + Jetpack Compose + Material 3 implementation of **NOIR** (`applicationId = "com.company.noir"`) in `android/`.

## Prerequisites
- **Android Studio**: Ladybug (2024.2+) or newer
- **JDK**: Java 17
- **Android SDK**: `compileSdk 35`, `targetSdk 35`, `minSdk 26`
- **Gradle**: 8.11.1 (configured in `android/gradle/wrapper/gradle-wrapper.properties`)

## 1. Open and Build Locally
1. Open the `android/` folder in Android Studio.
2. Let Gradle sync all dependencies defined in `android/gradle/libs.versions.toml`.
3. In the Gradle tool window, run `app > Tasks > verification > testDebugUnitTest`.
4. Run `app > Tasks > build > assembleDebug` to build a debug APK.
   Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

## 2. Firebase Configuration (`google-services.json`)
For security, `google-services.json` is excluded via `android/.gitignore`.

1. Copy your downloaded `google-services.json` into:
   ```text
   android/app/google-services.json
   ```
2. `android/app/build.gradle.kts` automatically detects `google-services.json` and applies the Google Services and Crashlytics Gradle plugins when present. Without it, the app still runs cleanly in local guest mode.

### Google Sign-In Fingerprints
- To enable **Google Sign-In** on Android:
  1. Register your **debug** and **release** SHA-1 and SHA-256 certificate fingerprints in Firebase Console → Project Settings → Android App (`com.company.noir`).
  2. Download the updated `google-services.json` and copy it into `android/app/`.
  3. Set the generated Web Client ID in `android/app/src/main/res/values/strings.xml`:
     ```xml
     <string name="default_web_client_id" translatable="false">YOUR_WEB_CLIENT_ID.apps.googleusercontent.com</string>
     ```
- Cloud sync uses the Firebase project configured for the Android app. Deploy the shared `firestore.rules` and indexes to that project.

Do not commit `android/app/google-services.json`, `local.properties`, or signing keystores.
