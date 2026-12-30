package com.company.noir

import android.app.ActivityManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.StreamSource
import com.company.noir.presentation.components.FloatingBottomNavBar
import com.company.noir.presentation.components.NoirNotificationData
import com.company.noir.presentation.components.NoirNotificationType
import com.company.noir.presentation.components.NoirTopNotificationHost
import com.company.noir.presentation.components.NoirTopNotificationManager
import com.company.noir.presentation.components.StreamSelectionSheet
import com.company.noir.presentation.navigation.NoirRoutes
import com.company.noir.presentation.screens.AccountSecurityScreen
import com.company.noir.presentation.screens.AnimeScreen
import com.company.noir.presentation.screens.CloudSyncScreen
import com.company.noir.presentation.screens.DetailsScreen
import com.company.noir.presentation.screens.ExploreScreen
import com.company.noir.presentation.screens.ExtensionsScreen
import com.company.noir.presentation.screens.HomeScreen
import com.company.noir.presentation.screens.IntegrationsScreen
import com.company.noir.presentation.screens.LibraryScreen
import com.company.noir.presentation.screens.LiveHubScreen
import com.company.noir.presentation.screens.LoginScreen
import com.company.noir.presentation.screens.OTTProviderScreen
import com.company.noir.presentation.screens.PlayerScreen
import com.company.noir.presentation.screens.ProfileScreen
import com.company.noir.presentation.screens.ProfileSelectionScreen
import com.company.noir.presentation.screens.RegisterScreen
import com.company.noir.presentation.screens.SavedAudioScreen
import com.company.noir.presentation.screens.SettingsScreen
import androidx.compose.ui.text.font.FontWeight
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirMotion
import com.company.noir.presentation.theme.NoirRadii
import com.company.noir.presentation.theme.NoirTheme
import com.company.noir.presentation.theme.rememberReducedMotionEnabled
import com.company.noir.presentation.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureRecentTaskIcon()
        setContent {
            val settings by viewModel.settings.collectAsState()
            NoirTheme(accentHex = settings.accentHex) {
                NoirAppRoot(viewModel)
            }
        }
    }

    private fun configureRecentTaskIcon() {
        runCatching {
            val label = getString(R.string.app_name)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setTaskDescription(
                    ActivityManager.TaskDescription.Builder()
                        .setLabel(label)
                        .setIcon(R.mipmap.ic_launcher)
                        .build()
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                setTaskDescription(ActivityManager.TaskDescription(label, R.mipmap.ic_launcher))
            } else {
                val icon = BitmapFactory.decodeResource(resources, R.drawable.noir_logo)
                @Suppress("DEPRECATION")
                setTaskDescription(ActivityManager.TaskDescription(label, icon))
            }
        }
    }
}

