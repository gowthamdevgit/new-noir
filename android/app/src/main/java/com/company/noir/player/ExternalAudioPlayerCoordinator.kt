package com.company.noir.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import com.company.noir.core.AudioSyncCoordinator
import com.company.noir.core.AudioSyncSnapshot
import com.company.noir.core.DriftCorrectionAction
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.NoirLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class AudioVerificationTelemetry(
    val isAudioTrackSelected: Boolean = false,
    val isDecoderInitialized: Boolean = false,
    val isAudioSinkReady: Boolean = false,
    val isAudioPosAdvancing: Boolean = false,
    val decoderName: String? = null,
    val inputFormatLabel: String? = null,
    val sampleRateHz: Int? = null,
    val channelCount: Int? = null,
    val bitrateKbps: Int? = null,
    val underrunCount: Int = 0,
    val audioError: String? = null,
    val isDualClockActive: Boolean = false
) {
    val isVerifiedProducingAudio: Boolean
        get() = audioError == null && isAudioTrackSelected &&
            (isDecoderInitialized || isAudioSinkReady || isAudioPosAdvancing)
}

data class VideoTelemetry(
    val decoderName: String? = null,
    val videoCodecLabel: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val bitrateKbps: Int? = null,
    val frameRate: Float? = null,
    val videoError: String? = null
)

/**
 * Coordinates single-clock merged playback AND dual-clock synchronized audio playback when
 * negative audio offsets (`< 0 ms`), progressive `.mka` extraction, or incompatible source
 * period layouts prevent direct `MergingMediaSource` merging.
 *
 * Also observes Media3 [AnalyticsListener] events from the active audio pipeline so Noir
 * NEVER displays an external audio connection success until actual decoded audio tracks,
 * MediaCodec initialization, and AudioTrack output are verified.
 */
