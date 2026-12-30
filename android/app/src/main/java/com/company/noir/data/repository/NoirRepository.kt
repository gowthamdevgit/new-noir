package com.company.noir.data.repository

import android.content.Context
import com.company.noir.core.AnimeIdResolver
import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.BuiltinExtensions
import com.company.noir.core.HistoryKeyBuilder
import com.company.noir.core.NoirLogger
import com.company.noir.core.OttCatalogService
import com.company.noir.core.Ranking
import com.company.noir.core.StreamHealthChecker
import com.company.noir.core.SyncAnchorPoint
import com.company.noir.core.TorrentHealthChecker
import com.company.noir.data.local.AudioSyncConfigEntity
import com.company.noir.data.local.ExtensionEntity
import com.company.noir.data.local.LibraryItemEntity
import com.company.noir.data.local.LiveChannelEntity
import com.company.noir.data.local.LivePlaylistEntity
import com.company.noir.data.local.NoirDatabase
import com.company.noir.data.local.NoirPreferencesDataStore
import com.company.noir.data.local.SearchHistoryEntity
import com.company.noir.data.local.WatchProgressEntity
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.ExtensionConfigBackup
import com.company.noir.data.model.ExtensionInstallPreview
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.data.model.LiveTvPlaylist
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.ProviderFetchStatus
import com.company.noir.data.model.ProviderNotice
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.ApiClients
import com.company.noir.data.remote.NoirHttpClient
import com.company.noir.data.remote.TmdbClient
import com.company.noir.data.remote.firebase.AuthManager
import com.company.noir.data.remote.firebase.CloudSyncService
import com.company.noir.data.remote.firebase.RemoteConfigManager
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.player.AudioCacheManager
import com.company.noir.player.AudioExtractionEngine
import com.company.noir.player.ExternalAudioStorageManager
import com.company.noir.player.TorrentEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicLong

data class StreamFetchBatch(
    val streams: List<StreamSource>,
    val statuses: List<ProviderFetchStatus>,
    val resolvedMedia: MediaItem,
    val resolvedSeason: Int? = null,
    val resolvedEpisode: Int? = null,
    val rejectedCount: Int = 0,
    val animeMappingSummary: String? = null
)

