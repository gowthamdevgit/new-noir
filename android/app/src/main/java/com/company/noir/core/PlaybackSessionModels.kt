package com.company.noir.core

import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.WatchProgress
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * Separates what kind of media is playing from how it is transported so Live TV
 * can never display torrent preparation states or inherit VOD resume logic.
 */
enum class PlaybackContentType {
    DIRECT_VIDEO,
    TORRENT,
    HLS,
    DASH,
    LIVE_TV,
    LOCAL_FILE
}

enum class PlaybackTransportType {
    HTTP_PROGRESSIVE,
    HLS_STREAM,
    DASH_STREAM,
    TORRENT_P2P,
    LOCAL_URI,
    EXTERNAL_HANDOFF
}

enum class PlaybackLifecycleState {
    IDLE,
    RESOLVING,
    PREPARING_TORRENT,
    PREPARING_DIRECT_STREAM,
    PREPARING_LIVE_TV,
    PREPARING_EXTERNAL_AUDIO,
    SYNCHRONIZING,
    BUFFERING,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
    RELEASED
}

object PlaybackClassifier {
    fun classifyContentType(stream: StreamSource, mediaType: MediaType): PlaybackContentType {
        if (stream.isLive || mediaType == MediaType.LIVE) return PlaybackContentType.LIVE_TV
        val url = stream.url.orEmpty()
        if (url.startsWith("content://", ignoreCase = true) || url.startsWith("file://", ignoreCase = true)) {
            return PlaybackContentType.LOCAL_FILE
        }
        if (stream.isTorrent || stream.format == StreamFormat.MAGNET || !stream.infoHash.isNullOrBlank()) {
            // Even when a cached HTTP link exists, treat P2P/magnet-only as TORRENT;
            // cached debrid direct links are classified by container/protocol.
            if (url.isBlank() || url.startsWith("magnet:", ignoreCase = true) || !stream.isCached) {
                return PlaybackContentType.TORRENT
            }
        }
        val lowerUrl = url.lowercase()
        return when {
            stream.format == StreamFormat.HLS || lowerUrl.contains(".m3u8") -> PlaybackContentType.HLS
            stream.format == StreamFormat.DASH || lowerUrl.contains(".mpd") -> PlaybackContentType.DASH
            else -> PlaybackContentType.DIRECT_VIDEO
        }
    }

    fun classifyTransportType(stream: StreamSource, contentType: PlaybackContentType): PlaybackTransportType {
        return when (contentType) {
            PlaybackContentType.LOCAL_FILE -> PlaybackTransportType.LOCAL_URI
            PlaybackContentType.TORRENT -> {
                // Route all valid torrent/magnet/infoHash sources through NOIR's internal libtorrent engine.
                PlaybackTransportType.TORRENT_P2P
            }
            PlaybackContentType.HLS -> PlaybackTransportType.HLS_STREAM
            PlaybackContentType.DASH -> PlaybackTransportType.DASH_STREAM
            PlaybackContentType.LIVE_TV -> {
                val lowerUrl = stream.url.orEmpty().lowercase()
                when {
                    lowerUrl.contains(".m3u8") || stream.format == StreamFormat.HLS -> PlaybackTransportType.HLS_STREAM
                    lowerUrl.contains(".mpd") || stream.format == StreamFormat.DASH -> PlaybackTransportType.DASH_STREAM
                    else -> PlaybackTransportType.HTTP_PROGRESSIVE
                }
            }
            PlaybackContentType.DIRECT_VIDEO -> PlaybackTransportType.HTTP_PROGRESSIVE
        }
    }

    fun initialPreparingState(contentType: PlaybackContentType): PlaybackLifecycleState {
        return when (contentType) {
            PlaybackContentType.LIVE_TV -> PlaybackLifecycleState.PREPARING_LIVE_TV
            PlaybackContentType.TORRENT -> PlaybackLifecycleState.PREPARING_TORRENT
            PlaybackContentType.HLS,
            PlaybackContentType.DASH,
            PlaybackContentType.DIRECT_VIDEO,
            PlaybackContentType.LOCAL_FILE -> PlaybackLifecycleState.PREPARING_DIRECT_STREAM
        }
    }
}

