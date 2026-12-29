package com.company.noir.data.remote.firebase

import android.content.Context
import android.os.Build
import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.HistoryKeyBuilder
import com.company.noir.core.NoirLogger
import com.company.noir.core.SyncAnchorPoint
import com.company.noir.data.model.AppRemoteConfig
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.DeviceRecord
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class FirestoreConnectionTestResult(
    val reachable: Boolean,
    val databaseId: String,
    val latencyMs: Long,
    val message: String,
    val isPermissionIssue: Boolean = false
)

data class CloudProfilePreferencesPatch(
    val preferredAudioLanguage: String? = null,
    val secondaryAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
    val preferredResolution: String? = null,
    val aspectRatioRaw: String? = null,
    val accentColorHex: String? = null,
    val autoNextEpisode: Boolean? = null,
    val autoStreamSelection: Boolean? = null,
    val seekDurationSeconds: Int? = null,
    val subtitleFontSizeSp: Float? = null,
    val subtitleColorHex: String? = null,
    val subtitleBgOpacity: Float? = null,
    val syncCategories: Map<String, Boolean> = emptyMap()
)

data class CloudPullSnapshot(
    val profiles: List<UserProfile> = emptyList(),
    val continueWatching: List<WatchProgress> = emptyList(),
    val watchHistory: List<WatchProgress> = emptyList(),
    val favorites: List<MediaItem> = emptyList(),
    val watchlist: List<MediaItem> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val audioMappings: List<AudioSyncConfig> = emptyList(),
    val addons: List<ExtensionItem> = emptyList(),
    val devices: List<DeviceRecord> = emptyList(),
    val preferencesPatch: CloudProfilePreferencesPatch? = null
)

/**
 * Cloud Firestore sync service connected to NOIR's named Firestore database
 * (`default` or `(default)`)
 * and strictly aligned with `/firestore.rules` & `/firebase-blueprint.json`.
 */
class CloudSyncService(private val context: Context) {

    @Volatile
    private var activeDatabaseId: String = SyncHelpers.DEFAULT_FIRESTORE_DATABASE_ID

    @Volatile
    private var emulatorEnabled: Boolean = false

    @Volatile
    private var emulatorHost: String = "10.0.2.2"

    @Volatile
    private var emulatorPort: Int = 8080

    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    val currentDatabaseId: String
        get() = activeDatabaseId.ifBlank { SyncHelpers.DEFAULT_FIRESTORE_DATABASE_ID }

    fun configureRuntime(
        databaseId: String,
        useEmulator: Boolean,
        emulatorHost: String = "10.0.2.2",
        emulatorPort: Int = 8080
    ) {
        this.activeDatabaseId = databaseId.trim().ifBlank { SyncHelpers.DEFAULT_FIRESTORE_DATABASE_ID }
        this.emulatorEnabled = useEmulator
        this.emulatorHost = emulatorHost.trim().ifBlank { "10.0.2.2" }
        this.emulatorPort = emulatorPort.coerceIn(1, 65535)
    }

    private val db: FirebaseFirestore?
        get() {
            if (!isConfigured) return null
            val targetDb = currentDatabaseId
            val emuKey = if (emulatorEnabled) "$emulatorHost:$emulatorPort" else "prod"
            val cacheKey = "$targetDb|$emuKey"
            return instanceCache[cacheKey] ?: synchronized(CloudSyncService::class.java) {
                instanceCache[cacheKey] ?: createFirestoreInstance(targetDb).also {
                    instanceCache[cacheKey] = it
                }
            }
        }