@OptIn(UnstableApi::class)
class ExternalAudioPlayerCoordinator(
    private val context: Context,
    private val primaryPlayer: ExoPlayer,
    private val primaryDelayProcessor: AudioDelayProcessor,
    enableHardwareDecoding: Boolean = true
) {
    private val audioOnlyDelayProcessor = AudioDelayProcessor()
    private val secondaryAudioPlayer: ExoPlayer = NoirMediaSourceFactory.createAudioOnlyExoPlayer(
        context = context,
        audioDelayProcessor = audioOnlyDelayProcessor,
        enableHardwareDecoding = enableHardwareDecoding
    )

    private val syncCoordinator = AudioSyncCoordinator { msg ->
        NoirLogger.d(NoirLogger.TAG_MEDIA_CLOCK, msg)
    }

    private val _audioTelemetry = MutableStateFlow(AudioVerificationTelemetry())
    val audioTelemetry: StateFlow<AudioVerificationTelemetry> = _audioTelemetry.asStateFlow()

    private val _videoTelemetry = MutableStateFlow(VideoTelemetry())
    val videoTelemetry: StateFlow<VideoTelemetry> = _videoTelemetry.asStateFlow()

    private val _syncSnapshot = MutableStateFlow(AudioSyncSnapshot())
    val syncSnapshot: StateFlow<AudioSyncSnapshot> = _syncSnapshot.asStateFlow()

    private val _seekStatusMessage = MutableStateFlow<String?>(null)
    val seekStatusMessage: StateFlow<String?> = _seekStatusMessage.asStateFlow()

    @Volatile
    private var seekRequestGeneration: Long = 0L

    @Volatile
    var isDualModeActive: Boolean = false
        private set

    @Volatile
    private var pausedByAudioBuffering: Boolean = false

    @Volatile
    private var userWantsPlay: Boolean = true

    @Volatile
    private var basePlaybackSpeed: Float = 1.0f

    @Volatile
    private var currentDelayOffsetMs: Long = 0L

    @Volatile
    private var windowBaseOffsetMs: Long = 0L

    @Volatile
    private var targetLanguage: String = "Tamil"

    @Volatile
    private var isSecondaryBuffering: Boolean = false

    @Volatile
    private var activeAudioListener: AnalyticsListener? = null

    private var onDualAudioErrorCallback: ((String) -> Unit)? = null

    private val primaryAnalytics = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            _videoTelemetry.value = _videoTelemetry.value.copy(decoderName = decoderName)
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
        ) {
            _videoTelemetry.value = _videoTelemetry.value.copy(
                videoCodecLabel = format.sampleMimeType?.substringAfter('/')?.uppercase(),
                width = format.width.coerceAtLeast(0),
                height = format.height.coerceAtLeast(0),
                bitrateKbps = if (format.bitrate > 0) format.bitrate / 1000 else null,
                frameRate = format.frameRate.takeIf { it > 0f }
            )
        }

        override fun onVideoCodecError(eventTime: AnalyticsListener.EventTime, videoCodecError: Exception) {
            _videoTelemetry.value = _videoTelemetry.value.copy(videoError = videoCodecError.localizedMessage)
        }

        override fun onAudioEnabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
            if (!isDualModeActive) {
                NoirLogger.i(NoirLogger.TAG_AUDIO_RENDERER, "Primary/Merged audio renderer enabled")
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            if (!isDualModeActive) {
                NoirLogger.i(NoirLogger.TAG_AUDIO_RENDERER, "Audio decoder initialized: $decoderName")
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    isDecoderInitialized = true,
                    decoderName = decoderName,
                    audioError = null
                )
            }
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
        ) {
            if (!isDualModeActive) {
                val badge = ExternalAudioMatcher.buildCompactFormatBadge(
                    format.sampleMimeType,
                    format.codecs,
                    format.channelCount
                ) ?: format.sampleMimeType
                val kbps = if (format.bitrate > 0) format.bitrate / 1000 else null
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    inputFormatLabel = badge,
                    sampleRateHz = format.sampleRate.takeIf { it > 0 },
                    channelCount = format.channelCount.takeIf { it > 0 },
                    bitrateKbps = kbps
                )
            }
        }

        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig
        ) {
            if (!isDualModeActive) {
                NoirLogger.i(
                    NoirLogger.TAG_AUDIO_RENDERER,
                    "AudioTrack initialized rate=${audioTrackConfig.sampleRate} ch=${audioTrackConfig.channelConfig} enc=${audioTrackConfig.encoding}"
                )
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    isAudioSinkReady = true,
                    audioError = null
                )
            }
        }

        override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
            if (!isDualModeActive) {
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    isAudioPosAdvancing = true,
                    audioError = null
                )
            }
        }

        override fun onAudioUnderrun(
            eventTime: AnalyticsListener.EventTime,
            bufferSize: Int,
            bufferSizeMs: Long,
            elapsedSinceLastFeedMs: Long
        ) {
            if (!isDualModeActive) {
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    underrunCount = _audioTelemetry.value.underrunCount + 1
                )
            }
        }

        override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
            if (!isDualModeActive) {
                NoirLogger.e(NoirLogger.TAG_AUDIO_RENDERER, "AudioSink error on primary player", audioSinkError)
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    audioError = audioSinkError.localizedMessage ?: "Audio sink initialization failed."
                )
            }
        }

        override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
            if (!isDualModeActive) {
                NoirLogger.e(NoirLogger.TAG_AUDIO_RENDERER, "AudioCodec error on primary player", audioCodecError)
                _audioTelemetry.value = _audioTelemetry.value.copy(
                    audioError = audioCodecError.localizedMessage ?: "Audio decoder initialization failed."
                )
            }
        }

        override fun onTracksChanged(eventTime: AnalyticsListener.EventTime, tracks: Tracks) {
            if (!isDualModeActive) {
                val hasSelectedAudio = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                _audioTelemetry.value = _audioTelemetry.value.copy(isAudioTrackSelected = hasSelectedAudio)
            }
        }
    }

    private val secondaryPlayerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (!isDualModeActive) return
            when (state) {
                Player.STATE_BUFFERING -> {
                    isSecondaryBuffering = true
                    if (userWantsPlay && primaryPlayer.isPlaying) {
                        pausedByAudioBuffering = true
                        primaryPlayer.pause()
                        NoirLogger.d(NoirLogger.TAG_BUFFER, "Paused video temporarily while external audio buffers")
                    }
                }
                Player.STATE_READY -> {
                    isSecondaryBuffering = false
                    _seekStatusMessage.value = null
                    // Mute primary embedded audio ONLY NOW that external audio is genuinely ready to play!
                    NoirMediaSourceFactory.mutePrimaryAudioOnly(primaryPlayer)
                    val videoPos = primaryPlayer.currentPosition.coerceAtLeast(0L)
                    val targetAudio = mapVideoToAudioStreamPos(videoPos)
                    val audioDur = secondaryAudioPlayer.duration.takeIf { it > 0L }
                    val actualAudio = secondaryAudioPlayer.currentPosition.coerceAtLeast(0L)
                    val clampedTarget = if (audioDur != null) {
                        targetAudio.coerceAtMost((audioDur - 150L).coerceAtLeast(0L))
                    } else targetAudio

                    if (audioDur != null && targetAudio >= audioDur) {
                        // Video is past end of shorter external audio track; do not restart from 0 or loop.
                        secondaryAudioPlayer.pause()
                    } else if (abs(actualAudio - clampedTarget) > 150L) {
                        secondaryAudioPlayer.seekTo(clampedTarget)
                    }
                    secondaryAudioPlayer.playbackParameters = PlaybackParameters(basePlaybackSpeed)
                    val shouldResume = (pausedByAudioBuffering || primaryPlayer.isPlaying) && userWantsPlay
                    pausedByAudioBuffering = false
                    if (shouldResume) {
                        if (!primaryPlayer.isPlaying && primaryPlayer.playWhenReady) {
                            primaryPlayer.play()
                        }
                        if (audioDur == null || targetAudio < audioDur) {
                            secondaryAudioPlayer.play()
                        }
                        NoirLogger.d(NoirLogger.TAG_MEDIA_CLOCK, "Resumed video & external audio synchronized at ${videoPos}ms")
                    } else {
                        secondaryAudioPlayer.pause()
                    }
                }
                Player.STATE_ENDED -> {
                    isSecondaryBuffering = false
                    if (pausedByAudioBuffering && userWantsPlay) {
                        pausedByAudioBuffering = false
                        primaryPlayer.play()
                    }
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (!isDualModeActive) return
            val selected = NoirMediaSourceFactory.ensurePlayableExternalTrackSelected(
                player = secondaryAudioPlayer,
                tracks = tracks,
                targetLanguage = targetLanguage
            )
            val hasSelected = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } || selected != null
            _audioTelemetry.value = _audioTelemetry.value.copy(isAudioTrackSelected = hasSelected)
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!isDualModeActive) return
            val msg = error.localizedMessage ?: "External audio stream failed."
            android.util.Log.e(
                "NOIR_PLAYER_ERROR",
                "Secondary audio error code=${error.errorCodeName} msg=$msg cause=${error.cause?.message} pos=${secondaryAudioPlayer.currentPosition} dur=${secondaryAudioPlayer.duration}",
                error
            )
            // Roll back safely: restore working original audio so the user is NEVER left with silent video!
            isDualModeActive = false
            isSecondaryBuffering = false
            _seekStatusMessage.value = null
            _audioTelemetry.value = _audioTelemetry.value.copy(audioError = msg, isDualClockActive = false)
            NoirMediaSourceFactory.restorePrimaryAudio(primaryPlayer, targetLanguage)
            if (pausedByAudioBuffering && userWantsPlay) {
                pausedByAudioBuffering = false
                if (!primaryPlayer.isPlaying && primaryPlayer.playWhenReady) {
                    primaryPlayer.play()
                }
            }
            android.util.Log.w("NOIR_AUDIO_FALLBACK", "Restored primary audio after external audio failure: ${error.errorCodeName}")
            onDualAudioErrorCallback?.invoke("External audio failed (${error.errorCodeName}). Restored original audio.")
        }
    }

    private val secondaryAnalytics = object : AnalyticsListener {
        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            NoirLogger.i(NoirLogger.TAG_AUDIO_RENDERER, "Dual external audio decoder initialized: $decoderName")
            _audioTelemetry.value = _audioTelemetry.value.copy(
                isDecoderInitialized = true,
                decoderName = decoderName,
                audioError = null
            )
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
        ) {
            val badge = ExternalAudioMatcher.buildCompactFormatBadge(
                format.sampleMimeType,
                format.codecs,
                format.channelCount
            ) ?: format.sampleMimeType
            val kbps = if (format.bitrate > 0) format.bitrate / 1000 else null
            _audioTelemetry.value = _audioTelemetry.value.copy(
                inputFormatLabel = badge,
                sampleRateHz = format.sampleRate.takeIf { it > 0 },
                channelCount = format.channelCount.takeIf { it > 0 },
                bitrateKbps = kbps
            )
        }

        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig
        ) {
            _audioTelemetry.value = _audioTelemetry.value.copy(
                isAudioSinkReady = true,
                audioError = null
            )
        }

        override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
            _audioTelemetry.value = _audioTelemetry.value.copy(
                isAudioPosAdvancing = true,
                audioError = null
            )
        }

        override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
            NoirLogger.e(NoirLogger.TAG_AUDIO_RENDERER, "External audio sink error", audioSinkError)
            _audioTelemetry.value = _audioTelemetry.value.copy(
                audioError = audioSinkError.localizedMessage ?: "External audio sink error."
            )
        }

        override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
            NoirLogger.e(NoirLogger.TAG_AUDIO_RENDERER, "External audio codec error", audioCodecError)
            _audioTelemetry.value = _audioTelemetry.value.copy(
                audioError = audioCodecError.localizedMessage ?: "Unsupported external audio codec."
            )
        }
    }

    init {
        primaryPlayer.addAnalyticsListener(primaryAnalytics)
        secondaryAudioPlayer.addListener(secondaryPlayerListener)
        secondaryAudioPlayer.addAnalyticsListener(secondaryAnalytics)
        activeAudioListener = secondaryAnalytics
    }

    fun resetTelemetry(isDual: Boolean) {
        _audioTelemetry.value = AudioVerificationTelemetry(isDualClockActive = isDual)
    }

    fun configureDualClockExternalAudio(
        audioUri: String,
        audioHeaders: Map<String, String>,
        customDataSourceFactory: DataSource.Factory?,
        preferredLanguage: String,
        initialVideoPositionMs: Long,
        delayOffsetMs: Long,
        windowStartBaseMs: Long,
        playbackSpeed: Float,
        shouldPlay: Boolean,
        onError: (String) -> Unit
    ) {
        isDualModeActive = true
        pausedByAudioBuffering = false
        targetLanguage = preferredLanguage
        currentDelayOffsetMs = delayOffsetMs
        windowBaseOffsetMs = windowStartBaseMs
        basePlaybackSpeed = playbackSpeed
        userWantsPlay = shouldPlay
        onDualAudioErrorCallback = onError

        resetTelemetry(isDual = true)

        // Do NOT mute primary embedded audio here — wait until secondary audio reaches STATE_READY
        // so the user is never left with silent video if the external audio fails to parse or load.

        val audioSource = NoirMediaSourceFactory.buildAudioOnlyMediaSource(
            context = context,
            audioUrl = audioUri,
            audioHeaders = audioHeaders,
            customDataSourceFactory = customDataSourceFactory
        )

        NoirMediaSourceFactory.prepareTrackSelectorForExternalAudio(secondaryAudioPlayer, preferredLanguage)
        audioOnlyDelayProcessor.setDelayMs(0L) // dual-player uses timeline mapping so even negative/positive are instant!

        // Note: noir delay convention (+ms = audio later, -ms = audio earlier) maps to advance = -delayOffsetMs
        syncCoordinator.offsetMs = -delayOffsetMs - windowBaseOffsetMs
        val rawTargetPos = mapVideoToAudioStreamPos(initialVideoPositionMs)
        // Avoid seeking inside an unindexed growing progressive MKA stream right at startup;
        // once finalized or when offset is small, start smoothly at 0ms and let sync lock adjust.
        val isProgressiveFactory = customDataSourceFactory != null
        val startPos = if (isProgressiveFactory && rawTargetPos < 5_000L) 0L else rawTargetPos

        secondaryAudioPlayer.volume = 1.0f
        secondaryAudioPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        secondaryAudioPlayer.setMediaSource(audioSource, startPos)
        secondaryAudioPlayer.prepare()
        secondaryAudioPlayer.playWhenReady = shouldPlay

        android.util.Log.i(
            "NOIR_AUDIO_MERGE",
            "Dual-clock started vidPos=${initialVideoPositionMs}ms -> audioStart=${startPos}ms (rawTarget=${rawTargetPos}ms offset=${delayOffsetMs}ms windowBase=${windowBaseOffsetMs}ms progressive=$isProgressiveFactory play=$shouldPlay)"
        )
    }

    fun disableDualClockAndRestoreSingle(preferredEmbeddedLang: String) {
        val wasDual = isDualModeActive
        isDualModeActive = false
        pausedByAudioBuffering = false
        isSecondaryBuffering = false
        onDualAudioErrorCallback = null
        secondaryAudioPlayer.stop()
        secondaryAudioPlayer.clearMediaItems()
        syncCoordinator.reset()
        windowBaseOffsetMs = 0L
        resetTelemetry(isDual = false)
        if (wasDual) {
            NoirMediaSourceFactory.restorePrimaryAudio(primaryPlayer, preferredEmbeddedLang)
        }
    }

    fun updateDelayOffsetMs(newDelayMs: Long) {
        currentDelayOffsetMs = newDelayMs
        if (isDualModeActive) {
            syncCoordinator.offsetMs = -newDelayMs - windowBaseOffsetMs
            val videoPos = primaryPlayer.currentPosition.coerceAtLeast(0L)
            val targetAudio = mapVideoToAudioStreamPos(videoPos)
            val curAudio = secondaryAudioPlayer.currentPosition.coerceAtLeast(0L)
            if (abs(curAudio - targetAudio) > 80L) {
                secondaryAudioPlayer.seekTo(targetAudio)
            }
            NoirLogger.d(NoirLogger.TAG_AUDIO_SYNC, "Dual-clock live delay applied: ${newDelayMs}ms (audioPos=${targetAudio}ms)")
        } else {
            primaryDelayProcessor.setDelayMs(newDelayMs.coerceAtLeast(0L))
        }
    }

    fun onPrimarySeek(targetVideoPosMs: Long) {
        if (!isDualModeActive) return
        val gen = ++seekRequestGeneration
        val targetAudio = mapVideoToAudioStreamPos(targetVideoPosMs)
        val audioDur = secondaryAudioPlayer.duration.takeIf { it > 0L }
        val wasPlaying = userWantsPlay && primaryPlayer.playWhenReady

        syncCoordinator.beginSeek(targetVideoPosMs, wasPlaying)
        _seekStatusMessage.value = "Preparing audio at ${com.company.noir.core.TimeFormatters.formatDurationMs(targetVideoPosMs)}..."

        if (audioDur != null && targetAudio >= audioDur) {
            secondaryAudioPlayer.pause()
            _seekStatusMessage.value = null
            android.util.Log.i("NOIR_AUDIO_SEEK", "Seek target ${targetAudio}ms past external audio duration ${audioDur}ms (gen=$gen)")
            return
        }

        val clampedAudio = if (audioDur != null) {
            targetAudio.coerceAtMost((audioDur - 150L).coerceAtLeast(0L))
        } else targetAudio

        secondaryAudioPlayer.playbackParameters = PlaybackParameters(basePlaybackSpeed)
        secondaryAudioPlayer.seekTo(clampedAudio)
        if (!wasPlaying) {
            secondaryAudioPlayer.pause()
        }
        android.util.Log.i("NOIR_AUDIO_SEEK", "Mirrored video seek ${targetVideoPosMs}ms -> external audio ${clampedAudio}ms (playing=$wasPlaying gen=$gen)")
    }

    fun clearSeekStatus() {
        _seekStatusMessage.value = null
    }

    fun onPrimaryPlayPauseChanged(wantPlay: Boolean) {
        userWantsPlay = wantPlay
        if (!isDualModeActive) return
        if (!wantPlay) {
            pausedByAudioBuffering = false
            secondaryAudioPlayer.pause()
        } else if (!isSecondaryBuffering) {
            val vPos = primaryPlayer.currentPosition.coerceAtLeast(0L)
            val targetAudio = mapVideoToAudioStreamPos(vPos)
            val aPos = secondaryAudioPlayer.currentPosition.coerceAtLeast(0L)
            if (abs(aPos - targetAudio) > 120L) {
                secondaryAudioPlayer.seekTo(targetAudio)
            }
            secondaryAudioPlayer.playbackParameters = PlaybackParameters(basePlaybackSpeed)
            secondaryAudioPlayer.play()
        }
    }

    fun onPrimarySpeedChanged(newSpeed: Float) {
        basePlaybackSpeed = newSpeed
        if (isDualModeActive) {
            secondaryAudioPlayer.playbackParameters = PlaybackParameters(newSpeed)
        }
    }

    fun onPrimaryBufferingChanged(isVideoBuffering: Boolean) {
        if (!isDualModeActive) return
        if (isVideoBuffering) {
            if (secondaryAudioPlayer.isPlaying) {
                secondaryAudioPlayer.pause()
            }
        } else if (userWantsPlay && !isSecondaryBuffering && primaryPlayer.isPlaying) {
            val target = mapVideoToAudioStreamPos(primaryPlayer.currentPosition.coerceAtLeast(0L))
            val curA = secondaryAudioPlayer.currentPosition.coerceAtLeast(0L)
            if (abs(curA - target) > 100L) {
                secondaryAudioPlayer.seekTo(target)
            }
            secondaryAudioPlayer.play()
        }
    }

    /**
     * Periodic drift check (~250-500ms). Gently trims rate within +-4% before resorting to seek,
     * never hammering `seekTo()` continuously.
     */
    fun tickSyncLock() {
        if (!isDualModeActive) return
        if (isSecondaryBuffering || !primaryPlayer.isPlaying) return

        val vPos = primaryPlayer.currentPosition.coerceAtLeast(0L)
        val aPos = secondaryAudioPlayer.currentPosition.coerceAtLeast(0L)
        val vDur = primaryPlayer.duration.coerceAtLeast(0L)
        val aDur = secondaryAudioPlayer.duration.coerceAtLeast(0L)

        // If video ended or external track ended early cleanly without looping
        if (aDur > 0L && vPos - currentDelayOffsetMs - windowBaseOffsetMs >= aDur) {
            if (secondaryAudioPlayer.isPlaying) secondaryAudioPlayer.pause()
            return
        }

        val eval = syncCoordinator.evaluateTick(
            videoPosMs = vPos,
            audioPosMs = aPos,
            videoDurationMs = vDur,
            audioDurationMs = aDur,
            baseSpeed = basePlaybackSpeed
        )
        _syncSnapshot.value = syncCoordinator.snapshot

        when (eval.action) {
            DriftCorrectionAction.NONE -> {
                if (secondaryAudioPlayer.playbackParameters.speed != basePlaybackSpeed) {
                    secondaryAudioPlayer.playbackParameters = PlaybackParameters(basePlaybackSpeed)
                }
            }
            DriftCorrectionAction.MICRO_SPEED_UP,
            DriftCorrectionAction.MICRO_SLOW_DOWN -> {
                val adj = eval.recommendedRate.coerceIn(0.90f, 2.2f)
                if (abs(secondaryAudioPlayer.playbackParameters.speed - adj) > 0.005f) {
                    secondaryAudioPlayer.playbackParameters = PlaybackParameters(adj)
                }
            }
            DriftCorrectionAction.HARD_SEEK -> {
                val target = mapVideoToAudioStreamPos(vPos)
                secondaryAudioPlayer.playbackParameters = PlaybackParameters(basePlaybackSpeed)
                secondaryAudioPlayer.seekTo(target)
                NoirLogger.i(NoirLogger.TAG_AUDIO_SYNC, "Corrected large drift (${eval.driftMs}ms) -> audio=${target}ms")
            }
        }
    }

    fun getSecondaryPositionMs(): Long = secondaryAudioPlayer.currentPosition.coerceAtLeast(0L)

    fun release() {
        isDualModeActive = false
        primaryPlayer.removeAnalyticsListener(primaryAnalytics)
        secondaryAudioPlayer.removeListener(secondaryPlayerListener)
        secondaryAudioPlayer.removeAnalyticsListener(secondaryAnalytics)
        secondaryAudioPlayer.release()
    }

    private fun mapVideoToAudioStreamPos(videoPosMs: Long): Long {
        val raw = videoPosMs - currentDelayOffsetMs - windowBaseOffsetMs
        return raw.coerceAtLeast(0L)
    }
}