object PlaybackStatusMessages {
    fun messageFor(contentType: PlaybackContentType, state: PlaybackLifecycleState): String? {
        return when (contentType) {
            PlaybackContentType.LIVE_TV -> when (state) {
                PlaybackLifecycleState.RESOLVING,
                PlaybackLifecycleState.PREPARING_LIVE_TV -> "Connecting to channel..."
                PlaybackLifecycleState.PREPARING_DIRECT_STREAM -> "Loading live stream..."
                PlaybackLifecycleState.BUFFERING -> "Buffering..."
                PlaybackLifecycleState.ERROR -> "Channel unavailable."
                else -> null
            }
            PlaybackContentType.TORRENT -> when (state) {
                PlaybackLifecycleState.RESOLVING -> "Fetching metadata..."
                PlaybackLifecycleState.PREPARING_TORRENT -> "Preparing torrent..."
                PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO -> "Preparing external audio..."
                PlaybackLifecycleState.SYNCHRONIZING -> "Synchronizing audio & video..."
                PlaybackLifecycleState.BUFFERING -> "Buffering video..."
                PlaybackLifecycleState.ERROR -> "Torrent playback unavailable."
                else -> null
            }
            else -> when (state) {
                PlaybackLifecycleState.RESOLVING -> "Resolving stream..."
                PlaybackLifecycleState.PREPARING_DIRECT_STREAM -> "Loading stream..."
                PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO -> "Preparing external audio..."
                PlaybackLifecycleState.SYNCHRONIZING -> "Synchronizing audio & video..."
                PlaybackLifecycleState.BUFFERING -> "Buffering..."
                PlaybackLifecycleState.ERROR -> "Playback failed for this stream source."
                else -> null
            }
        }
    }
}

/**
 * Generates monotonically increasing playback session IDs and rejects stale callbacks
 * from previous movies, torrents, or live channels.
 */
class PlaybackSessionGuard {
    private val counter = AtomicLong(0L)

    @Volatile
    var activeSessionId: Long = 0L
        private set

    @Volatile
    var activeContentType: PlaybackContentType? = null
        private set

    fun startSession(contentType: PlaybackContentType): Long {
        val next = counter.incrementAndGet()
        activeSessionId = next
        activeContentType = contentType
        return next
    }

    fun endSession(sessionId: Long? = null) {
        if (sessionId == null || sessionId == activeSessionId) {
            activeSessionId = counter.incrementAndGet()
            activeContentType = null
        }
    }

    fun isCurrent(sessionId: Long): Boolean = sessionId > 0L && sessionId == activeSessionId

    /**
     * Prevents torrent states/messages from ever leaking into a Live TV session.
     */
    fun sanitizeState(contentType: PlaybackContentType, requested: PlaybackLifecycleState): PlaybackLifecycleState {
        if (contentType == PlaybackContentType.LIVE_TV && requested == PlaybackLifecycleState.PREPARING_TORRENT) {
            return PlaybackLifecycleState.PREPARING_LIVE_TV
        }
        if (contentType != PlaybackContentType.TORRENT && requested == PlaybackLifecycleState.PREPARING_TORRENT) {
            return PlaybackLifecycleState.PREPARING_DIRECT_STREAM
        }
        return requested
    }
}

object HistoryKeyBuilder {
    fun progressCompositeKey(
        profileId: String,
        mediaId: String,
        season: Int? = null,
        episode: Int? = null
    ): String {
        val safeProfile = profileId.ifBlank { "default" }
        val safeMedia = mediaId.trim()
        return if (season != null && episode != null && season > 0 && episode > 0) {
            "$safeProfile:$safeMedia:s${season}e${episode}"
        } else {
            "$safeProfile:$safeMedia"
        }
    }

    fun progressItemId(
        mediaId: String,
        season: Int? = null,
        episode: Int? = null
    ): String {
        val safeMedia = mediaId.trim()
        return if (season != null && episode != null && season > 0 && episode > 0) {
            "$safeMedia:s${season}e${episode}"
        } else {
            safeMedia
        }
    }