@Composable
private fun NoirAppRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val authSnapshot by viewModel.authSnapshot.collectAsState()
    val isAuthenticated = authSnapshot != null
    val initialStartRoute = remember { if (viewModel.authSnapshot.value != null) NoirRoutes.HOME else NoirRoutes.LOGIN }
    val currentRoute = backStack?.destination?.route ?: initialStartRoute
    val authRoutes = remember { setOf(NoirRoutes.AUTH, NoirRoutes.LOGIN, NoirRoutes.REGISTER) }
    val streamSheetState by viewModel.streamSheet.collectAsState()
    val resumePrompt by viewModel.resumePrompt.collectAsState()
    val undoBanner by viewModel.undoBanner.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val topNotification by NoirTopNotificationManager.current.collectAsState()
    var pendingExternalAudio by remember { mutableStateOf<StreamSource?>(null) }
    val reducedMotion = rememberReducedMotionEnabled()
    var homeScrollTrigger by remember { mutableIntStateOf(0) }
    var exploreScrollTrigger by remember { mutableIntStateOf(0) }
    var liveScrollTrigger by remember { mutableIntStateOf(0) }
    var libraryScrollTrigger by remember { mutableIntStateOf(0) }

    // Auth-first navigation guard: logged-out users cannot access Home or protected screens
    LaunchedEffect(isAuthenticated, currentRoute) {
        if (!isAuthenticated && currentRoute !in authRoutes) {
            android.util.Log.i("NOIR_NAVIGATION", "Unauthenticated access to $currentRoute -> redirecting to LOGIN")
            navController.navigate(NoirRoutes.LOGIN) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        } else if (isAuthenticated && currentRoute in authRoutes) {
            android.util.Log.i("NOIR_AUTH", "Authenticated session active -> clearing auth stack to HOME")
            navController.navigate(NoirRoutes.HOME) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        val type = when {
            msg.contains("fail", true) || msg.contains("error", true) || msg.contains("unable", true) -> NoirNotificationType.ERROR
            msg.contains("missing", true) || msg.contains("warning", true) -> NoirNotificationType.WARNING
            msg.contains("success", true) || msg.contains("saved", true) || msg.contains("deleted", true) ||
                msg.contains("added", true) || msg.contains("copied", true) || msg.contains("updated", true) ||
                msg.contains("cleared", true) -> NoirNotificationType.SUCCESS
            else -> NoirNotificationType.INFO
        }
        NoirTopNotificationManager.show(
            NoirNotificationData(
                type = type,
                title = when (type) {
                    NoirNotificationType.SUCCESS -> "Done"
                    NoirNotificationType.ERROR -> "Notice"
                    NoirNotificationType.WARNING -> "Heads Up"
                    else -> "NOIR"
                },
                message = msg
            )
        )
        viewModel.clearMessage()
    }

    LaunchedEffect(undoBanner?.token) {
        val banner = undoBanner ?: return@LaunchedEffect
        NoirTopNotificationManager.show(
            NoirNotificationData(
                type = NoirNotificationType.INFO,
                title = "Continue Watching",
                message = banner.message,
                actionLabel = banner.actionLabel,
                durationMs = 5000L,
                onAction = { viewModel.undoClearContinueWatching() }
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NavHost(
            navController = navController,
            startDestination = initialStartRoute,
            modifier = Modifier
                .fillMaxSize()
                .background(NoirColors.Background),
            enterTransition = { fadeIn(animationSpec = NoirMotion.navTween(if (reducedMotion) 0 else NoirMotion.NAV_MS)) },
            exitTransition = { fadeOut(animationSpec = NoirMotion.quickTween(if (reducedMotion) 0 else NoirMotion.ICON_MS)) },
            popEnterTransition = { fadeIn(animationSpec = NoirMotion.navTween(if (reducedMotion) 0 else NoirMotion.NAV_MS)) },
            popExitTransition = { fadeOut(animationSpec = NoirMotion.quickTween(if (reducedMotion) 0 else NoirMotion.ICON_MS)) }
        ) {
            composable(NoirRoutes.HOME) {
                HomeScreen(
                    viewModel = viewModel,
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    },
                    onPlayMedia = { item ->
                        viewModel.openStreamSheet(item)
                    },
                    onOpenAnime = { navController.navigate(NoirRoutes.ANIME) },
                    onOpenExplore = { navController.navigate(NoirRoutes.EXPLORE) },
                    onOpenLive = { navController.navigate(NoirRoutes.LIVE) },
                    onOpenExtensions = { navController.navigate(NoirRoutes.EXTENSIONS) },
                    onOpenLibrary = { navController.navigate(NoirRoutes.LIBRARY) },
                    onOpenOttProvider = { provider ->
                        viewModel.openOttProvider(provider)
                        navController.navigate(NoirRoutes.OTT_PROVIDER)
                    },
                    onOpenProfile = { navController.navigate(NoirRoutes.PROFILE) },
                    onOpenIntegrations = { navController.navigate(NoirRoutes.INTEGRATIONS) },
                    scrollToTopTrigger = homeScrollTrigger
                )
            }
            composable(NoirRoutes.EXPLORE) {
                ExploreScreen(
                    viewModel = viewModel,
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    },
                    onOpenAnime = { navController.navigate(NoirRoutes.ANIME) },
                    scrollToTopTrigger = exploreScrollTrigger
                )
            }
            composable(NoirRoutes.ANIME) {
                AnimeScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    }
                )
            }
            composable(NoirRoutes.LIVE) {
                LiveHubScreen(
                    viewModel = viewModel,
                    onPlayChannel = { channel ->
                        viewModel.playLiveChannel(channel)
                        navController.navigate(NoirRoutes.PLAYER)
                    },
                    scrollToTopTrigger = liveScrollTrigger
                )
            }
            composable(NoirRoutes.LIBRARY) {
                LibraryScreen(
                    viewModel = viewModel,
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    },
                    scrollToTopTrigger = libraryScrollTrigger
                )
            }
            composable(NoirRoutes.DETAILS) {
                DetailsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenStreams = { item, epId -> viewModel.openStreamSheet(item, epId) }
                )
            }
            composable(NoirRoutes.PLAYER) {
                PlayerScreen(
                    viewModel = viewModel,
                    onClose = {
                        viewModel.closePlayer()
                        navController.popBackStack()
                    },
                    onSwitchSource = {
                        viewModel.playerSession.value?.media?.let { m ->
                            viewModel.openStreamSheet(m, viewModel.playerSession.value?.episodeId)
                        }
                    }
                )
            }
            composable(NoirRoutes.EXTENSIONS) {
                ExtensionsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(NoirRoutes.INTEGRATIONS) {
                IntegrationsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(NoirRoutes.SETTINGS) {
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenLogin = { navController.navigate(NoirRoutes.LOGIN) { launchSingleTop = true } },
                    onOpenCloudSync = { navController.navigate(NoirRoutes.CLOUD_SYNC) { launchSingleTop = true } },
                    onOpenSavedAudio = { navController.navigate(NoirRoutes.SAVED_AUDIO) { launchSingleTop = true } },
                    onOpenAccountSecurity = { navController.navigate(NoirRoutes.ACCOUNT_SECURITY) { launchSingleTop = true } }
                )
            }
            composable(NoirRoutes.ACCOUNT_SECURITY) {
                AccountSecurityScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onSignedOut = {
                        navController.navigate(NoirRoutes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(NoirRoutes.SAVED_AUDIO) {
                SavedAudioScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(NoirRoutes.PROFILE) {
                ProfileScreen(
                    viewModel = viewModel,
                    onOpenAuth = { navController.navigate(NoirRoutes.LOGIN) { launchSingleTop = true } },
                    onOpenRegister = { navController.navigate(NoirRoutes.REGISTER) { launchSingleTop = true } },
                    onOpenProfiles = { navController.navigate(NoirRoutes.PROFILE_SELECTION) },
                    onOpenCloudSync = { navController.navigate(NoirRoutes.CLOUD_SYNC) },
                    onOpenExtensions = { navController.navigate(NoirRoutes.EXTENSIONS) },
                    onOpenIntegrations = { navController.navigate(NoirRoutes.INTEGRATIONS) },
                    onOpenSettings = { navController.navigate(NoirRoutes.SETTINGS) }
                )
            }
            composable(NoirRoutes.AUTH) {
                LoginScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAuthenticated = {
                        while (navController.currentBackStackEntry?.destination?.route in setOf(NoirRoutes.AUTH, NoirRoutes.LOGIN, NoirRoutes.REGISTER)) {
                            if (!navController.popBackStack()) break
                        }
                    },
                    onNavigateToRegister = {
                        navController.navigate(NoirRoutes.REGISTER) { launchSingleTop = true }
                    }
                )
            }
            composable(NoirRoutes.LOGIN) {
                LoginScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAuthenticated = {
                        while (navController.currentBackStackEntry?.destination?.route in setOf(NoirRoutes.AUTH, NoirRoutes.LOGIN, NoirRoutes.REGISTER)) {
                            if (!navController.popBackStack()) break
                        }
                    },
                    onNavigateToRegister = {
                        navController.navigate(NoirRoutes.REGISTER) { launchSingleTop = true }
                    }
                )
            }
            composable(NoirRoutes.REGISTER) {
                RegisterScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAuthenticated = {
                        while (navController.currentBackStackEntry?.destination?.route in setOf(NoirRoutes.AUTH, NoirRoutes.LOGIN, NoirRoutes.REGISTER)) {
                            if (!navController.popBackStack()) break
                        }
                    },
                    onNavigateToLogin = {
                        if (!navController.popBackStack(NoirRoutes.LOGIN, inclusive = false)) {
                            navController.navigate(NoirRoutes.LOGIN) {
                                popUpTo(NoirRoutes.REGISTER) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }
            composable(NoirRoutes.PROFILE_SELECTION) {
                ProfileSelectionScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onSelected = { navController.popBackStack() }
                )
            }
            composable(NoirRoutes.CLOUD_SYNC) {
                CloudSyncScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAuth = { navController.navigate(NoirRoutes.LOGIN) { launchSingleTop = true } },
                    onOpenRegister = { navController.navigate(NoirRoutes.REGISTER) { launchSingleTop = true } }
                )
            }
            composable(NoirRoutes.OTT_PROVIDER) {
                OTTProviderScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenDetails = { item ->
                        viewModel.openDetails(item)
                        navController.navigate(NoirRoutes.DETAILS)
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = currentRoute in NoirRoutes.PRIMARY_TABS,
            enter = fadeIn(NoirMotion.quickTween(if (reducedMotion) 0 else NoirMotion.ICON_MS)) + slideInVertically(if (reducedMotion) tween(0) else NoirMotion.sheetSpring()) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FloatingBottomNavBar(
                currentRoute = currentRoute,
                onSelectRoute = { route ->
                    if (route != currentRoute) {
                        navController.navigate(route) {
                            popUpTo(NoirRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                onReselectRoute = { route ->
                    when (route) {
                        NoirRoutes.HOME -> homeScrollTrigger++
                        NoirRoutes.EXPLORE -> exploreScrollTrigger++
                        NoirRoutes.LIVE -> liveScrollTrigger++
                        NoirRoutes.LIBRARY -> libraryScrollTrigger++
                    }
                }
            )
        }

        NoirTopNotificationHost(
            notification = topNotification,
            onDismiss = {
                if (undoBanner != null) viewModel.dismissUndoBanner()
                NoirTopNotificationManager.dismiss()
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        StreamSelectionSheet(
            state = streamSheetState,
            onDismiss = { viewModel.closeStreamSheet() },
            onSortChange = { viewModel.updateStreamSort(it) },
            onFilterChange = { viewModel.updateStreamFilter(it) },
            onProbeHealth = { viewModel.probeStreamHealth(it) },
            onCheckAll = { viewModel.checkAllStreams(forceRefresh = false) },
            onCheckAgain = { viewModel.checkAllStreams(forceRefresh = true) },
            onCancelChecks = { viewModel.cancelStreamHealthChecks() },
            onRetryFailedChecks = { viewModel.retryFailedStreamChecks() },
            onToggleAvailableOnly = { viewModel.toggleAvailableOnlyFilter(it) },
            onToggleIncludeUnverified = { viewModel.toggleIncludeUnverifiedInAvailableOnly(it) },
            onPlayStream = { stream ->
                val media = streamSheetState.media ?: return@StreamSelectionSheet
                viewModel.startPlayback(
                    media = media,
                    primaryStream = stream,
                    externalAudioStream = pendingExternalAudio,
                    episodeId = streamSheetState.episodeId,
                    season = streamSheetState.season,
                    episode = streamSheetState.episode,
                    startFromBeginning = streamSheetState.startFromBeginning,
                    onReadyToNavigate = {
                        if (currentRoute != NoirRoutes.PLAYER) {
                            navController.navigate(NoirRoutes.PLAYER)
                        }
                    }
                )
                pendingExternalAudio = null
            },
            onUseAsExternalAudio = { audioStream ->
                pendingExternalAudio = audioStream
                viewModel.showMessage("Selected Audio 2: ${audioStream.providerName}. Now pick a video stream.")
            },
            onRetrySearch = { viewModel.retryStreamSearch() },
            onManageProviders = {
                viewModel.closeStreamSheet()
                navController.navigate(NoirRoutes.EXTENSIONS)
            }
        )

        resumePrompt?.let { prompt ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissResumePrompt() },
                shape = RoundedCornerShape(NoirRadii.LargeCard),
                containerColor = NoirColors.Surface,
                titleContentColor = Color.White,
                textContentColor = NoirColors.TextSecondary,
                title = { Text("Continue watching?", fontWeight = FontWeight.SemiBold) },
                text = {
                    val label = if (prompt.season != null && prompt.episode != null) {
                        "${prompt.media.title} (S${prompt.season} E${prompt.episode})"
                    } else {
                        prompt.media.title
                    }
                    Text("You previously watched $label up to ${TimeFormatters.formatDurationMs(prompt.savedPositionMs)}.")
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.confirmResumePrompt(resumeFromSaved = false) }) {
                        Text("Start from Beginning", color = NoirColors.TextSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmResumePrompt(resumeFromSaved = true) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text(
                            text = "Resume ${TimeFormatters.formatDurationMs(prompt.savedPositionMs)}",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }

        // Instant AMOLED fade-out splash once first frame composes (zero artificial startup delay)
        var showSplash by rememberSaveable { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            if (showSplash) {
                showSplash = false
            }
        }
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(80)),
            exit = fadeOut(tween(240, easing = NoirMotion.EaseOutQuint))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NoirColors.Background),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.noir_logo),
                    contentDescription = "NOIR",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(124.dp)
                        .clip(RoundedCornerShape(28.dp))
                )
            }
        }
    }
}
