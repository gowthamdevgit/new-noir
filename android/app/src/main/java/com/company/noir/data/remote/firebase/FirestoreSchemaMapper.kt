package com.company.noir.data.remote.firebase

import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.HistoryKeyBuilder
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress

/**
 * Pure Kotlin schema mapper ensuring every Firestore payload strictly satisfies
 * `firestore.rules` and `firebase-blueprint.json` field names, enums, ranges,
 * and allowlists (`hasAll` / `hasOnly`).
 *
 * Timestamp placeholders can be replaced with `FieldValue.serverTimestamp()` by `CloudSyncService`.
 */
object FirestoreSchemaMapper {

    fun buildUserAccountCreateMap(
        uid: String,
        displayName: String,
        email: String,
        authProvider: String,
        photoUrl: String?,
        lastProfileId: String?,
        cloudSyncEnabled: Boolean,
        migrationVersion: Int,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val safeUid = SyncHelpers.sanitizeDocId(uid)
        val safeName = displayName.trim().take(80).ifBlank { email.substringBefore('@').take(80).ifBlank { "NOIR User" } }
        val safeEmail = email.trim().take(254).ifBlank { "$safeUid@noir.local" }
        val safeProvider = if (authProvider == "google.com") "google.com" else "password"
        return buildMap {
            put("uid", safeUid)
            put("displayName", safeName)
            put("email", safeEmail)
            put("authProvider", safeProvider)
            SyncHelpers.sanitizeHttpUrlOrNull(photoUrl, 512)?.let { put("photoUrl", it) }
            lastProfileId?.let { SyncHelpers.sanitizeDocId(it) }?.let { put("lastProfileId", it) }
            put("cloudSyncEnabled", cloudSyncEnabled)
            put("migrationVersion", migrationVersion.coerceIn(0, 1000))
            put("createdAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
            put("lastLoginAt", serverTimestampSentinel)
        }
    }

    fun buildUserAccountUpdateMap(
        displayName: String?,
        photoUrl: String?,
        lastProfileId: String?,
        cloudSyncEnabled: Boolean?,
        migrationVersion: Int?,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        return buildMap {
            displayName?.trim()?.take(80)?.takeIf { it.isNotBlank() }?.let { put("displayName", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(photoUrl, 512)?.let { put("photoUrl", it) }
            lastProfileId?.let { SyncHelpers.sanitizeDocId(it) }?.let { put("lastProfileId", it) }
            cloudSyncEnabled?.let { put("cloudSyncEnabled", it) }
            migrationVersion?.let { put("migrationVersion", it.coerceIn(0, 1000)) }
            put("lastLoginAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
    }

    fun buildProfileCreateMap(
        uid: String,
        profile: UserProfile,
        isDefault: Boolean,
        settings: AppSettings,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profile.id)
        val safeName = profile.name.trim().take(40).ifBlank { "Member" }
        val safeGlyph = profile.avatarInitials.trim().take(4).ifBlank { safeName.take(1).uppercase() }
        val prefAudio = profile.preferredLanguage.trim().take(12).let { if (it.length < 2) settings.preferredAudioLanguage.trim().take(12).let { s -> if (s.length < 2) "Tamil" else s } else it }
        val secAudio = settings.secondaryAudioLanguage.trim().take(12).ifBlank { "English" }
        val prefSub = settings.preferredSubtitleLanguage.trim().take(12).let { if (it.length < 2) "English" else it }
        val map = buildMap<String, Any> {
            put("profileId", safeProfileId)
            put("uid", uid)
            put("name", safeName)
            put("avatarColorHex", SyncHelpers.sanitizeHexColorOrDefault(profile.avatarColorHex))
            put("avatarGlyph", safeGlyph)
            put("isKids", profile.isKids)
            put("isDefault", isDefault || safeProfileId == "default")
            profile.pinHash?.takeIf { it.isNotBlank() && it.length <= 128 }?.let { put("pinHash", it) }
            put("preferredAudioLanguage", prefAudio)
            put("secondaryAudioLanguage", secAudio)
            put("preferredSubtitleLanguage", prefSub)
            put("playbackSpeed", 1.0)
            put("aspectRatioMode", SyncHelpers.toBlueprintAspectRatio(settings.defaultAspectRatio))
            put("autoNextEpisode", settings.autoPlayNextEpisode)
            put("createdAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
        return safeProfileId to map
    }

    fun buildProfileUpdateMap(
        profile: UserProfile,
        isDefault: Boolean,
        settings: AppSettings,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profile.id)
        val safeName = profile.name.trim().take(40).ifBlank { "Member" }
        val safeGlyph = profile.avatarInitials.trim().take(4).ifBlank { safeName.take(1).uppercase() }
        val prefAudio = profile.preferredLanguage.trim().take(12).let { if (it.length < 2) "Tamil" else it }
        val secAudio = settings.secondaryAudioLanguage.trim().take(12).ifBlank { "English" }
        val prefSub = settings.preferredSubtitleLanguage.trim().take(12).let { if (it.length < 2) "English" else it }
        return buildMap {
            put("name", safeName)
            put("avatarColorHex", SyncHelpers.sanitizeHexColorOrDefault(profile.avatarColorHex))
            put("avatarGlyph", safeGlyph)
            put("isKids", profile.isKids)
            put("isDefault", isDefault || safeProfileId == "default")
            profile.pinHash?.takeIf { it.isNotBlank() && it.length <= 128 }?.let { put("pinHash", it) }
            put("preferredAudioLanguage", prefAudio)
            put("secondaryAudioLanguage", secAudio)
            put("preferredSubtitleLanguage", prefSub)
            put("aspectRatioMode", SyncHelpers.toBlueprintAspectRatio(settings.defaultAspectRatio))
            put("autoNextEpisode", settings.autoPlayNextEpisode)
            put("updatedAt", serverTimestampSentinel)
        }
    }

    fun buildContinueWatchingCreateMap(
        uid: String,
        profileId: String,
        progress: WatchProgress,
        deviceId: String,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val rawItemId = HistoryKeyBuilder.progressItemId(progress.mediaId, progress.season, progress.episode)
        val contentId = SyncHelpers.sanitizeDocId(rawItemId)
        val safeDuration = progress.durationMs.coerceIn(1L, 86_400_000L)
        val safePos = progress.positionMs.coerceIn(0L, 86_400_000L)
        val safePct = SyncHelpers.computeProgressPercentage(safePos, safeDuration).coerceIn(0.0, 100.0)
        val safeDevice = SyncHelpers.sanitizeDocId(deviceId.ifBlank { progress.updatedByDeviceId.ifBlank { "android_device" } })
        val safeSession = SyncHelpers.sanitizeDocId("sess_${progress.lastWatchedEpochMs.coerceAtLeast(1L)}")
        val map = buildMap<String, Any> {
            put("contentId", contentId)
            put("uid", uid)
            put("profileId", safeProfileId)
            put("mediaId", progress.mediaId.trim().take(128).ifBlank { contentId })
            put("title", progress.title.trim().take(200).ifBlank { "Untitled" })
            SyncHelpers.sanitizeHttpUrlOrNull(progress.posterUrl, 600)?.let { put("posterUrl", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(progress.backdropUrl, 600)?.let { put("backdropUrl", it) }
            put("mediaType", SyncHelpers.toBlueprintMediaType(progress.type))
            progress.season?.takeIf { it in 0..500 }?.let { put("seasonNumber", it) }
            progress.episode?.takeIf { it in 0..5000 }?.let { put("episodeNumber", it) }
            progress.episodeTitle?.trim()?.take(200)?.takeIf { it.isNotBlank() }?.let { put("episodeTitle", it) }
            put("playbackPositionMs", safePos)
            put("durationMs", safeDuration)
            put("progressPercentage", safePct)
            put("isCompleted", progress.completed)
            put("deviceId", safeDevice)
            put("playbackSessionId", safeSession)
            put("lastWatchedAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
        return contentId to map
    }

    fun buildContinueWatchingUpdateMap(
        progress: WatchProgress,
        deviceId: String,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val safeDuration = progress.durationMs.coerceIn(1L, 86_400_000L)
        val safePos = progress.positionMs.coerceIn(0L, 86_400_000L)
        val safePct = SyncHelpers.computeProgressPercentage(safePos, safeDuration).coerceIn(0.0, 100.0)
        val safeDevice = SyncHelpers.sanitizeDocId(deviceId.ifBlank { progress.updatedByDeviceId.ifBlank { "android_device" } })
        val safeSession = SyncHelpers.sanitizeDocId("sess_${progress.lastWatchedEpochMs.coerceAtLeast(1L)}")
        return buildMap {
            put("title", progress.title.trim().take(200).ifBlank { "Untitled" })
            SyncHelpers.sanitizeHttpUrlOrNull(progress.posterUrl, 600)?.let { put("posterUrl", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(progress.backdropUrl, 600)?.let { put("backdropUrl", it) }
            put("mediaType", SyncHelpers.toBlueprintMediaType(progress.type))
            progress.season?.takeIf { it in 0..500 }?.let { put("seasonNumber", it) }
            progress.episode?.takeIf { it in 0..5000 }?.let { put("episodeNumber", it) }
            progress.episodeTitle?.trim()?.take(200)?.takeIf { it.isNotBlank() }?.let { put("episodeTitle", it) }
            put("playbackPositionMs", safePos)
            put("durationMs", safeDuration)
            put("progressPercentage", safePct)
            put("isCompleted", progress.completed)
            put("deviceId", safeDevice)
            put("playbackSessionId", safeSession)
            put("lastWatchedAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
    }

    fun buildMediaListCreateMap(
        uid: String,
        profileId: String,
        item: MediaItem,
        isCompleted: Boolean = false,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val contentId = SyncHelpers.sanitizeDocId(item.id)
        val map = buildMap<String, Any> {
            put("contentId", contentId)
            put("uid", uid)
            put("profileId", safeProfileId)
            put("mediaId", item.id.trim().take(128).ifBlank { contentId })
            put("title", item.title.trim().take(200).ifBlank { "Untitled" })
            put("mediaType", SyncHelpers.toBlueprintMediaType(item.type))
            SyncHelpers.sanitizeHttpUrlOrNull(item.posterUrl, 600)?.let { put("posterUrl", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(item.backdropUrl, 600)?.let { put("backdropUrl", it) }
            item.year?.takeIf { it in 1880..2100 }?.let { put("year", it) }
            item.imdbId?.trim()?.take(32)?.takeIf { it.isNotBlank() }?.let { put("imdbId", it) }
            item.tmdbId?.toString()?.take(32)?.let { put("tmdbId", it) }
            put("isCompleted", isCompleted)
            put("addedAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
        return contentId to map
    }

    fun buildMediaListUpdateMap(
        item: MediaItem,
        isCompleted: Boolean = false,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        return buildMap {
            put("title", item.title.trim().take(200).ifBlank { "Untitled" })
            SyncHelpers.sanitizeHttpUrlOrNull(item.posterUrl, 600)?.let { put("posterUrl", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(item.backdropUrl, 600)?.let { put("backdropUrl", it) }
            item.year?.takeIf { it in 1880..2100 }?.let { put("year", it) }
            item.imdbId?.trim()?.take(32)?.takeIf { it.isNotBlank() }?.let { put("imdbId", it) }
            item.tmdbId?.toString()?.take(32)?.let { put("tmdbId", it) }
            put("isCompleted", isCompleted)
            put("updatedAt", serverTimestampSentinel)
        }
    }

    fun buildWatchHistoryFromProgressCreateMap(
        uid: String,
        profileId: String,
        progress: WatchProgress,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val contentId = SyncHelpers.sanitizeDocId(progress.mediaId)
        val map = buildMap<String, Any> {
            put("contentId", contentId)
            put("uid", uid)
            put("profileId", safeProfileId)
            put("mediaId", progress.mediaId.trim().take(128).ifBlank { contentId })
            put("title", progress.title.trim().take(200).ifBlank { "Untitled" })
            put("mediaType", SyncHelpers.toBlueprintMediaType(progress.type))
            SyncHelpers.sanitizeHttpUrlOrNull(progress.posterUrl, 600)?.let { put("posterUrl", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(progress.backdropUrl, 600)?.let { put("backdropUrl", it) }
            put("isCompleted", progress.completed)
            put("addedAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
        return contentId to map
    }

    fun buildWatchHistoryFromProgressUpdateMap(
        progress: WatchProgress,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        return buildMap {
            put("title", progress.title.trim().take(200).ifBlank { "Untitled" })
            SyncHelpers.sanitizeHttpUrlOrNull(progress.posterUrl, 600)?.let { put("posterUrl", it) }
            SyncHelpers.sanitizeHttpUrlOrNull(progress.backdropUrl, 600)?.let { put("backdropUrl", it) }
            put("isCompleted", progress.completed)
            put("updatedAt", serverTimestampSentinel)
        }
    }

    fun buildSearchHistoryCreateMap(
        uid: String,
        profileId: String,
        queryText: String,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val clean = queryText.trim().take(160)
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val searchId = SyncHelpers.sanitizeDocId(clean.lowercase())
        val map = mapOf<String, Any>(
            "searchId" to searchId,
            "uid" to uid,
            "profileId" to safeProfileId,
            "query" to clean.ifBlank { searchId },
            "createdAt" to serverTimestampSentinel,
            "updatedAt" to serverTimestampSentinel
        )
        return searchId to map
    }

    fun buildSearchHistoryUpdateMap(
        queryText: String,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        return mapOf(
            "query" to queryText.trim().take(160),
            "updatedAt" to serverTimestampSentinel
        )
    }

    private fun serializeAnchors(anchors: List<com.company.noir.core.SyncAnchorPoint>): List<Map<String, Any?>> {
        return anchors.take(25).map { anchor ->
            SyncHelpers.stripSensitiveStreamFields(
                mapOf(
                    "id" to SyncHelpers.sanitizeDocId(anchor.id),
                    "label" to anchor.label.take(120),
                    "videoPositionMs" to anchor.videoPositionMs,
                    "audioPositionMs" to anchor.audioPositionMs,
                    "createdAtEpochMs" to anchor.createdAtEpochMs
                )
            )
        }
    }

    fun buildAudioMappingCreateMap(
        uid: String,
        profileId: String,
        config: AudioSyncConfig,
        source1ProviderId: String = "primary",
        source2ProviderId: String = "external",
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val mappingId = SyncHelpers.sanitizeDocId(config.mediaId)
        val anchorMaps = serializeAnchors(config.anchors)
        val rawMap = buildMap<String, Any> {
            put("mappingId", mappingId)
            put("uid", uid)
            put("profileId", safeProfileId)
            put("contentId", config.mediaId.trim().take(128).ifBlank { mappingId })
            seasonNumber?.takeIf { it in 0..500 }?.let { put("seasonNumber", it) }
            episodeNumber?.takeIf { it in 0..5000 }?.let { put("episodeNumber", it) }
            put("source1ProviderId", source1ProviderId.trim().take(128).ifBlank { "primary" })
            put("source2ProviderId", source2ProviderId.trim().take(128).ifBlank { "external" })
            put("selectedAudioLanguage", config.languageLabel.trim().take(16).ifBlank { "ta" })
            put("audioOffsetMs", config.audioOffsetMs.coerceIn(-600_000L, 600_000L))
            put("manualDelayMs", config.audioOffsetMs.coerceIn(-600_000L, 600_000L))
            put("anchors", anchorMaps)
            put("createdAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
        @Suppress("UNCHECKED_CAST")
        return mappingId to (SyncHelpers.stripSensitiveStreamFields(rawMap) as Map<String, Any>)
    }

    fun buildAudioMappingUpdateMap(
        config: AudioSyncConfig,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val anchorMaps = serializeAnchors(config.anchors)
        val raw = mapOf<String, Any>(
            "selectedAudioLanguage" to config.languageLabel.trim().take(16).ifBlank { "ta" },
            "audioOffsetMs" to config.audioOffsetMs.coerceIn(-600_000L, 600_000L),
            "manualDelayMs" to config.audioOffsetMs.coerceIn(-600_000L, 600_000L),
            "anchors" to anchorMaps,
            "updatedAt" to serverTimestampSentinel
        )
        @Suppress("UNCHECKED_CAST")
        return SyncHelpers.stripSensitiveStreamFields(raw) as Map<String, Any>
    }

    fun buildProfilePreferencesMap(
        uid: String,
        profileId: String,
        settings: AppSettings,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId)
        val syncCategories = mapOf(
            "cloudSyncEnabled" to settings.cloudSyncEnabled,
            "syncOnWifiOnly" to settings.syncOnWifiOnly,
            "syncWatchHistory" to settings.syncWatchHistory,
            "syncContinueWatching" to settings.syncContinueWatching,
            "syncFavorites" to settings.syncFavorites,
            "syncWatchlist" to settings.syncWatchlist,
            "syncAddons" to settings.syncAddons,
            "syncSearchHistory" to settings.syncSearchHistory,
            "syncAudioMappings" to settings.syncAudioMappings,
            "syncSettings" to settings.syncSettings
        )
        return mapOf(
            "uid" to uid,
            "profileId" to safeProfileId,
            "preferredAudioLanguage" to settings.preferredAudioLanguage.trim().take(12).ifBlank { "Tamil" },
            "secondaryAudioLanguage" to settings.secondaryAudioLanguage.trim().take(12).ifBlank { "English" },
            "preferredSubtitleLanguage" to settings.preferredSubtitleLanguage.trim().take(12).ifBlank { "English" },
            "preferredResolution" to settings.defaultQuality.trim().take(24).ifBlank { "Auto" },
            "allow4k" to (settings.defaultQuality.equals("4K", true) || settings.defaultQuality.equals("Auto", true)),
            "aspectRatioMode" to SyncHelpers.toBlueprintAspectRatio(settings.defaultAspectRatio),
            "themeMode" to "amoled",
            "accentColorHex" to SyncHelpers.sanitizeHexColorOrDefault(settings.accentHex),
            "autoNextEpisode" to settings.autoPlayNextEpisode,
            "autoStreamSelection" to settings.autoSelectBestStream,
            "seekDurationSeconds" to settings.seekStepSeconds.coerceIn(5, 60),
            "subtitleFontSizeSp" to settings.subtitleStyle.fontSizeSp.toInt().coerceIn(12, 48),
            "subtitleColorHex" to SyncHelpers.sanitizeHexColorOrDefault(settings.subtitleStyle.textColorHex, "#FFFFFF"),
            "subtitleBgOpacity" to settings.subtitleStyle.backgroundOpacity.toDouble().coerceIn(0.0, 1.0),
            "syncCategories" to syncCategories,
            "updatedAt" to serverTimestampSentinel
        )
    }

    fun buildCloudAddonCreateMap(
        uid: String,
        ext: ExtensionItem,
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>>? {
        val safeUrl = SyncHelpers.sanitizeHttpUrlOrNull(ext.manifestUrl, 600) ?: return null
        val addonId = SyncHelpers.sanitizeDocId(ext.id)
        val map = buildMap<String, Any> {
            put("id", addonId)
            put("uid", uid)
            put("name", ext.name.trim().take(120).ifBlank { "Addon" })
            put("type", SyncHelpers.toBlueprintAddonType(ext.kind))
            put("manifestUrl", safeUrl)
            put("enabled", ext.enabled)
            put("priority", ext.priority.coerceIn(0, 100_000))
            put("version", ext.version.trim().take(32).ifBlank { "1.0.0" })
            put("description", ext.description.trim().take(400))
            SyncHelpers.sanitizeHttpUrlOrNull(ext.iconUrl, 512)?.let { put("logoUrl", it) }
            put("isDefault", ext.isBuiltIn)
            put("status", if (ext.enabled) "active" else "disabled")
            put("createdAt", serverTimestampSentinel)
            put("updatedAt", serverTimestampSentinel)
        }
        return addonId to map
    }

    fun buildCloudAddonUpdateMap(
        ext: ExtensionItem,
        serverTimestampSentinel: Any
    ): Map<String, Any>? {
        val safeUrl = SyncHelpers.sanitizeHttpUrlOrNull(ext.manifestUrl, 600) ?: return null
        return buildMap {
            put("name", ext.name.trim().take(120).ifBlank { "Addon" })
            put("type", SyncHelpers.toBlueprintAddonType(ext.kind))
            put("manifestUrl", safeUrl)
            put("enabled", ext.enabled)
            put("priority", ext.priority.coerceIn(0, 100_000))
            put("version", ext.version.trim().take(32).ifBlank { "1.0.0" })
            put("description", ext.description.trim().take(400))
            SyncHelpers.sanitizeHttpUrlOrNull(ext.iconUrl, 512)?.let { put("logoUrl", it) }
            put("isDefault", ext.isBuiltIn)
            put("status", if (ext.enabled) "active" else "disabled")
            put("updatedAt", serverTimestampSentinel)
        }
    }

    fun buildDeviceCreateMap(
        uid: String,
        deviceId: String,
        deviceName: String,
        userAgent: String,
        appVersion: String,
        platform: String = "android",
        serverTimestampSentinel: Any
    ): Pair<String, Map<String, Any>> {
        val safeDeviceId = SyncHelpers.sanitizeDocId(deviceId)
        val safePlatform = if (platform in setOf("web", "android", "android_tv", "ios", "desktop")) platform else "android"
        val map = mapOf<String, Any>(
            "deviceId" to safeDeviceId,
            "uid" to uid,
            "name" to deviceName.trim().take(100).ifBlank { "Android Device" },
            "platform" to safePlatform,
            "userAgent" to userAgent.trim().take(250),
            "appVersion" to appVersion.trim().take(32).ifBlank { "1.0.0" },
            "revoked" to false,
            "lastActiveAt" to serverTimestampSentinel,
            "createdAt" to serverTimestampSentinel,
            "updatedAt" to serverTimestampSentinel
        )
        return safeDeviceId to map
    }

    fun buildDeviceUpdateMap(
        deviceName: String,
        userAgent: String,
        appVersion: String,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        return mapOf(
            "name" to deviceName.trim().take(100).ifBlank { "Android Device" },
            "userAgent" to userAgent.trim().take(250),
            "appVersion" to appVersion.trim().take(32).ifBlank { "1.0.0" },
            "lastActiveAt" to serverTimestampSentinel,
            "updatedAt" to serverTimestampSentinel
        )
    }

    fun buildBackupMetadataMap(
        uid: String,
        backupId: String,
        label: String,
        categories: List<String>,
        chunkCount: Int,
        totalItems: Int,
        deviceId: String,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val safeCategories = categories.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct().take(12)
            .ifEmpty { listOf("library") }
        return mapOf(
            "backupId" to SyncHelpers.sanitizeDocId(backupId),
            "uid" to uid,
            "label" to label.trim().take(100).ifBlank { "Backup" },
            "schemaVersion" to 1,
            "categories" to safeCategories,
            "chunkCount" to chunkCount.coerceIn(0, 200),
            "totalItems" to totalItems.coerceIn(0, 10_000),
            "deviceId" to SyncHelpers.sanitizeDocId(deviceId),
            "createdAt" to serverTimestampSentinel,
            "updatedAt" to serverTimestampSentinel
        )
    }

    fun buildBackupChunkMap(
        uid: String,
        backupId: String,
        chunkId: String,
        category: String,
        index: Int,
        items: List<Map<String, Any?>>,
        serverTimestampSentinel: Any
    ): Map<String, Any> {
        val safeItems = items.take(50).map { SyncHelpers.stripSensitiveStreamFields(it) }
        return mapOf(
            "chunkId" to SyncHelpers.sanitizeDocId(chunkId),
            "uid" to uid,
            "backupId" to SyncHelpers.sanitizeDocId(backupId),
            "category" to category.trim().take(48).ifBlank { "library" },
            "index" to index.coerceIn(0, 200),
            "items" to safeItems,
            "createdAt" to serverTimestampSentinel
        )
    }
}