    fun audioSyncCompositeKey(
        profileId: String,
        mediaId: String,
        season: Int? = null,
        episode: Int? = null,
        videoSourceId: String? = null,
        audioSourceId: String? = null,
        audioTrackId: String? = null
    ): String {
        val base = progressCompositeKey(profileId, mediaId, season, episode)
        val vid = videoSourceId?.trim()?.takeIf { it.isNotEmpty() } ?: "default_v"
        val aud = audioSourceId?.trim()?.takeIf { it.isNotEmpty() } ?: "embedded_a"
        val trackSuffix = audioTrackId?.trim()?.takeIf { it.isNotEmpty() }?.let { "|t:${it.take(48)}" }.orEmpty()
        return "$base|v:${vid.take(64)}|a:${aud.take(64)}$trackSuffix"
    }
}

sealed interface ResumeDecision {
    data object StartAtZero : ResumeDecision
    data class PromptResume(val savedPositionMs: Long, val durationMs: Long) : ResumeDecision
    data class PreservePositionForSourceSwitch(val currentPositionMs: Long) : ResumeDecision
}

object ResumePolicy {
    private const val MIN_RESUME_MS = 15_000L

    fun decide(
        isLive: Boolean,
        isSameActiveSessionSwitch: Boolean,
        currentActivePositionMs: Long,
        explicitStartFromBeginning: Boolean,
        savedProgress: WatchProgress?,
        targetMediaId: String,
        targetSeason: Int?,
        targetEpisode: Int?,
        completionThresholdPercent: Int = 95
    ): ResumeDecision {
        if (isLive) return ResumeDecision.StartAtZero
        if (isSameActiveSessionSwitch) {
            return ResumeDecision.PreservePositionForSourceSwitch(currentActivePositionMs.coerceAtLeast(0L))
        }
        if (explicitStartFromBeginning) return ResumeDecision.StartAtZero
        if (savedProgress == null) return ResumeDecision.StartAtZero

        // Strict content identity match (never reuse another movie or another episode's timestamp).
        val sameMedia = savedProgress.mediaId == targetMediaId
        val sameSeason = (savedProgress.season ?: 0) == (targetSeason ?: 0)
        val sameEpisode = (savedProgress.episode ?: 0) == (targetEpisode ?: 0)
        if (!sameMedia || !sameSeason || !sameEpisode) return ResumeDecision.StartAtZero

        if (savedProgress.completed) return ResumeDecision.StartAtZero
        if (savedProgress.positionMs < MIN_RESUME_MS) return ResumeDecision.StartAtZero
        val duration = savedProgress.durationMs
        if (duration > 0L) {
            val pct = (savedProgress.positionMs.toDouble() / duration.toDouble()) * 100.0
            if (pct >= completionThresholdPercent.coerceIn(50, 99)) {
                return ResumeDecision.StartAtZero
            }
        }
        return ResumeDecision.PromptResume(savedProgress.positionMs, duration)
    }

    fun shouldSaveProgress(
        isLive: Boolean,
        lifecycleState: PlaybackLifecycleState,
        positionMs: Long,
        durationMs: Long,
        hadError: Boolean
    ): Boolean {
        if (isLive || hadError) return false
        if (durationMs <= 0L || positionMs < 3_000L) return false
        return when (lifecycleState) {
            PlaybackLifecycleState.PLAYING,
            PlaybackLifecycleState.PAUSED,
            PlaybackLifecycleState.ENDED -> true
            PlaybackLifecycleState.IDLE,
            PlaybackLifecycleState.RESOLVING,
            PlaybackLifecycleState.PREPARING_TORRENT,
            PlaybackLifecycleState.PREPARING_DIRECT_STREAM,
            PlaybackLifecycleState.PREPARING_LIVE_TV,
            PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO,
            PlaybackLifecycleState.SYNCHRONIZING,
            PlaybackLifecycleState.BUFFERING,
            PlaybackLifecycleState.ERROR,
            PlaybackLifecycleState.RELEASED -> false
        }
    }
}

enum class VerticalGestureSide { LEFT_BRIGHTNESS, RIGHT_VOLUME }

