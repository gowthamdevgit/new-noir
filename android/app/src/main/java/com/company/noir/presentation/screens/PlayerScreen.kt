package com.company.noir.presentation.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.company.noir.core.AspectRatioLayoutMath
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.GestureMath
import com.company.noir.core.NoirLogger
import com.company.noir.core.PlaybackContentType
import com.company.noir.core.PlaybackLifecycleState
import com.company.noir.core.PlaybackStatusMessages
import com.company.noir.core.TimeFormatters
import com.company.noir.core.VerticalGestureSide
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.VideoColorPreset
import com.company.noir.player.AudioDelayProcessor
import com.company.noir.player.EmbeddedAudioTrackRef
import com.company.noir.player.NoirMediaSourceFactory
import com.company.noir.presentation.components.AudioSourceBottomSheet
import com.company.noir.presentation.components.AudioSyncBottomSheet
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.LivePulseBadge
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.PlayerSettingsBottomSheet
import com.company.noir.presentation.components.VideoSourceBottomSheet
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: MainViewModel,
    onClose: () -> Unit,
    onSwitchSource: () -> Unit
) {
    val session by viewModel.playerSession.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val currentSession = session ?: run {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val accent = LocalNoirAccent.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current

    val sessionId = currentSession.playbackSessionId
    val isLive = currentSession.isLive
    val hasExternalAudio = currentSession.hasExternalAudio

    // Single-clock audio delay processor & single ExoPlayer instance (never recreated on recomposition).
    val audioDelayProcessor = remember { AudioDelayProcessor() }
    val exoPlayer = remember {
        NoirMediaSourceFactory.createExoPlayer(
            context = context,
            audioDelayProcessor = audioDelayProcessor,
            bufferProfile = settings.bufferProfile,
            enableHardwareDecoding = settings.hardwareDecoding
        )
    }

    // Track original window brightness so we always restore it cleanly on exit.
    val originalWindowBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }

    var isPlaying by remember(sessionId) { mutableStateOf(true) }
    var isBuffering by remember(sessionId) { mutableStateOf(true) }
    var playbackError by remember(sessionId) { mutableStateOf<String?>(null) }
    var lifecycleState by remember(sessionId) { mutableStateOf(currentSession.lifecycleState) }
    var positionMs by remember(sessionId) { mutableLongStateOf(currentSession.initialPositionMs) }
    var bufferedPositionMs by remember(sessionId) { mutableLongStateOf(0L) }
    var durationMs by remember(sessionId) { mutableLongStateOf(0L) }
    var videoNaturalRatio by remember(sessionId) { mutableStateOf<Float?>(null) }
    var activeResolutionBadge by remember(sessionId) { mutableStateOf(currentSession.primaryStream.resolution) }
    var audioOffsetMs by remember(sessionId, currentSession.sourceVersion) {
        mutableLongStateOf(currentSession.initialAudioOffsetMs)
    }
    var selectedSubtitle by remember(sessionId) { mutableStateOf<SubtitleTrackInfo?>(null) }
    var embeddedAudioTracks by remember(sessionId, currentSession.sourceVersion) {
        mutableStateOf<List<EmbeddedAudioTrackRef>>(emptyList())
    }
    var compatibilityWarning by remember(sessionId, currentSession.sourceVersion) {
        mutableStateOf<String?>(null)
    }

    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var pinchZoomScale by remember { mutableFloatStateOf(1f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var preHoldSpeed by remember { mutableFloatStateOf(1.0f) }
    var isSpeedBoosting by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(settings.defaultAspectRatio) }
    var colorPreset by remember { mutableStateOf(settings.videoEnhancement.preset) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }

    // Sheets & Menus
    var showVideoSourceSheet by remember { mutableStateOf(false) }
    var showAudioSourceSheet by remember { mutableStateOf(false) }
    var showAudioSyncSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSubsDrawer by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    // Gesture HUD overlays
    var brightnessHudPercent by remember { mutableStateOf<Int?>(null) }
    var brightnessHudToken by remember { mutableIntStateOf(0) }
    var volumeHudPercent by remember { mutableStateOf<Int?>(null) }
    var volumeHudToken by remember { mutableIntStateOf(0) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var doubleTapFeedback by remember { mutableStateOf<String?>(null) }
    var doubleTapToken by remember { mutableIntStateOf(0) }
    var lastInteractionToken by remember { mutableIntStateOf(0) }

    // Local audio file picker
    val localAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = resolveDocumentDisplayName(context, uri)
            val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            viewModel.importLocalAudioFile(uri.toString(), displayName, currentPos)
            showAudioSourceSheet = false
        }
    }

    // Apply initial audio offset from async DB lookup when it arrives for this session
    LaunchedEffect(sessionId, currentSession.initialAudioOffsetMs) {
        if (currentSession.initialAudioOffsetMs != audioOffsetMs && audioOffsetMs == 0L) {
            audioOffsetMs = currentSession.initialAudioOffsetMs
            audioDelayProcessor.setDelayMs(audioOffsetMs.coerceAtLeast(0L))
        }
    }

    // Sync MediaSource whenever session, video source, external audio, or subtitle changes.
    // Reuses the SINGLE ExoPlayer clock — never allocates a second audible player.
    LaunchedEffect(
        sessionId,
        currentSession.sourceVersion,
        currentSession.primaryStream.url,
        currentSession.effectiveAudioUrl,
        selectedSubtitle?.id
    ) {
        val url = currentSession.primaryStream.url
        if (url.isNullOrBlank()) {
            val msg = when (currentSession.contentType) {
                PlaybackContentType.TORRENT -> "Torrent magnet link ready. Select an external client or cached stream."
                PlaybackContentType.LIVE_TV -> "Channel unavailable."
                else -> "Stream URL is missing or unsupported."
            }
            playbackError = msg
            isBuffering = false
            lifecycleState = PlaybackLifecycleState.ERROR
            viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ERROR, msg)
            return@LaunchedEffect
        }

        // Reset stale error / progress state cleanly when switching to a brand new session
        playbackError = null
        compatibilityWarning = null
        isBuffering = true
        val initialPrep = currentSession.lifecycleState
        lifecycleState = initialPrep

        val resumePos = if (isLive) {
            0L
        } else if (currentSession.sourceVersion > 0) {
            exoPlayer.currentPosition.takeIf { it > 0L } ?: currentSession.initialPositionMs
        } else {
            currentSession.initialPositionMs.coerceAtLeast(0L)
        }

        val negClipMs = if (audioOffsetMs < 0L) audioOffsetMs else 0L
        audioDelayProcessor.setDelayMs(audioOffsetMs.coerceAtLeast(0L))

        val mediaSource = runCatching {
            NoirMediaSourceFactory.buildMediaSource(
                context = context,
                videoUrl = url,
                videoHeaders = currentSession.primaryStream.headers,
                externalAudioUrl = if (isLive) null else currentSession.effectiveAudioUrl,
                externalAudioHeaders = currentSession.effectiveAudioHeaders,
                audioOffsetMs = negClipMs,
                subtitle = if (isLive) null else selectedSubtitle
            )
        }.getOrElse { err ->
            val msg = err.localizedMessage ?: "Failed to initialize stream source."
            NoirLogger.e(NoirLogger.TAG_PLAYBACK_ERROR, "buildMediaSource failed session=$sessionId", err, url)
            playbackError = msg
            isBuffering = false
            lifecycleState = PlaybackLifecycleState.ERROR
            viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ERROR, msg)
            return@LaunchedEffect
        }

        // Guard against stale race after await/cancellation
        if (viewModel.playerSession.value?.playbackSessionId != sessionId) return@LaunchedEffect

        NoirLogger.i(
            if (isLive) NoirLogger.TAG_LIVE_TV else NoirLogger.TAG_PLAYER,
            "Preparing single-clock ExoPlayer session=$sessionId pos=${resumePos}ms extAudio=$hasExternalAudio",
            url
        )

        if (!hasExternalAudio) {
            NoirMediaSourceFactory.selectPreferredEmbeddedLanguage(exoPlayer, settings.preferredAudioLanguage)
        }
        exoPlayer.setMediaSource(mediaSource, resumePos)
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        positionMs = resumePos
    }

    // Listener + Lifecycle + Cleanup (single listener attached to single ExoPlayer)
    DisposableEffect(exoPlayer, sessionId) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                when (state) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                        val nextState = if (lifecycleState == PlaybackLifecycleState.PREPARING_LIVE_TV ||
                            lifecycleState == PlaybackLifecycleState.PREPARING_TORRENT ||
                            lifecycleState == PlaybackLifecycleState.PREPARING_DIRECT_STREAM ||
                            lifecycleState == PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO
                        ) lifecycleState else PlaybackLifecycleState.BUFFERING
                        lifecycleState = nextState
                        viewModel.updatePlaybackLifecycleState(sessionId, nextState)
                        NoirLogger.d(NoirLogger.TAG_BUFFER, "Buffering session=$sessionId type=${currentSession.contentType}")
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        playbackError = null
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                        val nextState = if (exoPlayer.isPlaying) PlaybackLifecycleState.PLAYING else PlaybackLifecycleState.PAUSED
                        lifecycleState = nextState
                        viewModel.updatePlaybackLifecycleState(sessionId, nextState)
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        lifecycleState = PlaybackLifecycleState.ENDED
                        viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ENDED)
                        if (!isLive && durationMs > 0L) {
                            viewModel.updatePlaybackProgress(
                                sessionId = sessionId,
                                media = currentSession.media,
                                positionMs = durationMs,
                                durationMs = durationMs,
                                audioOffsetMs = audioOffsetMs,
                                lifecycleState = PlaybackLifecycleState.ENDED,
                                hadError = false,
                                forceCloudFlush = true
                            )
                        }
                        if (!isLive && settings.autoPlayNextEpisode && currentSession.nextEpisode != null) {
                            viewModel.playAdjacentEpisode(1)
                        }
                    }
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                isPlaying = playing
                if (!isBuffering && playbackError == null) {
                    val nextState = if (playing) PlaybackLifecycleState.PLAYING else PlaybackLifecycleState.PAUSED
                    lifecycleState = nextState
                    viewModel.updatePlaybackLifecycleState(sessionId, nextState)
                }
                if (!playing && !isLive && durationMs > 0L && playbackError == null) {
                    viewModel.updatePlaybackProgress(
                        sessionId = sessionId,
                        media = currentSession.media,
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        durationMs = durationMs,
                        audioOffsetMs = audioOffsetMs,
                        lifecycleState = PlaybackLifecycleState.PAUSED,
                        hadError = false,
                        forceCloudFlush = true
                    )
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoNaturalRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    activeResolutionBadge = when {
                        videoSize.height >= 2000 -> "4K"
                        videoSize.height >= 1400 -> "1440p"
                        videoSize.height >= 1000 -> "1080p"
                        videoSize.height >= 700 -> "720p"
                        else -> "${videoSize.height}p"
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                val refs = NoirMediaSourceFactory.inspectEmbeddedAudioTracks(tracks)
                embeddedAudioTracks = refs
                if (hasExternalAudio && currentSession.effectiveAudioUrl != null && refs.isEmpty()) {
                    compatibilityWarning = "External audio stream returned no supported audio track. Check source or restore original audio."
                    NoirLogger.w(NoirLogger.TAG_AUDIO_SOURCE, "External audio track list empty session=$sessionId")
                } else {
                    compatibilityWarning = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                val msg = if (isLive) {
                    "Channel unavailable. Check your connection or try another channel."
                } else {
                    error.localizedMessage ?: "Playback failed for this stream source."
                }
                NoirLogger.e(NoirLogger.TAG_PLAYBACK_ERROR, "ExoPlayer error session=$sessionId code=${error.errorCodeName}", error)
                playbackError = msg
                isBuffering = false
                lifecycleState = PlaybackLifecycleState.ERROR
                viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ERROR, msg)
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                activity?.isInPictureInPictureMode == true
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && !inPip) {
                if (!isLive && playbackError == null) {
                    viewModel.updatePlaybackProgress(
                        sessionId = sessionId,
                        media = currentSession.media,
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        durationMs = exoPlayer.duration.coerceAtLeast(0L),
                        audioOffsetMs = audioOffsetMs,
                        lifecycleState = lifecycleState,
                        hadError = false,
                        forceCloudFlush = true
                    )
                }
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            if (!isLive && playbackError == null) {
                viewModel.updatePlaybackProgress(
                    sessionId = sessionId,
                    media = currentSession.media,
                    positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                    durationMs = exoPlayer.duration.coerceAtLeast(0L),
                    audioOffsetMs = audioOffsetMs,
                    lifecycleState = lifecycleState,
                    hadError = false,
                    forceCloudFlush = true
                )
            }
            exoPlayer.removeListener(listener)
        }
    }

    // Release ExoPlayer & restore screen brightness/orientation only when leaving PlayerScreen.
    DisposableEffect(Unit) {
        onDispose {
            NoirLogger.i(NoirLogger.TAG_PLAYER, "Releasing single-clock ExoPlayer & restoring window brightness")
            exoPlayer.release()
            activity?.window?.let { win ->
                val attrs = win.attributes
                attrs.screenBrightness = originalWindowBrightness
                win.attributes = attrs
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Smooth timeline tick & periodic history persistence (strictly gated by sessionId)
    LaunchedEffect(exoPlayer, sessionId, audioOffsetMs, playbackError, isLive) {
        var tick = 0
        while (true) {
            if (playbackError == null) {
                val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val curBuf = exoPlayer.bufferedPosition.coerceAtLeast(curPos)
                val curDur = exoPlayer.duration.coerceAtLeast(0L)
                positionMs = curPos
                bufferedPositionMs = curBuf
                durationMs = curDur
                tick++
                if (!isLive && isPlaying && !isBuffering && curDur > 0L && tick % 8 == 0) {
                    viewModel.updatePlaybackProgress(
                        sessionId = sessionId,
                        media = currentSession.media,
                        positionMs = curPos,
                        durationMs = curDur,
                        audioOffsetMs = audioOffsetMs,
                        lifecycleState = lifecycleState,
                        hadError = false,
                        forceCloudFlush = false
                    )
                }
            }
            delay(500L)
        }
    }

    // Auto-hide controls after inactivity while playing
    LaunchedEffect(showControls, isPlaying, lastInteractionToken, showVideoSourceSheet, showAudioSourceSheet, showAudioSyncSheet, showSettingsSheet) {
        val anySheetOpen = showVideoSourceSheet || showAudioSourceSheet || showAudioSyncSheet || showSettingsSheet || showSubsDrawer || showOverflowMenu
        if (showControls && isPlaying && !anySheetOpen && !isLocked && playbackError == null) {
            delay(4000L)
            showControls = false
        }
    }

    // Auto-hide vertical HUD indicators after ~1s
    LaunchedEffect(brightnessHudToken) {
        if (brightnessHudPercent != null) {
            delay(1000L)
            brightnessHudPercent = null
        }
    }
    LaunchedEffect(volumeHudToken) {
        if (volumeHudPercent != null) {
            delay(1000L)
            volumeHudPercent = null
        }
    }
    LaunchedEffect(doubleTapToken) {
        if (doubleTapFeedback != null) {
            delay(650L)
            doubleTapFeedback = null
        }
    }

    // Sleep timer countdown
    LaunchedEffect(sleepTimerMinutes) {
        val mins = sleepTimerMinutes ?: return@LaunchedEffect
        delay(mins * 60_000L)
        exoPlayer.pause()
        sleepTimerMinutes = null
    }

    fun seekToSafe(targetMs: Long) {
        if (isLive) return
        val maxDur = durationMs.takeIf { it > 0L } ?: targetMs.coerceAtLeast(0L)
        val clamped = targetMs.coerceIn(0L, maxDur)
        exoPlayer.seekTo(clamped)
        positionMs = clamped
        lastInteractionToken++
    }

    fun applyAudioOffset(newOffsetMs: Long, persist: Boolean = true) {
        val clamped = newOffsetMs.coerceIn(-5000L, 5000L)
        val signChanged = (audioOffsetMs < 0L) != (clamped < 0L) || (clamped < 0L && abs(clamped - audioOffsetMs) >= 50L)
        audioOffsetMs = clamped
        audioDelayProcessor.setDelayMs(clamped.coerceAtLeast(0L))

        if (persist) {
            viewModel.saveAudioOffset(
                mediaId = currentSession.media.id,
                offsetMs = clamped,
                languageLabel = currentSession.effectiveAudioDisplayName,
                season = currentSession.season,
                episode = currentSession.episode,
                videoSourceId = currentSession.primaryStream.id,
                audioSourceId = currentSession.effectiveAudioSourceId
            )
        }
        NoirLogger.d(NoirLogger.TAG_AUDIO_SYNC, "Applied audioOffset=${clamped}ms signChanged=$signChanged")

        // Negative offsets rely on ClippingMediaSource on Source 2, so rebuild seamlessly preserving position.
        if (signChanged && hasExternalAudio && !currentSession.primaryStream.url.isNullOrBlank()) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val updated = NoirMediaSourceFactory.buildMediaSource(
                context = context,
                videoUrl = currentSession.primaryStream.url,
                videoHeaders = currentSession.primaryStream.headers,
                externalAudioUrl = currentSession.effectiveAudioUrl,
                externalAudioHeaders = currentSession.effectiveAudioHeaders,
                audioOffsetMs = if (clamped < 0L) clamped else 0L,
                subtitle = selectedSubtitle
            )
            exoPlayer.setMediaSource(updated, pos)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = isPlaying
        }
    }

    fun updateBrightness(normalized: Float) {
        val clamped = normalized.coerceIn(GestureMath.MIN_BRIGHTNESS, GestureMath.MAX_BRIGHTNESS)
        activity?.window?.let { win ->
            val attrs = win.attributes
            attrs.screenBrightness = clamped
            win.attributes = attrs
        }
        brightnessHudPercent = GestureMath.brightnessToPercent(clamped)
        brightnessHudToken++
    }

    fun updateVolume(normalized: Float) {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val idx = GestureMath.volumeToIndex(normalized, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0)
        volumeHudPercent = GestureMath.volumeToPercent(idx, maxVol)
        volumeHudToken++
    }

    val colorTintOverlay = when (colorPreset) {
        VideoColorPreset.WARM_NIGHT -> Color(0x22FF9E44)
        VideoColorPreset.AMOLED_CONTRAST -> Color(0x14000000)
        VideoColorPreset.CINEMA -> Color(0x14223355)
        VideoColorPreset.HDR_BOOST -> Color(0x10FFFFFF)
        VideoColorPreset.VIVID -> Color(0x0CFF334B)
        VideoColorPreset.STANDARD -> Color.Transparent
    }

    val loadingText = if (isBuffering && playbackError == null) {
        PlaybackStatusMessages.messageFor(currentSession.contentType, lifecycleState)
            ?: currentSession.loadingMessage
            ?: if (isLive) "Buffering..." else "Loading stream..."
    } else null

    val touchSlopPx = viewConfig.touchSlop
    val edgeGuardPx = with(density) { 28.dp.toPx() }
    val targetRatioOverride = AspectRatioLayoutMath.containerAspectRatio(aspectMode, videoNaturalRatio)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val surfaceWidthPx = with(density) { maxWidth.toPx() }
        val surfaceHeightPx = with(density) { maxHeight.toPx() }
        val isCompactWidth = maxWidth < 460.dp

        // Video Surface Container (supports all 7 Aspect Ratio modes genuinely!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = pinchZoomScale
                    scaleY = pinchZoomScale
                },
            contentAlignment = Alignment.Center
        ) {
            val videoBoxModifier = if (targetRatioOverride != null) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetRatioOverride, matchHeightConstraintsFirst = false)
            } else {
                Modifier.fillMaxSize()
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        player = exoPlayer
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                    view.resizeMode = when (aspectMode) {
                        AspectRatioMode.FILL, AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioMode.FIT,
                        AspectRatioMode.ORIGINAL,
                        AspectRatioMode.RATIO_16_9,
                        AspectRatioMode.RATIO_4_3,
                        AspectRatioMode.RATIO_21_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = videoBoxModifier
            )
        }

        if (colorTintOverlay != Color.Transparent) {
            Box(Modifier.fillMaxSize().background(colorTintOverlay))
        }

        // Unified Gesture Surface (tap, double-tap ±10s, long-press 2x speed, left brightness, right volume, horizontal seek, pinch zoom)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, settings.gestures, isLive, surfaceWidthPx, surfaceHeightPx) {
                    if (isLocked) return@pointerInput
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                            lastInteractionToken++
                        },
                        onDoubleTap = { offset ->
                            if (!settings.gestures.doubleTapSeek || isLive) return@detectTapGestures
                            val isRight = offset.x >= surfaceWidthPx * 0.5f
                            val delta = if (isRight) 10_000L else -10_000L
                            seekToSafe(exoPlayer.currentPosition + delta)
                            doubleTapFeedback = if (isRight) "+10s" else "-10s"
                            doubleTapToken++
                            NoirLogger.d(NoirLogger.TAG_GESTURES, "Double-tap seek $doubleTapFeedback")
                        },
                        onLongPress = {
                            if (!settings.gestures.longPressSpeed || isLive) return@detectTapGestures
                            preHoldSpeed = playbackSpeed
                            exoPlayer.playbackParameters = PlaybackParameters(2.0f)
                            isSpeedBoosting = true
                            NoirLogger.d(NoirLogger.TAG_GESTURES, "Long-press 2x speed ON")
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isSpeedBoosting) {
                                exoPlayer.playbackParameters = PlaybackParameters(preHoldSpeed)
                                isSpeedBoosting = false
                                NoirLogger.d(NoirLogger.TAG_GESTURES, "Long-press 2x speed OFF")
                            }
                        }
                    )
                }
                .pointerInput(isLocked, settings.gestures, isLive, surfaceWidthPx, surfaceHeightPx) {
                    if (isLocked) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        // Ignore touches starting inside Android system edge-gesture zones
                        val inEdgeMargin = startX < edgeGuardPx || startX > (surfaceWidthPx - edgeGuardPx) ||
                            startY < edgeGuardPx || startY > (surfaceHeightPx - edgeGuardPx)
                        if (inEdgeMargin) return@awaitEachGesture

                        val side = GestureMath.classifySide(startX, surfaceWidthPx)
                        var dragMode: String? = null // "vertical" | "horizontal" | "pinch"
                        var totalDx = 0f
                        var totalDy = 0f

                        val startBrightness = activity?.window?.attributes?.screenBrightness
                            ?.takeIf { it > 0f } ?: 0.5f
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()
                        val startSeekPos = exoPlayer.currentPosition.coerceAtLeast(0L)

                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.filter { it.pressed }
                            if (activePointers.isEmpty()) {
                                if (dragMode == "horizontal" && !isLive) {
                                    seekPreviewMs?.let { seekToSafe(it) }
                                    seekPreviewMs = null
                                }
                                break
                            }

                            if (activePointers.size >= 2 && settings.gestures.pinchZoom) {
                                dragMode = "pinch"
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    pinchZoomScale = (pinchZoomScale * zoomChange).coerceIn(1f, 2.5f)
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            val change = activePointers.first()
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            totalDx += dx
                            totalDy += dy

                            if (dragMode == null) {
                                if (abs(totalDx) > touchSlopPx || abs(totalDy) > touchSlopPx) {
                                    dragMode = if (abs(totalDy) > abs(totalDx)) "vertical" else "horizontal"
                                } else {
                                    continue
                                }
                            }

                            if (dragMode == "vertical") {
                                if (side == VerticalGestureSide.LEFT_BRIGHTNESS && settings.gestures.brightnessSwipe) {
                                    val nextB = GestureMath.applyVerticalDelta(
                                        startNormalized = startBrightness,
                                        dragDeltaY = totalDy,
                                        surfaceHeightPx = surfaceHeightPx,
                                        minValue = GestureMath.MIN_BRIGHTNESS,
                                        maxValue = GestureMath.MAX_BRIGHTNESS
                                    )
                                    updateBrightness(nextB)
                                    change.consume()
                                } else if (side == VerticalGestureSide.RIGHT_VOLUME && settings.gestures.volumeSwipe) {
                                    val nextV = GestureMath.applyVerticalDelta(
                                        startNormalized = startVolume,
                                        dragDeltaY = totalDy,
                                        surfaceHeightPx = surfaceHeightPx,
                                        minValue = 0f,
                                        maxValue = 1f
                                    )
                                    updateVolume(nextV)
                                    change.consume()
                                }
                            } else if (dragMode == "horizontal" && !isLive && settings.gestures.horizontalSeek) {
                                val offsetMs = GestureMath.horizontalSeekOffsetMs(totalDx, surfaceWidthPx)
                                val target = (startSeekPos + offsetMs).coerceIn(0L, durationMs.takeIf { it > 0L } ?: (startSeekPos + 300_000L))
                                seekPreviewMs = target
                                change.consume()
                            }
                        }
                    }
                }
        )

        // Session-aware Buffering / Preparation Indicator (Live TV never shows Torrent text!)
        if (loadingText != null && playbackError == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xAA000000))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                Text(
                    text = loadingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Long-press 2x speed pill
        AnimatedVisibility(
            visible = isSpeedBoosting,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC000000))
                    .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Speed, null, tint = accent, modifier = Modifier.size(16.dp))
                Text("2.0x Speed", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // Double-tap seek feedback pill
        AnimatedVisibility(
            visible = doubleTapFeedback != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC000000))
                    .border(0.75.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(doubleTapFeedback.orEmpty(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Horizontal swipe seek preview pill
        AnimatedVisibility(
            visible = seekPreviewMs != null && !isLive,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val preview = seekPreviewMs ?: 0L
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xD9000000))
                    .border(0.75.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = TimeFormatters.formatDurationMs(preview),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (durationMs > 0L) {
                    Text(
                        text = "/ ${TimeFormatters.formatDurationMs(durationMs)}",
                        color = NoirColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Left Brightness Vertical Indicator (rounded, semi-transparent, auto-hides ~1s)
        AnimatedVisibility(
            visible = brightnessHudPercent != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
        ) {
            VerticalGestureHud(
                icon = Icons.Default.Brightness6,
                percent = brightnessHudPercent ?: 0,
                accentColor = Color(0xFFFBBF24)
            )
        }

        // Right Volume Vertical Indicator (rounded, semi-transparent, auto-hides ~1s)
        AnimatedVisibility(
            visible = volumeHudPercent != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 24.dp)
        ) {
            val pct = volumeHudPercent ?: 0
            VerticalGestureHud(
                icon = if (pct == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                percent = pct,
                accentColor = accent
            )
        }

        // Error Overlay
        playbackError?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .widthIn(max = 380.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(NoirColors.SurfaceSecondary)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isLive) "Channel Unavailable" else "Playback Failed",
                        style = MaterialTheme.typography.titleLarge,
                        color = NoirColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!isLive) {
                            Button(
                                onClick = {
                                    playbackError = null
                                    showVideoSourceSheet = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent)
                            ) {
                                Text("Switch Source", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                playbackError = null
                                isBuffering = true
                                exoPlayer.prepare()
                                exoPlayer.playWhenReady = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Retry", color = Color.White, maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClose,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, NoirColors.BorderSubtle)
                    ) {
                        Text("Back", color = NoirColors.TextSecondary, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Lock button stays accessible even while locked
        if (isLocked) {
            IconButton(
                onClick = { isLocked = false; showControls = true; lastInteractionToken++ },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
            ) {
                Icon(Icons.Default.LockOpen, contentDescription = "Unlock", tint = Color.White)
            }
        }

        // Main Modern AMOLED Player Controls Overlay
        AnimatedVisibility(
            visible = showControls && !isLocked && playbackError == null,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xD9000000),
                            0.22f to Color(0x20000000),
                            0.62f to Color(0x20000000),
                            1f to Color(0xEB000000)
                        )
                    )
            ) {
                // TOP BAR: Back, Title, Resolution badge, Cast (when supported), Settings, Three-dot menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = currentSession.media.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = buildString {
                            if (currentSession.season != null && currentSession.episode != null) {
                                append("S${currentSession.season} E${currentSession.episode}")
                                if (!currentSession.episodeTitle.isNullOrBlank()) append(" · ${currentSession.episodeTitle}")
                            } else {
                                append(currentSession.primaryStream.providerName)
                            }
                            if (hasExternalAudio) append(" · Ext Audio")
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isLive) {
                        LivePulseBadge()
                    } else if (!activeResolutionBadge.isNullOrBlank()) {
                        MediaBadge(activeResolutionBadge!!, tone = BadgeTone.INFO)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isCompactWidth) {
                        IconButton(
                            onClick = {
                                val params = PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                                activity?.enterPictureInPictureMode(params)
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (!isCompactWidth) {
                        IconButton(
                            onClick = {
                                viewModel.showMessage("Cast requires Google Cast receiver configuration on this network.")
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.Cast, contentDescription = "Cast", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true; lastInteractionToken++ },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Player settings", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true; lastInteractionToken++ },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            modifier = Modifier.background(NoirColors.Elevated)
                        ) {
                            if (!isLive) {
                                DropdownMenuItem(
                                    text = { Text("Video Source", color = Color.White) },
                                    onClick = { showOverflowMenu = false; showVideoSourceSheet = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Audio Source", color = Color.White) },
                                    onClick = { showOverflowMenu = false; showAudioSourceSheet = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Audio Sync", color = Color.White) },
                                    onClick = { showOverflowMenu = false; showAudioSyncSheet = true }
                                )
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                DropdownMenuItem(
                                    text = { Text("Picture-in-Picture", color = Color.White) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val params = PictureInPictureParams.Builder()
                                            .setAspectRatio(Rational(16, 9))
                                            .build()
                                        activity?.enterPictureInPictureMode(params)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Cast to TV", color = Color.White) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.showMessage("Cast requires Google Cast receiver configuration on this network.")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Reset Zoom", color = Color.White) },
                                onClick = { showOverflowMenu = false; pinchZoomScale = 1f }
                            )
                            DropdownMenuItem(
                                text = { Text("Lock Screen", color = Color.White) },
                                onClick = { showOverflowMenu = false; isLocked = true; showControls = false }
                            )
                        }
                    }
                }

                // CENTER TRANSPORT: Prev Episode, -10s, Play/Pause, +10s, Next Episode
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 16.dp else 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isLive && currentSession.previousEpisode != null) {
                        IconButton(
                            onClick = { viewModel.playAdjacentEpisode(-1) },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous episode", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                    if (!isLive) {
                        IconButton(
                            onClick = { seekToSafe(positionMs - 10_000L) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable {
                                if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                lastInteractionToken++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    if (!isLive) {
                        IconButton(
                            onClick = { seekToSafe(positionMs + 10_000L) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                    if (!isLive && currentSession.nextEpisode != null) {
                        IconButton(
                            onClick = { viewModel.playAdjacentEpisode(1) },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next episode", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                }

                // BOTTOM BAR: Seek bar w/ buffered indicator + remaining time + action buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (!isLive) {
                        val safeMax = durationMs.coerceAtLeast(1L)
                        val bufferedFraction = (bufferedPositionMs.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            // Buffered progress track
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(bufferedFraction)
                                        .fillMaxHeight()
                                        .background(Color.White.copy(alpha = 0.36f))
                                )
                            }
                            Slider(
                                value = positionMs.coerceIn(0L, safeMax).toFloat(),
                                onValueChange = { positionMs = it.toLong(); lastInteractionToken++ },
                                onValueChangeFinished = { seekToSafe(positionMs) },
                                valueRange = 0f..safeMax.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = Color.Transparent
                                )
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = TimeFormatters.formatDurationMs(positionMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = if (durationMs > 0L) {
                                    "${AspectRatioLayoutMath.formatRemainingLabel(positionMs, durationMs)}  /  ${TimeFormatters.formatDurationMs(durationMs)}"
                                } else "--:--",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    val chipColors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xCC131316),
                        labelColor = NoirColors.TextPrimary,
                        iconColor = NoirColors.TextSecondary,
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = accent
                    )
                    val chipBorder = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = NoirColors.Border,
                        selectedBorderColor = accent.copy(alpha = 0.6f),
                        borderWidth = 0.75.dp,
                        selectedBorderWidth = 1.dp
                    )
                    val selectedChipBorder = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = true,
                        borderColor = NoirColors.Border,
                        selectedBorderColor = accent.copy(alpha = 0.6f),
                        borderWidth = 0.75.dp,
                        selectedBorderWidth = 1.dp
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isLive) {
                            FilterChip(
                                selected = showVideoSourceSheet,
                                onClick = { showVideoSourceSheet = true; lastInteractionToken++ },
                                shape = RoundedCornerShape(10.dp),
                                colors = chipColors,
                                border = chipBorder,
                                leadingIcon = { Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Video Source", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                            FilterChip(
                                selected = hasExternalAudio,
                                onClick = { showAudioSourceSheet = true; lastInteractionToken++ },
                                shape = RoundedCornerShape(10.dp),
                                colors = chipColors,
                                border = if (hasExternalAudio) selectedChipBorder else chipBorder,
                                leadingIcon = { Icon(Icons.Default.Audiotrack, null, modifier = Modifier.size(16.dp)) },
                                label = {
                                    Text(
                                        text = if (hasExternalAudio) "Audio 2" else "Audio Source",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                            FilterChip(
                                selected = showAudioSyncSheet || audioOffsetMs != 0L,
                                onClick = { showAudioSyncSheet = true; lastInteractionToken++ },
                                shape = RoundedCornerShape(10.dp),
                                colors = chipColors,
                                border = if (audioOffsetMs != 0L) selectedChipBorder else chipBorder,
                                leadingIcon = { Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(16.dp)) },
                                label = {
                                    Text(
                                        text = if (audioOffsetMs == 0L) "Audio Tracks" else "Sync ${TimeFormatters.formatOffsetMs(audioOffsetMs)}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                            FilterChip(
                                selected = showSubsDrawer,
                                onClick = { showSubsDrawer = !showSubsDrawer; lastInteractionToken++ },
                                shape = RoundedCornerShape(10.dp),
                                colors = chipColors,
                                border = if (showSubsDrawer) selectedChipBorder else chipBorder,
                                leadingIcon = { Icon(Icons.Default.ClosedCaption, null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Subtitles (${currentSession.subtitles.size})", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                            FilterChip(
                                selected = playbackSpeed != 1.0f,
                                onClick = {
                                    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                    val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                    playbackSpeed = next
                                    exoPlayer.playbackParameters = PlaybackParameters(next)
                                    lastInteractionToken++
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = chipColors,
                                border = if (playbackSpeed != 1.0f) selectedChipBorder else chipBorder,
                                leadingIcon = { Icon(Icons.Default.Speed, null, modifier = Modifier.size(16.dp)) },
                                label = { Text("${playbackSpeed}x", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                        FilterChip(
                            selected = aspectMode != AspectRatioMode.FIT,
                            onClick = {
                                aspectMode = AspectRatioLayoutMath.nextMode(aspectMode)
                                lastInteractionToken++
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = chipColors,
                            border = if (aspectMode != AspectRatioMode.FIT) selectedChipBorder else chipBorder,
                            leadingIcon = { Icon(Icons.Default.AspectRatio, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(aspectMode.label, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = isLocked,
                            onClick = { isLocked = true; showControls = false },
                            shape = RoundedCornerShape(10.dp),
                            colors = chipColors,
                            border = chipBorder,
                            leadingIcon = { Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Lock", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = isLandscape,
                            onClick = {
                                isLandscape = !isLandscape
                                activity?.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                                lastInteractionToken++
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = chipColors,
                            border = chipBorder,
                            leadingIcon = {
                                Icon(
                                    if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(if (isLandscape) "Exit Full" else "Fullscreen", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                        )
                    }

                    // Inline Subtitles quick drawer
                    AnimatedVisibility(
                        visible = showSubsDrawer && !isLive,
                        enter = fadeIn(animationSpec = tween(160)),
                        exit = fadeOut(animationSpec = tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(NoirColors.SurfaceSecondary.copy(alpha = 0.96f))
                                .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text("Subtitles", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSubtitle == null,
                                    onClick = { selectedSubtitle = null },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = chipColors,
                                    border = if (selectedSubtitle == null) selectedChipBorder else chipBorder,
                                    label = { Text("Off", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                                currentSession.subtitles.take(12).forEach { sub ->
                                    val isSubSelected = selectedSubtitle?.id == sub.id
                                    FilterChip(
                                        selected = isSubSelected,
                                        onClick = { selectedSubtitle = sub },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = chipColors,
                                        border = if (isSubSelected) selectedChipBorder else chipBorder,
                                        label = {
                                            Text(
                                                text = sub.label,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 180.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheets
    if (showVideoSourceSheet && !isLive) {
        VideoSourceBottomSheet(
            streams = currentSession.availableStreams.ifEmpty { listOf(currentSession.primaryStream) },
            selectedStreamId = currentSession.primaryStream.id,
            onSelectStream = { selected ->
                val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                viewModel.switchVideoSourceInPlayer(selected, curPos)
                showVideoSourceSheet = false
            },
            onRefreshSources = {
                onSwitchSource()
                showVideoSourceSheet = false
            },
            onDismiss = { showVideoSourceSheet = false }
        )
    }

    if (showAudioSourceSheet && !isLive) {
        AudioSourceBottomSheet(
            currentVideoId = currentSession.primaryStream.id,
            currentVideoLabel = "${currentSession.primaryStream.providerName} ${activeResolutionBadge.orEmpty()}".trim(),
            hasExternalAudio = hasExternalAudio,
            activeAudioLabel = currentSession.effectiveAudioDisplayName,
            embeddedTracks = embeddedAudioTracks,
            candidateStreams = currentSession.availableStreams,
            compatibilityWarning = compatibilityWarning,
            onSelectOriginalAudio = {
                if (hasExternalAudio) {
                    viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                }
                showAudioSourceSheet = false
            },
            onSelectEmbeddedTrack = { ref ->
                NoirMediaSourceFactory.selectAudioTrack(exoPlayer, ref)
                showAudioSourceSheet = false
            },
            onSelectExternalStream = { stream, label ->
                viewModel.selectExternalAudioInPlayer(stream, label, exoPlayer.currentPosition.coerceAtLeast(0L))
                showAudioSourceSheet = false
            },
            onImportLocalAudio = {
                localAudioPicker.launch(arrayOf("audio/*"))
            },
            onOpenAudioSync = {
                showAudioSourceSheet = false
                showAudioSyncSheet = true
            },
            onResetToOriginalAudio = {
                viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                showAudioSourceSheet = false
            },
            onDismiss = { showAudioSourceSheet = false }
        )
    }

    if (showAudioSyncSheet && !isLive) {
        AudioSyncBottomSheet(
            currentVideoLabel = "${currentSession.primaryStream.providerName} ${activeResolutionBadge.orEmpty()}".trim(),
            currentAudioLabel = currentSession.effectiveAudioDisplayName,
            hasExternalAudio = hasExternalAudio,
            audioOffsetMs = audioOffsetMs,
            compatibilityWarning = compatibilityWarning,
            onSetOffsetMs = { offset -> applyAudioOffset(offset, persist = true) },
            onAutoSync = {
                // Single-clock MergingMediaSource aligns streams to 0ms base; reset drift cleanly.
                applyAudioOffset(0L, persist = true)
                viewModel.showMessage("Synced to master playback clock (0ms).")
            },
            onResetSync = { applyAudioOffset(0L, persist = true) },
            onRestoreOriginalAudio = {
                viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                showAudioSyncSheet = false
            },
            onDismiss = { showAudioSyncSheet = false }
        )
    }

    if (showSettingsSheet) {
        PlayerSettingsBottomSheet(
            aspectMode = aspectMode,
            colorPreset = colorPreset,
            playbackSpeed = playbackSpeed,
            sleepTimerMinutes = sleepTimerMinutes,
            settings = settings,
            isLive = isLive,
            onSelectAspectMode = { aspectMode = it },
            onSelectColorPreset = { colorPreset = it },
            onSelectSpeed = { spd ->
                playbackSpeed = spd
                exoPlayer.playbackParameters = PlaybackParameters(spd)
            },
            onSelectSleepTimer = { sleepTimerMinutes = it },
            onToggleGesture = { key, enabled ->
                viewModel.updateSettings { s ->
                    val g = when (key) {
                        "brightness" -> s.gestures.copy(brightnessSwipe = enabled)
                        "volume" -> s.gestures.copy(volumeSwipe = enabled)
                        "double_tap" -> s.gestures.copy(doubleTapSeek = enabled)
                        "horizontal_seek" -> s.gestures.copy(horizontalSeek = enabled)
                        "long_press" -> s.gestures.copy(longPressSpeed = enabled)
                        "pinch_zoom" -> s.gestures.copy(pinchZoom = enabled)
                        else -> s.gestures
                    }
                    s.copy(gestures = g)
                }
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun VerticalGestureHud(
    icon: ImageVector,
    percent: Int,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .width(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xAA0A0A0D))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(92.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight((percent / 100f).coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(3.dp))
                    .background(accentColor)
            )
        }
        Text(
            text = "$percent%",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun resolveDocumentDisplayName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Local Audio File"
}