    private fun createFirestoreInstance(databaseId: String): FirebaseFirestore {
        val app = FirebaseApp.getInstance()
        val instance = if (databaseId == SyncHelpers.STANDARD_FIRESTORE_DATABASE_ID || databaseId.isBlank()) {
            FirebaseFirestore.getInstance(app)
        } else {
            FirebaseFirestore.getInstance(app, databaseId)
        }
        runCatching {
            if (emulatorEnabled) {
                if (emulatorConfiguredKeys.add("$databaseId|$emulatorHost:$emulatorPort")) {
                    instance.useEmulator(emulatorHost, emulatorPort)
                }
                instance.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(30L * 1024L * 1024L)
                            .build()
                    )
                    .build()
            } else {
                instance.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(50L * 1024L * 1024L)
                            .build()
                    )
                    .build()
            }
        }
        return instance
    }

    companion object {
        private val instanceCache = java.util.concurrent.ConcurrentHashMap<String, FirebaseFirestore>()
        private val emulatorConfiguredKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    }

    private val activeListeners = mutableListOf<ListenerRegistration>()

    fun clearListeners() {
        activeListeners.forEach { runCatching { it.remove() } }
        activeListeners.clear()
    }

    /**
     * Upserts `/users/{uid}` using create-vs-update diff maps that satisfy `isValidUserAccount`
     * and `incoming().createdAt == existing().createdAt` in `firestore.rules`.
     */
    suspend fun upsertUserRoot(
        uid: String,
        email: String?,
        displayName: String?,
        authProvider: String = "password",
        photoUrl: String? = null,
        lastProfileId: String? = "default",
        cloudSyncEnabled: Boolean = true,
        migrationVersion: Int? = null
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val docRef = firestore.collection("users").document(safeUid)
        val serverTs = FieldValue.serverTimestamp()
        val snap = runCatching { docRef.get().await() }.getOrNull()
        if (snap != null && snap.exists()) {
            val updateMap = FirestoreSchemaMapper.buildUserAccountUpdateMap(
                displayName = displayName,
                photoUrl = photoUrl,
                lastProfileId = lastProfileId,
                cloudSyncEnabled = cloudSyncEnabled,
                migrationVersion = migrationVersion,
                serverTimestampSentinel = serverTs
            )
            docRef.update(updateMap).await()
        } else {
            val createMap = FirestoreSchemaMapper.buildUserAccountCreateMap(
                uid = safeUid,
                displayName = displayName.orEmpty(),
                email = email.orEmpty(),
                authProvider = authProvider,
                photoUrl = photoUrl,
                lastProfileId = lastProfileId,
                cloudSyncEnabled = cloudSyncEnabled,
                migrationVersion = migrationVersion ?: 1,
                serverTimestampSentinel = serverTs
            )
            docRef.set(createMap).await()
        }
    }

    /**
     * Ensures both `/users/{uid}` and `/users/{uid}/profiles/{profileId}` exist before
     * any profile-scoped subcollection write is attempted (`userExists` & `profileExists` rules).
     */
    suspend fun ensureBootstrapDocs(
        uid: String,
        email: String?,
        displayName: String?,
        authProvider: String,
        photoUrl: String? = null,
        activeProfile: UserProfile,
        settings: AppSettings
    ) {
        upsertUserRoot(
            uid = uid,
            email = email,
            displayName = displayName,
            authProvider = authProvider,
            photoUrl = photoUrl,
            lastProfileId = activeProfile.id,
            cloudSyncEnabled = settings.cloudSyncEnabled
        )
        upsertProfile(uid, activeProfile, isDefault = activeProfile.id == "default", settings = settings)
    }

    suspend fun registerDevice(uid: String, deviceId: String, appVersion: String = "1.0.0") {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeDeviceId = SyncHelpers.sanitizeDocId(deviceId)
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }
        val ua = "NOIR-Android/${Build.VERSION.RELEASE} (${Build.MODEL})"
        val docRef = firestore.collection("users").document(safeUid)
            .collection("devices").document(safeDeviceId)
        val serverTs = FieldValue.serverTimestamp()
        val existing = runCatching { docRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            docRef.update(
                FirestoreSchemaMapper.buildDeviceUpdateMap(
                    deviceName = deviceName,
                    userAgent = ua,
                    appVersion = appVersion,
                    serverTimestampSentinel = serverTs
                )
            ).await()
        } else {
            val (_, map) = FirestoreSchemaMapper.buildDeviceCreateMap(
                uid = safeUid,
                deviceId = safeDeviceId,
                deviceName = deviceName,
                userAgent = ua,
                appVersion = appVersion,
                platform = "android",
                serverTimestampSentinel = serverTs
            )
            docRef.set(map).await()
        }
    }

    suspend fun fetchDevices(uid: String): List<DeviceRecord> {
        val firestore = db ?: return emptyList()
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val snap = firestore.collection("users").document(safeUid)
            .collection("devices")
            .whereEqualTo("uid", safeUid)
            .limit(20)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            runCatching {
                if (doc.getBoolean("revoked") == true) return@mapNotNull null
                val tsMs = doc.getTimestamp("lastActiveAt")?.toDate()?.time
                    ?: doc.getLong("lastActiveEpochMs") ?: 0L
                DeviceRecord(
                    deviceId = doc.getString("deviceId") ?: doc.id,
                    deviceName = doc.getString("name") ?: doc.getString("deviceName") ?: "Android Device",
                    platform = doc.getString("platform") ?: "android",
                    appVersion = doc.getString("appVersion") ?: "1.0.0",
                    lastActiveEpochMs = tsMs,
                    osVersion = doc.getString("userAgent").orEmpty()
                )
            }.getOrNull()
        }.sortedByDescending { it.lastActiveEpochMs }
    }

    suspend fun removeDevice(uid: String, deviceId: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        firestore.collection("users").document(safeUid)
            .collection("devices").document(SyncHelpers.sanitizeDocId(deviceId))
            .delete()
            .await()
    }

    suspend fun upsertProfile(
        uid: String,
        profile: UserProfile,
        isDefault: Boolean = profile.id == "default",
        settings: AppSettings = AppSettings()
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profile.id)
        val docRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
        val serverTs = FieldValue.serverTimestamp()
        val existing = runCatching { docRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            docRef.update(
                FirestoreSchemaMapper.buildProfileUpdateMap(
                    profile = profile,
                    isDefault = isDefault,
                    settings = settings,
                    serverTimestampSentinel = serverTs
                )
            ).await()
        } else {
            val (_, map) = FirestoreSchemaMapper.buildProfileCreateMap(
                uid = safeUid,
                profile = profile,
                isDefault = isDefault,
                settings = settings,
                serverTimestampSentinel = serverTs
            )
            docRef.set(map).await()
        }
    }

    suspend fun fetchProfiles(uid: String): List<UserProfile> {
        val firestore = db ?: return emptyList()
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val snap = firestore.collection("users").document(safeUid)
            .collection("profiles")
            .whereEqualTo("uid", safeUid)
            .limit(10)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            runCatching {
                val createdMs = doc.getTimestamp("createdAt")?.toDate()?.time
                    ?: doc.getLong("createdAtEpochMs") ?: 0L
                val updatedMs = doc.getTimestamp("updatedAt")?.toDate()?.time
                    ?: doc.getLong("updatedAtEpochMs") ?: 0L
                UserProfile(
                    id = doc.getString("profileId") ?: doc.getString("id") ?: doc.id,
                    name = doc.getString("name") ?: "Profile",
                    avatarColorHex = doc.getString("avatarColorHex") ?: "#FF334B",
                    avatarInitials = doc.getString("avatarGlyph") ?: doc.getString("avatarInitials") ?: "N",
                    isKids = doc.getBoolean("isKids") ?: false,
                    preferredLanguage = doc.getString("preferredAudioLanguage")
                        ?: doc.getString("preferredLanguage") ?: "Tamil",
                    pinHash = doc.getString("pinHash"),
                    createdAtEpochMs = createdMs,
                    updatedAtEpochMs = updatedMs
                )
            }.getOrNull()
        }.sortedByDescending { it.id == "default" }
    }

    suspend fun pushWatchProgress(
        uid: String,
        profileId: String,
        progress: WatchProgress,
        deviceId: String = progress.updatedByDeviceId
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val profileRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
        val serverTs = FieldValue.serverTimestamp()

        // 1. Update watchHistory (uses isValidMediaListItem)
        val (historyDocId, historyCreate) = FirestoreSchemaMapper.buildWatchHistoryFromProgressCreateMap(
            uid = safeUid,
            profileId = safeProfileId,
            progress = progress,
            serverTimestampSentinel = serverTs
        )
        val historyRef = profileRef.collection("watchHistory").document(historyDocId)
        upsertCreateOrUpdate(
            docRef = historyRef,
            createMap = historyCreate,
            updateMap = FirestoreSchemaMapper.buildWatchHistoryFromProgressUpdateMap(progress, serverTs)
        )

        // 2. Update or remove continueWatching
        val (cwDocId, cwCreate) = FirestoreSchemaMapper.buildContinueWatchingCreateMap(
            uid = safeUid,
            profileId = safeProfileId,
            progress = progress,
            deviceId = deviceId,
            serverTimestampSentinel = serverTs
        )
        val cwRef = profileRef.collection("continueWatching").document(cwDocId)
        if (progress.completed) {
            runCatching { cwRef.delete().await() }
        } else {
            upsertCreateOrUpdate(
                docRef = cwRef,
                createMap = cwCreate,
                updateMap = FirestoreSchemaMapper.buildContinueWatchingUpdateMap(progress, deviceId, serverTs)
            )
        }
    }

    suspend fun pushLibraryItem(uid: String, profileId: String, bucket: String, item: MediaItem) {
        val firestore = db ?: return
        val safeBucket = if (bucket in setOf("favorites", "watchlist", "watchHistory")) bucket else return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val serverTs = FieldValue.serverTimestamp()
        val (docId, createMap) = FirestoreSchemaMapper.buildMediaListCreateMap(
            uid = safeUid,
            profileId = safeProfileId,
            item = item,
            isCompleted = false,
            serverTimestampSentinel = serverTs
        )
        val docRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection(safeBucket).document(docId)
        upsertCreateOrUpdate(
            docRef = docRef,
            createMap = createMap,
            updateMap = FirestoreSchemaMapper.buildMediaListUpdateMap(item, false, serverTs)
        )
    }

    suspend fun deleteLibraryItem(uid: String, profileId: String, bucket: String, mediaId: String) {
        val firestore = db ?: return
        val safeBucket = if (bucket in setOf("favorites", "watchlist", "watchHistory", "continueWatching")) bucket else return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection(safeBucket).document(SyncHelpers.sanitizeDocId(mediaId))
            .delete()
            .await()
    }

    suspend fun pushSearchQuery(uid: String, profileId: String, queryText: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val serverTs = FieldValue.serverTimestamp()
        val (searchId, createMap) = FirestoreSchemaMapper.buildSearchHistoryCreateMap(
            uid = safeUid,
            profileId = safeProfileId,
            queryText = queryText,
            serverTimestampSentinel = serverTs
        )
        val docRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("searchHistory").document(searchId)
        upsertCreateOrUpdate(
            docRef = docRef,
            createMap = createMap,
            updateMap = FirestoreSchemaMapper.buildSearchHistoryUpdateMap(queryText, serverTs)
        )
    }

    suspend fun pushAudioMapping(
        uid: String,
        profileId: String,
        config: AudioSyncConfig,
        source1ProviderId: String = "primary",
        source2ProviderId: String = "external",
        seasonNumber: Int? = null,
        episodeNumber: Int? = null
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val serverTs = FieldValue.serverTimestamp()
        val (mappingId, createMap) = FirestoreSchemaMapper.buildAudioMappingCreateMap(
            uid = safeUid,
            profileId = safeProfileId,
            config = config,
            source1ProviderId = source1ProviderId,
            source2ProviderId = source2ProviderId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            serverTimestampSentinel = serverTs
        )
        val docRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("audioMappings").document(mappingId)
        upsertCreateOrUpdate(
            docRef = docRef,
            createMap = createMap,
            updateMap = FirestoreSchemaMapper.buildAudioMappingUpdateMap(config, serverTs)
        )
    }

    suspend fun pushSettings(uid: String, profileId: String, settings: AppSettings) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val serverTs = FieldValue.serverTimestamp()
        val createMap = FirestoreSchemaMapper.buildProfilePreferencesMap(
            uid = safeUid,
            profileId = safeProfileId,
            settings = settings,
            serverTimestampSentinel = serverTs
        )
        val docRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("settings").document("preferences")
        val existing = runCatching { docRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            // Update allowlist excludes immutable `uid` & `profileId`
            val updateMap = createMap.filterKeys { it != "uid" && it != "profileId" }
            docRef.update(updateMap).await()
        } else {
            docRef.set(createMap).await()
        }
    }

    suspend fun pushExtension(uid: String, ext: ExtensionItem) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val serverTs = FieldValue.serverTimestamp()
        val (addonId, createMap) = FirestoreSchemaMapper.buildCloudAddonCreateMap(safeUid, ext, serverTs) ?: return
        val updateMap = FirestoreSchemaMapper.buildCloudAddonUpdateMap(ext, serverTs) ?: return
        val docRef = firestore.collection("users").document(safeUid)
            .collection("addons").document(addonId)
        upsertCreateOrUpdate(docRef = docRef, createMap = createMap, updateMap = updateMap)
    }

    suspend fun deleteExtension(uid: String, extId: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        firestore.collection("users").document(safeUid)
            .collection("addons").document(SyncHelpers.sanitizeDocId(extId))
            .delete()
            .await()
    }

    suspend fun createChunkedBackup(
        uid: String,
        label: String,
        entries: List<Map<String, Any?>>,
        deviceId: String = "android_device"
    ): String? {
        val firestore = db ?: return null
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val backupId = "bk_${System.currentTimeMillis()}"
        val sanitizedEntries = entries.map { SyncHelpers.stripSensitiveStreamFields(it) }
        val chunks = SyncHelpers.chunkItems(sanitizedEntries, chunkSize = 50)
        val categories = sanitizedEntries.mapNotNull { it["bucket"]?.toString() }.distinct().ifEmpty { listOf("library") }
        val serverTs = FieldValue.serverTimestamp()

        val backupRef = firestore.collection("users").document(safeUid)
            .collection("backups").document(backupId)

        backupRef.set(
            FirestoreSchemaMapper.buildBackupMetadataMap(
                uid = safeUid,
                backupId = backupId,
                label = label,
                categories = categories,
                chunkCount = chunks.size,
                totalItems = sanitizedEntries.size,
                deviceId = deviceId,
                serverTimestampSentinel = serverTs
            )
        ).await()

        chunks.forEachIndexed { idx, chunk ->
            val chunkId = "chunk_$idx"
            backupRef.collection("chunks").document(chunkId)
                .set(
                    FirestoreSchemaMapper.buildBackupChunkMap(
                        uid = safeUid,
                        backupId = backupId,
                        chunkId = chunkId,
                        category = "mixed",
                        index = idx,
                        items = chunk,
                        serverTimestampSentinel = serverTs
                    )
                ).await()
        }
        return backupId
    }

    suspend fun fetchAppConfig(): AppRemoteConfig {
        val firestore = db ?: return AppRemoteConfig()
        return runCatching {
            val general = firestore.collection("appConfig").document("general").get().await()
            val maintenance = firestore.collection("appConfig").document("maintenance").get().await()
            val version = firestore.collection("appConfig").document("version").get().await()
            AppRemoteConfig(
                maintenanceMode = maintenance.getBoolean("maintenanceEnabled") ?: false,
                maintenanceMessage = maintenance.getString("maintenanceMessage").orEmpty(),
                minSupportedVersion = version.getString("minimumAppVersion") ?: "1.0.0",
                latestVersion = version.getString("latestAppVersion") ?: "1.0.0",
                forceUpdate = version.getBoolean("forceUpdateEnabled") ?: false,
                featureCloudSync = general.getBoolean("cloudSyncEnabled") ?: true,
                featureCrossSourceAudio = general.getBoolean("externalAudioEnabled") ?: true,
                featureLiveTv = general.getBoolean("liveTvEnabled") ?: true
            )
        }.getOrDefault(AppRemoteConfig())
    }

    suspend fun pullAllUserData(uid: String, profileId: String): CloudPullSnapshot? {
        val firestore = db ?: return null
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val userRef = firestore.collection("users").document(safeUid)
        val profileRef = userRef.collection("profiles").document(safeProfileId)

        val profiles = runCatching { fetchProfiles(safeUid) }.getOrDefault(emptyList())
        val devices = runCatching { fetchDevices(safeUid) }.getOrDefault(emptyList())

        val cwDocs = runCatching {
            profileRef.collection("continueWatching")
                .whereEqualTo("uid", safeUid)
                .limit(30)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val continueWatching = cwDocs.mapNotNull { parseContinueWatchingDoc(it) }

        val historyDocs = runCatching {
            profileRef.collection("watchHistory")
                .whereEqualTo("uid", safeUid)
                .limit(50)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val watchHistory = historyDocs.mapNotNull { parseHistoryMediaDoc(it) }

        val watchlistDocs = runCatching {
            profileRef.collection("watchlist")
                .whereEqualTo("uid", safeUid)
                .limit(100)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val watchlist = watchlistDocs.mapNotNull { parseLibraryMediaDoc(it) }

        val favDocs = runCatching {
            profileRef.collection("favorites")
                .whereEqualTo("uid", safeUid)
                .limit(100)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val favorites = favDocs.mapNotNull { parseLibraryMediaDoc(it) }

        val searchDocs = runCatching {
            profileRef.collection("searchHistory")
                .whereEqualTo("uid", safeUid)
                .limit(20)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val searchHistory = searchDocs
            .sortedByDescending { it.getTimestamp("updatedAt")?.toDate()?.time ?: 0L }
            .mapNotNull { it.getString("query")?.takeIf(String::isNotBlank) }

        val audioDocs = runCatching {
            profileRef.collection("audioMappings")
                .whereEqualTo("uid", safeUid)
                .limit(50)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val audioMappings = audioDocs.mapNotNull { doc ->
            runCatching {
                @Suppress("UNCHECKED_CAST")
                val rawAnchors = doc.get("anchors") as? List<Map<String, Any?>> ?: emptyList()
                val anchors = rawAnchors.mapIndexed { idx, m ->
                    SyncAnchorPoint(
                        id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: "anchor_$idx",
                        label = m["label"]?.toString().orEmpty(),
                        videoPositionMs = (m["videoPositionMs"] as? Number)?.toLong() ?: 0L,
                        audioPositionMs = (m["audioPositionMs"] as? Number)?.toLong() ?: 0L,
                        createdAtEpochMs = (m["createdAtEpochMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                }
                AudioSyncConfig(
                    mediaId = doc.getString("contentId") ?: doc.id,
                    audioOffsetMs = doc.getLong("audioOffsetMs") ?: 0L,
                    playbackSpeedRatio = 1.0f,
                    languageLabel = doc.getString("selectedAudioLanguage") ?: "Tamil",
                    anchors = anchors,
                    updatedAtEpochMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                )
            }.getOrNull()
        }

        val addonDocs = runCatching {
            userRef.collection("addons")
                .whereEqualTo("uid", safeUid)
                .limit(50)
                .get()
                .await()
        }.getOrNull()?.documents.orEmpty()
        val addons = addonDocs.mapNotNull { doc ->
            runCatching {
                val manifest = doc.getString("manifestUrl") ?: return@mapNotNull null
                ExtensionItem(
                    id = doc.getString("id") ?: doc.id,
                    name = doc.getString("name") ?: "Addon",
                    kind = SyncHelpers.fromBlueprintAddonType(doc.getString("type")),
                    manifestUrl = manifest,
                    version = doc.getString("version") ?: "1.0.0",
                    description = doc.getString("description").orEmpty(),
                    iconUrl = doc.getString("logoUrl"),
                    enabled = doc.getBoolean("enabled") ?: true,
                    isBuiltIn = doc.getBoolean("isDefault") ?: false,
                    priority = doc.getLong("priority")?.toInt() ?: 50
                )
            }.getOrNull()
        }

        val prefsPatch = runCatching {
            val prefDoc = profileRef.collection("settings").document("preferences").get().await()
            if (!prefDoc.exists()) null
            else {
                @Suppress("UNCHECKED_CAST")
                val rawSyncCats = (prefDoc.get("syncCategories") as? Map<String, Any?>)
                    ?.mapValues { it.value == true }
                    .orEmpty()
                CloudProfilePreferencesPatch(
                    preferredAudioLanguage = prefDoc.getString("preferredAudioLanguage"),
                    secondaryAudioLanguage = prefDoc.getString("secondaryAudioLanguage"),
                    preferredSubtitleLanguage = prefDoc.getString("preferredSubtitleLanguage"),
                    preferredResolution = prefDoc.getString("preferredResolution"),
                    aspectRatioRaw = prefDoc.getString("aspectRatioMode"),
                    accentColorHex = prefDoc.getString("accentColorHex"),
                    autoNextEpisode = prefDoc.getBoolean("autoNextEpisode"),
                    autoStreamSelection = prefDoc.getBoolean("autoStreamSelection"),
                    seekDurationSeconds = prefDoc.getLong("seekDurationSeconds")?.toInt(),
                    subtitleFontSizeSp = prefDoc.getLong("subtitleFontSizeSp")?.toFloat(),
                    subtitleColorHex = prefDoc.getString("subtitleColorHex"),
                    subtitleBgOpacity = prefDoc.getDouble("subtitleBgOpacity")?.toFloat(),
                    syncCategories = rawSyncCats
                )
            }
        }.getOrNull()

        return CloudPullSnapshot(
            profiles = profiles,
            continueWatching = continueWatching,
            watchHistory = watchHistory,
            favorites = favorites,
            watchlist = watchlist,
            searchHistory = searchHistory,
            audioMappings = audioMappings,
            addons = addons,
            devices = devices,
            preferencesPatch = prefsPatch
        )
    }

    /**
     * Actively probes the configured Firestore database against the server (`Source.SERVER`)
     * so Cloud Sync diagnostics reflect live reachability rather than stale local cache.
     */
    suspend fun testDatabaseConnection(uid: String?): FirestoreConnectionTestResult {
        val targetDb = currentDatabaseId
        val firestore = db ?: return FirestoreConnectionTestResult(
            reachable = false,
            databaseId = targetDb,
            latencyMs = 0L,
            message = "Firebase is not configured. Place android/app/google-services.json first."
        )
        val start = System.currentTimeMillis()
        val result = withTimeoutOrNull(8_000L) {
            runCatching {
                val safeUid = uid?.let { SyncHelpers.sanitizeDocId(it) }
                if (safeUid != null) {
                    firestore.collection("users").document(safeUid).get(Source.SERVER).await()
                } else {
                    firestore.collection("appConfig").document("general").get(Source.SERVER).await()
                }
            }
        }
        val elapsed = System.currentTimeMillis() - start
        if (result == null) {
            return FirestoreConnectionTestResult(
                reachable = false,
                databaseId = targetDb,
                latencyMs = elapsed,
                message = "Timed out reaching Firestore ($targetDb). Check internet or emulator host."
            )
        }
        return result.fold(
            onSuccess = {
                FirestoreConnectionTestResult(
                    reachable = true,
                    databaseId = targetDb,
                    latencyMs = elapsed,
                    message = "Connected to Firestore ($targetDb) in ${elapsed}ms"
                )
            },
            onFailure = { err ->
                val msg = err.message.orEmpty()
                val ffe = err as? FirebaseFirestoreException
                val friendly = when {
                    msg.contains("NOT_FOUND", true) || msg.contains("database", true) && msg.contains("does not exist", true) ->
                        "Database \"$targetDb\" not found. Verify database ID in Settings or firebase.json."
                    ffe?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        msg.contains("PERMISSION_DENIED", true) ->
                        "Permission denied by firestore.rules. Verify your email or deploy firestore.rules to \"$targetDb\"."
                    ffe?.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                        msg.contains("UNAVAILABLE", true) ->
                        "Firestore unavailable offline (${if (emulatorEnabled) "check emulator $emulatorHost:$emulatorPort" else "check internet"})."
                    else -> msg.ifBlank { "Firestore connection failed." }
                }
                NoirLogger.w("NOIR_FIREBASE", "DB test failed for $targetDb: $friendly")
                FirestoreConnectionTestResult(
                    reachable = false,
                    databaseId = targetDb,
                    latencyMs = elapsed,
                    message = friendly,
                    isPermissionIssue = ffe?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                )
            }
        )
    }

    fun listenContinueWatching(
        uid: String,
        profileId: String,
        onUpdate: (List<WatchProgress>) -> Unit
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val reg = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("continueWatching")
            .whereEqualTo("uid", safeUid)
            .limit(30)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents
                    .mapNotNull { parseContinueWatchingDoc(it) }
                    .sortedByDescending { it.lastWatchedEpochMs }
                onUpdate(list)
            }
        activeListeners.add(reg)
    }

    suspend fun deleteAllUserData(uid: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        runCatching {
            val userRef = firestore.collection("users").document(safeUid)
            val profiles = userRef.collection("profiles").whereEqualTo("uid", safeUid).get().await()
            profiles.documents.forEach { profDoc ->
                val pRef = profDoc.reference
                listOf("continueWatching", "watchHistory", "favorites", "watchlist", "searchHistory", "audioMappings").forEach { col ->
                    runCatching {
                        pRef.collection(col).whereEqualTo("uid", safeUid).get().await().documents.forEach {
                            it.reference.delete().await()
                        }
                    }
                }
                runCatching { pRef.collection("settings").document("preferences").delete().await() }
                runCatching { pRef.delete().await() }
            }
            val addons = userRef.collection("addons").whereEqualTo("uid", safeUid).get().await()
            addons.documents.forEach { it.reference.delete().await() }
            val devices = userRef.collection("devices").whereEqualTo("uid", safeUid).get().await()
            devices.documents.forEach { it.reference.delete().await() }
            val backups = userRef.collection("backups").whereEqualTo("uid", safeUid).get().await()
            backups.documents.forEach { bkDoc ->
                runCatching {
                    bkDoc.reference.collection("chunks").whereEqualTo("uid", safeUid).get().await().documents.forEach {
                        it.reference.delete().await()
                    }
                }
                runCatching { bkDoc.reference.delete().await() }
            }
            userRef.delete().await()
        }
    }

    private suspend fun upsertCreateOrUpdate(
        docRef: DocumentReference,
        createMap: Map<String, Any>,
        updateMap: Map<String, Any>
    ) {
        val existing = runCatching { docRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            docRef.update(updateMap).await()
        } else {
            docRef.set(createMap, SetOptions.merge()).await()
        }
    }

    private fun parseContinueWatchingDoc(doc: com.google.firebase.firestore.DocumentSnapshot): WatchProgress? {
        return runCatching {
            val lastWatchedMs = doc.getTimestamp("lastWatchedAt")?.toDate()?.time
                ?: doc.getLong("lastWatchedEpochMs") ?: 0L
            WatchProgress(
                mediaId = doc.getString("mediaId") ?: doc.id,
                title = doc.getString("title").orEmpty(),
                type = SyncHelpers.fromBlueprintMediaType(doc.getString("mediaType") ?: doc.getString("type")),
                posterUrl = doc.getString("posterUrl"),
                backdropUrl = doc.getString("backdropUrl"),
                season = (doc.getLong("seasonNumber") ?: doc.getLong("season"))?.toInt(),
                episode = (doc.getLong("episodeNumber") ?: doc.getLong("episode"))?.toInt(),
                episodeTitle = doc.getString("episodeTitle"),
                positionMs = doc.getLong("playbackPositionMs") ?: doc.getLong("positionMs") ?: 0L,
                durationMs = doc.getLong("durationMs") ?: 0L,
                percentage = doc.getDouble("progressPercentage") ?: doc.getDouble("percentage") ?: 0.0,
                completed = doc.getBoolean("isCompleted") ?: doc.getBoolean("completed") ?: false,
                lastWatchedEpochMs = lastWatchedMs,
                updatedByDeviceId = doc.getString("deviceId") ?: doc.getString("updatedByDeviceId").orEmpty()
            )
        }.getOrNull()
    }

    private fun parseLibraryMediaDoc(doc: com.google.firebase.firestore.DocumentSnapshot): MediaItem? {
        return runCatching {
            val mediaId = doc.getString("mediaId") ?: doc.id
            val title = doc.getString("title")?.takeIf(String::isNotBlank) ?: return@runCatching null
            MediaItem(
                id = mediaId,
                title = title,
                type = SyncHelpers.fromBlueprintMediaType(doc.getString("mediaType")),
                posterUrl = doc.getString("posterUrl"),
                backdropUrl = doc.getString("backdropUrl"),
                year = doc.getLong("year")?.toInt(),
                imdbId = doc.getString("imdbId"),
                tmdbId = doc.getString("tmdbId")?.toIntOrNull()
            )
        }.getOrNull()
    }

    private fun parseHistoryMediaDoc(doc: com.google.firebase.firestore.DocumentSnapshot): WatchProgress? {
        return runCatching {
            val mediaId = doc.getString("mediaId") ?: doc.id
            val title = doc.getString("title")?.takeIf(String::isNotBlank) ?: return@runCatching null
            val updatedMs = doc.getTimestamp("updatedAt")?.toDate()?.time
                ?: doc.getTimestamp("addedAt")?.toDate()?.time ?: 0L
            val completed = doc.getBoolean("isCompleted") ?: true
            WatchProgress(
                mediaId = mediaId,
                title = title,
                type = SyncHelpers.fromBlueprintMediaType(doc.getString("mediaType")),
                posterUrl = doc.getString("posterUrl"),
                backdropUrl = doc.getString("backdropUrl"),
                positionMs = if (completed) 1_000L else 0L,
                durationMs = 1_000L,
                percentage = if (completed) 100.0 else 0.0,
                completed = completed,
                lastWatchedEpochMs = updatedMs
            )
        }.getOrNull()
    }
}
