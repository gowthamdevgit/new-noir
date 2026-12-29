# NOIR — Full Platform & Native Android Implementation Plan

## Workspace & Environment Status
- **Application**: Native Kotlin Android app under `android/`; the web implementation has been removed.
- **Native Kotlin Android App**: Implemented under `android/` (`com.company.noir`, Jetpack Compose, Material 3, Media3 ExoPlayer, Room, DataStore, WorkManager, Retrofit/OkHttp, Firebase).
- **Git Status in Container**: This workspace has no `.git` repository or remote credentials configured, so branch creation (`feature/noir-native-android`) and pushing to `https://github.com/gowthamdevgit/noir.git` must be performed on a machine with the cloned repository and Git credentials (exact commands documented in `ANDROID_SETUP.md`).
- **Android Toolchain in Container**: JDK, Gradle, Android SDK, and `adb` are not installed in this container; APK compilation and instrumentation tests must be run locally in Android Studio or CLI with the Android SDK.
- **Firebase**: Configure the Android app with its own `google-services.json` and deploy the shared Firestore rules and indexes to that Firebase project.

## 15-Phase Native Android Checklist
1. **Phase 1 — Git Inspection & Branch Strategy**: Inspected repository state and planned native Android integration.
2. **Phase 2 — Prior Source Audit**: The original source audit covered screens, models, built-in extensions, API clients, ranking/language detectors, `AudioSyncController`, and Firestore rules before the web implementation was removed.
3. **Phase 3 — Android Project Scaffold (`android/`)**: Gradle wrapper config, version catalog (`libs.versions.toml`), Kotlin DSL build files, ProGuard rules, Manifest, adaptive resources, and `.gitignore` (excluding `google-services.json`, `local.properties`, keystores).
4. **Phase 4 — Core Models & Pure Logic**: Kotlin ports of `MediaModels`, `ExtensionModels`, `LiveTvModels`, `SettingsModels`, `TimeFormatters`, `UrlValidator`, `LogRedactor`, `TamilLanguageDetector`, `ExtensionClassifier`, `SmartSourceRanker`, `Ranking`, and `AudioSyncController`.
5. **Phase 5 — Local Persistence Layer**: Room database (`NoirDatabase`) with entities & DAOs for Watchlist, Favorites, WatchProgress, History, SearchHistory, Extensions, LiveTvChannels, LiveTvPlaylists, and AudioSyncConfigs + DataStore preferences (`NoirPreferencesDataStore`).
6. **Phase 6 — Remote API Clients**: OkHttp/Retrofit + coroutines clients for Stremio Add-on Protocol (catalog/meta/stream/subtitles), AniList GraphQL, TMDB v3/v4, MDBList, Personal Servers (Jellyfin/Emby), M3U/XMLTV parsers, and built-in 23 extensions seed.
7. **Phase 7 — Firebase Integration Layer**: Firebase BoM, Auth (`AuthManager` — Google Credential Manager + Email/Password + verification + reset), Firestore (`CloudSyncService` matching `firebase-blueprint.json` exactly with conflict resolution, chunked backups `<= 50`, and no stream URLs in `audioMappings`), Remote Config, App Check, and Crashlytics hooks.
8. **Phase 8 — Background Sync Workers**: WorkManager `CloudSyncWorker` & `BackupWorker` with network constraints and exponential backoff.
9. **Phase 9 — Repositories & State Management**: Offline-first `NoirRepository` + `MainViewModel` exposing reactive `StateFlow` UI state with 8s local / 60s cloud playback sync throttling and immediate flush on pause/stop/exit.
10. **Phase 10 — AMOLED Theme & Design System**: Exact `#000000` / `#0B0B0D` / `#131316` / `#1A1A1F` / `#26262B` palette, 5 accent presets (`#FF334B`, `#F59E0B`, `#22C55E`, `#38BDF8`, `#E4E4E7`), rounded cards, badges, switches, shimmer wordmark, and `FloatingBottomNavBar`.
11. **Phase 11 — Navigation Graph & Stream Sheet**: Navigation Compose graph wiring all 14 screens + `StreamSelectionSheet` modal bottom sheet with health probing, filters, sorting, and provider status tray.
12. **Phase 12 — All 14 Jetpack Compose Screens**: `HomeScreen`, `ExploreScreen`, `AnimeScreen`, `LiveHubScreen`, `LibraryScreen`, `DetailsScreen`, `PlayerScreen` (Media3 ExoPlayer + dual-source audio sync), `ExtensionsScreen`, `IntegrationsScreen`, `ProfileScreen`, `SettingsScreen`, `AuthScreen`, `ProfileSelectionScreen`, `CloudSyncScreen`.
13. **Phase 13 — Unit Tests (`android/app/src/test/`)**: JUnit tests for `AudioSyncController`, `TamilLanguageDetector`, `UrlValidator`, `SyncHelpers`, `SmartSourceRanker`, and `LiveTvParsers`.
14. **Phase 14 — Setup Documentation**: `ANDROID_SETUP.md`, `API_INTEGRATION.md`, and `TEST_REPORT.md`.
15. **Phase 15 — Verification & Final Report**: Verify the Android project with Gradle tests and report any local toolchain limitations.
