package com.company.noir.presentation.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Rational
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.company.noir.core.AspectRatioLayoutMath
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.GestureMath
import com.company.noir.core.NoirLogger
import com.company.noir.core.PlaybackContentType
import com.company.noir.core.PlaybackLifecycleState
import com.company.noir.core.PlaybackStatusMessages
import com.company.noir.core.TorrentErrorCode
import com.company.noir.player.TorrentPrepPhase
import com.company.noir.player.TorrentTelemetrySnapshot
import com.company.noir.core.TimeFormatters
import com.company.noir.core.VerticalGestureSide
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.SmartAudioMergeMode
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.VideoColorPreset
import com.company.noir.player.AudioDelayProcessor
import com.company.noir.player.EmbeddedAudioTrackRef
import com.company.noir.player.ExternalAudioPlayerCoordinator
import com.company.noir.player.NoirMediaSourceFactory
import com.company.noir.presentation.components.AudioSourceBottomSheet
import com.company.noir.presentation.components.AudioSyncBottomSheet
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.LivePulseBadge
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.PlayerSettingsPanel
import com.company.noir.presentation.components.SmartAudioMergeSheet
import com.company.noir.presentation.components.VideoSourceBottomSheet
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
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
    val componentActivity = activity as? ComponentActivity
    val view = LocalView.current
    val windowInfo = LocalWindowInfo.current
    val configuration = LocalConfiguration.current
    val haptic = LocalHapticFeedback.current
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

    // Single-clock audio delay processor, single primary ExoPlayer, & coordinated audio pipeline.
    val audioDelayProcessor = remember { AudioDelayProcessor() }
    val exoPlayer = remember {
        NoirMediaSourceFactory.createExoPlayer(
            context = context,
            audioDelayProcessor = audioDelayProcessor,
            bufferProfile = settings.bufferProfile,
            enableHardwareDecoding = settings.hardwareDecoding
        )
    }
    val audioCoordinator = remember {
        ExternalAudioPlayerCoordinator(
            context = context,
            primaryPlayer = exoPlayer,
            primaryDelayProcessor = audioDelayProcessor,
            enableHardwareDecoding = settings.hardwareDecoding
        )
    }
    val audioTelemetry by audioCoordinator.audioTelemetry.collectAsState()
    val videoTelemetry by audioCoordinator.videoTelemetry.collectAsState()
    val audioPrepState by viewModel.audioPrepState.collectAsState()
    val audioCacheSummary by viewModel.audioCacheSummary.collectAsState()
    val torrentTelemetry by viewModel.torrentTelemetry.collectAsState()
    val clipboardManager = LocalClipboardManager.current

    // Track original window brightness & system UI state so we always restore cleanly on exit.
    val originalWindowBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }

    var inPipMode by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                activity?.isInPictureInPictureMode == true
        )
    }

    fun applyImmersiveMode() {
        val win = activity?.window ?: return
        if (inPipMode) return
        WindowCompat.setDecorFitsSystemWindows(win, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = win.attributes
            if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                win.attributes = lp
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            run {
                win.statusBarColor = android.graphics.Color.TRANSPARENT
                win.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
        }
        WindowCompat.getInsetsController(win, view).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    var isPlaying by remember(sessionId) { mutableStateOf(true) }
    var isBuffering by remember(sessionId) { mutableStateOf(true) }
    var playbackError by remember(sessionId) { mutableStateOf<String?>(null) }
    var playbackErrorTitle by remember(sessionId) { mutableStateOf<String?>(null) }
    var technicalErrorDetails by remember(sessionId) { mutableStateOf<String?>(null) }
    var lifecycleState by remember(sessionId) { mutableStateOf(currentSession.lifecycleState) }
    var positionMs by remember(sessionId) { mutableLongStateOf(currentSession.initialPositionMs) }
    var sliderPositionMs by remember(sessionId) { mutableLongStateOf(currentSession.initialPositionMs) }
    var isUserDragging by remember(sessionId) { mutableStateOf(false) }
    var pendingSeekPositionMs by remember(sessionId) { mutableStateOf<Long?>(null) }
    var canSeek by remember(sessionId) { mutableStateOf(false) }
    var seekRequestCounter by remember(sessionId) { mutableLongStateOf(0L) }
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
    var hasExplicitUserAudioSelection by remember(sessionId) { mutableStateOf(false) }
    var explicitSelectedLangName by remember(sessionId) { mutableStateOf<String?>(null) }
    var pendingEmbeddedLangOnRestore by remember(sessionId) { mutableStateOf<String?>(null) }
    var autoAppliedPreferredForSource by remember(sessionId, currentSession.sourceVersion) {
        mutableStateOf(false)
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
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var isAutoSyncing by remember { mutableStateOf(false) }
    var autoSyncStatusText by remember(sessionId, currentSession.sourceVersion) {
        mutableStateOf<String?>(null)
    }

    // Sheets & Menus
    var showVideoSourceSheet by remember { mutableStateOf(false) }
    var showAudioSourceSheet by remember { mutableStateOf(false) }
    var showSmartMergeSheet by remember { mutableStateOf(false) }
    var showAudioSyncSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSubsDrawer by remember { mutableStateOf(false) }
    var showAudioLanguageMenu by remember { mutableStateOf(false) }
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

    // Sync MediaSource whenever session, video source, torrent DataSource, external audio, or subtitle changes.
    LaunchedEffect(
        sessionId,
        currentSession.sourceVersion,
        currentSession.primaryStream.url,
        currentSession.torrentVideoDataSourceFactory,
        currentSession.errorMessage,
        currentSession.effectiveAudioUrl,
        selectedSubtitle?.id
    ) {
        if (currentSession.contentType == PlaybackContentType.TORRENT &&
            currentSession.torrentVideoDataSourceFactory == null
        ) {
            if (!currentSession.errorMessage.isNullOrBlank()) {
                playbackErrorTitle = currentSession.torrentErrorCode?.title ?: "Torrent Playback Error"
                playbackError = currentSession.errorMessage
                technicalErrorDetails = currentSession.torrentTechnicalDetails
                isBuffering = false
                lifecycleState = PlaybackLifecycleState.ERROR
            } else {
                playbackError = null
                playbackErrorTitle = null
                technicalErrorDetails = null
                isBuffering = true
                lifecycleState = PlaybackLifecycleState.PREPARING_TORRENT
            }
            return@LaunchedEffect
        }

        val url = currentSession.primaryStream.url
        if (url.isNullOrBlank() && currentSession.torrentVideoDataSourceFactory == null) {
            val msg = when (currentSession.contentType) {
                PlaybackContentType.LIVE_TV -> "Channel unavailable."
                else -> "Stream URL is missing or unsupported."
            }
            playbackErrorTitle = if (isLive) "Channel Unavailable" else "Stream Unavailable"
            playbackError = msg
            isBuffering = false
            lifecycleState = PlaybackLifecycleState.ERROR
            viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ERROR, msg)
            return@LaunchedEffect
        }

        playbackError = null
        playbackErrorTitle = null
        technicalErrorDetails = null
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
        val wasPlayingBeforeMerge = if (currentSession.sourceVersion > 0) exoPlayer.playWhenReady else true

        android.util.Log.i(
            "NOIR_AUDIO_MERGE",
            "Session=$sessionId v=${currentSession.sourceVersion} resumePos=${resumePos}ms wasPlaying=$wasPlayingBeforeMerge extAudio=$hasExternalAudio windowBase=${currentSession.preparedWindowBaseOffsetMs}ms progressive=${currentSession.isProgressiveAudioStream} offset=${audioOffsetMs}ms"
        )

        val targetExtLang = currentSession.externalAudioLanguage
            ?: settings.preferredAudioLanguage.ifBlank { "Tamil" }

        val needsDualClock = hasExternalAudio && !isLive && (
            audioOffsetMs < 0L ||
                currentSession.isProgressiveAudioStream ||
                currentSession.preparedWindowBaseOffsetMs > 0L
            )

        val videoDsFactory = currentSession.torrentVideoDataSourceFactory
        val mediaSource = runCatching {
            if (!hasExternalAudio || isLive || needsDualClock) {
                NoirMediaSourceFactory.buildPrimaryMediaSource(
                    context = context,
                    videoUrl = url.orEmpty(),
                    videoHeaders = currentSession.primaryStream.headers,
                    subtitle = if (isLive) null else selectedSubtitle,
                    customDataSourceFactory = videoDsFactory
                )
            } else {
                NoirMediaSourceFactory.buildMediaSource(
                    context = context,
                    videoUrl = url.orEmpty(),
                    videoHeaders = currentSession.primaryStream.headers,
                    externalAudioUrl = currentSession.effectiveAudioUrl,
                    externalAudioHeaders = currentSession.effectiveAudioHeaders,
                    audioOffsetMs = audioOffsetMs.coerceAtLeast(0L),
                    subtitle = selectedSubtitle,
                    customAudioDataSourceFactory = currentSession.progressiveAudioDataSourceFactory,
                    customVideoDataSourceFactory = videoDsFactory
                )
            }
        }.getOrElse { err ->
            val msg = err.localizedMessage ?: "Failed to initialize stream source."
            NoirLogger.e(NoirLogger.TAG_PLAYBACK_ERROR, "buildMediaSource failed session=$sessionId", err, url)
            playbackErrorTitle = if (currentSession.contentType == PlaybackContentType.TORRENT) {
                "Media Container Initialization Failed"
            } else {
                "Playback Failed"
            }
            playbackError = msg
            technicalErrorDetails = err.stackTraceToString().take(1800)
            isBuffering = false
            lifecycleState = PlaybackLifecycleState.ERROR
            viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ERROR, msg)
            return@LaunchedEffect
        }

        if (viewModel.playerSession.value?.playbackSessionId != sessionId) return@LaunchedEffect

        NoirLogger.i(
            if (isLive) NoirLogger.TAG_LIVE_TV else NoirLogger.TAG_PLAYER,
            "Preparing session=$sessionId pos=${resumePos}ms extAudio=$hasExternalAudio dualClock=$needsDualClock offset=${audioOffsetMs}ms",
            url
        )

        val langToPrefer = explicitSelectedLangName?.takeIf { hasExplicitUserAudioSelection }
            ?: settings.preferredAudioLanguage

        if (!hasExternalAudio || isLive) {
            audioCoordinator.disableDualClockAndRestoreSingle(langToPrefer)
            NoirMediaSourceFactory.selectPreferredEmbeddedLanguage(
                player = exoPlayer,
                preferredLang = langToPrefer,
                clearManualOverrides = !hasExplicitUserAudioSelection
            )
            audioDelayProcessor.setDelayMs(0L)
        } else if (needsDualClock) {
            audioDelayProcessor.setDelayMs(0L)
            audioCoordinator.configureDualClockExternalAudio(
                audioUri = currentSession.effectiveAudioUrl!!,
                audioHeaders = currentSession.effectiveAudioHeaders,
                customDataSourceFactory = currentSession.progressiveAudioDataSourceFactory,
                preferredLanguage = targetExtLang,
                initialVideoPositionMs = resumePos,
                delayOffsetMs = audioOffsetMs,
                windowStartBaseMs = currentSession.preparedWindowBaseOffsetMs,
                playbackSpeed = playbackSpeed,
                shouldPlay = wasPlayingBeforeMerge,
                onError = { err ->
                    compatibilityWarning = err
                    viewModel.markExternalAudioVerified(false)
                }
            )
        } else {
            audioCoordinator.disableDualClockAndRestoreSingle(targetExtLang)
            audioCoordinator.resetTelemetry(isDual = false)
            NoirMediaSourceFactory.prepareTrackSelectorForExternalAudio(exoPlayer, targetExtLang)
            audioDelayProcessor.setDelayMs(audioOffsetMs.coerceAtLeast(0L))
        }

        exoPlayer.volume = 1.0f
        exoPlayer.repeatMode = repeatMode
        exoPlayer.setMediaSource(mediaSource, resumePos)
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlayingBeforeMerge
        positionMs = resumePos
    }

    // Track real decoded audio verification from AudioCoordinator -> MainViewModel
    LaunchedEffect(audioTelemetry, hasExternalAudio, sessionId) {
        if (hasExternalAudio) {
            if (audioTelemetry.isVerifiedProducingAudio) {
                viewModel.markExternalAudioVerified(true, audioTelemetry.inputFormatLabel)
                compatibilityWarning = null
            } else if (audioTelemetry.audioError != null) {
                viewModel.markExternalAudioVerified(false)
                compatibilityWarning = audioTelemetry.audioError
            }
        }
    }

    // Live state holders so Player.Listener inside DisposableEffect NEVER reads stale closures
    // after Merge & Play increments sourceVersion without recreating ExoPlayer.
    val latestHasExternalAudio by rememberUpdatedState(hasExternalAudio)
    val latestCurrentSession by rememberUpdatedState(currentSession)
    val latestAudioOffsetMs by rememberUpdatedState(audioOffsetMs)
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)

    // Guard against recursive fallback rebuilds for the same merge sourceVersion
    var lastFallbackSourceVersion by remember(sessionId) { mutableIntStateOf(-1) }
    val latestFallbackVersion by rememberUpdatedState(lastFallbackSourceVersion)

    // Listener + Lifecycle + Cleanup (single listener attached to single ExoPlayer)
    DisposableEffect(exoPlayer, sessionId) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                when (state) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                        audioCoordinator.onPrimaryBufferingChanged(true)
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
                        audioCoordinator.onPrimaryBufferingChanged(false)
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
                audioCoordinator.onPrimaryPlayPauseChanged(playing)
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

                if (latestHasExternalAudio) {
                    val liveSession = latestCurrentSession
                    if (!audioCoordinator.isDualModeActive && liveSession.effectiveAudioUrl != null) {
                        val selectedExt = NoirMediaSourceFactory.ensurePlayableExternalTrackSelected(
                            player = exoPlayer,
                            tracks = tracks,
                            targetLanguage = liveSession.externalAudioLanguage
                                ?: settings.preferredAudioLanguage.ifBlank { "Tamil" }
                        )
                        // CRITICAL: Do NOT trigger fallback on initial empty tracks emitted ~4ms after prepare()!
                        // Wait until the media actually finishes preparing (STATE_READY) and exposes real track groups.
                        val mediaReady = exoPlayer.playbackState == Player.STATE_READY && tracks.groups.isNotEmpty()
                        val alreadyFellBack = latestFallbackVersion == liveSession.sourceVersion
                        if (mediaReady && !alreadyFellBack && (refs.isEmpty() || (selectedExt == null && refs.none { it.isSupported }))) {
                            lastFallbackSourceVersion = liveSession.sourceVersion
                            android.util.Log.w(
                                "NOIR_AUDIO_FALLBACK",
                                "Confirmed 0 playable external tracks at STATE_READY (v=${liveSession.sourceVersion}); promoting to DualClock"
                            )
                            val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val keepPlaying = exoPlayer.playWhenReady
                            val videoSource = NoirMediaSourceFactory.buildPrimaryMediaSource(
                                context = context,
                                videoUrl = liveSession.primaryStream.url.orEmpty(),
                                videoHeaders = liveSession.primaryStream.headers,
                                subtitle = selectedSubtitle,
                                customDataSourceFactory = liveSession.torrentVideoDataSourceFactory
                            )
                            exoPlayer.setMediaSource(videoSource, curPos)
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = keepPlaying
                            audioCoordinator.configureDualClockExternalAudio(
                                audioUri = liveSession.effectiveAudioUrl!!,
                                audioHeaders = liveSession.effectiveAudioHeaders,
                                customDataSourceFactory = liveSession.progressiveAudioDataSourceFactory,
                                preferredLanguage = liveSession.externalAudioLanguage
                                    ?: settings.preferredAudioLanguage.ifBlank { "Tamil" },
                                initialVideoPositionMs = curPos,
                                delayOffsetMs = latestAudioOffsetMs,
                                windowStartBaseMs = liveSession.preparedWindowBaseOffsetMs,
                                playbackSpeed = latestPlaybackSpeed,
                                shouldPlay = keepPlaying,
                                onError = { err -> compatibilityWarning = err }
                            )
                        } else if (selectedExt != null) {
                            compatibilityWarning = null
                        }
                    }
                    return
                }

                embeddedAudioTracks = refs
                if (refs.isNotEmpty()) {
                    val restoreTarget = pendingEmbeddedLangOnRestore
                    if (restoreTarget != null) {
                        val match = NoirMediaSourceFactory.findPreferredTrack(refs, restoreTarget)
                        if (match != null && !match.isSelected) {
                            NoirMediaSourceFactory.selectAudioTrack(exoPlayer, match)
                        }
                        pendingEmbeddedLangOnRestore = null
                    } else if (!hasExplicitUserAudioSelection && !autoAppliedPreferredForSource) {
                        val preferred = NoirMediaSourceFactory.findPreferredTrack(refs, settings.preferredAudioLanguage)
                        if (preferred != null && !preferred.isSelected) {
                            NoirMediaSourceFactory.selectAudioTrack(exoPlayer, preferred)
                        }
                        autoAppliedPreferredForSource = true
                    } else if (hasExplicitUserAudioSelection && explicitSelectedLangName != null) {
                        val manual = NoirMediaSourceFactory.findPreferredTrack(refs, explicitSelectedLangName!!)
                        if (manual != null && !manual.isSelected) {
                            NoirMediaSourceFactory.selectAudioTrack(exoPlayer, manual)
                        }
                    }
                }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                val validDur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                if (validDur > 0L) durationMs = validDur
                val isSeekableNow = exoPlayer.isCurrentMediaItemSeekable
                val hasSeekCmd = exoPlayer.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                canSeek = isSeekableNow && hasSeekCmd
                android.util.Log.d(
                    "NOIR_PLAYER_TIMELINE",
                    "TimelineChanged reason=$reason periods=${timeline.periodCount} dur=${exoPlayer.duration} seekable=$isSeekableNow hasSeekCmd=$hasSeekCmd canSeek=$canSeek extAudio=$latestHasExternalAudio dual=${audioCoordinator.isDualModeActive}"
                )
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                    val settled = newPosition.positionMs.coerceAtLeast(0L)
                    pendingSeekPositionMs = null
                    if (!isUserDragging) {
                        positionMs = settled
                        sliderPositionMs = settled
                    }
                    android.util.Log.i(
                        "NOIR_SEEK_RESULT",
                        "Seek confirmed reason=$reason ${oldPosition.positionMs}ms -> ${settled}ms extAudio=$latestHasExternalAudio dual=${audioCoordinator.isDualModeActive}"
                    )
                }
            }

            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                val hasSeekCmd = availableCommands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                canSeek = exoPlayer.isCurrentMediaItemSeekable && hasSeekCmd
                android.util.Log.d(
                    "NOIR_PLAYER_TIMELINE",
                    "CommandsChanged hasSeekCmd=$hasSeekCmd seekable=${exoPlayer.isCurrentMediaItemSeekable} canSeek=$canSeek"
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                if (viewModel.playerSession.value?.playbackSessionId != sessionId) return
                val liveSession = latestCurrentSession
                android.util.Log.e(
                    "NOIR_PLAYER_ERROR",
                    "Primary error code=${error.errorCodeName} pos=${exoPlayer.currentPosition} dur=${exoPlayer.duration} seekable=${exoPlayer.isCurrentMediaItemSeekable} extAudio=$latestHasExternalAudio dual=${audioCoordinator.isDualModeActive} cause=${error.cause?.message}",
                    error
                )
                // If MergingMediaSource failed (e.g., IllegalMergeException period mismatch on Source 2),
                // promote ONCE per sourceVersion to Dual-Clock so primary video keeps playing (no recursive loop!).
                val alreadyFellBack = latestFallbackVersion == liveSession.sourceVersion
                if (latestHasExternalAudio && !audioCoordinator.isDualModeActive && !alreadyFellBack && !liveSession.primaryStream.url.isNullOrBlank()) {
                    lastFallbackSourceVersion = liveSession.sourceVersion
                    android.util.Log.w(
                        "NOIR_AUDIO_FALLBACK",
                        "Single merged error (${error.errorCodeName}) v=${liveSession.sourceVersion}; promoting once to DualClock"
                    )
                    val resumePos = exoPlayer.currentPosition.coerceAtLeast(positionMs)
                    val keepPlaying = exoPlayer.playWhenReady
                    val videoOnly = NoirMediaSourceFactory.buildPrimaryMediaSource(
                        context = context,
                        videoUrl = currentSession.primaryStream.url!!,
                        videoHeaders = currentSession.primaryStream.headers,
                        subtitle = selectedSubtitle,
                        customDataSourceFactory = currentSession.torrentVideoDataSourceFactory
                    )
                    audioCoordinator.configureDualClockExternalAudio(
                        audioUri = currentSession.effectiveAudioUrl!!,
                        audioHeaders = currentSession.effectiveAudioHeaders,
                        customDataSourceFactory = currentSession.progressiveAudioDataSourceFactory,
                        preferredLanguage = currentSession.externalAudioLanguage
                            ?: settings.preferredAudioLanguage.ifBlank { "Tamil" },
                        initialVideoPositionMs = resumePos,
                        delayOffsetMs = audioOffsetMs,
                        windowStartBaseMs = currentSession.preparedWindowBaseOffsetMs,
                        playbackSpeed = playbackSpeed,
                        shouldPlay = keepPlaying,
                        onError = { err -> compatibilityWarning = err }
                    )
                    exoPlayer.setMediaSource(videoOnly, resumePos)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = keepPlaying
                    return
                }
                val (errTitle, friendlyMsg) = classifyPlaybackException(error, isLive)
                NoirLogger.e(NoirLogger.TAG_PLAYBACK_ERROR, "ExoPlayer error session=$sessionId code=${error.errorCodeName}", error)
                playbackErrorTitle = errTitle
                playbackError = friendlyMsg
                technicalErrorDetails = "Code: ${error.errorCodeName} (${error.errorCode})\nMessage: ${error.message}\nCause: ${error.cause?.message ?: "None"}"
                isBuffering = false
                lifecycleState = PlaybackLifecycleState.ERROR
                viewModel.updatePlaybackLifecycleState(sessionId, PlaybackLifecycleState.ERROR, friendlyMsg)
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                activity?.isInPictureInPictureMode == true
            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START) {
                if (!inPip) applyImmersiveMode()
            }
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

    // Manage True Immersive Fullscreen, Display Cutout, PiP listener & System UI restoration.
    DisposableEffect(componentActivity) {
        val pipListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            inPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                showControls = false
                showAudioLanguageMenu = false
                showOverflowMenu = false
            } else {
                applyImmersiveMode()
            }
        }
        componentActivity?.addOnPictureInPictureModeChangedListener(pipListener)
        onDispose {
            componentActivity?.removeOnPictureInPictureModeChangedListener(pipListener)
        }
    }

    DisposableEffect(activity, view) {
        val win = activity?.window
        val prevCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && win != null) {
            when (win.attributes.layoutInDisplayCutoutMode) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES ->
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER ->
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    win.attributes.layoutInDisplayCutoutMode == WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                ) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
        } else {
            0
        }
        @Suppress("DEPRECATION")
        val prevStatusColor = win?.statusBarColor ?: android.graphics.Color.BLACK
        @Suppress("DEPRECATION")
        val prevNavColor = win?.navigationBarColor ?: android.graphics.Color.BLACK
        val controller = win?.let { WindowCompat.getInsetsController(it, view) }
        val prevBehavior = controller?.systemBarsBehavior
            ?: WindowInsetsControllerCompat.BEHAVIOR_DEFAULT

        applyImmersiveMode()

        onDispose {
            if (win != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val lp = win.attributes
                    lp.layoutInDisplayCutoutMode = when (prevCutoutMode) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES ->
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER ->
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
                        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                            prevCutoutMode == WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        ) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                        }
                    }
                    win.attributes = lp
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    @Suppress("DEPRECATION")
                    run {
                        win.statusBarColor = prevStatusColor
                        win.navigationBarColor = prevNavColor
                    }
                }
                WindowCompat.getInsetsController(win, view).apply {
                    systemBarsBehavior = prevBehavior
                    show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    LaunchedEffect(
        windowInfo.isWindowFocused,
        configuration.orientation,
        inPipMode,
        showVideoSourceSheet,
        showAudioSourceSheet,
        showAudioSyncSheet,
        showSettingsSheet,
        showSubsDrawer,
        showAudioLanguageMenu,
        showOverflowMenu
    ) {
        if (windowInfo.isWindowFocused && !inPipMode) {
            applyImmersiveMode()
        }
    }

    // Release ExoPlayer + Dual-Clock AudioCoordinator & restore screen brightness/orientation on exit.
    DisposableEffect(Unit) {
        onDispose {
            NoirLogger.i(NoirLogger.TAG_PLAYER, "Releasing ExoPlayer + AudioCoordinator & restoring window state")
            audioCoordinator.release()
            exoPlayer.release()
            activity?.window?.let { win ->
                val attrs = win.attributes
                attrs.screenBrightness = originalWindowBrightness
                win.attributes = attrs
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Bounded timeout so pendingSeekPositionMs never sticks permanently
    LaunchedEffect(pendingSeekPositionMs) {
        if (pendingSeekPositionMs != null) {
            delay(3_000L)
            pendingSeekPositionMs = null
        }
    }

    // Smooth timeline tick, Dual-Clock drift lock, & periodic history persistence
    LaunchedEffect(exoPlayer, sessionId, audioOffsetMs, playbackError, isLive) {
        var tick = 0
        while (true) {
            if (playbackError == null) {
                val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val curBuf = exoPlayer.bufferedPosition.coerceAtLeast(curPos)
                val rawDur = exoPlayer.duration
                val curDur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur else durationMs
                if (!isUserDragging && pendingSeekPositionMs == null) {
                    positionMs = curPos
                    sliderPositionMs = curPos
                }
                bufferedPositionMs = curBuf
                if (curDur > 0L) durationMs = curDur
                canSeek = exoPlayer.isCurrentMediaItemSeekable &&
                    exoPlayer.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                if (hasExternalAudio && audioCoordinator.isDualModeActive) {
                    audioCoordinator.tickSyncLock()
                }
                tick++
                if (!isLive && isPlaying && !isBuffering && curDur > 0L && tick % 12 == 0) {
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
            delay(300L)
        }
    }

    // Auto-hide controls after ~3 seconds while playing and no overlay is active
    LaunchedEffect(
        showControls,
        isPlaying,
        lastInteractionToken,
        showVideoSourceSheet,
        showAudioSourceSheet,
        showSmartMergeSheet,
        showAudioSyncSheet,
        showSettingsSheet,
        showSubsDrawer,
        showAudioLanguageMenu,
        showOverflowMenu
    ) {
        val anySheetOpen = showVideoSourceSheet ||
            showAudioSourceSheet ||
            showSmartMergeSheet ||
            showAudioSyncSheet ||
            showSettingsSheet ||
            showSubsDrawer ||
            showAudioLanguageMenu ||
            showOverflowMenu
        if (showControls && isPlaying && !anySheetOpen && !isLocked && playbackError == null) {
            delay(3000L)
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

    var pendingProgressiveSeekMs by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(pendingProgressiveSeekMs) {
        val targetMs = pendingProgressiveSeekMs ?: return@LaunchedEffect
        delay(280L)
        if (hasExternalAudio && currentSession.isProgressiveAudioStream && currentSession.externalAudioStream != null) {
            val winStart = currentSession.preparedWindowBaseOffsetMs
            val cachedEnd = winStart + audioPrepState.cachedDurationMs
            if (targetMs < winStart || (cachedEnd > winStart && targetMs > cachedEnd + 25_000L)) {
                android.util.Log.i("NOIR_AUDIO_SEEK", "Debounced progressive re-anchor to ${targetMs}ms (window=$winStart..$cachedEnd)")
                viewModel.prepareOrMergeExternalAudio(
                    audioStream = currentSession.externalAudioStream,
                    mode = SmartAudioMergeMode.PROGRESSIVE_EXTRACT,
                    targetLanguage = currentSession.externalAudioLanguage ?: settings.preferredAudioLanguage.ifBlank { "Tamil" },
                    preferredTrackId = currentSession.externalAudioTrackId,
                    currentPositionMs = targetMs,
                    primaryDurationMs = durationMs,
                    autoSyncEnabled = false,
                    mergeImmediatelyOnReady = true
                )
            }
        }
        pendingProgressiveSeekMs = null
    }

    fun seekToSafe(targetMs: Long) {
        if (isLive) return
        val reqId = ++seekRequestCounter
        val hasValidDur = durationMs > 0L
        val clamped = if (hasValidDur) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
        val keepPlaying = exoPlayer.playWhenReady
        pendingSeekPositionMs = clamped
        sliderPositionMs = clamped
        positionMs = clamped
        android.util.Log.i(
            "NOIR_SEEK_REQUEST",
            "req=$reqId session=$sessionId cur=${exoPlayer.currentPosition}ms target=${clamped}ms dur=${durationMs}ms canSeek=$canSeek extAudio=$hasExternalAudio keepPlaying=$keepPlaying"
        )
        if (!exoPlayer.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            pendingSeekPositionMs = null
            com.company.noir.presentation.components.NoirTopNotificationManager.warning(
                "Seek Unavailable",
                "This stream does not support seeking right now."
            )
            return
        }
        exoPlayer.seekTo(clamped)
        audioCoordinator.onPrimarySeek(clamped)
        exoPlayer.playWhenReady = keepPlaying
        if (hasExternalAudio && currentSession.isProgressiveAudioStream && currentSession.externalAudioStream != null) {
            val winStart = currentSession.preparedWindowBaseOffsetMs
            val cachedEnd = winStart + audioPrepState.cachedDurationMs
            if (clamped < winStart || (cachedEnd > winStart && clamped > cachedEnd + 25_000L)) {
                pendingProgressiveSeekMs = clamped
            }
        }
        lastInteractionToken++
    }

    fun applyAudioOffset(newOffsetMs: Long, persist: Boolean = true) {
        val clamped = newOffsetMs.coerceIn(-5000L, 5000L)
        val prevOffset = audioOffsetMs
        audioOffsetMs = clamped

        if (persist) {
            viewModel.saveAudioOffset(
                mediaId = currentSession.media.id,
                offsetMs = clamped,
                languageLabel = currentSession.effectiveAudioDisplayName,
                season = currentSession.season,
                episode = currentSession.episode,
                videoSourceId = currentSession.primaryStream.id,
                audioSourceId = currentSession.effectiveAudioSourceId,
                audioTrackId = currentSession.externalAudioTrackId
            )
        }
        NoirLogger.d(NoirLogger.TAG_AUDIO_SYNC, "Applied audioOffset=${clamped}ms prev=${prevOffset}ms dual=${audioCoordinator.isDualModeActive}")

        if (hasExternalAudio && !audioCoordinator.isDualModeActive && clamped < 0L && !currentSession.primaryStream.url.isNullOrBlank()) {
            // Switch seamlessly to Dual-Clock External Audio without restarting video playback!
            val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val videoOnly = NoirMediaSourceFactory.buildPrimaryMediaSource(
                context = context,
                videoUrl = currentSession.primaryStream.url,
                videoHeaders = currentSession.primaryStream.headers,
                subtitle = selectedSubtitle
            )
            exoPlayer.setMediaSource(videoOnly, curPos)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = isPlaying
            audioCoordinator.configureDualClockExternalAudio(
                audioUri = currentSession.effectiveAudioUrl.orEmpty(),
                audioHeaders = currentSession.effectiveAudioHeaders,
                customDataSourceFactory = currentSession.progressiveAudioDataSourceFactory,
                preferredLanguage = currentSession.externalAudioLanguage ?: settings.preferredAudioLanguage.ifBlank { "Tamil" },
                initialVideoPositionMs = curPos,
                delayOffsetMs = clamped,
                windowStartBaseMs = currentSession.preparedWindowBaseOffsetMs,
                playbackSpeed = playbackSpeed,
                shouldPlay = isPlaying,
                onError = { err -> compatibilityWarning = err }
            )
        } else {
            audioCoordinator.updateDelayOffsetMs(clamped)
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
                    view.subtitleView?.let { subView ->
                        val style = settings.subtitleStyle
                        subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp)
                        val fgColor = runCatching {
                            android.graphics.Color.parseColor(style.textColorHex)
                        }.getOrDefault(android.graphics.Color.WHITE)
                        val bgAlpha = (style.backgroundOpacity.coerceIn(0f, 1f) * 255).toInt()
                        val bgColor = android.graphics.Color.argb(bgAlpha, 0, 0, 0)
                        val edge = if (style.edgeShadow) CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW else CaptionStyleCompat.EDGE_TYPE_NONE
                        subView.setStyle(
                            CaptionStyleCompat(
                                fgColor,
                                bgColor,
                                android.graphics.Color.TRANSPARENT,
                                edge,
                                android.graphics.Color.BLACK,
                                if (style.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                            )
                        )
                        subView.setBottomPaddingFraction((style.bottomPaddingDp / 360f).coerceIn(0.03f, 0.35f))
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
                            audioCoordinator.onPrimarySpeedChanged(2.0f)
                            isSpeedBoosting = true
                            NoirLogger.d(NoirLogger.TAG_GESTURES, "Long-press 2x speed ON")
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isSpeedBoosting) {
                                exoPlayer.playbackParameters = PlaybackParameters(preHoldSpeed)
                                audioCoordinator.onPrimarySpeedChanged(preHoldSpeed)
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

        // Torrent Preparation Screen (shown while libtorrent4j resolves metadata, connects peers & buffers start)
        if (currentSession.contentType == PlaybackContentType.TORRENT &&
            currentSession.torrentVideoDataSourceFactory == null &&
            playbackError == null
        ) {
            TorrentPreparationOverlay(
                telemetry = torrentTelemetry,
                reportedSeedersFallback = currentSession.primaryStream.seeders,
                magnetUri = torrentTelemetry.magnetUri ?: currentSession.resolvedMagnetUri,
                accent = accent,
                onRetry = { viewModel.retryTorrentPreparation() },
                onContinueWaiting = { viewModel.continueWaitingTorrent() },
                onChangeSource = { showVideoSourceSheet = true },
                onCancel = {
                    viewModel.cancelTorrentPreparation()
                    onClose()
                },
                onOpenExternalClient = { rawMagnet ->
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(rawMagnet)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }.onFailure {
                        viewModel.showMessage("No external torrent client installed.")
                    }
                }
            )
        } else if (loadingText != null && playbackError == null) {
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
            visible = isSpeedBoosting && !inPipMode,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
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

        // Error Overlay with specific cause, expandable technical diagnostics & Copy Error
        playbackError?.let { err ->
            var showTechDetails by remember(sessionId, err) { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(NoirColors.SurfaceSecondary)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = playbackErrorTitle ?: if (isLive) "Channel Unavailable" else "Playback Failed",
                        style = MaterialTheme.typography.titleLarge,
                        color = NoirColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )

                    val techText = technicalErrorDetails ?: currentSession.torrentTechnicalDetails
                    if (!techText.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            onClick = { showTechDetails = !showTechDetails },
                            shape = RoundedCornerShape(10.dp),
                            color = NoirColors.Card,
                            border = BorderStroke(0.75.dp, NoirColors.BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (showTechDetails) "Technical Details ▴" else "Technical Details ▾",
                                        fontSize = 11.5.sp,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    TextButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString("${playbackErrorTitle ?: "Error"}: $err\n$techText"))
                                            viewModel.showMessage("Copied technical error details")
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Copy Error", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                                if (showTechDetails) {
                                    Text(
                                        text = techText,
                                        fontSize = 10.5.sp,
                                        color = NoirColors.TextTertiary,
                                        maxLines = 8,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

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
                                playbackErrorTitle = null
                                isBuffering = true
                                if (currentSession.contentType == PlaybackContentType.TORRENT) {
                                    viewModel.retryTorrentPreparation()
                                } else {
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = true
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Retry", color = Color.White, maxLines = 1, softWrap = false)
                        }
                    }
                    if (!isLive && hasExternalAudio) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val keepPos = exoPlayer.currentPosition.takeIf { it > 0L } ?: positionMs
                                playbackError = null
                                playbackErrorTitle = null
                                isBuffering = true
                                viewModel.resetToOriginalAudio(keepPos)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF27272A)),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Continue With Original Audio", color = Color.White, maxLines = 1, softWrap = false)
                        }
                    }
                    if (!isLive && !currentSession.resolvedMagnetUri.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(currentSession.resolvedMagnetUri!!)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }.onFailure {
                                    viewModel.showMessage("No external torrent client installed.")
                                }
                            }
                        ) {
                            Text("Open External Client (Optional)", fontSize = 12.sp, color = NoirColors.TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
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
        if (isLocked && !inPipMode) {
            IconButton(
                onClick = { isLocked = false; showControls = true; lastInteractionToken++ },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .displayCutoutPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
            ) {
                Icon(Icons.Default.LockOpen, contentDescription = "Unlock", tint = Color.White)
            }
        }

        // Main Modern AMOLED Player Controls Overlay
        AnimatedVisibility(
            visible = showControls && !isLocked && !inPipMode && playbackError == null,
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
                val activeEmbeddedTrack = remember(embeddedAudioTracks) {
                    embeddedAudioTracks.firstOrNull { it.isSelected }
                        ?: embeddedAudioTracks.firstOrNull { it.isSupported }
                }
                val currentAudioLanguageLabel = remember(
                    hasExternalAudio,
                    currentSession.externalAudioLanguage,
                    currentSession.effectiveAudioDisplayName,
                    activeEmbeddedTrack
                ) {
                    if (hasExternalAudio) {
                        currentSession.externalAudioLanguage?.takeIf { it.isNotBlank() }
                            ?: currentSession.effectiveAudioDisplayName.substringAfter("·").trim()
                                .substringBefore("·").trim()
                                .ifBlank { "External" }
                    } else {
                        activeEmbeddedTrack?.info?.languageName ?: "Audio"
                    }
                }
                val showTopAudioButton = !isLive && (embeddedAudioTracks.size > 1 || hasExternalAudio)
                val isWideForEpisodeButtons = !isCompactWidth || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

                // TOP BAR
                // Left side: Back (48dp), Title + Season/Episode (concise, no codec spam in toolbar)
                // Right side: Audio Language dropdown button, Subtitles, Settings, Overflow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(NoirColors.GlassBackground)
                            .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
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
                            if (hasExternalAudio) {
                                append(if (audioTelemetry.isVerifiedProducingAudio) " · External Audio" else " · Preparing Audio")
                            }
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
                    }

                    if (showTopAudioButton) {
                        val arrowRotation by animateFloatAsState(
                            targetValue = if (showAudioLanguageMenu) 180f else 0f,
                            animationSpec = tween(180),
                            label = "audioArrow"
                        )
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showOverflowMenu = false
                                showAudioLanguageMenu = !showAudioLanguageMenu
                                lastInteractionToken++
                            },
                            shape = CircleShape,
                            color = if (showAudioLanguageMenu || hasExternalAudio) Color(0xCC1C1C1E) else NoirColors.GlassBackground,
                            border = BorderStroke(
                                0.75.dp,
                                if (showAudioLanguageMenu || hasExternalAudio) Color.White.copy(alpha = 0.42f)
                                else NoirColors.GlassBorder
                            ),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Audiotrack,
                                    contentDescription = "Audio language",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = currentAudioLanguageLabel,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = if (isCompactWidth) 78.dp else 120.dp)
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = NoirColors.TextSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .rotate(arrowRotation)
                                )
                            }
                        }
                    }

                    if (!isLive) {
                        IconButton(
                            onClick = {
                                showAudioLanguageMenu = false
                                showOverflowMenu = false
                                showSubsDrawer = !showSubsDrawer
                                lastInteractionToken++
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showSubsDrawer || selectedSubtitle != null) Color.White.copy(alpha = 0.24f)
                                    else NoirColors.GlassBackground
                                )
                                .border(
                                    0.75.dp,
                                    if (showSubsDrawer || selectedSubtitle != null) Color.White.copy(alpha = 0.45f)
                                    else NoirColors.GlassBorder,
                                    CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            showAudioLanguageMenu = false
                            showOverflowMenu = false
                            showSettingsSheet = true
                            lastInteractionToken++
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(NoirColors.GlassBackground)
                            .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Player settings", tint = Color.White, modifier = Modifier.size(20.dp))
                    }

                    IconButton(
                        onClick = {
                            showAudioLanguageMenu = false
                            showOverflowMenu = !showOverflowMenu
                            lastInteractionToken++
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(NoirColors.GlassBackground)
                            .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Dismissible Scrim when Top-Right Dropdown or Overflow Menu is open
                if (showAudioLanguageMenu || showOverflowMenu) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                showAudioLanguageMenu = false
                                showOverflowMenu = false
                            }
                    )
                }

                // TOP-RIGHT FLOATING AUDIO LANGUAGE DROPDOWN (Dark translucent, 16dp corners, smooth fade+scale)
                AnimatedVisibility(
                    visible = showAudioLanguageMenu && !isLive,
                    enter = fadeIn(tween(150)) + scaleIn(
                        animationSpec = tween(170),
                        initialScale = 0.92f,
                        transformOrigin = TransformOrigin(1f, 0f)
                    ),
                    exit = fadeOut(tween(120)) + scaleOut(
                        animationSpec = tween(120),
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(1f, 0f)
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .displayCutoutPadding()
                        .padding(top = 56.dp, end = 14.dp)
                ) {
                    val isLandscapeLayout = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xE6101012),
                        border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                        shadowElevation = 20.dp,
                        modifier = Modifier.widthIn(min = 248.dp, max = 308.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = if (isLandscapeLayout) 248.dp else 380.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Audio Language",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Default: ${settings.preferredAudioLanguage}",
                                    fontSize = 10.sp,
                                    color = NoirColors.TextTertiary
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )

                            embeddedAudioTracks.forEach { ref ->
                                val isActive = !hasExternalAudio && ref.isSelected
                                val rowEnabled = ref.isSupported
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = rowEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            hasExplicitUserAudioSelection = true
                                            explicitSelectedLangName = ref.info.languageName
                                            if (hasExternalAudio) {
                                                pendingEmbeddedLangOnRestore = ref.info.languageName
                                                viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                                            } else {
                                                NoirMediaSourceFactory.selectAudioTrack(exoPlayer, ref)
                                            }
                                            showAudioLanguageMenu = false
                                            lastInteractionToken++
                                        }
                                        .background(if (isActive) accent.copy(alpha = 0.14f) else Color.Transparent)
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.width(18.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isActive) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = ref.info.languageName,
                                        fontSize = 13.sp,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                        color = when {
                                            !rowEnabled -> NoirColors.TextTertiary.copy(alpha = 0.5f)
                                            isActive -> Color.White
                                            else -> Color(0xFFE4E4E7)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val badgeText = if (!rowEnabled) {
                                        "Unsupported"
                                    } else {
                                        ref.info.shortFormatBadge ?: ref.info.codec ?: ""
                                    }
                                    if (badgeText.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    if (!rowEnabled) Color.White.copy(alpha = 0.04f)
                                                    else Color.White.copy(alpha = 0.08f)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = badgeText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (!rowEnabled) NoirColors.TextTertiary.copy(alpha = 0.55f) else NoirColors.TextSecondary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )

                            Text(
                                text = "EXTERNAL AUDIO",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = NoirColors.TextTertiary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                            DropdownActionRow(
                                icon = Icons.Default.FolderOpen,
                                label = "Select External Audio",
                                onClick = {
                                    showAudioLanguageMenu = false
                                    localAudioPicker.launch(arrayOf("audio/*"))
                                }
                            )
                            DropdownActionRow(
                                icon = Icons.Default.Audiotrack,
                                label = "Merge Audio From Another Source",
                                onClick = {
                                    showAudioLanguageMenu = false
                                    showSmartMergeSheet = true
                                }
                            )
                            DropdownActionRow(
                                icon = Icons.Default.GraphicEq,
                                label = "Audio Synchronization",
                                onClick = {
                                    showAudioLanguageMenu = false
                                    showAudioSyncSheet = true
                                }
                            )
                            if (hasExternalAudio) {
                                DropdownActionRow(
                                    icon = Icons.Default.Restore,
                                    label = "Restore Original Audio",
                                    accentTint = accent,
                                    onClick = {
                                        showAudioLanguageMenu = false
                                        viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                                    }
                                )
                            }
                        }
                    }
                }

                // TOP-RIGHT IN-WINDOW OVERFLOW MENU (Secondary actions move here gracefully on small screens)
                AnimatedVisibility(
                    visible = showOverflowMenu,
                    enter = fadeIn(tween(140)) + scaleIn(
                        animationSpec = tween(160),
                        initialScale = 0.92f,
                        transformOrigin = TransformOrigin(1f, 0f)
                    ),
                    exit = fadeOut(tween(110)) + scaleOut(
                        animationSpec = tween(110),
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(1f, 0f)
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .displayCutoutPadding()
                        .padding(top = 60.dp, end = 14.dp, bottom = 108.dp)
                ) {
                    val safeMenuMaxHeight = (configuration.screenHeightDp.dp - 176.dp).coerceIn(140.dp, 320.dp)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xE6101012),
                        border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                        shadowElevation = 20.dp,
                        modifier = Modifier.widthIn(min = 228.dp, max = 276.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = safeMenuMaxHeight)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 6.dp)
                        ) {
                            if (!isLive) {
                                if (!isWideForEpisodeButtons && currentSession.previousEpisode != null) {
                                    DropdownActionRow(Icons.Default.SkipPrevious, "Previous Episode") {
                                        showOverflowMenu = false
                                        viewModel.playAdjacentEpisode(-1)
                                    }
                                }
                                if (!isWideForEpisodeButtons && currentSession.nextEpisode != null) {
                                    DropdownActionRow(Icons.Default.SkipNext, "Next Episode") {
                                        showOverflowMenu = false
                                        viewModel.playAdjacentEpisode(1)
                                    }
                                }
                                if (isCompactWidth) {
                                    DropdownActionRow(Icons.Default.Speed, "Playback Speed (${playbackSpeed}x)") {
                                        showOverflowMenu = false
                                        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                        val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                        playbackSpeed = next
                                        exoPlayer.playbackParameters = PlaybackParameters(next)
                                        audioCoordinator.onPrimarySpeedChanged(next)
                                    }
                                    DropdownActionRow(Icons.Default.AspectRatio, "Aspect Ratio (${aspectMode.label})") {
                                        showOverflowMenu = false
                                        aspectMode = AspectRatioLayoutMath.nextMode(aspectMode)
                                    }
                                }
                                DropdownActionRow(Icons.Default.VideoLibrary, "Video Source") {
                                    showOverflowMenu = false
                                    showVideoSourceSheet = true
                                }
                                DropdownActionRow(Icons.Default.Audiotrack, "Smart Audio Merge") {
                                    showOverflowMenu = false
                                    showSmartMergeSheet = true
                                }
                                DropdownActionRow(Icons.Default.FolderOpen, "Select Local Audio") {
                                    showOverflowMenu = false
                                    localAudioPicker.launch(arrayOf("audio/*"))
                                }
                                DropdownActionRow(Icons.Default.GraphicEq, "Audio Synchronization") {
                                    showOverflowMenu = false
                                    showAudioSyncSheet = true
                                }
                                if (hasExternalAudio) {
                                    DropdownActionRow(Icons.Default.Restore, "Restore Original Audio", accentTint = accent) {
                                        showOverflowMenu = false
                                        viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                                    }
                                }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                DropdownActionRow(Icons.Default.PictureInPictureAlt, "Picture-in-Picture") {
                                    showOverflowMenu = false
                                    val params = PictureInPictureParams.Builder()
                                        .setAspectRatio(Rational(16, 9))
                                        .build()
                                    activity?.enterPictureInPictureMode(params)
                                }
                            }
                            DropdownActionRow(Icons.Default.Cast, "Cast to TV") {
                                showOverflowMenu = false
                                viewModel.showMessage("Cast requires Google Cast receiver configuration on this network.")
                            }
                            DropdownActionRow(Icons.Default.AspectRatio, "Reset Zoom") {
                                showOverflowMenu = false
                                pinchZoomScale = 1f
                            }
                            DropdownActionRow(Icons.Default.Settings, "Player Settings") {
                                showOverflowMenu = false
                                showSettingsSheet = true
                            }
                            DropdownActionRow(Icons.Default.Lock, "Lock Screen") {
                                showOverflowMenu = false
                                isLocked = true
                                showControls = false
                            }
                        }
                    }
                }

                // CENTER TRANSPORT: Uncluttered 52dp secondary controls & 72dp Play/Pause button
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 20.dp else 28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isLive && isWideForEpisodeButtons && currentSession.previousEpisode != null) {
                        PlayerTransportCircleButton(
                            icon = Icons.Default.SkipPrevious,
                            contentDescription = "Previous episode",
                            buttonSize = 48.dp,
                            iconSize = 26.dp,
                            background = NoirColors.GlassBackground,
                            onClick = { viewModel.playAdjacentEpisode(-1) }
                        )
                    }
                    if (!isLive) {
                        PlayerTransportCircleButton(
                            icon = Icons.Default.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            buttonSize = 54.dp,
                            iconSize = 28.dp,
                            background = NoirColors.GlassBackground,
                            onClick = { seekToSafe((pendingSeekPositionMs ?: positionMs) - 10_000L) }
                        )
                    }
                    PlayerTransportCircleButton(
                        icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        buttonSize = 72.dp,
                        iconSize = 38.dp,
                        background = Color(0xB818181B),
                        borderColor = Color.White.copy(alpha = 0.34f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                            lastInteractionToken++
                        }
                    )
                    if (!isLive) {
                        PlayerTransportCircleButton(
                            icon = Icons.Default.Forward10,
                            contentDescription = "Forward 10 seconds",
                            buttonSize = 54.dp,
                            iconSize = 28.dp,
                            background = NoirColors.GlassBackground,
                            onClick = { seekToSafe((pendingSeekPositionMs ?: positionMs) + 10_000L) }
                        )
                    }
                    if (!isLive && isWideForEpisodeButtons && currentSession.nextEpisode != null) {
                        PlayerTransportCircleButton(
                            icon = Icons.Default.SkipNext,
                            contentDescription = "Next episode",
                            buttonSize = 48.dp,
                            iconSize = 26.dp,
                            background = NoirColors.GlassBackground,
                            onClick = { viewModel.playAdjacentEpisode(1) }
                        )
                    }
                }

                // BOTTOM BAR:
                // Row 1: Current Time + Full-Width Seek Bar w/ Buffered Progress + Duration
                // Row 2: Left (Lock, Speed) · Center (Video Source, External Audio) · Right (Aspect Ratio, Fullscreen)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .displayCutoutPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // External Audio diagnostic fallback banner (never leave user muted without recovery options!)
                    if (hasExternalAudio && !compatibilityWarning.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xD91A1013),
                            border = BorderStroke(0.75.dp, NoirColors.Warning.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = compatibilityWarning.orEmpty(),
                                    fontSize = 11.5.sp,
                                    color = Color(0xFFFDE68A),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { showSmartMergeSheet = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Fix Audio", fontSize = 11.sp, color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Original", fontSize = 11.sp, color = accent)
                                }
                            }
                        }
                    }

                    // Bottom Section — First Row: Time | Seekbar + Buffered Indicator | Duration
                    if (!isLive) {
                        val safeMax = durationMs.coerceAtLeast(1L)
                        val bufferedFraction = (bufferedPositionMs.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = TimeFormatters.formatDurationMs(if (isUserDragging || pendingSeekPositionMs != null) sliderPositionMs else positionMs),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(bufferedFraction)
                                            .fillMaxHeight()
                                            .background(Color.White.copy(alpha = 0.28f))
                                    )
                                }
                                Slider(
                                    value = sliderPositionMs.coerceIn(0L, safeMax).toFloat(),
                                    onValueChange = { value ->
                                        isUserDragging = true
                                        sliderPositionMs = value.toLong()
                                        lastInteractionToken++
                                    },
                                    onValueChangeFinished = {
                                        val target = sliderPositionMs
                                        pendingSeekPositionMs = target
                                        isUserDragging = false
                                        android.util.Log.d("NOIR_SEEK_UI", "Slider released target=${target}ms dur=${durationMs}ms canSeek=$canSeek")
                                        seekToSafe(target)
                                    },
                                    valueRange = 0f..safeMax.toFloat(),
                                    enabled = canSeek && durationMs > 0L,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = Color.White,
                                        inactiveTrackColor = Color.Transparent
                                    )
                                )
                            }
                            Text(
                                text = if (durationMs > 0L) {
                                    if (showRemainingTime) AspectRatioLayoutMath.formatRemainingLabel(positionMs, durationMs)
                                    else TimeFormatters.formatDurationMs(durationMs)
                                } else "--:--",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.clickable { showRemainingTime = !showRemainingTime }
                            )
                        }
                    }

                    // Bottom Section — Second Row (3 uncluttered groups, minimum 48dp touch height)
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // LEFT: Lock + Playback Speed
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlayerControlPillButton(
                                icon = Icons.Default.Lock,
                                label = if (isCompactWidth) null else "Lock",
                                selected = false,
                                accent = accent,
                                onClick = { isLocked = true; showControls = false }
                            )
                            if (!isLive && !isCompactWidth) {
                                PlayerControlPillButton(
                                    icon = Icons.Default.Speed,
                                    label = "${playbackSpeed}x",
                                    selected = playbackSpeed != 1.0f,
                                    accent = accent,
                                    onClick = {
                                        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                        val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                        playbackSpeed = next
                                        exoPlayer.playbackParameters = PlaybackParameters(next)
                                        audioCoordinator.onPrimarySpeedChanged(next)
                                        lastInteractionToken++
                                    }
                                )
                            }
                        }

                        // CENTER: Video Source + External Audio
                        if (!isLive) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlayerControlPillButton(
                                    icon = Icons.Default.VideoLibrary,
                                    label = if (isCompactWidth) "Video" else "Video Source",
                                    selected = showVideoSourceSheet,
                                    accent = accent,
                                    onClick = { showVideoSourceSheet = true; lastInteractionToken++ }
                                )
                                PlayerControlPillButton(
                                    icon = Icons.Default.Audiotrack,
                                    label = if (hasExternalAudio) currentAudioLanguageLabel else "External Audio",
                                    selected = hasExternalAudio || showSmartMergeSheet,
                                    accent = accent,
                                    onClick = { showSmartMergeSheet = true; lastInteractionToken++ }
                                )
                            }
                        }

                        // RIGHT: Aspect Ratio + Fullscreen
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isCompactWidth) {
                                PlayerControlPillButton(
                                    icon = Icons.Default.AspectRatio,
                                    label = aspectMode.label,
                                    selected = aspectMode != AspectRatioMode.FIT,
                                    accent = accent,
                                    onClick = {
                                        aspectMode = AspectRatioLayoutMath.nextMode(aspectMode)
                                        lastInteractionToken++
                                    }
                                )
                            }
                            PlayerControlPillButton(
                                icon = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                label = if (isCompactWidth) null else if (isLandscape) "Exit Full" else "Fullscreen",
                                selected = isLandscape,
                                accent = accent,
                                onClick = {
                                    isLandscape = !isLandscape
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    }
                                    lastInteractionToken++
                                }
                            )
                        }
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
                                .padding(top = 6.dp)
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

    // Bottom Sheets & Categorized Player Settings Panel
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

    if (showSmartMergeSheet && !isLive) {
        val authUid = viewModel.authSnapshot.collectAsState().value?.uid
            ?: viewModel.activeProfileId.collectAsState().value
        val savedForMovie by remember(authUid, currentSession.media.id) {
            viewModel.repository.externalAudioStorage.observeSavedAudioForContent(
                userId = authUid,
                contentId = currentSession.media.id
            )
        }.collectAsState(initial = emptyList())
        val sheetScope = androidx.compose.runtime.rememberCoroutineScope()

        SmartAudioMergeSheet(
            currentVideoStream = currentSession.primaryStream,
            currentVideoQualityLabel = activeResolutionBadge ?: currentSession.primaryStream.resolution.orEmpty(),
            currentMovieTitle = currentSession.media.title,
            currentMoviePosterUrl = currentSession.media.posterUrl,
            currentMovieDurationMs = durationMs,
            savedAudioTracks = savedForMovie,
            onUseSavedAudio = { saved ->
                val resolved = runCatching {
                    viewModel.repository.externalAudioStorage.resolvePrivateFile(saved.relativeFilePath)
                }.getOrNull()
                if (resolved != null && resolved.exists()) {
                    viewModel.importLocalAudioFile(
                        uriString = Uri.fromFile(resolved).toString(),
                        displayName = "${saved.language} (Saved Offline)",
                        currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    )
                    applyAudioOffset(saved.audioOffsetMs, persist = false)
                    sheetScope.launch {
                        viewModel.repository.externalAudioStorage.touchLastPlayed(saved.id)
                    }
                    showSmartMergeSheet = false
                } else {
                    viewModel.showMessage("Saved audio file is missing. Please prepare it again.")
                }
            },
            onDeleteSavedAudio = { saved ->
                sheetScope.launch {
                    viewModel.repository.externalAudioStorage.deleteTrack(saved)
                    viewModel.showMessage("Deleted saved ${saved.language} audio")
                }
            },
            candidateStreams = currentSession.availableStreams,
            activeExternalStream = currentSession.externalAudioStream,
            hasExternalAudio = hasExternalAudio,
            activeAudioLabel = currentSession.effectiveAudioDisplayName,
            audioOffsetMs = audioOffsetMs,
            initialMode = settings.preferredSmartAudioMode,
            initialLanguage = settings.preferredAudioLanguage.ifBlank { "Tamil" },
            prepState = audioPrepState,
            onInspectCandidate = { cand ->
                viewModel.inspectExternalAudioCandidate(cand)
            },
            onPrepareAudio = { cand, mode, lang, trackId, autoSync ->
                viewModel.prepareOrMergeExternalAudio(
                    audioStream = cand,
                    mode = mode,
                    targetLanguage = lang,
                    preferredTrackId = trackId,
                    currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                    primaryDurationMs = durationMs,
                    autoSyncEnabled = autoSync,
                    mergeImmediatelyOnReady = false
                )
            },
            onMergeAndPlay = { cand, mode, lang, trackId, autoSync ->
                viewModel.prepareOrMergeExternalAudio(
                    audioStream = cand,
                    mode = mode,
                    targetLanguage = lang,
                    preferredTrackId = trackId,
                    currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                    primaryDurationMs = durationMs,
                    autoSyncEnabled = autoSync,
                    mergeImmediatelyOnReady = true
                )
                showSmartMergeSheet = false
            },
            onApplyPreparedNow = { cand, prep ->
                viewModel.applyPreparedExternalAudio(
                    audioStream = cand,
                    prep = prep,
                    currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                )
                showSmartMergeSheet = false
            },
            onCancelPreparation = { viewModel.cancelAudioPreparation() },
            onPickLocalAudio = {
                localAudioPicker.launch(arrayOf("audio/*"))
            },
            onOpenManualSync = {
                showSmartMergeSheet = false
                showAudioSyncSheet = true
            },
            onRestoreOriginalAudio = {
                viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                showSmartMergeSheet = false
            },
            onDismiss = { showSmartMergeSheet = false }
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
            syncStatusText = autoSyncStatusText,
            isAutoSyncing = isAutoSyncing,
            onSetOffsetMs = { offset -> applyAudioOffset(offset, persist = true) },
            onAutoSync = {
                if (!hasExternalAudio) {
                    applyAudioOffset(0L, persist = true)
                    autoSyncStatusText = "Embedded track aligned to 0ms reference clock."
                } else {
                    isAutoSyncing = true
                    viewModel.runAutoAudioSync(
                        anchorPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        primaryDurationMs = durationMs
                    ) { res ->
                        isAutoSyncing = false
                        autoSyncStatusText = res.detailMessage
                        if (!res.isEditionMismatch && res.confidenceScore >= 0.40f) {
                            applyAudioOffset(res.detectedOffsetMs, persist = true)
                            viewModel.showMessage("Auto Sync locked: ${if (res.detectedOffsetMs > 0) "+" else ""}${res.detectedOffsetMs}ms")
                        } else {
                            viewModel.showMessage(res.detailMessage)
                        }
                    }
                }
            },
            onResetSync = {
                autoSyncStatusText = "Offset reset to 0ms."
                applyAudioOffset(0L, persist = true)
            },
            onRestoreOriginalAudio = {
                viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
                showAudioSyncSheet = false
            },
            onDismiss = { showAudioSyncSheet = false }
        )
    }

    PlayerSettingsPanel(
        visible = showSettingsSheet,
        isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        currentVideoStream = currentSession.primaryStream,
        activeResolutionBadge = activeResolutionBadge,
        aspectMode = aspectMode,
        colorPreset = colorPreset,
        playbackSpeed = playbackSpeed,
        sleepTimerMinutes = sleepTimerMinutes,
        repeatMode = repeatMode,
        embeddedTracks = embeddedAudioTracks,
        hasExternalAudio = hasExternalAudio,
        activeAudioLabel = currentSession.effectiveAudioDisplayName,
        audioOffsetMs = audioOffsetMs,
        subtitles = currentSession.subtitles,
        selectedSubtitle = selectedSubtitle,
        subtitleStyle = settings.subtitleStyle,
        settings = settings,
        isLive = isLive,
        transportType = currentSession.transportType,
        bufferedMs = (bufferedPositionMs - positionMs).coerceAtLeast(0L),
        bitrateEstimateMbps = videoTelemetry.bitrateKbps?.let { it / 1000f },
        audioTelemetry = audioTelemetry,
        videoTelemetry = videoTelemetry,
        cacheSummary = audioCacheSummary,
        torrentTelemetry = if (currentSession.contentType == PlaybackContentType.TORRENT) torrentTelemetry else null,
        onSelectAspectMode = { aspectMode = it },
        onSelectColorPreset = { colorPreset = it },
        onOpenVideoSource = { showVideoSourceSheet = true },
        onSelectEmbeddedTrack = { ref ->
            hasExplicitUserAudioSelection = true
            explicitSelectedLangName = ref.info.languageName
            if (hasExternalAudio) {
                pendingEmbeddedLangOnRestore = ref.info.languageName
                viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
            } else {
                NoirMediaSourceFactory.selectAudioTrack(exoPlayer, ref)
            }
        },
        onOpenSmartAudioMerge = { showSmartMergeSheet = true },
        onDownloadAudioOnly = {
            viewModel.updateSettings { it.copy(preferredSmartAudioMode = SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY) }
            showSmartMergeSheet = true
        },
        onSelectLocalAudio = {
            localAudioPicker.launch(arrayOf("audio/*"))
        },
        onOpenAudioSync = { showAudioSyncSheet = true },
        onRestoreOriginalAudio = {
            viewModel.resetToOriginalAudio(exoPlayer.currentPosition.coerceAtLeast(0L))
        },
        onSelectSubtitle = { selectedSubtitle = it },
        onUpdateSubtitleStyle = { transform ->
            viewModel.updateSettings { s -> s.copy(subtitleStyle = transform(s.subtitleStyle)) }
        },
        onSelectSpeed = { spd ->
            playbackSpeed = spd
            exoPlayer.playbackParameters = PlaybackParameters(spd)
            audioCoordinator.onPrimarySpeedChanged(spd)
        },
        onSelectSleepTimer = { sleepTimerMinutes = it },
        onSelectRepeatMode = { mode ->
            repeatMode = mode
            exoPlayer.repeatMode = mode
        },
        onToggleAutoPlayNext = { en ->
            viewModel.updateSettings { it.copy(autoPlayNextEpisode = en) }
        },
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
        onEnterPip = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                activity?.enterPictureInPictureMode(params)
            }
        },
        onSelectBufferProfile = { prof ->
            viewModel.updateSettings { it.copy(bufferProfile = prof) }
        },
        onClearTempAudioCache = { viewModel.clearTemporaryAudioCache() },
        onDismiss = { showSettingsSheet = false }
    )
}

