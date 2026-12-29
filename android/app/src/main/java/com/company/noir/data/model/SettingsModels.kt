package com.company.noir.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class BufferProfile {
    LOW_LATENCY,
    BALANCED,
    LARGE_CACHE
}

@Serializable
enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
    STRETCH("Stretch"),
    ORIGINAL("Original"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
    RATIO_21_9("21:9")
}

@Serializable
enum class VideoColorPreset(val label: String) {
    STANDARD("Standard"),
    VIVID("Vivid"),
    CINEMA("Cinema"),
    AMOLED_CONTRAST("AMOLED"),
    WARM_NIGHT("Warm Night"),
    HDR_BOOST("HDR Boost")
}

@Serializable
enum class SmartAudioMergeMode(val label: String, val subtitle: String) {
    AUTOMATIC("Automatic — Recommended", "Auto-selects streaming, progressive extraction, or ready cache"),
    DIRECT_STREAM("Stream Audio Directly", "Best for HLS/DASH audio renditions or direct audio URLs"),
    PROGRESSIVE_EXTRACT("Extract and Cache Audio", "Demuxes audio-only into temporary cache during playback"),
    DOWNLOAD_AUDIO_ONLY("Download Audio Only", "Prepares & stores full extracted audio track offline"),
    LOCAL_FILE("Select Local Audio", "Load M4A, AAC, AC3, EAC3, MP3, Opus, FLAC, WAV from storage")
}

@Serializable
data class SubtitleStyle(
    val fontSizeSp: Float = 18f,
    val textColorHex: String = "#FFFFFF",
    val backgroundOpacity: Float = 0.55f,
    val edgeShadow: Boolean = true,
    val bottomPaddingDp: Int = 36,
    val bold: Boolean = false,
    val syncOffsetMs: Long = 0L
)

@Serializable
data class VideoEnhancementSettings(
    val preset: VideoColorPreset = VideoColorPreset.STANDARD,
    val brightness: Float = 1.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0.0f
)

@Serializable
enum class HomeSectionType {
    CONTINUE_WATCHING,
    TAMIL_PICKS,
    TRENDING_MOVIES,
    TRENDING_SERIES,
    TOP_ANIME,
    LIVE_SPORTS,
    TAMIL_LIVE_TV,
    WATCHLIST,
    DISCOVER_MORE
}

@Serializable
data class HomeSectionConfig(
    val id: String,
    val type: HomeSectionType,
    val title: String,
    val enabled: Boolean = true,
    val order: Int = 0
)

@Serializable
data class AccentPreset(
    val id: String,
    val name: String,
    val hex: String
)

val ACCENT_PRESETS = listOf(
    AccentPreset("crimson", "Crimson", "#FF334B"),
    AccentPreset("amber", "Signal Amber", "#F59E0B"),
    AccentPreset("emerald", "Emerald", "#22C55E"),
    AccentPreset("electric_blue", "Electric Blue", "#38BDF8"),
    AccentPreset("monochrome", "Monochrome", "#E4E4E7")
)

val SUPPORTED_AUDIO_LANGUAGES = listOf(
    "Tamil",
    "English",
    "Malayalam",
    "Telugu",
    "Hindi",
    "Kannada",
    "Japanese",
    "Korean",
    "Spanish",
    "French"
)

