# NOIR Cloud Sync Architecture (`CLOUD_SYNC_ARCHITECTURE.md`)

## Core Design Principles
1. **Offline-First & Guest-Friendly**: Screens work immediately with local Room and DataStore storage; sign-in is optional.
2. **Firestore Persistent Local Cache**: The Android Firebase SDK caches data locally and queues writes while offline.
3. **Strict Cost Discipline**:
   - Playback progress persists **locally every ~8 seconds**.
   - Cloud progress writes throttle to **~60 seconds** during steady playback.
   - Important events (**pause**, **exit player**) trigger an immediate flush.
   - Settings changes are debounced so slider adjustments do not spam writes.
4. **Loop & Leak Prevention**:
   - Firestore snapshot listeners do not write back to Firestore.
   - Listeners are scoped to the signed-in user and active profile and stop when the user or profile changes.
5. **Cross-Source Audio Mapping Safety**:
   - `audioMappings` sync only `contentId`, episode coordinates, `source1ProviderId`, `source2ProviderId`, language codes, `audioOffsetMs`, `manualDelayMs`, and up to 25 timeline anchors.
   - Signed/temporary stream URLs, headers, and tokens are **strictly stripped** before writing and **rejected** by `firestore.rules`.
6. **Chunked Versioned Backups**:
   - Snapshots write a metadata doc under `users/{uid}/backups/{backupId}` and immutable payload slices (`<= 50` items each) under `chunks/{chunkId}` in batches of 15, avoiding the 1 MiB document cap.

## Android Implementation Map
| Layer | File | Responsibility |
|---|---|---|
| Authentication | `android/app/src/main/java/com/company/noir/data/remote/firebase/AuthManager.kt` | Credential Manager Google Sign-In and email/password |
| Pure Logic | `android/app/src/main/java/com/company/noir/data/remote/firebase/SyncHelpers.kt` | ID sanitization, conflict resolution, sensitive-field stripping, chunking |
| Data Access | `android/app/src/main/java/com/company/noir/data/remote/firebase/CloudSyncService.kt` | Cloud sync, chunked backups, device registry, Firestore listeners |
| Local Storage | `android/app/src/main/java/com/company/noir/data/local/` | Room persistence and DataStore preferences |
| UI Screens | `android/app/src/main/java/com/company/noir/presentation/screens/` | Authentication, profiles, and cloud sync screens |
| Background Work | `android/app/src/main/java/com/company/noir/services/` | Network-constrained WorkManager sync and backup workers |

## Data Migration Safety
- Existing local guest data is detected automatically after verified sign-in.
- Users choose **Migrate Now** or **Skip** in the Cloud Sync screen.
- Migration merges local and cloud entries using deduplication and `resolvePlaybackConflict()`, records `migrationVersion: 1` on `users/{uid}`, and **never deletes local data**.