@Composable
private fun PlayerTransportCircleButton(
    icon: ImageVector,
    contentDescription: String,
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    background: Color,
    borderColor: Color = NoirColors.GlassBorder,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "transportScale"
    )
    Box(
        modifier = Modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(background)
            .border(0.75.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun PlayerControlPillButton(
    icon: ImageVector,
    label: String?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Color.White.copy(alpha = 0.22f) else NoirColors.GlassBackground,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (selected) Color.White.copy(alpha = 0.45f) else NoirColors.GlassBorder
        ),
        modifier = Modifier.heightIn(min = 44.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 13.dp else 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label ?: "Player action",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun DropdownActionRow(
    icon: ImageVector,
    label: String,
    accentTint: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentTint ?: NoirColors.TextSecondary,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = accentTint ?: Color(0xFFE4E4E7),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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

private fun classifyPlaybackException(error: PlaybackException, isLive: Boolean): Pair<String, String> {
    val raw = "${error.message.orEmpty()} | ${error.cause?.message.orEmpty()} | ${error.cause?.cause?.message.orEmpty()}"
        .lowercase(Locale.US)
    val codeName = error.errorCodeName
    return when {
        raw.contains("torrent data unavailable") || raw.contains("requested position") ->
            "Torrent Data Unavailable" to
                "Required media pieces at this playback position are not yet downloaded. Wait for peers or seek back to buffered data."
        raw.contains("local streaming server") || (raw.contains("127.0.0.1") && raw.contains("connect")) ->
            "Local Streaming Server Unavailable" to
                "The internal loopback HTTP range server could not serve this torrent stream ($codeName)."
        raw.contains("insufficient storage") || raw.contains("enospc") ->
            "Insufficient Storage" to
                "Not enough free device storage available to buffer incoming media pieces."
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "Media Container Unsupported" to
                "ExoPlayer could not parse this media container or manifest ($codeName). Try switching to another source."
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            ((error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) && raw.contains("audio")) ->
            "Audio Decoder Failed" to
                "Your device audio decoder failed for this track ($codeName). Switch embedded audio track or use Smart Audio Merge."
        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ->
            "Video Decoder Failed" to
                "Your device video decoder failed to render this stream ($codeName). Choose another quality or source."
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ->
            if (raw.contains("torrent") || raw.contains("127.0.0.1")) {
                "Torrent Stream Interrupted" to
                    "Piece streaming timed out while reading from peers ($codeName). Retry or switch to a healthier torrent."
            } else {
                "Network Connection Interrupted" to if (isLive) {
                    "Live TV stream connection dropped or upstream host failed ($codeName)."
                } else {
                    "Stream network request failed or the upstream media URL expired ($codeName)."
                }
            }
        else ->
            "Playback Failed ($codeName)" to
                (error.cause?.localizedMessage ?: error.localizedMessage ?: "An unexpected playback error occurred.")
    }
}

@Composable
private fun TorrentPreparationOverlay(
    telemetry: com.company.noir.player.TorrentTelemetrySnapshot,
    reportedSeedersFallback: Int?,
    magnetUri: String?,
    accent: Color,
    onRetry: () -> Unit,
    onContinueWaiting: () -> Unit,
    onChangeSource: () -> Unit,
    onCancel: () -> Unit,
    onOpenExternalClient: (String) -> Unit
) {
    val phaseStep = when (telemetry.phase) {
        com.company.noir.player.TorrentPrepPhase.INITIALIZING -> 0.14f
        com.company.noir.player.TorrentPrepPhase.RETRIEVING_METADATA -> 0.30f
        com.company.noir.player.TorrentPrepPhase.CONNECTING_PEERS -> 0.46f
        com.company.noir.player.TorrentPrepPhase.SELECTING_FILE -> 0.60f
        com.company.noir.player.TorrentPrepPhase.PREPARING_CONTAINER -> 0.74f
        com.company.noir.player.TorrentPrepPhase.BUFFERING_INITIAL,
        com.company.noir.player.TorrentPrepPhase.STALLED -> {
            val headProgress = (telemetry.contiguousHeadBytes.toFloat() / (4f * 1024f * 1024f)).coerceIn(0f, 1f)
            0.78f + (headProgress * 0.18f)
        }
        com.company.noir.player.TorrentPrepPhase.READY,
        com.company.noir.player.TorrentPrepPhase.STREAMING -> 1f
        else -> 0.10f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = phaseStep,
        animationSpec = spring(stiffness = 280f),
        label = "torrentPrepProgress"
    )
    val effectiveReportedSeeders = telemetry.reportedSeeders ?: reportedSeedersFallback
    val bufferedText = when {
        telemetry.contiguousHeadBytes > 0L -> formatTorrentBytes(telemetry.contiguousHeadBytes)
        telemetry.fileDownloadedBytes > 0L -> formatTorrentBytes(telemetry.fileDownloadedBytes)
        else -> "0 B"
    }
    val durationEstimateText = if (telemetry.estimatedBufferedDurationMs > 0L) {
        formatTorrentBufferDuration(telemetry.estimatedBufferedDurationMs)
    } else {
        "--"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEB070709))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier
                .fillMaxWidth(0.94f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF101116),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (telemetry.isPrivateTorrent) "BUILTIN P2P • PRIVATE TORRENT" else "BUILTIN P2P STREAM",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = accent
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = telemetry.phaseMessage,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (telemetry.phase != com.company.noir.player.TorrentPrepPhase.READY &&
                                telemetry.phase != com.company.noir.player.TorrentPrepPhase.STREAMING
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = accent,
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }

                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.12f)
                        )

                        if (telemetry.timedOutWaiting) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x28F59E0B),
                                border = BorderStroke(1.dp, Color(0x88F59E0B))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = when (telemetry.timeoutKind) {
                                            "metadata" -> "Metadata retrieval is taking longer than expected."
                                            "peers" -> "Peer discovery is slow on this swarm."
                                            else -> "Initial startup piece buffer is taking longer than usual."
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFFCD34D)
                                    )
                                    Text(
                                        text = "You can continue waiting for peers, switch streams, or retry.",
                                        fontSize = 11.sp,
                                        color = Color(0xFFD4D4D8)
                                    )
                                }
                            }
                        }

                        if (!telemetry.selectedFileName.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF171820),
                                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = telemetry.selectedFileName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (telemetry.selectedFileSizeBytes > 0L) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = formatTorrentBytes(telemetry.selectedFileSizeBytes),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NoirColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TorrentMetricCell(
                                    label = "Seeders reported",
                                    value = effectiveReportedSeeders?.toString() ?: "--",
                                    modifier = Modifier.weight(1f)
                                )
                                TorrentMetricCell(
                                    label = "Connected peers",
                                    value = if (telemetry.connectedSeeders > 0) {
                                        "${telemetry.connectedPeers} (${telemetry.connectedSeeders} seeds)"
                                    } else {
                                        "${telemetry.connectedPeers}"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TorrentMetricCell(
                                    label = "Download speed",
                                    value = formatTorrentSpeed(telemetry.downloadRateBytesPerSec),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TorrentMetricCell(
                                    label = "Buffered data",
                                    value = bufferedText,
                                    modifier = Modifier.weight(1f)
                                )
                                TorrentMetricCell(
                                    label = "Playable buffer",
                                    value = durationEstimateText,
                                    modifier = Modifier.weight(1f)
                                )
                                TorrentMetricCell(
                                    label = "Pieces",
                                    value = if (telemetry.totalFilePieces > 0) {
                                        "${telemetry.availablePieceCount}/${telemetry.totalFilePieces}"
                                    } else {
                                        "--"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text(
                            text = "Trackers: ${telemetry.trackerStatus} • DHT: ${if (telemetry.isPrivateTorrent) "Disabled (Private)" else "${telemetry.dhtNodes} nodes"}",
                            fontSize = 11.sp,
                            color = NoirColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (telemetry.timedOutWaiting) {
                                androidx.compose.material3.Button(
                                    onClick = onContinueWaiting,
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Continue Waiting", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            } else {
                                androidx.compose.material3.Button(
                                    onClick = onRetry,
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = onChangeSource,
                                border = BorderStroke(1.dp, NoirColors.Border),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Change Source", fontSize = 12.sp, color = Color.White, maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.TextButton(onClick = onCancel) {
                                Text("Cancel", fontSize = 12.sp, color = NoirColors.TextSecondary)
                            }
                            if (!magnetUri.isNullOrBlank()) {
                                androidx.compose.material3.TextButton(onClick = { onOpenExternalClient(magnetUri) }) {
                                    Text("Open External Client", fontSize = 12.sp, color = NoirColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TorrentMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF16171E),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.07f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = NoirColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatTorrentBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

private fun formatTorrentSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB/s", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB/s", mb)
}

private fun formatTorrentBufferDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (mins > 0L) "${mins}m ${secs}s" else "${secs}s"
}