@Serializable
data class AppSettings(
    val accentHex: String = "#FF334B",
    val preferredAudioLanguage: String = "Tamil",
    val secondaryAudioLanguage: String = "English",
    val preferredSubtitleLanguage: String = "English",
    val prioritizeTamilAudio: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val defaultQuality: String = "Auto",
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val hardwareDecoding: Boolean = true,
    val tunnelMode: Boolean = false,
    val skipIntroSeconds: Int = 85,
    val seekStepSeconds: Int = 10,
    val allowLanHosts: Boolean = false,
    val wifiOnlyDownloads: Boolean = true,
    val cellularStreamWarning: Boolean = true,
    val dataSaverMode: Boolean = false,
    val autoSelectBestStream: Boolean = false,
    val showExternalTorrents: Boolean = true,
    val externalPlayerPackage: String? = null,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val completionThresholdPercent: Int = 95,
    val gestures: GestureSettings = GestureSettings(),
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val videoEnhancement: VideoEnhancementSettings = VideoEnhancementSettings(),
    val cloudSyncEnabled: Boolean = true,
    val syncOnWifiOnly: Boolean = false,
    val syncWatchHistory: Boolean = true,
    val syncContinueWatching: Boolean = true,
    val syncFavorites: Boolean = true,
    val syncWatchlist: Boolean = true,
    val syncAddons: Boolean = true,
    val syncSearchHistory: Boolean = true,
    val syncAudioMappings: Boolean = true,
    val syncSettings: Boolean = true,
    val firestoreDatabaseId: String = "default",
    val firebaseEmulatorEnabled: Boolean = false,
    val firebaseEmulatorHost: String = "10.0.2.2",
    val firebaseAuthEmulatorPort: Int = 9099,
    val firestoreEmulatorPort: Int = 8080,
    val tmdbApiKey: String = "",
    val mdblistApiKey: String = "",
    val openSubtitlesApiKey: String = "",
    val favoriteOttProviderIds: List<Int> = emptyList(),
    val preferredWatchRegion: String = "IN",
    val audioCacheMaxBytes: Long = 512L * 1024L * 1024L,
    val audioCacheAutoCleanup: Boolean = true,
    val preferredSmartAudioMode: SmartAudioMergeMode = SmartAudioMergeMode.AUTOMATIC,
    val homeSections: List<HomeSectionConfig> = defaultHomeSections()
)

enum class OttContentTypeFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("TV Series"),
    ANIME("Anime")
}

enum class OttYearPreset(val label: String) {
    ANY("Any Year"),
    CURRENT_YEAR("Current Year"),
    PREVIOUS_YEAR("Previous Year"),
    LAST_5_YEARS("Last 5 Years"),
    CUSTOM("Custom Year Range")
}

enum class OttSortBy(val label: String, val movieSortParam: String, val tvSortParam: String) {
    LATEST_RELEASED("Latest Released", "primary_release_date.desc", "first_air_date.desc"),
    MOST_POPULAR("Most Popular", "popularity.desc", "popularity.desc"),
    HIGHEST_IMDB("Highest IMDb Rating", "vote_average.desc", "vote_average.desc"),
    HIGHEST_TMDB("Highest TMDB Rating", "vote_average.desc", "vote_average.desc"),
    MOST_VOTED("Most Voted", "vote_count.desc", "vote_count.desc"),
    ALPHABETICAL("Alphabetical", "title.asc", "name.asc")
}

data class OttFilterState(
    val contentType: OttContentTypeFilter = OttContentTypeFilter.ALL,
    val languages: Set<String> = emptySet(),
    val yearPreset: OttYearPreset = OttYearPreset.ANY,
    val customYearFrom: Int? = null,
    val customYearTo: Int? = null,
    val minRating: Float? = null,
    val sortBy: OttSortBy = OttSortBy.MOST_POPULAR,
    val genreIds: Set<Int> = emptySet(),
    val monetizations: Set<OttMonetizationType> = setOf(OttMonetizationType.FLATRATE)
) {
    val activeFilterCount: Int
        get() = (if (contentType != OttContentTypeFilter.ALL) 1 else 0) +
            languages.size +
            (if (yearPreset != OttYearPreset.ANY) 1 else 0) +
            (if (minRating != null) 1 else 0) +
            genreIds.size +
            (if (monetizations != setOf(OttMonetizationType.FLATRATE)) 1 else 0)
}

@Serializable
data class GestureSettings(
    val brightnessSwipe: Boolean = true,
    val volumeSwipe: Boolean = true,
    val doubleTapSeek: Boolean = true,
    val horizontalSeek: Boolean = true,
    val longPressSpeed: Boolean = true,
    val pinchZoom: Boolean = true
)

