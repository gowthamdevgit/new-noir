# NOIR Test & Verification Report

## Environment Status
| Check | Status | Notes |
| --- | --- | --- |
| Android Gradle Build | Not run during web app removal | Android sources were not changed |
| Android Unit Tests | Not run during web app removal | 6 JUnit 4 suites are present under `android/app/src/test/java/com/company/noir/` |
| Android Instrumentation / Device UI Tests | Not executed | Requires local Android emulator or physical device |

## Written Android Unit Test Suites
1. `AudioSyncControllerTest.kt` — Offset mapping, duration clamping, mismatch detection, drift actions, and stale seek generation cancellation.
2. `TamilLanguageDetectorTest.kt` — Explicit markers, Tamil Unicode script, original language verification, and negative-only exclusion.
3. `UrlValidatorTest.kt` — Public HTTP/HTTPS allowance, private/loopback/metadata blocking, LAN opt-in, and `.cs3` detection.
4. `SyncHelpersTest.kt` — Firestore doc ID sanitization, sensitive stream field stripping, 50-item backup chunking, and playback conflict resolution.
5. `SmartSourceRankerTest.kt` — Verified Tamil direct-stream ranking and resolution sort mode.
6. `LiveTvParsersTest.kt` — M3U `#EXTINF` / `#EXTVLCOPT` header extraction and XMLTV EPG programme parsing.

## Recommended Local Verification Steps
Run `testDebugUnitTest`, `lintDebug`, and `assembleDebug` from Android Studio's Gradle tool window.
Test dual-source ExoPlayer playback, Picture-in-Picture, MediaCodec decoding, and Firebase Auth/Firestore sync on a physical Android device or API 34/35 emulator after placing `google-services.json` into `android/app/`.