class NoirRepository(
    context: Context,
    val db: NoirDatabase = NoirDatabase.getInstance(context),
    val prefs: NoirPreferencesDataStore = NoirPreferencesDataStore(context),
    val httpClient: NoirHttpClient = NoirHttpClient(),
    val api: ApiClients = ApiClients(httpClient),
    val tmdb: TmdbClient = TmdbClient(httpClient),
    val auth: AuthManager = AuthManager(context),
    val cloudSync: CloudSyncService = CloudSyncService(context),
    val remoteConfig: RemoteConfigManager = RemoteConfigManager(context)
) {
    val streamHealthChecker = StreamHealthChecker(
        probeDirect = { stream, allowLan -> httpClient.probeStreamDetailed(stream, allowLan) },
        probeTorrent = { stream, allowLan ->
            TorrentHealthChecker.checkTorrentHealth(stream, httpClient.probeOkHttp, allowLan)
        }
    )

    val ottService = OttCatalogService(tmdb = tmdb, api = api)
    val torrentEngine = TorrentEngine(context, httpClient.okHttp)
    val audioCacheManager = AudioCacheManager(context)
    val externalAudioStorage = ExternalAudioStorageManager(context, db.savedExternalAudioDao())
    val audioExtractionEngine = AudioExtractionEngine(
        context = context,
        cacheManager = audioCacheManager,
        externalTorrentUrlResolver = { stream ->
            // Only extract external audio over TorrentEngine when the primary session isn't already using P2P.
            if (torrentEngine.telemetry.value.playbackSessionId > 0L &&
                torrentEngine.telemetry.value.phase != com.company.noir.player.TorrentPrepPhase.IDLE
            ) {
                null
            } else {
                val res = torrentEngine.prepareAndStreamTorrent(
                    playbackSessionId = System.currentTimeMillis(),
                    stream = stream,
                    targetSeason = null,
                    targetEpisode = null,
                    allowLan = prefs.settingsFlow.first().allowLanHosts
                ) {}
                res.getOrNull()?.localHttpUrl
            }
        }
    )
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Monotonic guard incremented whenever Continue Watching is cleared so delayed
    // playback callbacks started before Clear All can never resurrect cleared entries.
    private val historyClearEpoch = AtomicLong(0L)
    @Volatile
    private var lastHistoryClearEpochMs: Long = 0L

    fun currentHistoryEpoch(): Long = historyClearEpoch.get()

    val settingsFlow: Flow<AppSettings> = prefs.settingsFlow
    val activeProfileIdFlow: Flow<String> = prefs.activeProfileIdFlow
    val profilesFlow: Flow<List<UserProfile>> = prefs.profilesFlow
    val personalServersFlow: Flow<List<PersonalServerConfig>> = prefs.personalServersFlow
    val lastCloudSyncFlow: Flow<Long> = prefs.lastCloudSyncFlow

    val extensionsFlow: Flow<List<ExtensionItem>> = db.extensionDao().observeAll().map { rows ->
        rows.mapNotNull { row ->
            runCatching { json.decodeFromString<ExtensionItem>(row.payloadJson) }.getOrNull()
        }
    }

    val liveChannelsFlow: Flow<List<LiveTvChannel>> = db.liveTvDao().observeChannels().map { rows ->
        rows.mapNotNull { row ->
            runCatching {
                json.decodeFromString<LiveTvChannel>(row.payloadJson).copy(isFavorite = row.isFavorite)
            }.getOrNull()
        }
    }

    val livePlaylistsFlow: Flow<List<LiveTvPlaylist>> = db.liveTvDao().observePlaylists().map { rows ->
        rows.map {
            LiveTvPlaylist(
                id = it.id,
                name = it.name,
                url = it.url,
                epgUrl = it.epgUrl,
                channelCount = it.channelCount,
                lastUpdatedEpochMs = it.lastUpdatedEpochMs,
                isBuiltIn = it.isBuiltIn,
                enabled = it.enabled
            )
        }
    }

    fun observeLibraryBucket(profileId: String, bucket: String): Flow<List<MediaItem>> {
        return db.libraryDao().observeBucket(profileId, bucket).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<MediaItem>(row.payloadJson) }.getOrNull()
            }
        }
    }

    fun observeContinueWatching(profileId: String): Flow<List<WatchProgress>> {
        return db.watchProgressDao().observeContinueWatching(profileId).map { rows ->
            rows
                .map { it.toModel() }
                .filter { it.type != MediaType.LIVE && !it.completed && it.durationMs > 0L && it.positionMs >= 0L }
                .distinctBy { it.uniqueKey }
        }
    }

    fun observeWatchHistory(profileId: String): Flow<List<WatchProgress>> {
        return db.watchProgressDao().observeAll(profileId).map { rows ->
            rows.map { it.toModel() }
        }
    }

    fun observeSearchHistory(profileId: String): Flow<List<String>> {
        return db.searchHistoryDao().observeRecent(profileId).map { rows ->
            rows.map { it.query }
        }
    }

    suspend fun ensureBuiltinExtensionsSeeded() {
        val current = db.extensionDao().getAll().mapNotNull {
            runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
        }
        val merged = BuiltinExtensions.mergeWithBuiltinExtensions(current)
        if (merged.size != current.size || current.isEmpty()) {
            db.extensionDao().upsertAll(merged.map { it.toEntity() })
        }

        val playlists = db.liveTvDao().getPlaylists()
        if (playlists.isEmpty()) {
            BuiltinExtensions.BUILTIN_M3U_PLAYLISTS.forEach { p ->
                db.liveTvDao().upsertPlaylist(
                    LivePlaylistEntity(
                        id = p.id,
                        name = p.name,
                        url = p.url,
                        isBuiltIn = true,
                        enabled = true
                    )
                )
            }
        }
    }

    suspend fun upsertExtension(ext: ExtensionItem) {
        db.extensionDao().upsert(ext.toEntity())
        val uid = auth.currentUser?.uid
        val settings = prefs.settingsFlow.first()
        if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled && settings.syncAddons) {
            runCatching { cloudSync.pushExtension(uid, ext) }
        }
    }

    suspend fun toggleExtension(ext: ExtensionItem, enabled: Boolean) {
        upsertExtension(ext.copy(enabled = enabled))
    }

    suspend fun deleteExtension(extId: String) {
        db.extensionDao().deleteById(extId)
        val uid = auth.currentUser?.uid
        val settings = prefs.settingsFlow.first()
        if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled && settings.syncAddons) {
            runCatching { cloudSync.deleteExtension(uid, extId) }
        }
    }

    suspend fun inspectExtension(url: String): ExtensionInstallPreview {
        val allowLan = prefs.settingsFlow.first().allowLanHosts
        return api.inspectExtensionUrl(url, allowLan = allowLan)
    }

    suspend fun exportExtensionsBackup(): ExtensionConfigBackup {
        val all = db.extensionDao().getAll().mapNotNull {
            runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
        }
        return ExtensionConfigBackup(
            schemaVersion = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            stremioUrls = all.filter { it.kind == ExtensionKind.STREMIO }.map { it.manifestUrl },
            nuvioRepoUrls = all.filter { it.kind == ExtensionKind.NUVIO }.map { it.manifestUrl },
            m3uUrls = all.filter { it.kind == ExtensionKind.M3U }.map { it.manifestUrl }
        )
    }

    suspend fun toggleLibraryBucket(profileId: String, bucket: String, item: MediaItem, add: Boolean) {
        val key = "$profileId:$bucket:${item.id}"
        val uid = auth.currentUser?.uid
        val settings = prefs.settingsFlow.first()
        if (add) {
            db.libraryDao().upsert(
                LibraryItemEntity(
                    compositeKey = key,
                    profileId = profileId,
                    bucket = bucket,
                    mediaId = item.id,
                    title = item.title,
                    type = item.type.name,
                    year = item.year,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    rating = item.primaryRating,
                    isTamilNative = item.isTamilNative,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    payloadJson = json.encodeToString(item)
                )
            )
            val syncAllowed = (bucket == "favorites" && settings.syncFavorites) ||
                (bucket == "watchlist" && settings.syncWatchlist)
            if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled && syncAllowed) {
                runCatching { cloudSync.pushLibraryItem(uid, profileId, bucket, item) }
            }
        } else {
            db.libraryDao().deleteByKey(key)
            if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled) {
                runCatching { cloudSync.deleteLibraryItem(uid, profileId, bucket, item.id) }
            }
        }
    }

    suspend fun saveWatchProgress(
        profileId: String,
        progress: WatchProgress,
        pushCloud: Boolean,
        expectedHistoryEpoch: Long? = null
    ) {
        if (progress.type == MediaType.LIVE) {
            NoirLogger.d(NoirLogger.TAG_HISTORY, "Skipped saving Live TV item to Continue Watching: ${progress.mediaId}")
            return
        }
        if (expectedHistoryEpoch != null && expectedHistoryEpoch != historyClearEpoch.get()) {
            NoirLogger.i(NoirLogger.TAG_HISTORY, "Dropped stale progress save after Clear All for ${progress.mediaId}")
            return
        }
        if (progress.durationMs <= 0L) return

        val settings = prefs.settingsFlow.first()
        val threshold = settings.completionThresholdPercent.toDouble().coerceIn(50.0, 99.0)
        val deviceId = prefs.getOrCreateDeviceId()
        val completed = progress.completed || SyncHelpers.isCompleted(progress.positionMs, progress.durationMs, threshold)
        val now = System.currentTimeMillis()
        if (expectedHistoryEpoch != null && now < lastHistoryClearEpochMs) return

        val normalized = progress.copy(
            percentage = SyncHelpers.computeProgressPercentage(progress.positionMs, progress.durationMs),
            completed = completed,
            lastWatchedEpochMs = if (progress.lastWatchedEpochMs > 0L && !pushCloud) progress.lastWatchedEpochMs else now,
            updatedByDeviceId = deviceId
        )
        db.watchProgressDao().upsert(normalized.toEntity(profileId))
        NoirLogger.d(
            NoirLogger.TAG_HISTORY,
            "Saved progress key=${normalized.uniqueKey} pos=${normalized.positionMs}ms pct=${normalized.percentage.toInt()}% completed=$completed"
        )
        if (pushCloud) {
            val uid = auth.currentUser?.uid
            if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled && (settings.syncContinueWatching || settings.syncWatchHistory)) {
                runCatching { cloudSync.pushWatchProgress(uid, profileId, normalized, deviceId) }
            }
        }
    }

    suspend fun removeContinueWatching(
        profileId: String,
        mediaId: String,
        season: Int? = null,
        episode: Int? = null
    ) {
        val exactKey = HistoryKeyBuilder.progressCompositeKey(profileId, mediaId, season, episode)
        db.watchProgressDao().deleteByKey(exactKey)
        // Clean legacy movie-only key if matching a movie or legacy entry
        if (season == null || episode == null) {
            db.watchProgressDao().deleteByKey("$profileId:$mediaId")
        }
        NoirLogger.i(NoirLogger.TAG_HISTORY, "Removed Continue Watching key=$exactKey")
        val uid = auth.currentUser?.uid
        if (uid != null && auth.isUserVerified(auth.currentUser)) {
            val docKey = HistoryKeyBuilder.progressItemId(mediaId, season, episode)
            runCatching { cloudSync.deleteLibraryItem(uid, profileId, "continueWatching", docKey) }
        }
    }

    suspend fun markWatchProgressCompleted(profileId: String, progress: WatchProgress) {
        val updated = progress.copy(
            positionMs = progress.durationMs.coerceAtLeast(progress.positionMs),
            percentage = 100.0,
            completed = true,
            lastWatchedEpochMs = System.currentTimeMillis()
        )
        db.watchProgressDao().upsert(updated.toEntity(profileId))
        NoirLogger.i(NoirLogger.TAG_HISTORY, "Marked watched key=${updated.uniqueKey}")
    }

    suspend fun clearAllContinueWatching(profileId: String): List<WatchProgress> {
        val previous = db.watchProgressDao().getAll(profileId).map { it.toModel() }
        historyClearEpoch.incrementAndGet()
        lastHistoryClearEpochMs = System.currentTimeMillis()
        db.watchProgressDao().clearForProfile(profileId)
        NoirLogger.i(NoirLogger.TAG_HISTORY, "Cleared all Continue Watching (${previous.size} entries) epoch=${historyClearEpoch.get()}")
        return previous
    }

    suspend fun restoreContinueWatchingBatch(profileId: String, items: List<WatchProgress>) {
        if (items.isEmpty()) return
        db.watchProgressDao().upsertAll(items.map { it.toEntity(profileId) })
        NoirLogger.i(NoirLogger.TAG_HISTORY, "Restored ${items.size} Continue Watching entries via Undo")
    }

    suspend fun addSearchQuery(profileId: String, query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(
                compositeKey = "$profileId:${clean.lowercase()}",
                profileId = profileId,
                query = clean,
                timestampEpochMs = System.currentTimeMillis()
            )
        )
        val uid = auth.currentUser?.uid
        val settings = prefs.settingsFlow.first()
        if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled && settings.syncSearchHistory) {
            runCatching { cloudSync.pushSearchQuery(uid, profileId, clean) }
        }
    }

    suspend fun clearSearchHistory(profileId: String) {
        db.searchHistoryDao().clearForProfile(profileId)
    }

    suspend fun saveAudioSyncConfig(
        profileId: String,
        config: AudioSyncConfig,
        season: Int? = null,
        episode: Int? = null,
        videoSourceId: String? = null,
        audioSourceId: String? = null,
        audioTrackId: String? = null
    ) {
        val key = HistoryKeyBuilder.audioSyncCompositeKey(
            profileId = profileId,
            mediaId = config.mediaId,
            season = season,
            episode = episode,
            videoSourceId = videoSourceId,
            audioSourceId = audioSourceId,
            audioTrackId = audioTrackId
        )
        db.audioSyncDao().upsert(
            AudioSyncConfigEntity(
                compositeKey = key,
                profileId = profileId,
                mediaId = config.mediaId,
                audioOffsetMs = config.audioOffsetMs,
                playbackSpeedRatio = config.playbackSpeedRatio,
                languageLabel = config.languageLabel,
                anchorsJson = json.encodeToString(config.anchors),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        NoirLogger.d(NoirLogger.TAG_AUDIO_SYNC, "Persisted sync key=$key offset=${config.audioOffsetMs}ms")
        val uid = auth.currentUser?.uid
        val settings = prefs.settingsFlow.first()
        if (uid != null && auth.isUserVerified(auth.currentUser) && settings.cloudSyncEnabled && settings.syncAudioMappings) {
            runCatching {
                cloudSync.pushAudioMapping(
                    uid = uid,
                    profileId = profileId,
                    config = config,
                    source1ProviderId = videoSourceId ?: "primary",
                    source2ProviderId = audioSourceId ?: "external",
                    seasonNumber = season,
                    episodeNumber = episode
                )
            }
        }
    }

    suspend fun getAudioSyncConfig(
        profileId: String,
        mediaId: String,
        season: Int? = null,
        episode: Int? = null,
        videoSourceId: String? = null,
        audioSourceId: String? = null,
        audioTrackId: String? = null
    ): AudioSyncConfig? {
        val exactKey = HistoryKeyBuilder.audioSyncCompositeKey(
            profileId = profileId,
            mediaId = mediaId,
            season = season,
            episode = episode,
            videoSourceId = videoSourceId,
            audioSourceId = audioSourceId,
            audioTrackId = audioTrackId
        )
        val fallbackNoTrackKey = HistoryKeyBuilder.audioSyncCompositeKey(
            profileId = profileId,
            mediaId = mediaId,
            season = season,
            episode = episode,
            videoSourceId = videoSourceId,
            audioSourceId = audioSourceId
        )
        val entity = db.audioSyncDao().getConfig(exactKey)
            ?: db.audioSyncDao().getConfig(fallbackNoTrackKey)
            ?: db.audioSyncDao().getConfig(HistoryKeyBuilder.progressCompositeKey(profileId, mediaId, season, episode))
            ?: db.audioSyncDao().getConfig("$profileId:$mediaId")
            ?: return null
        val anchors = runCatching {
            json.decodeFromString<List<SyncAnchorPoint>>(entity.anchorsJson)
        }.getOrDefault(emptyList())
        return AudioSyncConfig(
            mediaId = entity.mediaId,
            audioOffsetMs = entity.audioOffsetMs,
            playbackSpeedRatio = entity.playbackSpeedRatio,
            languageLabel = entity.languageLabel,
            anchors = anchors,
            updatedAtEpochMs = entity.updatedAtEpochMs
        )
    }

    suspend fun enrichAnimeMedia(media: MediaItem): MediaItem = coroutineScope {
        if (media.type != MediaType.ANIME && media.anilistId == null) return@coroutineScope media
        val anilistId = media.anilistId
            ?: media.id.takeIf { it.startsWith("anilist:") }?.removePrefix("anilist:")?.toIntOrNull()
        var current = if (anilistId != null && (media.alternativeTitles.isEmpty() || media.episodes.isEmpty())) {
            val details = runCatching { api.fetchAniListDetails(anilistId) }.getOrNull()
            if (details != null) {
                media.copy(
                    anilistId = media.anilistId ?: details.anilistId,
                    malId = media.malId ?: details.malId,
                    alternativeTitles = details.alternativeTitles.ifEmpty { media.alternativeTitles },
                    animeFormat = media.animeFormat ?: details.animeFormat,
                    totalEpisodes = media.totalEpisodes ?: details.totalEpisodes,
                    runtimeMinutes = media.runtimeMinutes ?: details.runtimeMinutes,
                    overview = media.overview.ifBlank { details.overview },
                    genres = media.genres.ifEmpty { details.genres },
                    episodes = media.episodes.ifEmpty { details.episodes },
                    posterUrl = media.posterUrl ?: details.posterUrl,
                    backdropUrl = media.backdropUrl ?: details.backdropUrl
                )
            } else media
        } else media

        val kitsuDeferred = async {
            if (current.kitsuId == null && anilistId != null) {
                runCatching { api.resolveKitsuIdForAniList(anilistId) }.getOrNull()
            } else current.kitsuId
        }
        val imdbDeferred = async {
            if (current.imdbId.isNullOrBlank()) {
                val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "com.linvo.cinemeta" }
                if (cinemeta != null) {
                    val searchType = if (AnimeIdResolver.isAnimeMovie(current)) "movie" else "series"
                    val candidates = AnimeIdResolver.collectCandidateTitles(current).take(2).flatMap { q ->
                        runCatching { api.fetchStremioCatalog(cinemeta, searchType, "top", searchQuery = q) }
                            .getOrDefault(emptyList())
                    }.distinctBy { it.id }
                    AnimeIdResolver.bestTitleMatch(current, candidates)?.imdbId
                } else null
            } else current.imdbId
        }

        val resolvedKitsu = kitsuDeferred.await()
        val resolvedImdb = imdbDeferred.await()
        current = current.copy(
            kitsuId = current.kitsuId ?: resolvedKitsu,
            imdbId = current.imdbId ?: resolvedImdb
        )
        if (current.episodes.isEmpty()) {
            current = current.copy(episodes = AnimeIdResolver.buildAnimeEpisodes(current))
        }
        current
    }

    suspend fun fetchStreamsAcrossProvidersBatch(
        media: MediaItem,
        episodeId: String? = null,
        season: Int? = null,
        episode: Int? = null
    ): StreamFetchBatch = coroutineScope {
        val allExts = db.extensionDao().getAll().mapNotNull {
            runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
        }

        // For AniList anime, resolve Kitsu/IMDb IDs and alternative titles before querying providers.
        val resolvedMedia = if (media.type == MediaType.ANIME || media.anilistId != null) {
            enrichAnimeMedia(media)
        } else media

        val parsedRef = AnimeIdResolver.parseEpisodeRef(episodeId, season, episode)
        val resolvedSeason = season ?: parsedRef?.season ?: resolvedMedia.seasonNumber ?: if (resolvedMedia.type == MediaType.SERIES || (resolvedMedia.type == MediaType.ANIME && !AnimeIdResolver.isAnimeMovie(resolvedMedia))) 1 else null
        val resolvedEpisode = episode ?: parsedRef?.episode ?: resolvedMedia.episodeNumber ?: if (resolvedMedia.type == MediaType.SERIES || (resolvedMedia.type == MediaType.ANIME && !AnimeIdResolver.isAnimeMovie(resolvedMedia))) 1 else null

        val diagnosticStatuses = mutableListOf<ProviderFetchStatus>()
        val queryableProviders = mutableListOf<Pair<ExtensionItem, com.company.noir.core.ProviderTargetResolution>>()

        // Classify EVERY extension so users see why only N of M providers are active.
        allExts.forEach { ext ->
            val isStreamCapable = "stream" in ext.resources ||
                "aggregator" in ext.categories ||
                "streams" in ext.categories
            if (!isStreamCapable) return@forEach

            when {
                !ext.enabled -> {
                    diagnosticStatuses.add(
                        ProviderFetchStatus(
                            providerId = ext.id,
                            providerName = ext.name,
                            status = "disabled",
                            compatible = false,
                            supportedTypes = ext.types,
                            idPrefixes = ext.idPrefixes,
                            message = "Disabled in Extensions"
                        )
                    )
                }
                ext.kind == ExtensionKind.NUVIO -> {
                    diagnosticStatuses.add(
                        ProviderFetchStatus(
                            providerId = ext.id,
                            providerName = ext.name,
                            status = "unsupported_kind",
                            compatible = false,
                            supportedTypes = ext.types,
                            idPrefixes = ext.idPrefixes,
                            message = "Nuvio JS plugin repo is not directly queryable by the Stremio HTTP resolver"
                        )
                    )
                }
                ext.kind != ExtensionKind.STREMIO -> {
                    diagnosticStatuses.add(
                        ProviderFetchStatus(
                            providerId = ext.id,
                            providerName = ext.name,
                            status = "unsupported_kind",
                            compatible = false,
                            supportedTypes = ext.types,
                            idPrefixes = ext.idPrefixes,
                            message = "Unsupported provider format (${ext.kind.name})"
                        )
                    )
                }
                "stream" !in ext.resources -> {
                    diagnosticStatuses.add(
                        ProviderFetchStatus(
                            providerId = ext.id,
                            providerName = ext.name,
                            status = "needs_config",
                            compatible = false,
                            supportedTypes = ext.types,
                            idPrefixes = ext.idPrefixes,
                            message = "Addon manifest needs configuration to enable stream resources",
                            notices = listOf(
                                ProviderNotice(
                                    providerId = ext.id,
                                    providerName = ext.name,
                                    category = StreamEntryCategory.CONFIGURATION_ERROR,
                                    title = "Configure ${ext.name} manifest URL to enable streams",
                                    detail = ext.description,
                                    reason = "missing_stream_resource"
                                )
                            )
                        )
                    )
                }
                else -> {
                    val target = AnimeIdResolver.resolveTargetForProvider(
                        provider = ext,
                        media = resolvedMedia,
                        episodeId = episodeId,
                        seasonOverride = resolvedSeason,
                        episodeOverride = resolvedEpisode
                    )
                    if (!target.compatible || target.requestId.isNullOrBlank()) {
                        diagnosticStatuses.add(
                            ProviderFetchStatus(
                                providerId = ext.id,
                                providerName = ext.name,
                                status = "incompatible",
                                compatible = false,
                                requestType = target.stremioType,
                                supportedTypes = ext.types,
                                idPrefixes = ext.idPrefixes,
                                message = target.incompatibilityReason ?: "Incompatible with this title"
                            )
                        )
                    } else {
                        queryableProviders.add(ext to target)
                    }
                }
            }
        }

        val deferred = queryableProviders.map { (provider, target) ->
            async {
                val start = System.currentTimeMillis()
                val timedResult = withTimeoutOrNull(14_000L) {
                    try {
                        val (parsed, httpStatus) = api.fetchStremioStreamsDetailed(
                            extension = provider,
                            type = target.stremioType,
                            mediaId = target.requestId!!
                        )
                        val elapsed = System.currentTimeMillis() - start
                        val finalStatus = parsed.providerStatusOverride
                            ?: if (parsed.streams.isNotEmpty()) "ok" else "empty"
                        parsed to ProviderFetchStatus(
                            providerId = provider.id,
                            providerName = provider.name,
                            status = finalStatus,
                            streamCount = parsed.streams.size,
                            rawStreamCount = parsed.rawStreamCount,
                            rejectedCount = parsed.rejectedCount,
                            latencyMs = elapsed,
                            requestType = target.stremioType,
                            requestId = target.requestId,
                            httpStatus = httpStatus,
                            compatible = true,
                            supportedTypes = provider.types,
                            idPrefixes = provider.idPrefixes,
                            message = parsed.statusMessage,
                            notices = parsed.notices
                        )
                    } catch (e: Exception) {
                        val elapsed = System.currentTimeMillis() - start
                        val rawMsg = e.message?.take(120) ?: "Request failed"
                        val isAuth = rawMsg.contains("401") || rawMsg.contains("403")
                        val isRate = rawMsg.contains("429")
                        val inferredStatus = when {
                            isAuth -> "auth_required"
                            isRate -> "rate_limited"
                            else -> "error"
                        }
                        null to ProviderFetchStatus(
                            providerId = provider.id,
                            providerName = provider.name,
                            status = inferredStatus,
                            latencyMs = elapsed,
                            requestType = target.stremioType,
                            requestId = target.requestId,
                            compatible = true,
                            supportedTypes = provider.types,
                            idPrefixes = provider.idPrefixes,
                            message = rawMsg
                        )
                    }
                }

                if (timedResult == null) {
                    val elapsed = System.currentTimeMillis() - start
                    emptyList<StreamSource>() to ProviderFetchStatus(
                        providerId = provider.id,
                        providerName = provider.name,
                        status = "timeout",
                        latencyMs = elapsed,
                        requestType = target.stremioType,
                        requestId = target.requestId,
                        compatible = true,
                        supportedTypes = provider.types,
                        idPrefixes = provider.idPrefixes,
                        message = "Timed out after 14s"
                    )
                } else {
                    (timedResult.first?.streams.orEmpty()) to timedResult.second
                }
            }
        }

        val results = deferred.awaitAll()
        val combined = Ranking.dedupeStreams(
            results.flatMap { it.first }.filter { it.isPlayableOrTorrent }
        )
        val allStatuses = results.map { it.second } + diagnosticStatuses
        val totalRejected = allStatuses.sumOf { it.rejectedCount }
        StreamFetchBatch(
            streams = combined,
            statuses = allStatuses,
            resolvedMedia = resolvedMedia,
            resolvedSeason = resolvedSeason,
            resolvedEpisode = resolvedEpisode,
            rejectedCount = totalRejected,
            animeMappingSummary = AnimeIdResolver.formatAnimeMappingSummary(resolvedMedia, resolvedSeason, resolvedEpisode)
        )
    }

    suspend fun fetchStreamsAcrossProviders(
        media: MediaItem,
        episodeId: String? = null
    ): Pair<List<StreamSource>, List<ProviderFetchStatus>> {
        val batch = fetchStreamsAcrossProvidersBatch(media, episodeId)
        return batch.streams to batch.statuses
    }

    suspend fun fetchSubtitlesAcrossProviders(media: MediaItem, episodeId: String? = null): List<SubtitleTrackInfo> =
        coroutineScope {
            val allExts = db.extensionDao().getAll().mapNotNull {
                runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
            }
            val subProviders = allExts.filter {
                it.enabled && it.kind == ExtensionKind.STREMIO && "subtitles" in it.resources
            }
            subProviders.map { provider ->
                async {
                    val target = AnimeIdResolver.resolveTargetForProvider(provider, media, episodeId)
                    if (!target.compatible || target.requestId.isNullOrBlank()) return@async emptyList()
                    runCatching { api.fetchStremioSubtitles(provider, target.stremioType, target.requestId) }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

    suspend fun refreshM3uPlaylist(playlist: LiveTvPlaylist): Int {
        val allowLan = prefs.settingsFlow.first().allowLanHosts
        val defaultLang = if (playlist.id.contains("tamil", true)) "ta" else null
        val channels = api.fetchM3uPlaylist(playlist.url, playlist.id, defaultLang, allowLan)
        db.liveTvDao().deleteChannelsByPlaylist(playlist.id)
        db.liveTvDao().upsertChannels(
            channels.map { ch ->
                LiveChannelEntity(
                    id = ch.id,
                    name = ch.name,
                    url = ch.url,
                    groupName = ch.group,
                    category = ch.category.name,
                    playlistId = ch.playlistId,
                    isFavorite = ch.isFavorite,
                    isTamil = ch.isTamil,
                    isSports = ch.isSports,
                    logoUrl = ch.logoUrl,
                    payloadJson = json.encodeToString(ch)
                )
            }
        )
        db.liveTvDao().upsertPlaylist(
            LivePlaylistEntity(
                id = playlist.id,
                name = playlist.name,
                url = playlist.url,
                epgUrl = playlist.epgUrl,
                channelCount = channels.size,
                lastUpdatedEpochMs = System.currentTimeMillis(),
                isBuiltIn = playlist.isBuiltIn,
                enabled = playlist.enabled
            )
        )
        return channels.size
    }

    suspend fun setChannelFavorite(channelId: String, favorite: Boolean) {
        db.liveTvDao().setFavorite(channelId, favorite)
    }

    suspend fun pullCloudDataIntoLocal(uid: String, profileId: String): Boolean {
        if (!cloudSync.isConfigured) return false
        val snap = cloudSync.pullAllUserData(uid, profileId) ?: return false

        if (snap.profiles.isNotEmpty()) {
            val localProfiles = prefs.profilesFlow.first()
            val localAvatarById = localProfiles.associate { it.id to it.avatarUrl }
            val mergedProfiles = (snap.profiles + localProfiles)
                .distinctBy { it.id }
                .map { prof ->
                    val preservedUrl = prof.avatarUrl ?: localAvatarById[prof.id]
                    if (preservedUrl != null && prof.avatarUrl == null) prof.copy(avatarUrl = preservedUrl) else prof
                }
            prefs.saveProfiles(mergedProfiles)
        }

        // Merge watchlist & favorites preserving richer local payload if already cached
        listOf("watchlist" to snap.watchlist, "favorites" to snap.favorites).forEach { (bucket, remoteItems) ->
            if (remoteItems.isEmpty()) return@forEach
            val existingByMediaId = db.libraryDao().getBucket(profileId, bucket).associateBy { it.mediaId }
            val toUpsert = remoteItems.mapNotNull { remote ->
                if (existingByMediaId.containsKey(remote.id)) null
                else LibraryItemEntity(
                    compositeKey = "$profileId:$bucket:${remote.id}",
                    profileId = profileId,
                    bucket = bucket,
                    mediaId = remote.id,
                    title = remote.title,
                    type = remote.type.name,
                    year = remote.year,
                    posterUrl = remote.posterUrl,
                    backdropUrl = remote.backdropUrl,
                    rating = remote.primaryRating,
                    isTamilNative = remote.isTamilNative,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    payloadJson = json.encodeToString(remote)
                )
            }
            if (toUpsert.isNotEmpty()) {
                db.libraryDao().upsertAll(toUpsert)
            }
        }

        // Merge watch progress via last-write-wins / further progress conflict resolver
        val existingProgress = db.watchProgressDao().getAll(profileId)
            .associateBy { HistoryKeyBuilder.progressCompositeKey(profileId, it.mediaId, it.season, it.episode) }
        val resolvedProgress = (snap.continueWatching + snap.watchHistory).mapNotNull { remote ->
            if (remote.lastWatchedEpochMs in 1L until lastHistoryClearEpochMs) return@mapNotNull null
            val key = HistoryKeyBuilder.progressCompositeKey(profileId, remote.mediaId, remote.season, remote.episode)
            val localModel = existingProgress[key]?.toModel()
            val winner = if (localModel != null) SyncHelpers.resolvePlaybackConflict(localModel, remote) else remote
            winner.toEntity(profileId)
        }
        if (resolvedProgress.isNotEmpty()) {
            db.watchProgressDao().upsertAll(resolvedProgress)
        }

        snap.searchHistory.forEach { q ->
            val clean = q.trim()
            if (clean.isNotBlank()) {
                db.searchHistoryDao().upsert(
                    SearchHistoryEntity(
                        compositeKey = "$profileId:${clean.lowercase()}",
                        profileId = profileId,
                        query = clean,
                        timestampEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }

        if (snap.audioMappings.isNotEmpty()) {
            val entities = snap.audioMappings.mapNotNull { cfg ->
                val key = HistoryKeyBuilder.audioSyncCompositeKey(profileId, cfg.mediaId)
                val existing = db.audioSyncDao().getConfig(key)
                if (existing != null && existing.updatedAtEpochMs >= cfg.updatedAtEpochMs) null
                else AudioSyncConfigEntity(
                    compositeKey = key,
                    profileId = profileId,
                    mediaId = cfg.mediaId,
                    audioOffsetMs = cfg.audioOffsetMs,
                    playbackSpeedRatio = cfg.playbackSpeedRatio,
                    languageLabel = cfg.languageLabel,
                    anchorsJson = json.encodeToString(cfg.anchors),
                    updatedAtEpochMs = cfg.updatedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
            }
            if (entities.isNotEmpty()) db.audioSyncDao().upsertAll(entities)
        }

        if (snap.addons.isNotEmpty()) {
            val localExts = db.extensionDao().getAll().mapNotNull {
                runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
            }
            val merged = SyncHelpers.dedupeByManifestUrl(localExts + snap.addons)
            db.extensionDao().upsertAll(merged.map { it.toEntity() })
        }

        snap.preferencesPatch?.let { patch ->
            prefs.updateSettings { current ->
                current.copy(
                    preferredAudioLanguage = patch.preferredAudioLanguage?.takeIf(String::isNotBlank) ?: current.preferredAudioLanguage,
                    secondaryAudioLanguage = patch.secondaryAudioLanguage?.takeIf(String::isNotBlank) ?: current.secondaryAudioLanguage,
                    preferredSubtitleLanguage = patch.preferredSubtitleLanguage?.takeIf(String::isNotBlank) ?: current.preferredSubtitleLanguage,
                    defaultQuality = patch.preferredResolution?.takeIf(String::isNotBlank) ?: current.defaultQuality,
                    defaultAspectRatio = patch.aspectRatioRaw?.let { SyncHelpers.fromBlueprintAspectRatio(it) } ?: current.defaultAspectRatio,
                    accentHex = patch.accentColorHex?.let { SyncHelpers.sanitizeHexColorOrDefault(it, current.accentHex) } ?: current.accentHex,
                    autoPlayNextEpisode = patch.autoNextEpisode ?: current.autoPlayNextEpisode,
                    autoSelectBestStream = patch.autoStreamSelection ?: current.autoSelectBestStream,
                    seekStepSeconds = patch.seekDurationSeconds ?: current.seekStepSeconds,
                    cloudSyncEnabled = patch.syncCategories["cloudSyncEnabled"] ?: current.cloudSyncEnabled,
                    syncOnWifiOnly = patch.syncCategories["syncOnWifiOnly"] ?: current.syncOnWifiOnly,
                    syncWatchHistory = patch.syncCategories["syncWatchHistory"] ?: current.syncWatchHistory,
                    syncContinueWatching = patch.syncCategories["syncContinueWatching"] ?: current.syncContinueWatching,
                    syncFavorites = patch.syncCategories["syncFavorites"] ?: current.syncFavorites,
                    syncWatchlist = patch.syncCategories["syncWatchlist"] ?: current.syncWatchlist,
                    syncAddons = patch.syncCategories["syncAddons"] ?: current.syncAddons,
                    syncSearchHistory = patch.syncCategories["syncSearchHistory"] ?: current.syncSearchHistory,
                    syncAudioMappings = patch.syncCategories["syncAudioMappings"] ?: current.syncAudioMappings,
                    syncSettings = patch.syncCategories["syncSettings"] ?: current.syncSettings
                )
            }
        }
        return true
    }

    suspend fun computeGuestMigrationPrompt(uid: String, profileId: String): com.company.noir.data.model.GuestMigrationPromptState? {
        if (prefs.hasMigratedGuestForUid(uid)) return null
        val watchlistCount = db.libraryDao().getBucket(profileId, "watchlist").size
        val favoritesCount = db.libraryDao().getBucket(profileId, "favorites").size
        val progressCount = db.watchProgressDao().getAll(profileId).size
        val customExtensionsCount = db.extensionDao().getAll().count { !it.isBuiltIn }
        if (!SyncHelpers.hasMigratableGuestData(watchlistCount, favoritesCount, progressCount, progressCount, customExtensionsCount)) {
            return null
        }
        return com.company.noir.data.model.GuestMigrationPromptState(
            uid = uid,
            watchlistCount = watchlistCount,
            favoritesCount = favoritesCount,
            continueWatchingCount = progressCount,
            customExtensionsCount = customExtensionsCount
        )
    }

    suspend fun migrateGuestDataToCloud(uid: String, profileId: String) {
        val user = auth.currentUser ?: return
        if (!auth.isUserVerified(user)) return
        val settings = prefs.settingsFlow.first()
        val profiles = prefs.profilesFlow.first()
        val activeProfile = profiles.find { it.id == profileId } ?: profiles.firstOrNull() ?: UserProfile()
        val deviceId = prefs.getOrCreateDeviceId()

        val snapUser = with(auth) { user.toSnapshot() }
        cloudSync.ensureBootstrapDocs(
            uid = uid,
            email = user.email,
            displayName = user.displayName,
            authProvider = snapUser.authProvider,
            photoUrl = snapUser.photoUrl,
            activeProfile = activeProfile,
            settings = settings
        )
        profiles.forEach { prof ->
            cloudSync.upsertProfile(uid, prof, isDefault = prof.id == "default", settings = settings)
        }
        cloudSync.registerDevice(uid, deviceId)

        if (settings.syncWatchlist) {
            db.libraryDao().getBucket(profileId, "watchlist").forEach { row ->
                runCatching { json.decodeFromString<MediaItem>(row.payloadJson) }.getOrNull()?.let {
                    cloudSync.pushLibraryItem(uid, profileId, "watchlist", it)
                }
            }
        }
        if (settings.syncFavorites) {
            db.libraryDao().getBucket(profileId, "favorites").forEach { row ->
                runCatching { json.decodeFromString<MediaItem>(row.payloadJson) }.getOrNull()?.let {
                    cloudSync.pushLibraryItem(uid, profileId, "favorites", it)
                }
            }
        }
        if (settings.syncContinueWatching || settings.syncWatchHistory) {
            db.watchProgressDao().getAll(profileId).take(30).forEach { entity ->
                cloudSync.pushWatchProgress(uid, profileId, entity.toModel(), deviceId)
            }
        }
        if (settings.syncSearchHistory) {
            db.searchHistoryDao().getRecent(profileId).take(15).forEach { entry ->
                cloudSync.pushSearchQuery(uid, profileId, entry.query)
            }
        }
        if (settings.syncAddons) {
            db.extensionDao().getAll().filter { !it.isBuiltIn }.forEach { row ->
                runCatching { json.decodeFromString<ExtensionItem>(row.payloadJson) }.getOrNull()?.let {
                    cloudSync.pushExtension(uid, it)
                }
            }
        }
        if (settings.syncSettings) {
            cloudSync.pushSettings(uid, profileId, settings)
        }
        cloudSync.upsertUserRoot(
            uid = uid,
            email = user.email,
            displayName = user.displayName,
            authProvider = auth.resolveAuthProvider(user),
            lastProfileId = profileId,
            cloudSyncEnabled = settings.cloudSyncEnabled,
            migrationVersion = 1
        )
        prefs.markGuestMigratedForUid(uid)
        prefs.setLastCloudSync(System.currentTimeMillis())
    }

    private fun ExtensionItem.toEntity(): ExtensionEntity = ExtensionEntity(
        id = id,
        name = name,
        kind = kind.name,
        manifestUrl = manifestUrl,
        enabled = enabled,
        isBuiltIn = isBuiltIn,
        priority = priority,
        lastCheckedEpochMs = lastCheckedEpochMs,
        payloadJson = json.encodeToString(this)
    )

    private fun WatchProgress.toEntity(profileId: String): WatchProgressEntity = WatchProgressEntity(
        compositeKey = HistoryKeyBuilder.progressCompositeKey(profileId, mediaId, season, episode),
        profileId = profileId,
        mediaId = mediaId,
        title = title,
        type = type.name,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        positionMs = positionMs,
        durationMs = durationMs,
        percentage = percentage,
        completed = completed,
        lastWatchedEpochMs = lastWatchedEpochMs,
        updatedByDeviceId = updatedByDeviceId,
        preferredAudioOffsetMs = preferredAudioOffsetMs
    )

    private fun WatchProgressEntity.toModel(): WatchProgress = WatchProgress(
        mediaId = mediaId,
        title = title,
        type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE),
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        positionMs = positionMs,
        durationMs = durationMs,
        percentage = percentage,
        completed = completed,
        lastWatchedEpochMs = lastWatchedEpochMs,
        updatedByDeviceId = updatedByDeviceId,
        preferredAudioOffsetMs = preferredAudioOffsetMs
    )
}