fun defaultHomeSections(): List<HomeSectionConfig> = listOf(
    HomeSectionConfig("continue", HomeSectionType.CONTINUE_WATCHING, "Continue Watching", true, 0),
    HomeSectionConfig("tamil_picks", HomeSectionType.TAMIL_PICKS, "Tamil Picks", true, 1),
    HomeSectionConfig("trending_movies", HomeSectionType.TRENDING_MOVIES, "Trending Movies", true, 2),
    HomeSectionConfig("trending_series", HomeSectionType.TRENDING_SERIES, "Trending Series", true, 3),
    HomeSectionConfig("top_anime", HomeSectionType.TOP_ANIME, "Top Anime", true, 4),
    HomeSectionConfig("live_sports", HomeSectionType.LIVE_SPORTS, "Live Sports", true, 5),
    HomeSectionConfig("tamil_live", HomeSectionType.TAMIL_LIVE_TV, "Tamil Live TV", true, 6),
    HomeSectionConfig("watchlist", HomeSectionType.WATCHLIST, "From Your Watchlist", true, 7)
)

@Serializable
data class UserProfile(
    val id: String = "default",
    val name: String = "Guest",
    val avatarColorHex: String = "#FF334B",
    val avatarInitials: String = "N",
    val avatarUrl: String? = null,
    val isKids: Boolean = false,
    val preferredLanguage: String = "Tamil",
    val pinHash: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class WatchProgress(
    val mediaId: String,
    val title: String,
    val type: MediaType,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val episodeId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val percentage: Double = 0.0,
    val completed: Boolean = false,
    val lastWatchedEpochMs: Long = 0L,
    val updatedByDeviceId: String = "",
    val preferredAudioOffsetMs: Long = 0L
) {
    val uniqueKey: String
        get() = if (season != null && episode != null && season > 0 && episode > 0) {
            "$mediaId:s${season}e${episode}"
        } else {
            mediaId
        }

    val remainingMs: Long
        get() = (durationMs - positionMs).coerceAtLeast(0L)
}

@Serializable
enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

@Serializable
data class DownloadItem(
    val id: String,
    val mediaId: String,
    val title: String,
    val posterUrl: String? = null,
    val state: DownloadState = DownloadState.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val qualityLabel: String = "1080p",
    val localPath: String? = null,
    val errorMessage: String? = null
)

@Serializable
data class PersonalServerConfig(
    val id: String,
    val name: String,
    val serverType: String, // JELLYFIN or EMBY
    val baseUrl: String,
    val username: String = "",
    val accessToken: String = "",
    val userId: String = "",
    val enabled: Boolean = true,
    val lastSyncedEpochMs: Long = 0L
)

@Serializable
data class DeviceRecord(
    val deviceId: String,
    val deviceName: String,
    val platform: String = "Android",
    val appVersion: String = "1.0.0",
    val lastActiveEpochMs: Long = 0L,
    val osVersion: String = ""
)

@Serializable
data class AppRemoteConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val minSupportedVersion: String = "1.0.0",
    val latestVersion: String = "1.0.0",
    val forceUpdate: Boolean = false,
    val featureCloudSync: Boolean = true,
    val featureCrossSourceAudio: Boolean = true,
    val featureLiveTv: Boolean = true
)

@Serializable
data class SyncStatusSummary(
    val state: String = "idle", // idle, syncing, synced, verification_required, setup_needed, offline, error
    val lastSyncedEpochMs: Long = 0L,
    val pendingOperations: Int = 0,
    val lastError: String? = null,
    val estimatedDailyReads: Int = 0,
    val estimatedDailyWrites: Int = 0,
    val databaseId: String = "default"
)

data class FirebaseConnectionDiagnostics(
    val isAppConfigured: Boolean = false,
    val projectId: String? = null,
    val databaseId: String = "default",
    val hasWebClientId: Boolean = false,
    val isEmulatorActive: Boolean = false,
    val emulatorHost: String? = null,
    val isSignedIn: Boolean = false,
    val isEmailVerified: Boolean = false,
    val authProvider: String? = null,
    val statusText: String = "Setup needed",
    val detailText: String = "Add google-services.json or connect Firebase Emulator"
)

data class GuestMigrationPromptState(
    val uid: String,
    val watchlistCount: Int = 0,
    val favoritesCount: Int = 0,
    val continueWatchingCount: Int = 0,
    val customExtensionsCount: Int = 0
) {
    val totalCount: Int
        get() = watchlistCount + favoritesCount + continueWatchingCount + customExtensionsCount
}