object GestureMath {
    const val MIN_BRIGHTNESS = 0.02f
    const val MAX_BRIGHTNESS = 1.0f

    fun classifySide(x: Float, width: Float): VerticalGestureSide {
        return if (x < width * 0.5f) VerticalGestureSide.LEFT_BRIGHTNESS
        else VerticalGestureSide.RIGHT_VOLUME
    }

    /**
     * Converts vertical drag delta (positive dragY = down, negative dragY = up)
     * into a normalized value in `minValue..maxValue`.
     */
    fun applyVerticalDelta(
        startNormalized: Float,
        dragDeltaY: Float,
        surfaceHeightPx: Float,
        sensitivity: Float = 1.25f,
        minValue: Float = 0f,
        maxValue: Float = 1f
    ): Float {
        if (surfaceHeightPx <= 1f) return startNormalized.coerceIn(minValue, maxValue)
        val deltaFraction = (-dragDeltaY / surfaceHeightPx) * sensitivity
        return (startNormalized + deltaFraction).coerceIn(minValue, maxValue)
    }

    fun brightnessToPercent(brightness: Float): Int =
        (brightness.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)

    fun volumeToIndex(normalized: Float, maxVolume: Int): Int {
        if (maxVolume <= 0) return 0
        return kotlin.math.round(normalized.coerceIn(0f, 1f) * maxVolume).toInt().coerceIn(0, maxVolume)
    }

    fun volumeToPercent(index: Int, maxVolume: Int): Int {
        if (maxVolume <= 0) return 0
        return ((index.toFloat() / maxVolume.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    fun horizontalSeekOffsetMs(
        dragDeltaX: Float,
        surfaceWidthPx: Float,
        maxSpanMs: Long = 180_000L
    ): Long {
        if (surfaceWidthPx <= 1f) return 0L
        val fraction = (dragDeltaX / surfaceWidthPx).coerceIn(-1f, 1f)
        return (fraction * maxSpanMs).toLong()
    }
}

object AspectRatioLayoutMath {
    /**
     * Target container aspect ratio override for modes that enforce a fixed frame ratio
     * before applying Fit/Fill/Zoom. Returns null when filling the full screen surface.
     */
    fun containerAspectRatio(mode: AspectRatioMode, naturalVideoRatio: Float?): Float? {
        return when (mode) {
            AspectRatioMode.RATIO_16_9 -> 16f / 9f
            AspectRatioMode.RATIO_4_3 -> 4f / 3f
            AspectRatioMode.RATIO_21_9 -> 21f / 9f
            AspectRatioMode.ORIGINAL -> naturalVideoRatio?.takeIf { it.isFinite() && it in 0.4f..4.0f }
            AspectRatioMode.FIT,
            AspectRatioMode.FILL,
            AspectRatioMode.ZOOM,
            AspectRatioMode.STRETCH -> null
        }
    }

    /**
     * Returns true only when stretch mode is explicitly selected by the user.
     */
    fun isStretched(mode: AspectRatioMode): Boolean {
        return mode == AspectRatioMode.FILL || mode == AspectRatioMode.STRETCH
    }

    fun nextMode(current: AspectRatioMode): AspectRatioMode {
        val order = listOf(
            AspectRatioMode.FIT,
            AspectRatioMode.FILL,
            AspectRatioMode.ZOOM,
            AspectRatioMode.STRETCH,
            AspectRatioMode.ORIGINAL,
            AspectRatioMode.RATIO_16_9,
            AspectRatioMode.RATIO_4_3
        )
        val idx = order.indexOf(current)
        return order[(idx + 1) % order.size]
    }

    fun formatRemainingLabel(positionMs: Long, durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val remaining = (durationMs - positionMs).coerceAtLeast(0L)
        return "-${TimeFormatters.formatDurationMs(remaining)}"
    }

    fun isCutMismatch(videoDurationMs: Long, audioDurationMs: Long, toleranceMs: Long = 5_000L): Boolean {
        if (videoDurationMs <= 0L || audioDurationMs <= 0L) return false
        return abs(videoDurationMs - audioDurationMs) > toleranceMs
    }
}
