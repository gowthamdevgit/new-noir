package com.company.noir.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "library_items")
data class LibraryItemEntity(
    @PrimaryKey val compositeKey: String, // "${profileId}:${bucket}:${mediaId}"
    val profileId: String,
    val bucket: String, // watchlist, favorites, history
    val mediaId: String,
    val title: String,
    val type: String,
    val year: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Double? = null,
    val isTamilNative: Boolean = false,
    val addedAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val payloadJson: String
)

@Entity(tableName = "watch_progress")
data class WatchProgressEntity(
    @PrimaryKey val compositeKey: String, // "${profileId}:${mediaId}"
    val profileId: String,
    val mediaId: String,
    val title: String,
    val type: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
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
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val compositeKey: String, // "${profileId}:${normalizedQuery}"
    val profileId: String,
    val query: String,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "extensions")
data class ExtensionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val manifestUrl: String,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val priority: Int = 50,
    val lastCheckedEpochMs: Long = 0L,
    val payloadJson: String
)

@Entity(tableName = "live_channels")
data class LiveChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val groupName: String,
    val category: String,
    val playlistId: String,
    val isFavorite: Boolean = false,
    val isTamil: Boolean = false,
    val isSports: Boolean = false,
    val logoUrl: String? = null,
    val payloadJson: String
)

@Entity(tableName = "live_playlists")
data class LivePlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val epgUrl: String? = null,
    val channelCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L,
    val isBuiltIn: Boolean = false,
    val enabled: Boolean = true
)

@Entity(tableName = "audio_sync_configs")
data class AudioSyncConfigEntity(
    @PrimaryKey val compositeKey: String, // "${profileId}:${mediaId}"
    val profileId: String,
    val mediaId: String,
    val audioOffsetMs: Long = 0L,
    val playbackSpeedRatio: Float = 1.0f,
    val languageLabel: String = "Tamil",
    val anchorsJson: String = "[]",
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_external_audio")
data class SavedExternalAudioEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val contentId: String,
    val tmdbId: Int? = null,
    val imdbId: String? = null,
    val movieTitle: String,
    val posterUrl: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val sourceIdentifier: String,
    val audioTrackId: String,
    val language: String,
    val codec: String? = null,
    val channels: String? = null,
    val bitrate: Int? = null,
    val durationMs: Long = 0L,
    val audioOffsetMs: Long = 0L,
    val relativeFilePath: String,
    val fileSize: Long = 0L,
    val downloadStatus: String = "READY", // READY, DOWNLOADING, FAILED
    val downloadedBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L
)
