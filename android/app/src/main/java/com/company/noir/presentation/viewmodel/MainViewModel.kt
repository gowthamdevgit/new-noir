package com.company.noir.presentation.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.BuiltinExtensions
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.NoirLogger
import com.company.noir.core.OttCatalogHelper
import com.company.noir.core.OttCategorySection
import com.company.noir.core.OttDiscoverSpec
import com.company.noir.core.OttNavigationTab
import com.company.noir.core.PlaybackClassifier
import com.company.noir.core.PlaybackContentType
import com.company.noir.core.PlaybackLifecycleState
import com.company.noir.core.PlaybackSessionGuard
import com.company.noir.core.PlaybackStatusMessages
import com.company.noir.core.PlaybackTransportType
import com.company.noir.core.Ranking
import com.company.noir.core.ResumeDecision
import com.company.noir.core.ResumePolicy
import com.company.noir.core.SmartRankPreferences
import com.company.noir.core.SmartSourceRanker
import com.company.noir.core.TmdbCredentialHelper
import com.company.noir.core.TorrentErrorCode
import com.company.noir.core.TorrentMagnetResolver
import com.company.noir.data.local.LivePlaylistEntity
import com.company.noir.data.model.AppRemoteConfig
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.DeviceRecord
import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.ExtensionConfigBackup
import com.company.noir.data.model.ExtensionInstallPreview
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.FirebaseConnectionDiagnostics
import com.company.noir.data.model.GuestMigrationPromptState
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.data.model.LiveTvPlaylist
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.OttFilterState
import com.company.noir.data.model.OttMonetizationType
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.PersonDetails
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.ProviderFetchStatus
import com.company.noir.data.model.SmartAudioMergeMode
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.SyncStatusSummary
import com.company.noir.data.model.TmdbConnectionState
import com.company.noir.data.model.TmdbConnectionStatus
import com.company.noir.data.model.TmdbGenreInfo
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.AuthResult
import com.company.noir.data.remote.firebase.AuthUserSnapshot
import com.company.noir.data.remote.firebase.FirestoreConnectionTestResult
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.data.repository.NoirRepository
import com.company.noir.player.AudioCacheSummary
import com.company.noir.player.AudioPrepPhase
import com.company.noir.player.AudioSyncAnalyzer
import com.company.noir.player.ExternalAudioPrepState
import com.company.noir.player.SyncCorrelationResult
import com.company.noir.player.TorrentMediaDataSource
import com.company.noir.player.TorrentSessionException
import com.company.noir.player.TorrentTelemetrySnapshot
import androidx.media3.datasource.DataSource
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

data class HomeFeedState(
    val isLoading: Boolean = true,
    val isLoadingOttSections: Boolean = false,
    val error: String? = null,
    val heroItems: List<MediaItem> = emptyList(),
    val ottProviders: List<OttProviderInfo> = emptyList(),
    val ottProvidersError: String? = null,
    val trendingToday: List<MediaItem> = emptyList(),
    val latestOttReleases: List<MediaItem> = emptyList(),
    val top10India: List<MediaItem> = emptyList(),
    val tamilPicks: List<MediaItem> = emptyList(),
    val tamilDubbedMovies: List<MediaItem> = emptyList(),
    val trendingMovies: List<MediaItem> = emptyList(),
    val trendingSeries: List<MediaItem> = emptyList(),
    val topImdbMovies: List<MediaItem> = emptyList(),
    val topImdbMoviesVerified: Boolean = false,
    val netflixProvider: OttProviderInfo? = null,
    val popularOnNetflix: List<MediaItem> = emptyList(),
    val primeProvider: OttProviderInfo? = null,
    val popularOnPrime: List<MediaItem> = emptyList(),
    val jioHotstarProvider: OttProviderInfo? = null,
    val popularOnJioHotstar: List<MediaItem> = emptyList(),
    val sonyLivProvider: OttProviderInfo? = null,
    val popularOnSonyLiv: List<MediaItem> = emptyList(),
    val latestMalayalamMovies: List<MediaItem> = emptyList(),
    val latestTeluguMovies: List<MediaItem> = emptyList(),
    val topAnime: List<MediaItem> = emptyList(),
    val koreanDramas: List<MediaItem> = emptyList(),
    val actionAndThriller: List<MediaItem> = emptyList(),
    val recommendedForYou: List<MediaItem> = emptyList(),
    val upcomingMovies: List<MediaItem> = emptyList()
)

data class OttProviderScreenState(
    val provider: OttProviderInfo? = null,
    val selectedTab: OttNavigationTab = OttNavigationTab.ALL,
    val availableTabs: List<OttNavigationTab> = listOf(OttNavigationTab.ALL),
    val heroBackdropUrl: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val categories: List<OttCategorySection> = emptyList(),
    val movieGenres: List<TmdbGenreInfo> = emptyList(),
    val tvGenres: List<TmdbGenreInfo> = emptyList(),
    val filterState: OttFilterState = OttFilterState(),
    val isFilterActive: Boolean = false,
    val isLoadingFiltered: Boolean = false,
    val filteredItems: List<MediaItem> = emptyList(),
    val filteredPage: Int = 1,
    val isLoadingMoreFiltered: Boolean = false,
    val canLoadMoreFiltered: Boolean = true,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<MediaItem> = emptyList()
)

data class SectionViewAllState(
    val isOpen: Boolean = false,
    val title: String = "",
    val provider: OttProviderInfo? = null,
    val discoverSpec: OttDiscoverSpec? = null,
    val items: List<MediaItem> = emptyList(),
    val page: Int = 1,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false
)

data class PlayerSession(
    val playbackSessionId: Long = 0L,
    val media: MediaItem,
    val primaryStream: StreamSource,
    val externalAudioStream: StreamSource? = null,
    val externalAudioTrackLabel: String? = null,
    val externalAudioTrackId: String? = null,
    val externalAudioLanguage: String? = null,
    val externalAudioFormatBadge: String? = null,
    val localAudioUri: String? = null,
    val localAudioLabel: String? = null,
    val smartAudioMode: SmartAudioMergeMode = SmartAudioMergeMode.AUTOMATIC,
    val preparedAudioUri: String? = null,
    val preparedAudioHeaders: Map<String, String> = emptyMap(),
    val preparedAudioCacheId: String? = null,
    val preparedWindowBaseOffsetMs: Long = 0L,
    val isProgressiveAudioStream: Boolean = false,
    val progressiveAudioDataSourceFactory: DataSource.Factory? = null,
    val verifiedExternalAudioActive: Boolean = false,
    val torrentVideoDataSourceFactory: DataSource.Factory? = null,
    val torrentResolvedLocalUrl: String? = null,
    val torrentSelectedFileName: String? = null,
    val torrentErrorCode: TorrentErrorCode? = null,
    val torrentTechnicalDetails: String? = null,
    val resolvedMagnetUri: String? = null,
    val availableStreams: List<StreamSource> = emptyList(),
    val episodeId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val initialPositionMs: Long = 0L,
    val initialAudioOffsetMs: Long = 0L,
    val subtitles: List<SubtitleTrackInfo> = emptyList(),
    val contentType: PlaybackContentType = PlaybackContentType.DIRECT_VIDEO,
    val transportType: PlaybackTransportType = PlaybackTransportType.HTTP_PROGRESSIVE,
    val lifecycleState: PlaybackLifecycleState = PlaybackLifecycleState.PREPARING_DIRECT_STREAM,
    val loadingMessage: String? = null,
    val errorMessage: String? = null,
    val previousEpisode: EpisodeItem? = null,
    val nextEpisode: EpisodeItem? = null,
    val historyEpochAtStart: Long = 0L,
    val sourceVersion: Int = 0
) {
    val isLive: Boolean
        get() = contentType == PlaybackContentType.LIVE_TV || primaryStream.isLive || media.type == MediaType.LIVE

    val hasExternalAudio: Boolean
        get() = !localAudioUri.isNullOrBlank() ||
            !preparedAudioUri.isNullOrBlank() ||
            !externalAudioStream?.url.isNullOrBlank()

    val effectiveAudioUrl: String?
        get() = localAudioUri?.takeIf { it.isNotBlank() }
            ?: preparedAudioUri?.takeIf { it.isNotBlank() }
            ?: externalAudioStream?.url?.takeIf { it.isNotBlank() }

    val effectiveAudioHeaders: Map<String, String>
        get() = when {
            !localAudioUri.isNullOrBlank() -> emptyMap()
            !preparedAudioUri.isNullOrBlank() -> preparedAudioHeaders
            else -> externalAudioStream?.headers.orEmpty()
        }

    val effectiveAudioSourceId: String?
        get() = when {
            !localAudioUri.isNullOrBlank() -> "local_${localAudioUri.hashCode()}"
            externalAudioStream != null -> externalAudioStream.id
            else -> null
        }

    val effectiveAudioDisplayName: String
        get() = when {
            !localAudioLabel.isNullOrBlank() -> localAudioLabel
            !externalAudioTrackLabel.isNullOrBlank() -> externalAudioTrackLabel
            externalAudioStream != null -> ExternalAudioMatcher.buildAudioSourceLabel(externalAudioStream)
            else -> "Original Audio"
        }
}

data class ResumePromptState(
    val media: MediaItem,
    val primaryStream: StreamSource,
    val externalAudioStream: StreamSource? = null,
    val episodeId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val savedPositionMs: Long,
    val durationMs: Long,
    val availableStreams: List<StreamSource> = emptyList(),
    val onConfirmed: () -> Unit = {}
)

data class UndoBannerState(
    val message: String,
    val actionLabel: String = "Undo",
    val token: Long = System.currentTimeMillis()
)

data class StreamSheetState(
    val isOpen: Boolean = false,
    val media: MediaItem? = null,
    val episodeId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val isLoading: Boolean = false,
    val streams: List<StreamSource> = emptyList(),
    val statuses: List<ProviderFetchStatus> = emptyList(),
    val rejectedCount: Int = 0,
    val animeMappingSummary: String? = null,
    val sortMode: StreamSortMode = StreamSortMode.SMART,
    val activeFilter: String = "All",
    val error: String? = null,
    val startFromBeginning: Boolean = false,
    val isCheckingAll: Boolean = false,
    val checkingTotal: Int = 0,
    val checkingCompleted: Int = 0,
    val checkingAvailableCount: Int = 0,
    val checkingUnavailableCount: Int = 0,
    val checkingUnknownCount: Int = 0,
    val availableOnlyFilter: Boolean = false,
    val includeUnverifiedInAvailableOnly: Boolean = false,
    val hasCompletedHealthSweep: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = NoirRepository(application)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val activeProfileId: StateFlow<String> = repository.activeProfileIdFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "default")

    val profiles: StateFlow<List<UserProfile>> = repository.profilesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf(UserProfile()))

    val personalServers: StateFlow<List<PersonalServerConfig>> = repository.personalServersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val extensions: StateFlow<List<ExtensionItem>> = repository.extensionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val liveChannels: StateFlow<List<LiveTvChannel>> = repository.liveChannelsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val livePlaylists: StateFlow<List<LiveTvPlaylist>> = repository.livePlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentUser: StateFlow<FirebaseUser?> = repository.auth.authStateFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.auth.currentUser)

    val authSnapshot: StateFlow<AuthUserSnapshot?> = repository.auth.authSnapshotFlow
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            repository.auth.currentUser?.let { with(repository.auth) { it.toSnapshot() } }
        )

    val watchlist: StateFlow<List<MediaItem>> = activeProfileId
        .flatMapLatest { repository.observeLibraryBucket(it, "watchlist") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<MediaItem>> = activeProfileId
        .flatMapLatest { repository.observeLibraryBucket(it, "favorites") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val continueWatching: StateFlow<List<WatchProgress>> = activeProfileId
        .flatMapLatest { repository.observeContinueWatching(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val watchHistory: StateFlow<List<WatchProgress>> = activeProfileId
        .flatMapLatest { repository.observeWatchHistory(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchHistory: StateFlow<List<String>> = activeProfileId
        .flatMapLatest { repository.observeSearchHistory(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _homeFeed = MutableStateFlow(HomeFeedState())
    val homeFeed: StateFlow<HomeFeedState> = _homeFeed.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _selectedMedia = MutableStateFlow<MediaItem?>(null)
    val selectedMedia: StateFlow<MediaItem?> = _selectedMedia.asStateFlow()

    private val _isLoadingDetails = MutableStateFlow(false)
    val isLoadingDetails: StateFlow<Boolean> = _isLoadingDetails.asStateFlow()

    private val _streamSheet = MutableStateFlow(StreamSheetState())
    val streamSheet: StateFlow<StreamSheetState> = _streamSheet.asStateFlow()

    private val _playerSession = MutableStateFlow<PlayerSession?>(null)
    val playerSession: StateFlow<PlayerSession?> = _playerSession.asStateFlow()

    private val _installPreview = MutableStateFlow<ExtensionInstallPreview?>(null)
    val installPreview: StateFlow<ExtensionInstallPreview?> = _installPreview.asStateFlow()

    private val _isInspecting = MutableStateFlow(false)
    val isInspecting: StateFlow<Boolean> = _isInspecting.asStateFlow()

    private val _devices = MutableStateFlow<List<DeviceRecord>>(emptyList())
    val devices: StateFlow<List<DeviceRecord>> = _devices.asStateFlow()

    private val _remoteConfig = MutableStateFlow(AppRemoteConfig())
    val remoteConfig: StateFlow<AppRemoteConfig> = _remoteConfig.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatusSummary())
    val syncStatus: StateFlow<SyncStatusSummary> = _syncStatus.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _resumePrompt = MutableStateFlow<ResumePromptState?>(null)
    val resumePrompt: StateFlow<ResumePromptState?> = _resumePrompt.asStateFlow()

    private val _undoBanner = MutableStateFlow<UndoBannerState?>(null)
    val undoBanner: StateFlow<UndoBannerState?> = _undoBanner.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _verificationPendingEmail = MutableStateFlow<String?>(null)
    val verificationPendingEmail: StateFlow<String?> = _verificationPendingEmail.asStateFlow()

    private val _guestMigrationPrompt = MutableStateFlow<GuestMigrationPromptState?>(null)
    val guestMigrationPrompt: StateFlow<GuestMigrationPromptState?> = _guestMigrationPrompt.asStateFlow()

    private val _dbTestResult = MutableStateFlow<FirestoreConnectionTestResult?>(null)
    val dbTestResult: StateFlow<FirestoreConnectionTestResult?> = _dbTestResult.asStateFlow()

    private val _firebaseDiagnostics = MutableStateFlow(FirebaseConnectionDiagnostics())
    val firebaseDiagnostics: StateFlow<FirebaseConnectionDiagnostics> = _firebaseDiagnostics.asStateFlow()

    private val _tmdbStatus = MutableStateFlow(TmdbConnectionStatus())
    val tmdbStatus: StateFlow<TmdbConnectionStatus> = _tmdbStatus.asStateFlow()

    private val _selectedPerson = MutableStateFlow<PersonDetails?>(null)
    val selectedPerson: StateFlow<PersonDetails?> = _selectedPerson.asStateFlow()

    private val _isLoadingPerson = MutableStateFlow(false)
    val isLoadingPerson: StateFlow<Boolean> = _isLoadingPerson.asStateFlow()

    private val _ottProviderState = MutableStateFlow(OttProviderScreenState())
    val ottProviderState: StateFlow<OttProviderScreenState> = _ottProviderState.asStateFlow()

    private val _sectionViewAll = MutableStateFlow(SectionViewAllState())
    val sectionViewAll: StateFlow<SectionViewAllState> = _sectionViewAll.asStateFlow()

    val audioPrepState: StateFlow<ExternalAudioPrepState> = repository.audioExtractionEngine.prepState
    val audioCacheSummary: StateFlow<AudioCacheSummary> = repository.audioCacheManager.summary
    val torrentTelemetry: StateFlow<TorrentTelemetrySnapshot> = repository.torrentEngine.telemetry

    private val sessionGuard = PlaybackSessionGuard()
    private var activePlaybackJob: Job? = null
    private var activeTorrentPrepJob: Job? = null
    private var activeSubtitlesJob: Job? = null
    private var activeStreamFetchJob: Job? = null
    private var activeHealthCheckJob: Job? = null
    private var activeDetailsJob: Job? = null
    private var activePersonJob: Job? = null
    private var activeHomeLoadJob: Job? = null
    private var activeOttProviderJob: Job? = null
    private var activeOttFilterJob: Job? = null
    private var activeOttSearchJob: Job? = null
    private var activeAudioPrepJob: Job? = null
    private var activeAudioInspectJob: Job? = null
    private var activeAudioSyncJob: Job? = null
    private var cachedVerifiedTamilDubbed: List<MediaItem> = emptyList()
    private var lastClearedContinueWatching: List<WatchProgress> = emptyList()
    private var lastCloudProgressPushMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.ensureBuiltinExtensionsSeeded()
            loadHomeFeed()
            runCatching {
                val appCfg = repository.cloudSync.fetchAppConfig()
                _remoteConfig.value = repository.remoteConfig.fetchRemoteConfig(appCfg)
            }
            val usage = SyncHelpers.estimateDailyFirestoreUsage()
            _syncStatus.update {
                it.copy(
                    estimatedDailyReads = usage.dailyReads,
                    estimatedDailyWrites = usage.dailyWrites
                )
            }
        }
        viewModelScope.launch {
            settings.map { it.tmdbApiKey }
                .distinctUntilChanged()
                .collect { key ->
                    repository.tmdb.invalidateCache()
                    val parsed = TmdbCredentialHelper.parse(key)
                    if (parsed == null) {
                        _tmdbStatus.value = TmdbConnectionStatus(
                            state = TmdbConnectionState.UNCONFIGURED,
                            message = "Not configured"
                        )
                    } else {
                        val status = repository.tmdb.validateCredential(parsed.token)
                        _tmdbStatus.value = status
                        if (status.state == TmdbConnectionState.CONNECTED) {
                            loadHomeFeed()
                            _ottProviderState.value.provider?.let { p ->
                                openOttProvider(p)
                            }
                        }
                        _selectedMedia.value?.let { current ->
                            refreshDetailsWithTmdb(current, parsed.token)
                        }
                    }
                }
        }
        viewModelScope.launch {
            settings.map { it.favoriteOttProviderIds }
                .distinctUntilChanged()
                .collect { favIds ->
                    _homeFeed.update { state ->
                        if (state.ottProviders.isEmpty()) state
                        else state.copy(ottProviders = OttCatalogHelper.prioritizeProviders(state.ottProviders, favIds))
                    }
                }
        }
        viewModelScope.launch {
            settings.map { it.audioCacheMaxBytes }
                .distinctUntilChanged()
                .collect { maxBytes ->
                    repository.audioCacheManager.setMaxTemporaryBytes(maxBytes)
                }
        }
        viewModelScope.launch {
            settings
                .map {
                    listOf(
                        it.firestoreDatabaseId,
                        it.firebaseEmulatorEnabled.toString(),
                        it.firebaseEmulatorHost,
                        it.firebaseAuthEmulatorPort.toString(),
                        it.firestoreEmulatorPort.toString()
                    )
                }
                .distinctUntilChanged()
                .collect {
                    val s = settings.value
                    val isDebug = (getApplication<Application>().applicationInfo.flags and
                        android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                    if (isDebug && s.firebaseEmulatorEnabled) {
                        repository.auth.configureDebugEmulator(s.firebaseEmulatorHost, s.firebaseAuthEmulatorPort)
                    }
                    repository.cloudSync.configureRuntime(
                        databaseId = s.firestoreDatabaseId,
                        useEmulator = isDebug && s.firebaseEmulatorEnabled,
                        emulatorHost = s.firebaseEmulatorHost,
                        emulatorPort = s.firestoreEmulatorPort
                    )
                    _syncStatus.update { it.copy(databaseId = repository.cloudSync.currentDatabaseId) }
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                }
        }
        viewModelScope.launch {
            combine(authSnapshot, activeProfileId) { snap, profileId -> snap to profileId }
                .collect { (snap, profileId) ->
                    repository.cloudSync.clearListeners()
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                    if (snap == null) {
                        _devices.value = emptyList()
                        _guestMigrationPrompt.value = null
                        _verificationPendingEmail.value = null
                        _syncStatus.update {
                            it.copy(
                                state = if (repository.cloudSync.isConfigured) "idle" else "setup_needed",
                                databaseId = repository.cloudSync.currentDatabaseId
                            )
                        }
                        return@collect
                    }
                    if (!repository.cloudSync.isConfigured) {
                        _syncStatus.update { it.copy(state = "setup_needed") }
                        return@collect
                    }
                    if (!snap.isEmailVerified) {
                        _verificationPendingEmail.value = snap.email
                        _syncStatus.update {
                            it.copy(
                                state = "verification_required",
                                lastError = "Verify your email to unlock Firestore writes."
                            )
                        }
                        return@collect
                    }

                    _verificationPendingEmail.value = null
                    val deviceId = repository.prefs.getOrCreateDeviceId()
                    val currentSettings = settings.value
                    val activeProfile = syncSsoAvatarToActiveProfile(snap, profileId)

                    _syncStatus.update { it.copy(state = "syncing", lastError = null) }
                    runCatching {
                        repository.cloudSync.ensureBootstrapDocs(
                            uid = snap.uid,
                            email = snap.email,
                            displayName = snap.displayName,
                            authProvider = snap.authProvider,
                            photoUrl = snap.photoUrl,
                            activeProfile = activeProfile,
                            settings = currentSettings
                        )
                        repository.cloudSync.registerDevice(snap.uid, deviceId)
                        _guestMigrationPrompt.value = repository.computeGuestMigrationPrompt(snap.uid, profileId)
                        repository.pullCloudDataIntoLocal(snap.uid, profileId)
                        _devices.value = repository.cloudSync.fetchDevices(snap.uid)
                        val syncedAt = System.currentTimeMillis()
                        repository.prefs.setLastCloudSync(syncedAt)
                        _syncStatus.update {
                            it.copy(
                                state = "synced",
                                lastSyncedEpochMs = syncedAt,
                                lastError = null,
                                databaseId = repository.cloudSync.currentDatabaseId
                            )
                        }
                    }.onFailure { err ->
                        _syncStatus.update {
                            it.copy(state = "error", lastError = err.message ?: "Cloud sync failed")
                        }
                    }

                    repository.cloudSync.listenContinueWatching(snap.uid, profileId) { remoteList ->
                        viewModelScope.launch {
                            remoteList.forEach { remote ->
                                repository.saveWatchProgress(profileId, remote, pushCloud = false)
                            }
                        }
                    }
                }
        }
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    fun loadHomeFeed() {
        activeHomeLoadJob?.cancel()
        activeHomeLoadJob = viewModelScope.launch {
            _homeFeed.update { it.copy(isLoading = true, isLoadingOttSections = false, error = null, ottProvidersError = null) }
            val allExts = BuiltinExtensions.ALL_EXTENSIONS
            val seetiyo = allExts.find { it.id == "community.seetiyo" }
            val cinemeta = allExts.find { it.id == "com.linvo.cinemeta" }
            val regional = allExts.find { it.id == "org.nuvio.regionalcatalog" }
            val tmdbKey = settings.value.tmdbApiKey.trim()
            val mdblistKey = settings.value.mdblistApiKey.trim()
            val watchRegion = settings.value.preferredWatchRegion.ifBlank { "IN" }

            // Phase 1: Base catalogs + TMDB India watch providers + TMDB Trending Today
            val tamilDeferred = async {
                runCatching {
                    seetiyo?.let { repository.api.fetchStremioCatalog(it, "movie", "ta_latest") }.orEmpty()
                }.getOrElse {
                    runCatching {
                        regional?.let { repository.api.fetchStremioCatalog(it, "movie", "regional.movie.ta.popular") }.orEmpty()
                    }.getOrDefault(emptyList())
                }
            }
            val dubbedDeferred = async {
                runCatching {
                    seetiyo?.let { repository.api.fetchStremioCatalog(it, "movie", "ta_mixed_dubbed") }.orEmpty()
                }.getOrDefault(emptyList()).map { it.copy(isTamilDubbed = true) }
            }
            val moviesDeferred = async {
                runCatching {
                    cinemeta?.let { repository.api.fetchStremioCatalog(it, "movie", "top") }.orEmpty()
                }.getOrDefault(emptyList())
            }
            val seriesDeferred = async {
                runCatching {
                    cinemeta?.let { repository.api.fetchStremioCatalog(it, "series", "top") }.orEmpty()
                }.getOrDefault(emptyList())
            }
            val animeDeferred = async {
                runCatching { repository.api.fetchAniListTrending(18) }.getOrDefault(emptyList())
            }
            val providersDeferred = async {
                if (tmdbKey.isNotEmpty()) {
                    repository.tmdb.fetchIndiaWatchProviders(tmdbKey, watchRegion)
                } else {
                    emptyList<OttProviderInfo>() to TmdbConnectionStatus(TmdbConnectionState.UNCONFIGURED, "Not configured")
                }
            }
            val tmdbTrendingDayDeferred = async {
                if (tmdbKey.isNotEmpty()) {
                    runCatching { repository.tmdb.fetchTrending(tmdbKey, "all", "day") }.getOrDefault(emptyList())
                } else emptyList()
            }

            val tamil = tamilDeferred.await()
            val verifiedDubbed = dubbedDeferred.await()
            cachedVerifiedTamilDubbed = verifiedDubbed
            val movies = moviesDeferred.await()
            val series = seriesDeferred.await()
            val anime = animeDeferred.await()
            val (rawProviders, provStatus) = providersDeferred.await()
            val prioritizedProviders = OttCatalogHelper.prioritizeProviders(
                rawProviders,
                settings.value.favoriteOttProviderIds
            )
            val trendingTodayRaw = tmdbTrendingDayDeferred.await()

            val initialHeroes = (trendingTodayRaw.take(4) + tamil.take(3) + movies.take(3))
                .distinctBy { it.id }
                .filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                .take(7)

            _homeFeed.value = HomeFeedState(
                isLoading = false,
                isLoadingOttSections = tmdbKey.isNotEmpty() && provStatus.state == TmdbConnectionState.CONNECTED,
                error = if (tamil.isEmpty() && movies.isEmpty() && series.isEmpty() && anime.isEmpty() && trendingTodayRaw.isEmpty()) {
                    "Could not reach discovery catalogs. Check your connection and retry."
                } else null,
                heroItems = initialHeroes,
                ottProviders = prioritizedProviders,
                ottProvidersError = if (tmdbKey.isNotEmpty() && provStatus.state != TmdbConnectionState.CONNECTED) {
                    provStatus.message
                } else null,
                trendingToday = trendingTodayRaw.ifEmpty { (movies.take(10) + tamil.take(6)).distinctBy { it.id } },
                top10India = trendingTodayRaw.take(10).ifEmpty { movies.take(10) },
                tamilPicks = tamil.take(20),
                tamilDubbedMovies = verifiedDubbed.take(20),
                trendingMovies = movies.take(20),
                trendingSeries = series.take(20),
                topAnime = anime
            )

            // Phase 2: Enrich Hero logos/providers/IMDb + dynamic OTT India Home sections when TMDB key is valid
            if (tmdbKey.isNotEmpty() && provStatus.state == TmdbConnectionState.CONNECTED) {
                val today = LocalDate.now().toString()
                val mon = setOf(OttMonetizationType.FLATRATE, OttMonetizationType.FREE, OttMonetizationType.ADS)

                val netflix = OttCatalogHelper.findProviderByKeywords(prioritizedProviders, "netflix")
                val prime = OttCatalogHelper.findProviderByKeywords(prioritizedProviders, "amazon prime", "prime video")
                val jioHotstar = OttCatalogHelper.findProviderByKeywords(prioritizedProviders, "jiohotstar", "hotstar")
                val sonyLiv = OttCatalogHelper.findProviderByKeywords(prioritizedProviders, "sonyliv", "sony liv")

                val (movieGenres, tvGenres) = repository.tmdb.fetchGenres(tmdbKey)
                val actionThrillerIds = movieGenres
                    .filter { it.name.equals("Action", true) || it.name.equals("Thriller", true) }
                    .map { it.id }.toSet()

                val latestOttDef = async {
                    repository.tmdb.discoverMedia(
                        rawKey = tmdbKey,
                        isTv = false,
                        watchRegion = watchRegion,
                        monetizations = mon,
                        sortBy = "primary_release_date.desc",
                        releaseDateLte = today,
                        minVotes = 10,
                        digitalReleaseOnly = true
                    )
                }
                val latestTamilDef = async {
                    repository.tmdb.discoverMedia(
                        rawKey = tmdbKey,
                        isTv = false,
                        watchRegion = watchRegion,
                        sortBy = "primary_release_date.desc",
                        originalLanguage = "ta",
                        releaseDateLte = today,
                        minVotes = 3
                    )
                }
                val topImdbDef = async {
                    val candidates = repository.tmdb.discoverMedia(
                        rawKey = tmdbKey,
                        isTv = false,
                        watchRegion = watchRegion,
                        sortBy = "vote_average.desc",
                        minVotes = 500
                    )
                    repository.tmdb.enrichItemsWithImdbRatings(
                        items = candidates,
                        rawKey = tmdbKey,
                        mdblistApiKey = mdblistKey,
                        apiClients = repository.api,
                        minImdbVotes = 1000
                    )
                }
                val netflixDef = async {
                    netflix?.let {
                        repository.tmdb.discoverMedia(tmdbKey, isTv = false, providerId = it.providerId, attachProvider = it, watchRegion = watchRegion, monetizations = mon)
                    }.orEmpty()
                }
                val primeDef = async {
                    prime?.let {
                        repository.tmdb.discoverMedia(tmdbKey, isTv = false, providerId = it.providerId, attachProvider = it, watchRegion = watchRegion, monetizations = mon)
                    }.orEmpty()
                }
                val hotstarDef = async {
                    jioHotstar?.let {
                        repository.tmdb.discoverMedia(tmdbKey, isTv = false, providerId = it.providerId, attachProvider = it, watchRegion = watchRegion, monetizations = mon)
                    }.orEmpty()
                }
                val sonyDef = async {
                    sonyLiv?.let {
                        repository.tmdb.discoverMedia(tmdbKey, isTv = false, providerId = it.providerId, attachProvider = it, watchRegion = watchRegion, monetizations = mon)
                    }.orEmpty()
                }
                val malayalamDef = async {
                    repository.tmdb.discoverMedia(tmdbKey, isTv = false, watchRegion = watchRegion, sortBy = "primary_release_date.desc", originalLanguage = "ml", releaseDateLte = today, minVotes = 3)
                }
                val teluguDef = async {
                    repository.tmdb.discoverMedia(tmdbKey, isTv = false, watchRegion = watchRegion, sortBy = "primary_release_date.desc", originalLanguage = "te", releaseDateLte = today, minVotes = 3)
                }
                val koreanDef = async {
                    repository.tmdb.discoverMedia(tmdbKey, isTv = true, watchRegion = watchRegion, sortBy = "popularity.desc", originalLanguage = "ko")
                }
                val actionThrillerDef = async {
                    repository.tmdb.discoverMedia(tmdbKey, isTv = false, watchRegion = watchRegion, sortBy = "popularity.desc", genreIds = actionThrillerIds)
                }
                val upcomingDef = async {
                    repository.tmdb.fetchUpcomingMovies(tmdbKey, watchRegion)
                }
                val heroEnrichDef = async {
                    initialHeroes.map { hero ->
                        async {
                            val tid = hero.tmdbId ?: return@async hero
                            val isTv = hero.type == MediaType.SERIES
                            val logo = runCatching { repository.tmdb.fetchItemTitleLogo(tid, isTv, tmdbKey) }.getOrNull()
                            val wps = runCatching { repository.tmdb.fetchItemWatchProvidersPublic(tid, isTv, tmdbKey, watchRegion) }.getOrDefault(emptyList())
                            val imdbRes = if (hero.ratings.imdb == null) {
                                runCatching {
                                    repository.tmdb.enrichItemsWithImdbRatings(listOf(hero), tmdbKey, mdblistKey, repository.api, minImdbVotes = 100).items.firstOrNull()
                                }.getOrNull()
                            } else null
                            (imdbRes ?: hero).copy(
                                logoUrl = logo ?: hero.logoUrl,
                                ottProviders = wps.ifEmpty { hero.ottProviders }
                            )
                        }
                    }.awaitAll()
                }
                val recommendedDef = async {
                    val seed = (watchlist.value + favorites.value).firstOrNull { it.tmdbId != null }
                    if (seed != null) {
                        val (enrichedSeed, _) = repository.tmdb.enrichMedia(seed, tmdbKey)
                        enrichedSeed?.recommendations.orEmpty()
                    } else {
                        repository.tmdb.discoverMedia(tmdbKey, isTv = false, watchRegion = watchRegion, sortBy = "vote_average.desc", originalLanguage = if (settings.value.prioritizeTamilAudio) "ta" else null, minVotes = 40)
                    }
                }

                val latestOtt = latestOttDef.await()
                val latestTamil = latestTamilDef.await().ifEmpty { tamil }
                val topImdbRes = topImdbDef.await()
                val netflixList = netflixDef.await()
                val primeList = primeDef.await()
                val hotstarList = hotstarDef.await()
                val sonyList = sonyDef.await()
                val malayalamList = malayalamDef.await()
                val teluguList = teluguDef.await()
                val koreanList = koreanDef.await()
                val actionList = actionThrillerDef.await()
                val upcomingList = upcomingDef.await()
                val enrichedHeroes = heroEnrichDef.await()
                val recommendedList = recommendedDef.await()

                // Avoid consecutive duplicate cards across adjacent rows
                val trendingIds = trendingTodayRaw.map { it.id }.toSet()
                val latestOttDeduped = OttCatalogHelper.dedupeConsecutiveSections(latestOtt, trendingIds)
                val top10Deduped = trendingTodayRaw.take(10).ifEmpty { movies.take(10) }
                val tamilDeduped = OttCatalogHelper.dedupeConsecutiveSections(latestTamil, top10Deduped.map { it.id }.toSet())
                val netflixDeduped = OttCatalogHelper.dedupeConsecutiveSections(netflixList, topImdbRes.items.map { it.id }.toSet())
                val primeDeduped = OttCatalogHelper.dedupeConsecutiveSections(primeList, netflixDeduped.map { it.id }.toSet())
                val hotstarDeduped = OttCatalogHelper.dedupeConsecutiveSections(hotstarList, primeDeduped.map { it.id }.toSet())
                val sonyDeduped = OttCatalogHelper.dedupeConsecutiveSections(sonyList, hotstarDeduped.map { it.id }.toSet())

                _homeFeed.update { cur ->
                    cur.copy(
                        isLoadingOttSections = false,
                        heroItems = enrichedHeroes.ifEmpty { cur.heroItems },
                        latestOttReleases = latestOttDeduped,
                        top10India = top10Deduped,
                        tamilPicks = tamilDeduped,
                        topImdbMovies = topImdbRes.items,
                        topImdbMoviesVerified = topImdbRes.hasVerifiedImdbRatings,
                        netflixProvider = netflix,
                        popularOnNetflix = netflixDeduped,
                        primeProvider = prime,
                        popularOnPrime = primeDeduped,
                        jioHotstarProvider = jioHotstar,
                        popularOnJioHotstar = hotstarDeduped,
                        sonyLivProvider = sonyLiv,
                        popularOnSonyLiv = sonyDeduped,
                        latestMalayalamMovies = malayalamList,
                        latestTeluguMovies = teluguList,
                        koreanDramas = koreanList,
                        actionAndThriller = actionList,
                        recommendedForYou = recommendedList,
                        upcomingMovies = upcomingList
                    )
                }
            }
        }
    }

    fun toggleFavoriteOttProvider(provider: OttProviderInfo) {
        viewModelScope.launch {
            val currentFavs = settings.value.favoriteOttProviderIds
            val exists = provider.providerId in currentFavs
            val updated = if (exists) currentFavs - provider.providerId else listOf(provider.providerId) + currentFavs
            updateSettings { it.copy(favoriteOttProviderIds = updated) }
            showMessage(
                if (exists) "Removed ${provider.providerName} from favourite platforms"
                else "Pinned ${provider.providerName} to top of Explore OTT Platforms"
            )
        }
    }

    fun openOttProvider(provider: OttProviderInfo) {
        activeOttProviderJob?.cancel()
        activeOttFilterJob?.cancel()
        activeOttSearchJob?.cancel()
        val tabs = buildList {
            add(OttNavigationTab.ALL)
            if (provider.supportsMovies) add(OttNavigationTab.MOVIES)
            if (provider.supportsTv) add(OttNavigationTab.TV_SHOWS)
            add(OttNavigationTab.TAMIL)
            add(OttNavigationTab.ANIME)
            add(OttNavigationTab.REGIONAL)
        }
        val preservedFilter = _ottProviderState.value.filterState
        _ottProviderState.value = OttProviderScreenState(
            provider = provider,
            selectedTab = OttNavigationTab.ALL,
            availableTabs = tabs,
            isLoading = true,
            filterState = preservedFilter,
            isFilterActive = false
        )
        val tmdbKey = settings.value.tmdbApiKey.trim()
        val mdblistKey = settings.value.mdblistApiKey.trim()
        val watchRegion = settings.value.preferredWatchRegion.ifBlank { "IN" }
        if (tmdbKey.isEmpty()) {
            _ottProviderState.update {
                it.copy(
                    isLoading = false,
                    error = "Save a valid TMDB API key in Integrations to browse ${provider.providerName} in India."
                )
            }
            return
        }

        activeOttProviderJob = viewModelScope.launch {
            runCatching {
                repository.ottService.loadProviderSections(
                    provider = provider,
                    tmdbKey = tmdbKey,
                    mdblistKey = mdblistKey,
                    verifiedTamilDubbedCatalog = cachedVerifiedTamilDubbed,
                    watchRegion = watchRegion
                )
            }.onSuccess { (sections, movieGenres, tvGenres) ->
                val heroBackdrop = sections.firstOrNull()?.items
                    ?.firstOrNull { !it.backdropUrl.isNullOrBlank() }?.backdropUrl
                val visibleTabs = buildList {
                    add(OttNavigationTab.ALL)
                    if (sections.any { OttNavigationTab.MOVIES in it.categoryTabs }) add(OttNavigationTab.MOVIES)
                    if (sections.any { OttNavigationTab.TV_SHOWS in it.categoryTabs }) add(OttNavigationTab.TV_SHOWS)
                    if (sections.any { OttNavigationTab.TAMIL in it.categoryTabs }) add(OttNavigationTab.TAMIL)
                    if (sections.any { OttNavigationTab.ANIME in it.categoryTabs }) add(OttNavigationTab.ANIME)
                    if (sections.any { OttNavigationTab.REGIONAL in it.categoryTabs }) add(OttNavigationTab.REGIONAL)
                }
                _ottProviderState.update {
                    it.copy(
                        isLoading = false,
                        availableTabs = visibleTabs,
                        heroBackdropUrl = heroBackdrop,
                        categories = sections,
                        movieGenres = movieGenres,
                        tvGenres = tvGenres,
                        error = if (sections.isEmpty()) "No titles available for ${provider.providerName} in $watchRegion." else null
                    )
                }
            }.onFailure { err ->
                _ottProviderState.update {
                    it.copy(
                        isLoading = false,
                        error = "Unable to load ${provider.providerName} catalog. Check your network and retry."
                    )
                }
            }
        }
    }

    fun selectOttTab(tab: OttNavigationTab) {
        _ottProviderState.update { it.copy(selectedTab = tab) }
    }

    fun searchInsideOttProvider(query: String) {
        _ottProviderState.update { it.copy(searchQuery = query) }
        val clean = query.trim()
        activeOttSearchJob?.cancel()
        if (clean.isEmpty()) {
            _ottProviderState.update { it.copy(isSearching = false, searchResults = emptyList()) }
            return
        }
        val provider = _ottProviderState.value.provider ?: return
        val tmdbKey = settings.value.tmdbApiKey.trim()
        if (tmdbKey.isEmpty()) return
        val watchRegion = settings.value.preferredWatchRegion.ifBlank { "IN" }

        activeOttSearchJob = viewModelScope.launch {
            _ottProviderState.update { it.copy(isSearching = true) }
            val results = runCatching {
                repository.tmdb.searchProviderMedia(provider, clean, tmdbKey, watchRegion)
            }.getOrDefault(emptyList())
            _ottProviderState.update { it.copy(isSearching = false, searchResults = results) }
        }
    }

    fun applyOttFilter(filter: OttFilterState) {
        val state = _ottProviderState.value
        val provider = state.provider ?: return
        val tmdbKey = settings.value.tmdbApiKey.trim()
        val mdblistKey = settings.value.mdblistApiKey.trim()
        val watchRegion = settings.value.preferredWatchRegion.ifBlank { "IN" }
        if (tmdbKey.isEmpty()) return

        activeOttFilterJob?.cancel()
        _ottProviderState.update {
            it.copy(
                filterState = filter,
                isFilterActive = true,
                isLoadingFiltered = true,
                filteredPage = 1,
                canLoadMoreFiltered = true
            )
        }

        activeOttFilterJob = viewModelScope.launch {
            val items = runCatching {
                repository.ottService.discoverFilteredPage(
                    provider = provider,
                    filter = filter,
                    movieGenres = state.movieGenres,
                    tvGenres = state.tvGenres,
                    tmdbKey = tmdbKey,
                    mdblistKey = mdblistKey,
                    page = 1,
                    watchRegion = watchRegion
                )
            }.getOrDefault(emptyList())
            _ottProviderState.update {
                it.copy(
                    isLoadingFiltered = false,
                    filteredItems = items,
                    canLoadMoreFiltered = items.size >= 15
                )
            }
        }
    }

    fun loadMoreOttFiltered() {
        val state = _ottProviderState.value
        if (!state.isFilterActive || state.isLoadingMoreFiltered || !state.canLoadMoreFiltered) return
        val provider = state.provider ?: return
        val tmdbKey = settings.value.tmdbApiKey.trim()
        val mdblistKey = settings.value.mdblistApiKey.trim()
        val watchRegion = settings.value.preferredWatchRegion.ifBlank { "IN" }
        val nextPage = state.filteredPage + 1

        activeOttFilterJob = viewModelScope.launch {
            _ottProviderState.update { it.copy(isLoadingMoreFiltered = true) }
            val more = runCatching {
                repository.ottService.discoverFilteredPage(
                    provider = provider,
                    filter = state.filterState,
                    movieGenres = state.movieGenres,
                    tvGenres = state.tvGenres,
                    tmdbKey = tmdbKey,
                    mdblistKey = mdblistKey,
                    page = nextPage,
                    watchRegion = watchRegion
                )
            }.getOrDefault(emptyList())
            _ottProviderState.update { cur ->
                val merged = (cur.filteredItems + more).distinctBy { it.id }
                cur.copy(
                    isLoadingMoreFiltered = false,
                    filteredItems = merged,
                    filteredPage = nextPage,
                    canLoadMoreFiltered = more.isNotEmpty()
                )
            }
        }
    }

    fun resetOttFilter() {
        activeOttFilterJob?.cancel()
        _ottProviderState.update {
            it.copy(
                filterState = OttFilterState(),
                isFilterActive = false,
                isLoadingFiltered = false,
                filteredItems = emptyList()
            )
        }
    }

    fun openSectionViewAll(
        title: String,
        initialItems: List<MediaItem>,
        discoverSpec: OttDiscoverSpec? = null,
        provider: OttProviderInfo? = null
    ) {
        _sectionViewAll.value = SectionViewAllState(
            isOpen = true,
            title = title,
            provider = provider,
            discoverSpec = discoverSpec,
            items = initialItems,
            page = 1,
            canLoadMore = discoverSpec != null && settings.value.tmdbApiKey.isNotBlank()
        )
    }

    fun loadMoreSectionViewAll() {
        val cur = _sectionViewAll.value
        val spec = cur.discoverSpec ?: return
        if (cur.isLoadingMore || !cur.canLoadMore) return
        val tmdbKey = settings.value.tmdbApiKey.trim()
        if (tmdbKey.isEmpty()) return
        val nextPage = cur.page + 1
        val watchRegion = settings.value.preferredWatchRegion.ifBlank { "IN" }

        viewModelScope.launch {
            _sectionViewAll.update { it.copy(isLoadingMore = true) }
            val more = runCatching {
                repository.ottService.loadDiscoverSpecPage(spec, cur.provider, tmdbKey, nextPage, watchRegion)
            }.getOrDefault(emptyList())
            _sectionViewAll.update { state ->
                val combined = (state.items + more).distinctBy { it.id }
                state.copy(
                    items = combined,
                    page = nextPage,
                    isLoadingMore = false,
                    canLoadMore = more.isNotEmpty()
                )
            }
        }
    }

    fun closeSectionViewAll() {
        _sectionViewAll.update { it.copy(isOpen = false) }
    }

    fun search(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            repository.addSearchQuery(activeProfileId.value, clean)
            val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "com.linvo.cinemeta" }
            val seetiyo = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "community.seetiyo" }

            val results = listOf(
                async { runCatching { seetiyo?.let { repository.api.fetchStremioCatalog(it, "movie", "ta_search_movies", searchQuery = clean) }.orEmpty() }.getOrDefault(emptyList()) },
                async { runCatching { cinemeta?.let { repository.api.fetchStremioCatalog(it, "movie", "top", searchQuery = clean) }.orEmpty() }.getOrDefault(emptyList()) },
                async { runCatching { cinemeta?.let { repository.api.fetchStremioCatalog(it, "series", "top", searchQuery = clean) }.orEmpty() }.getOrDefault(emptyList()) },
                async { runCatching { repository.api.searchAniList(clean, 12) }.getOrDefault(emptyList()) }
            ).awaitAll().flatten()

            val deduped = results.distinctBy { it.id }
            _searchResults.value = Ranking.rankMediaByQuery(deduped, clean)
            _isSearching.value = false
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { repository.clearSearchHistory(activeProfileId.value) }
    }

    fun openDetails(item: MediaItem) {
        activeDetailsJob?.cancel()
        _selectedPerson.value = null
        _selectedMedia.value = item
        activeDetailsJob = viewModelScope.launch {
            _isLoadingDetails.value = true
            val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "com.linvo.cinemeta" }
            val baseEnriched = when {
                item.type == MediaType.ANIME || item.anilistId != null -> {
                    runCatching { repository.enrichAnimeMedia(item) }.getOrNull()
                }
                cinemeta != null && item.id.startsWith("tt") -> {
                    val targetType = if (item.type == MediaType.SERIES) "series" else "movie"
                    runCatching { repository.api.fetchStremioMeta(cinemeta, targetType, item.id) }.getOrNull()
                }
                else -> null
            }

            var current = if (baseEnriched != null) {
                baseEnriched.copy(
                    isTamilNative = item.isTamilNative || baseEnriched.isTamilNative,
                    posterUrl = baseEnriched.posterUrl ?: item.posterUrl,
                    backdropUrl = baseEnriched.backdropUrl ?: item.backdropUrl
                )
            } else {
                item
            }

            if (_selectedMedia.value?.id == item.id) {
                _selectedMedia.value = current
            }

            val tmdbKey = settings.value.tmdbApiKey.trim()
            if (tmdbKey.isNotEmpty() && _selectedMedia.value?.id == item.id) {
                val (tmdbItem, status) = repository.tmdb.enrichMedia(current, tmdbKey)
                if (status.state != TmdbConnectionState.FAILED) {
                    _tmdbStatus.value = status
                }
                if (tmdbItem != null && _selectedMedia.value?.id == item.id) {
                    current = tmdbItem
                    _selectedMedia.value = current
                }
            }
            _isLoadingDetails.value = false
        }
    }

    private fun refreshDetailsWithTmdb(item: MediaItem, tmdbKey: String) {
        if (tmdbKey.isBlank()) return
        activeDetailsJob?.cancel()
        activeDetailsJob = viewModelScope.launch {
            _isLoadingDetails.value = true
            val (tmdbItem, status) = repository.tmdb.enrichMedia(item, tmdbKey)
            if (status.state != TmdbConnectionState.FAILED) {
                _tmdbStatus.value = status
            }
            if (tmdbItem != null && _selectedMedia.value?.id == item.id) {
                _selectedMedia.value = tmdbItem
            }
            _isLoadingDetails.value = false
        }
    }

    fun loadTmdbSeasonIfNeeded(seriesTmdbId: Int, seasonNumber: Int) {
        val tmdbKey = settings.value.tmdbApiKey.trim()
        if (tmdbKey.isBlank() || seriesTmdbId <= 0 || seasonNumber <= 0) return
        val current = _selectedMedia.value ?: return
        val existingForSeason = current.episodes.filter { it.season == seasonNumber }
        if (existingForSeason.isNotEmpty() && existingForSeason.any { !it.thumbnailUrl.isNullOrBlank() }) {
            return
        }
        viewModelScope.launch {
            val seasonEpisodes = repository.tmdb.fetchSeasonEpisodes(seriesTmdbId, seasonNumber, tmdbKey)
            if (seasonEpisodes.isEmpty()) return@launch
            _selectedMedia.update { cur ->
                if (cur == null || cur.tmdbId != seriesTmdbId) return@update cur
                val mergedByKey = (cur.episodes + seasonEpisodes)
                    .groupBy { it.season to it.episode }
                    .map { (_, group) ->
                        val base = group.first()
                        val rich = group.last()
                        base.copy(
                            title = if (base.title.startsWith("Episode ") && rich.title.isNotBlank()) rich.title else base.title,
                            overview = base.overview.ifBlank { rich.overview },
                            thumbnailUrl = rich.thumbnailUrl ?: base.thumbnailUrl,
                            released = rich.released ?: base.released,
                            runtimeMinutes = rich.runtimeMinutes ?: base.runtimeMinutes
                        )
                    }
                    .sortedWith(compareBy({ it.season }, { it.episode }))
                cur.copy(episodes = mergedByKey)
            }
        }
    }

    fun openPersonDetails(tmdbPersonId: Int) {
        val tmdbKey = settings.value.tmdbApiKey.trim()
        if (tmdbKey.isBlank()) {
            showMessage("Save a valid TMDB key in Integrations to view actor details.")
            return
        }
        activePersonJob?.cancel()
        _isLoadingPerson.value = true
        _selectedPerson.value = null
        activePersonJob = viewModelScope.launch {
            val (person, status) = repository.tmdb.fetchPersonDetails(tmdbPersonId, tmdbKey)
            if (person != null) {
                _selectedPerson.value = person
            } else {
                showMessage(status.message.ifBlank { "Unable to load actor details" })
            }
            _isLoadingPerson.value = false
        }
    }

    fun dismissPersonDetails() {
        activePersonJob?.cancel()
        _isLoadingPerson.value = false
        _selectedPerson.value = null
    }

    fun saveTmdbApiKey(
        rawKey: String,
        otherMdblistKey: String? = null,
        otherOpenSubKey: String? = null
    ) {
        val cleaned = rawKey.trim()
            .replace(Regex("""^Bearer\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
        viewModelScope.launch {
            if (cleaned.isEmpty()) {
                repository.tmdb.invalidateCache()
                repository.prefs.updateSettings { s ->
                    s.copy(
                        tmdbApiKey = "",
                        mdblistApiKey = otherMdblistKey?.trim() ?: s.mdblistApiKey,
                        openSubtitlesApiKey = otherOpenSubKey?.trim() ?: s.openSubtitlesApiKey
                    )
                }
                _tmdbStatus.value = TmdbConnectionStatus(TmdbConnectionState.UNCONFIGURED, "Not configured")
                showMessage("TMDB key cleared")
                return@launch
            }

            _tmdbStatus.value = TmdbConnectionStatus(TmdbConnectionState.VALIDATING, "Validating credentials...")
            val status = repository.tmdb.validateCredential(cleaned)
            _tmdbStatus.value = status

            if (status.state == TmdbConnectionState.CONNECTED) {
                repository.tmdb.invalidateCache()
                val updated = repository.prefs.updateSettings { s ->
                    s.copy(
                        tmdbApiKey = cleaned,
                        mdblistApiKey = otherMdblistKey?.trim() ?: s.mdblistApiKey,
                        openSubtitlesApiKey = otherOpenSubKey?.trim() ?: s.openSubtitlesApiKey
                    )
                }
                val uid = currentUser.value?.uid
                if (uid != null && updated.cloudSyncEnabled && updated.syncSettings) {
                    runCatching { repository.cloudSync.pushSettings(uid, activeProfileId.value, updated) }
                }
                _selectedMedia.value?.let { current ->
                    refreshDetailsWithTmdb(current, cleaned)
                }
                showMessage("Connected successfully (${status.authTypeLabel ?: "TMDB"})")
            } else {
                showMessage(status.message)
            }
        }
    }

    fun openStreamSheet(
        media: MediaItem,
        episodeId: String? = null,
        season: Int? = null,
        episode: Int? = null,
        startFromBeginning: Boolean = false
    ) {
        activeStreamFetchJob?.cancel()
        activeHealthCheckJob?.cancel()
        val parsedSeason = season ?: media.episodes.find { it.id == episodeId }?.season
        val parsedEpisode = episode ?: media.episodes.find { it.id == episodeId }?.episode
        _streamSheet.value = StreamSheetState(
            isOpen = true,
            media = media,
            episodeId = episodeId,
            season = parsedSeason,
            episode = parsedEpisode,
            isLoading = true,
            startFromBeginning = startFromBeginning
        )
        activeStreamFetchJob = viewModelScope.launch {
            val batch = repository.fetchStreamsAcrossProvidersBatch(
                media = media,
                episodeId = episodeId,
                season = parsedSeason,
                episode = parsedEpisode
            )
            // Attach any non-expired cached health reports right away
            val withCachedHealth = batch.streams.map { s ->
                val cached = repository.streamHealthChecker.getCachedReport(s)
                if (cached != null) applyReportToStream(s, cached) else s
            }
            val ranked = SmartSourceRanker.rankStreams(
                withCachedHealth,
                sortMode = _streamSheet.value.sortMode,
                prefs = SmartRankPreferences(
                    preferredLanguage = settings.value.preferredAudioLanguage,
                    prioritizeTamil = settings.value.prioritizeTamilAudio
                )
            )
            // Keep selected media updated if AniList IDs/episodes were resolved
            if (_selectedMedia.value?.id == batch.resolvedMedia.id) {
                _selectedMedia.value = batch.resolvedMedia
            }
            // Keep active player session's available streams refreshed when matching content
            val active = _playerSession.value
            if (active != null && active.media.id == batch.resolvedMedia.id && !active.isLive) {
                _playerSession.update { cur ->
                    if (cur != null && cur.media.id == batch.resolvedMedia.id) {
                        cur.copy(availableStreams = ranked)
                    } else cur
                }
            }
            _streamSheet.update {
                it.copy(
                    media = batch.resolvedMedia,
                    season = batch.resolvedSeason,
                    episode = batch.resolvedEpisode,
                    isLoading = false,
                    streams = ranked,
                    statuses = batch.statuses,
                    rejectedCount = batch.rejectedCount,
                    animeMappingSummary = batch.animeMappingSummary,
                    error = if (ranked.isEmpty()) "No playable streams found." else null
                )
            }
        }
    }

    fun retryStreamSearch() {
        val current = _streamSheet.value
        val media = current.media ?: return
        repository.streamHealthChecker.invalidateForStreams(current.streams)
        openStreamSheet(
            media = media,
            episodeId = current.episodeId,
            season = current.season,
            episode = current.episode
        )
    }

    fun closeStreamSheet() {
        activeHealthCheckJob?.cancel()
        _streamSheet.update { it.copy(isOpen = false, isCheckingAll = false) }
    }

    fun updateStreamSort(mode: StreamSortMode) {
        _streamSheet.update { state ->
            val ranked = SmartSourceRanker.rankStreams(
                state.streams,
                sortMode = mode,
                prefs = SmartRankPreferences(
                    preferredLanguage = settings.value.preferredAudioLanguage,
                    prioritizeTamil = settings.value.prioritizeTamilAudio
                )
            )
            state.copy(sortMode = mode, streams = ranked)
        }
    }

    fun updateStreamFilter(filter: String) {
        _streamSheet.update { it.copy(activeFilter = filter) }
    }

    fun toggleAvailableOnlyFilter(enabled: Boolean) {
        _streamSheet.update { it.copy(availableOnlyFilter = enabled) }
    }

    fun toggleIncludeUnverifiedInAvailableOnly(include: Boolean) {
        _streamSheet.update { it.copy(includeUnverifiedInAvailableOnly = include) }
    }

    fun checkAllStreams(forceRefresh: Boolean = false) {
        val snapshot = _streamSheet.value
        val candidates = snapshot.streams.filter { it.isPlayableOrTorrent }
        if (candidates.isEmpty()) return

        activeHealthCheckJob?.cancel()
        if (forceRefresh) {
            repository.streamHealthChecker.invalidateForStreams(candidates)
        }

        val initialStreams = snapshot.streams.map { s ->
            if (!s.isPlayableOrTorrent) s
            else {
                val cached = if (!forceRefresh) repository.streamHealthChecker.getCachedReport(s) else null
                if (cached != null) applyReportToStream(s, cached)
                else applyReportToStream(s, StreamHealthReport(state = StreamHealthState.CHECKING, checkedAtEpochMs = System.currentTimeMillis()))
            }
        }

        val initialCounts = recomputeHealthCounters(initialStreams)
        _streamSheet.update {
            it.copy(
                streams = initialStreams,
                isCheckingAll = true,
                checkingTotal = candidates.size,
                checkingCompleted = initialCounts.completed,
                checkingAvailableCount = initialCounts.available,
                checkingUnavailableCount = initialCounts.unavailable,
                checkingUnknownCount = initialCounts.unknown,
                hasCompletedHealthSweep = false
            )
        }

        activeHealthCheckJob = viewModelScope.launch {
            try {
                repository.streamHealthChecker.checkStreamsBatch(
                    streams = candidates,
                    allowLan = settings.value.allowLanHosts,
                    forceRefresh = forceRefresh,
                    maxDirectConcurrency = 5,
                    maxTorrentConcurrency = 2
                ) { streamId, report ->
                    _streamSheet.update { state ->
                        val updated = state.streams.map { s ->
                            if (s.id == streamId) applyReportToStream(s, report) else s
                        }
                        val ranked = SmartSourceRanker.rankStreams(
                            updated,
                            sortMode = state.sortMode,
                            prefs = SmartRankPreferences(
                                preferredLanguage = settings.value.preferredAudioLanguage,
                                prioritizeTamil = settings.value.prioritizeTamilAudio
                            )
                        )
                        val counts = recomputeHealthCounters(ranked)
                        state.copy(
                            streams = ranked,
                            checkingCompleted = counts.completed,
                            checkingAvailableCount = counts.available,
                            checkingUnavailableCount = counts.unavailable,
                            checkingUnknownCount = counts.unknown
                        )
                    }
                }
                _streamSheet.update { state ->
                    val counts = recomputeHealthCounters(state.streams)
                    state.copy(
                        isCheckingAll = false,
                        checkingCompleted = counts.completed,
                        checkingAvailableCount = counts.available,
                        checkingUnavailableCount = counts.unavailable,
                        checkingUnknownCount = counts.unknown,
                        hasCompletedHealthSweep = true
                    )
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                _streamSheet.update { state ->
                    val cleaned = state.streams.map { s ->
                        if (s.healthReport?.state == StreamHealthState.CHECKING) {
                            applyReportToStream(s, StreamHealthReport(state = StreamHealthState.UNKNOWN))
                        } else s
                    }
                    val counts = recomputeHealthCounters(cleaned)
                    state.copy(
                        streams = cleaned,
                        isCheckingAll = false,
                        checkingCompleted = counts.completed,
                        checkingAvailableCount = counts.available,
                        checkingUnavailableCount = counts.unavailable,
                        checkingUnknownCount = counts.unknown
                    )
                }
            }
        }
    }

    fun retryFailedStreamChecks() {
        val current = _streamSheet.value
        val toRetry = current.streams.filter { s ->
            s.isPlayableOrTorrent && s.healthReport?.state in setOf(
                StreamHealthState.UNAVAILABLE,
                StreamHealthState.UNKNOWN,
                StreamHealthState.UNSTABLE
            )
        }
        if (toRetry.isEmpty()) {
            checkAllStreams(forceRefresh = true)
            return
        }
        activeHealthCheckJob?.cancel()
        repository.streamHealthChecker.invalidateForStreams(toRetry)
        val retryIds = toRetry.map { it.id }.toSet()

        val initialStreams = current.streams.map { s ->
            if (s.id in retryIds) {
                applyReportToStream(s, StreamHealthReport(state = StreamHealthState.CHECKING, checkedAtEpochMs = System.currentTimeMillis()))
            } else s
        }
        val initialCounts = recomputeHealthCounters(initialStreams)
        _streamSheet.update {
            it.copy(
                streams = initialStreams,
                isCheckingAll = true,
                checkingTotal = current.streams.count { s -> s.isPlayableOrTorrent },
                checkingCompleted = initialCounts.completed,
                checkingAvailableCount = initialCounts.available,
                checkingUnavailableCount = initialCounts.unavailable,
                checkingUnknownCount = initialCounts.unknown
            )
        }

        activeHealthCheckJob = viewModelScope.launch {
            repository.streamHealthChecker.checkStreamsBatch(
                streams = toRetry,
                allowLan = settings.value.allowLanHosts,
                forceRefresh = true,
                maxDirectConcurrency = 5,
                maxTorrentConcurrency = 2
            ) { streamId, report ->
                _streamSheet.update { state ->
                    val updated = state.streams.map { s ->
                        if (s.id == streamId) applyReportToStream(s, report) else s
                    }
                    val ranked = SmartSourceRanker.rankStreams(
                        updated,
                        sortMode = state.sortMode,
                        prefs = SmartRankPreferences(
                            preferredLanguage = settings.value.preferredAudioLanguage,
                            prioritizeTamil = settings.value.prioritizeTamilAudio
                        )
                    )
                    val counts = recomputeHealthCounters(ranked)
                    state.copy(
                        streams = ranked,
                        checkingCompleted = counts.completed,
                        checkingAvailableCount = counts.available,
                        checkingUnavailableCount = counts.unavailable,
                        checkingUnknownCount = counts.unknown
                    )
                }
            }
            _streamSheet.update { it.copy(isCheckingAll = false, hasCompletedHealthSweep = true) }
        }
    }

    fun cancelStreamHealthChecks() {
        activeHealthCheckJob?.cancel()
    }

    fun probeStreamHealth(stream: StreamSource) {
        if (!stream.isPlayableOrTorrent) return
        viewModelScope.launch {
            _streamSheet.update { state ->
                state.copy(
                    streams = state.streams.map {
                        if (it.id == stream.id) {
                            applyReportToStream(it, StreamHealthReport(state = StreamHealthState.CHECKING, checkedAtEpochMs = System.currentTimeMillis()))
                        } else it
                    }
                )
            }
            val report = repository.streamHealthChecker.checkSingle(
                stream = stream,
                allowLan = settings.value.allowLanHosts,
                forceRefresh = true
            )
            _streamSheet.update { state ->
                val updated = state.streams.map {
                    if (it.id == stream.id) applyReportToStream(it, report) else it
                }
                val ranked = SmartSourceRanker.rankStreams(
                    updated,
                    sortMode = state.sortMode,
                    prefs = SmartRankPreferences(
                        preferredLanguage = settings.value.preferredAudioLanguage,
                        prioritizeTamil = settings.value.prioritizeTamilAudio
                    )
                )
                val counts = recomputeHealthCounters(ranked)
                state.copy(
                    streams = ranked,
                    checkingCompleted = counts.completed,
                    checkingAvailableCount = counts.available,
                    checkingUnavailableCount = counts.unavailable,
                    checkingUnknownCount = counts.unknown
                )
            }
            val msg = when (report.state) {
                StreamHealthState.EXCELLENT -> "Stream excellent (${report.latencyMs ?: 0}ms)"
                StreamHealthState.AVAILABLE -> "Stream available (${report.latencyMs ?: 0}ms)"
                StreamHealthState.READY_TO_BUFFER -> "Ready to buffer (${report.seedersCount ?: 0} seeders)"
                StreamHealthState.PEERS_CONNECTED -> "Peers connected (${report.peerCount ?: 0} peers)"
                StreamHealthState.METADATA_VERIFIED -> "Torrent metadata verified"
                StreamHealthState.P2P_AVAILABLE -> "P2P available (ready to connect)"
                StreamHealthState.BUFFERING -> "Buffering torrent"
                StreamHealthState.SLOW -> "Stream reachable but slow (${report.latencyMs ?: 0}ms)"
                StreamHealthState.UNSTABLE -> report.detail ?: "Stream unstable"
                StreamHealthState.STALLED -> report.detail ?: "Torrent swarm stalled"
                StreamHealthState.UNAVAILABLE -> report.detail ?: "Stream unavailable"
                StreamHealthState.UNSUPPORTED -> report.detail ?: "Unsupported stream format"
                StreamHealthState.UNKNOWN -> report.detail ?: "Stream status unknown"
                StreamHealthState.CHECKING -> "Checking..."
            }
            showMessage(msg)
        }
    }

    private fun applyReportToStream(stream: StreamSource, report: StreamHealthReport): StreamSource {
        val legacyStatus = when (report.state) {
            StreamHealthState.EXCELLENT,
            StreamHealthState.AVAILABLE,
            StreamHealthState.READY_TO_BUFFER,
            StreamHealthState.PEERS_CONNECTED,
            StreamHealthState.METADATA_VERIFIED,
            StreamHealthState.P2P_AVAILABLE,
            StreamHealthState.BUFFERING,
            StreamHealthState.SLOW -> "ok"
            StreamHealthState.UNSTABLE,
            StreamHealthState.STALLED -> "unstable"
            StreamHealthState.UNAVAILABLE,
            StreamHealthState.UNSUPPORTED -> when {
                report.statusCode == 401 || report.statusCode == 403 -> "auth_required"
                report.statusCode == 429 -> "rate_limited"
                report.detail?.contains("HTML", true) == true -> "html"
                report.detail?.contains("markup", true) == true || report.detail?.contains("non-media", true) == true -> "invalid_content"
                else -> "dead"
            }
            StreamHealthState.UNKNOWN,
            StreamHealthState.CHECKING -> null
        }
        return stream.copy(
            healthReport = report,
            healthStatus = legacyStatus,
            latencyMs = report.latencyMs ?: stream.latencyMs,
            seeders = report.seedersCount ?: stream.seeders
        )
    }

    private data class HealthCounters(
        val completed: Int,
        val available: Int,
        val unavailable: Int,
        val unknown: Int
    )

    private fun recomputeHealthCounters(streams: List<StreamSource>): HealthCounters {
        var completed = 0
        var available = 0
        var unavailable = 0
        var unknown = 0
        streams.filter { it.isPlayableOrTorrent }.forEach { s ->
            when (s.healthReport?.state) {
                StreamHealthState.EXCELLENT,
                StreamHealthState.AVAILABLE,
                StreamHealthState.READY_TO_BUFFER,
                StreamHealthState.PEERS_CONNECTED,
                StreamHealthState.METADATA_VERIFIED,
                StreamHealthState.P2P_AVAILABLE,
                StreamHealthState.BUFFERING,
                StreamHealthState.SLOW,
                StreamHealthState.UNSTABLE -> {
                    completed++
                    available++
                }
                StreamHealthState.STALLED -> {
                    completed++
                    unknown++
                }
                StreamHealthState.UNAVAILABLE,
                StreamHealthState.UNSUPPORTED -> {
                    completed++
                    unavailable++
                }
                StreamHealthState.UNKNOWN -> {
                    if (s.healthReport.checkedAtEpochMs > 0L) {
                        completed++
                        unknown++
                    }
                }
                StreamHealthState.CHECKING,
                null -> Unit
            }
        }
        return HealthCounters(completed, available, unavailable, unknown)
    }

    fun dismissResumePrompt() {
        _resumePrompt.value = null
    }

    fun confirmResumePrompt(resumeFromSaved: Boolean) {
        val prompt = _resumePrompt.value ?: return
        _resumePrompt.value = null
        launchIsolatedPlaybackSession(
            media = prompt.media,
            primaryStream = prompt.primaryStream,
            externalAudioStream = prompt.externalAudioStream,
            episodeId = prompt.episodeId,
            season = prompt.season,
            episode = prompt.episode,
            episodeTitle = prompt.episodeTitle,
            explicitStartPositionMs = if (resumeFromSaved) prompt.savedPositionMs else 0L,
            availableStreamsOverride = prompt.availableStreams
        )
        prompt.onConfirmed()
    }

    fun startPlayback(
        media: MediaItem,
        primaryStream: StreamSource,
        externalAudioStream: StreamSource? = null,
        episodeId: String? = null,
        season: Int? = null,
        episode: Int? = null,
        episodeTitle: String? = null,
        startFromBeginning: Boolean = false,
        preserveCurrentPosition: Boolean = false,
        currentPositionOverrideMs: Long = 0L,
        onReadyToNavigate: () -> Unit = {}
    ) {
        val epObj = media.episodes.find { it.id == episodeId }
            ?: _selectedMedia.value?.takeIf { it.id == media.id }?.episodes?.find { it.id == episodeId }
        val resolvedSeason = season ?: epObj?.season
        val resolvedEpisode = episode ?: epObj?.episode
        val resolvedEpisodeTitle = episodeTitle ?: epObj?.title
        val currentAvailable = _streamSheet.value.streams
            .takeIf { _streamSheet.value.media?.id == media.id && it.isNotEmpty() }
            ?: _playerSession.value?.takeIf { it.media.id == media.id }?.availableStreams
            ?: listOf(primaryStream)

        val contentType = PlaybackClassifier.classifyContentType(primaryStream, media.type)
        val isLive = contentType == PlaybackContentType.LIVE_TV
        val existingActive = _playerSession.value
        val isSameContentSwitch = preserveCurrentPosition &&
            existingActive != null &&
            !existingActive.isLive &&
            existingActive.media.id == media.id &&
            (existingActive.season ?: 0) == (resolvedSeason ?: 0) &&
            (existingActive.episode ?: 0) == (resolvedEpisode ?: 0)

        // Exact episode-aware lookup (never reuse another movie or another episode's timestamp).
        val matchingProgress = if (isLive) null else continueWatching.value.find {
            it.mediaId == media.id &&
                (it.season ?: 0) == (resolvedSeason ?: 0) &&
                (it.episode ?: 0) == (resolvedEpisode ?: 0)
        }

        val decision = ResumePolicy.decide(
            isLive = isLive,
            isSameActiveSessionSwitch = isSameContentSwitch,
            currentActivePositionMs = currentPositionOverrideMs,
            explicitStartFromBeginning = startFromBeginning,
            savedProgress = matchingProgress,
            targetMediaId = media.id,
            targetSeason = resolvedSeason,
            targetEpisode = resolvedEpisode,
            completionThresholdPercent = settings.value.completionThresholdPercent
        )

        when (decision) {
            is ResumeDecision.PromptResume -> {
                NoirLogger.i(
                    NoirLogger.TAG_SESSION,
                    "Prompting resume for ${media.id} s=${resolvedSeason ?: 0} e=${resolvedEpisode ?: 0} pos=${decision.savedPositionMs}ms"
                )
                _streamSheet.update { it.copy(isOpen = false) }
                _resumePrompt.value = ResumePromptState(
                    media = media,
                    primaryStream = primaryStream,
                    externalAudioStream = externalAudioStream,
                    episodeId = episodeId,
                    season = resolvedSeason,
                    episode = resolvedEpisode,
                    episodeTitle = resolvedEpisodeTitle,
                    savedPositionMs = decision.savedPositionMs,
                    durationMs = decision.durationMs,
                    availableStreams = currentAvailable,
                    onConfirmed = onReadyToNavigate
                )
            }
            is ResumeDecision.PreservePositionForSourceSwitch -> {
                launchIsolatedPlaybackSession(
                    media = media,
                    primaryStream = primaryStream,
                    externalAudioStream = externalAudioStream,
                    episodeId = episodeId,
                    season = resolvedSeason,
                    episode = resolvedEpisode,
                    episodeTitle = resolvedEpisodeTitle,
                    explicitStartPositionMs = decision.currentPositionMs,
                    availableStreamsOverride = currentAvailable
                )
                onReadyToNavigate()
            }
            ResumeDecision.StartAtZero -> {
                launchIsolatedPlaybackSession(
                    media = media,
                    primaryStream = primaryStream,
                    externalAudioStream = externalAudioStream,
                    episodeId = episodeId,
                    season = resolvedSeason,
                    episode = resolvedEpisode,
                    episodeTitle = resolvedEpisodeTitle,
                    explicitStartPositionMs = 0L,
                    availableStreamsOverride = currentAvailable
                )
                onReadyToNavigate()
            }
        }
    }

    private fun launchIsolatedPlaybackSession(
        media: MediaItem,
        primaryStream: StreamSource,
        externalAudioStream: StreamSource?,
        episodeId: String?,
        season: Int?,
        episode: Int?,
        episodeTitle: String?,
        explicitStartPositionMs: Long,
        availableStreamsOverride: List<StreamSource>
    ) {
        // Cancel ALL stale background work from any prior session (torrent/VOD/Live TV).
        activePlaybackJob?.cancel()
        activeTorrentPrepJob?.cancel()
        activeSubtitlesJob?.cancel()
        repository.torrentEngine.stopStreamingSession()
        _resumePrompt.value = null
        _streamSheet.update { it.copy(isOpen = false) }

        val contentType = PlaybackClassifier.classifyContentType(primaryStream, media.type)
        val transportType = PlaybackClassifier.classifyTransportType(primaryStream, contentType)
        val initialState = PlaybackClassifier.initialPreparingState(contentType)
        val sessionId = sessionGuard.startSession(contentType)
        val historyEpoch = repository.currentHistoryEpoch()
        val isLive = contentType == PlaybackContentType.LIVE_TV
        val resolvedMagnet = if (contentType == PlaybackContentType.TORRENT) {
            TorrentMagnetResolver.resolve(
                stream = primaryStream,
                targetSeason = season,
                targetEpisode = episode,
                allowLan = settings.value.allowLanHosts
            ).magnetUri ?: primaryStream.url
        } else null

        val sourceMedia = _selectedMedia.value?.takeIf { it.id == media.id } ?: media
        val sortedEps = sourceMedia.episodes.sortedWith(compareBy({ it.season }, { it.episode }))
        val epIdx = if (episodeId != null) sortedEps.indexOfFirst { it.id == episodeId }
        else if (season != null && episode != null) sortedEps.indexOfFirst { it.season == season && it.episode == episode }
        else -1
        val prevEp = if (epIdx > 0) sortedEps[epIdx - 1] else null
        val nextEp = if (epIdx >= 0 && epIdx < sortedEps.lastIndex) sortedEps[epIdx + 1] else null

        val logTag = if (isLive) NoirLogger.TAG_LIVE_TV else if (contentType == PlaybackContentType.TORRENT) NoirLogger.TAG_TORRENT else NoirLogger.TAG_SESSION
        NoirLogger.i(
            logTag,
            "Start session=$sessionId type=$contentType transport=$transportType state=$initialState media=${media.id} s=${season ?: 0} e=${episode ?: 0} startPos=${explicitStartPositionMs}ms",
            primaryStream.url
        )

        // Publish clean session immediately so Live TV NEVER flashes stale movie/torrent UI.
        _playerSession.value = PlayerSession(
            playbackSessionId = sessionId,
            media = sourceMedia,
            primaryStream = primaryStream,
            externalAudioStream = if (isLive) null else externalAudioStream,
            availableStreams = if (isLive) listOf(primaryStream) else availableStreamsOverride.ifEmpty { listOf(primaryStream) },
            episodeId = episodeId,
            season = season,
            episode = episode,
            episodeTitle = episodeTitle,
            initialPositionMs = if (isLive) 0L else explicitStartPositionMs.coerceAtLeast(0L),
            initialAudioOffsetMs = 0L,
            resolvedMagnetUri = resolvedMagnet,
            subtitles = emptyList(),
            contentType = contentType,
            transportType = transportType,
            lifecycleState = initialState,
            loadingMessage = PlaybackStatusMessages.messageFor(contentType, initialState),
            errorMessage = null,
            previousEpisode = if (isLive) null else prevEp,
            nextEpisode = if (isLive) null else nextEp,
            historyEpochAtStart = historyEpoch,
            sourceVersion = 0
        )

        if (isLive) return

        if (contentType == PlaybackContentType.TORRENT) {
            launchTorrentPreparationForSession(
                sessionId = sessionId,
                primaryStream = primaryStream,
                season = season,
                episode = episode
            )
        }

        // Load persisted per-movie/episode/source audio sync offset and subtitles gated by sessionId.
        activePlaybackJob = viewModelScope.launch {
            val syncCfg = repository.getAudioSyncConfig(
                profileId = activeProfileId.value,
                mediaId = media.id,
                season = season,
                episode = episode,
                videoSourceId = primaryStream.id,
                audioSourceId = externalAudioStream?.id
            )
            if (!sessionGuard.isCurrent(sessionId)) return@launch
            if (syncCfg != null && syncCfg.audioOffsetMs != 0L) {
                _playerSession.update { cur ->
                    if (cur?.playbackSessionId == sessionId) {
                        cur.copy(initialAudioOffsetMs = syncCfg.audioOffsetMs)
                    } else cur
                }
                NoirLogger.d(NoirLogger.TAG_AUDIO_SYNC, "Loaded offset=${syncCfg.audioOffsetMs}ms for session=$sessionId")
            }
        }

        activeSubtitlesJob = viewModelScope.launch {
            val subs = runCatching { repository.fetchSubtitlesAcrossProviders(media, episodeId) }
                .getOrDefault(emptyList())
            if (!sessionGuard.isCurrent(sessionId)) return@launch
            _playerSession.update { cur ->
                if (cur?.playbackSessionId == sessionId && !cur.isLive) {
                    cur.copy(subtitles = subs)
                } else cur
            }
        }
    }

    fun playLiveChannel(channel: LiveTvChannel) {
        // Immediately wipe stale VOD/torrent session state before launching Live TV.
        activePlaybackJob?.cancel()
        activeTorrentPrepJob?.cancel()
        activeSubtitlesJob?.cancel()
        repository.torrentEngine.stopStreamingSession()
        _resumePrompt.value = null
        _streamSheet.update { it.copy(isOpen = false) }

        val media = MediaItem(
            id = channel.id,
            title = channel.name,
            type = MediaType.LIVE,
            posterUrl = channel.logoUrl,
            backdropUrl = channel.logoUrl,
            isTamilNative = channel.isTamil
        )
        val stream = StreamSource(
            id = "live_${channel.id}",
            providerId = channel.playlistId,
            providerName = channel.group,
            title = channel.currentProgram?.title ?: channel.name,
            url = channel.url,
            isDirectPlayable = true,
            isLive = true,
            hasTamilAudio = channel.isTamil,
            headers = channel.headers
        )
        NoirLogger.i(NoirLogger.TAG_LIVE_TV, "Launching live channel=${channel.name}", channel.url)
        launchIsolatedPlaybackSession(
            media = media,
            primaryStream = stream,
            externalAudioStream = null,
            episodeId = null,
            season = null,
            episode = null,
            episodeTitle = channel.currentProgram?.title,
            explicitStartPositionMs = 0L,
            availableStreamsOverride = listOf(stream)
        )
    }

    fun updatePlaybackLifecycleState(
        sessionId: Long,
        state: PlaybackLifecycleState,
        errorMessage: String? = null
    ) {
        if (!sessionGuard.isCurrent(sessionId)) return
        _playerSession.update { cur ->
            if (cur == null || cur.playbackSessionId != sessionId) return@update cur
            val safeState = sessionGuard.sanitizeState(cur.contentType, state)
            cur.copy(
                lifecycleState = safeState,
                loadingMessage = PlaybackStatusMessages.messageFor(cur.contentType, safeState),
                errorMessage = if (safeState == PlaybackLifecycleState.ERROR) errorMessage else null
            )
        }
    }

    fun switchVideoSourceInPlayer(newStream: StreamSource, currentPositionMs: Long) {
        val cur = _playerSession.value ?: return
        if (cur.isLive) return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return

        activeTorrentPrepJob?.cancel()
        repository.torrentEngine.stopStreamingSession()

        val newContentType = PlaybackClassifier.classifyContentType(newStream, cur.media.type)
        val newTransport = PlaybackClassifier.classifyTransportType(newStream, newContentType)
        val prepState = PlaybackClassifier.initialPreparingState(newContentType)
        val resolvedMagnet = if (newContentType == PlaybackContentType.TORRENT) {
            TorrentMagnetResolver.resolve(
                stream = newStream,
                targetSeason = cur.season,
                targetEpisode = cur.episode,
                allowLan = settings.value.allowLanHosts
            ).magnetUri ?: newStream.url
        } else null

        NoirLogger.i(
            NoirLogger.TAG_VIDEO_SOURCE,
            "Switching video source session=$sessionId from=${cur.primaryStream.id} to=${newStream.id} preservePos=${currentPositionMs}ms",
            newStream.url
        )

        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                primaryStream = newStream,
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                torrentVideoDataSourceFactory = null,
                torrentResolvedLocalUrl = null,
                torrentSelectedFileName = null,
                torrentErrorCode = null,
                torrentTechnicalDetails = null,
                resolvedMagnetUri = resolvedMagnet,
                contentType = newContentType,
                transportType = newTransport,
                lifecycleState = prepState,
                loadingMessage = PlaybackStatusMessages.messageFor(newContentType, prepState),
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
            )
        }

        if (newContentType == PlaybackContentType.TORRENT) {
            launchTorrentPreparationForSession(
                sessionId = sessionId,
                primaryStream = newStream,
                season = cur.season,
                episode = cur.episode
            )
        }

        // Load saved offset for the new video+audio source combination
        viewModelScope.launch {
            val saved = repository.getAudioSyncConfig(
                profileId = activeProfileId.value,
                mediaId = cur.media.id,
                season = cur.season,
                episode = cur.episode,
                videoSourceId = newStream.id,
                audioSourceId = cur.effectiveAudioSourceId
            )
            if (!sessionGuard.isCurrent(sessionId)) return@launch
            if (saved != null) {
                _playerSession.update { s ->
                    if (s?.playbackSessionId == sessionId) s.copy(initialAudioOffsetMs = saved.audioOffsetMs) else s
                }
            }
        }
    }

    fun selectExternalAudioInPlayer(
        audioStream: StreamSource,
        trackLabel: String? = null,
        currentPositionMs: Long
    ) {
        prepareOrMergeExternalAudio(
            audioStream = audioStream,
            mode = settings.value.preferredSmartAudioMode,
            targetLanguage = settings.value.preferredAudioLanguage.ifBlank { "Tamil" },
            preferredTrackId = null,
            currentPositionMs = currentPositionMs,
            primaryDurationMs = 0L,
            autoSyncEnabled = true,
            mergeImmediatelyOnReady = true,
            trackLabelOverride = trackLabel
        )
    }

    fun inspectExternalAudioCandidate(audioStream: StreamSource) {
        val cur = _playerSession.value ?: return
        if (cur.isLive) return
        // NEVER cancel an active extraction/download just because the user opened/scrolled the drawer
        // or inspected another candidate source! Keep inspection on its own dedicated job.
        activeAudioInspectJob?.cancel()
        val isExtractionRunning = activeAudioPrepJob?.isActive == true
        if (!isExtractionRunning) {
            val currentPhase = audioPrepState.value.phase
            val isTerminalOrIdle = currentPhase == AudioPrepPhase.IDLE ||
                currentPhase == AudioPrepPhase.FAILED ||
                currentPhase == AudioPrepPhase.CANCELLED
            if (isTerminalOrIdle) {
                repository.audioExtractionEngine.resetState(
                    mode = settings.value.preferredSmartAudioMode,
                    targetLanguage = settings.value.preferredAudioLanguage.ifBlank { "Tamil" }
                )
            }
        }
        activeAudioInspectJob = viewModelScope.launch {
            val inspected = repository.audioExtractionEngine.inspectSourceTracks(audioStream)
            NoirLogger.i(
                NoirLogger.TAG_AUDIO_EXTRACT,
                "Inspected candidate tracks count=${inspected.tracks.size} (extractionRunning=$isExtractionRunning)",
                audioStream.url
            )
        }
    }

    fun prepareOrMergeExternalAudio(
        audioStream: StreamSource,
        mode: SmartAudioMergeMode,
        targetLanguage: String,
        preferredTrackId: String?,
        currentPositionMs: Long,
        primaryDurationMs: Long,
        autoSyncEnabled: Boolean,
        mergeImmediatelyOnReady: Boolean,
        trackLabelOverride: String? = null
    ) {
        val cur = _playerSession.value ?: return
        if (cur.isLive) return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return

        activeAudioPrepJob?.cancel()
        updateSettings { it.copy(preferredSmartAudioMode = mode) }

        activeAudioPrepJob = viewModelScope.launch {
            repository.audioExtractionEngine.prepareExternalAudio(
                mediaId = cur.media.id,
                mediaTitle = cur.media.title,
                primaryVideoUrl = cur.primaryStream.url,
                primaryVideoHeaders = cur.primaryStream.headers,
                primaryDurationMs = primaryDurationMs,
                audioStream = audioStream,
                requestedMode = mode,
                targetLanguage = targetLanguage,
                preferredTrackId = preferredTrackId,
                startPositionMs = currentPositionMs.coerceAtLeast(0L),
                autoSyncEnabled = autoSyncEnabled,
                onInitialBufferReady = { readyState ->
                    if (mergeImmediatelyOnReady && sessionGuard.isCurrent(sessionId)) {
                        applyPreparedExternalAudioState(
                            sessionId = sessionId,
                            audioStream = audioStream,
                            prep = readyState,
                            currentPositionMs = currentPositionMs,
                            trackLabelOverride = trackLabelOverride
                        )
                    }
                }
            )
        }
    }

    fun applyPreparedExternalAudio(
        audioStream: StreamSource,
        prep: ExternalAudioPrepState,
        currentPositionMs: Long,
        trackLabelOverride: String? = null
    ) {
        val cur = _playerSession.value ?: return
        if (!prep.isReadyToPlay || prep.playableUri.isNullOrBlank()) return
        viewModelScope.launch {
            applyPreparedExternalAudioState(
                sessionId = cur.playbackSessionId,
                audioStream = audioStream,
                prep = prep,
                currentPositionMs = currentPositionMs,
                trackLabelOverride = trackLabelOverride
            )
        }
    }

    private suspend fun applyPreparedExternalAudioState(
        sessionId: Long,
        audioStream: StreamSource,
        prep: ExternalAudioPrepState,
        currentPositionMs: Long,
        trackLabelOverride: String?
    ) {
        if (!sessionGuard.isCurrent(sessionId)) return
        val cur = _playerSession.value ?: return
        if (cur.playbackSessionId != sessionId) return

        val trackId = prep.selectedTrack?.id
        val savedSync = repository.getAudioSyncConfig(
            profileId = activeProfileId.value,
            mediaId = cur.media.id,
            season = cur.season,
            episode = cur.episode,
            videoSourceId = cur.primaryStream.id,
            audioSourceId = audioStream.id,
            audioTrackId = trackId
        )

        val effectiveOffset = savedSync?.audioOffsetMs ?: prep.detectedOffsetMs ?: 0L
        val resolvedLang = prep.selectedTrack?.languageName ?: prep.targetLanguage
        val badge = listOfNotNull(prep.audioCodec, prep.audioChannels).joinToString(" · ").takeIf { it.isNotBlank() }
        val resolvedLabel = trackLabelOverride ?: listOfNotNull(
            audioStream.providerName,
            resolvedLang,
            prep.audioCodec,
            prep.audioChannels
        ).distinct().joinToString(" · ")

        NoirLogger.i(
            NoirLogger.TAG_AUDIO_MERGE,
            "Applying prepared external audio mode=${prep.resolvedEffectiveMode} lang=$resolvedLang offset=${effectiveOffset}ms progressive=${prep.isProgressiveLiveStream}",
            prep.playableUri
        )

        repository.audioCacheManager.setProtectedActiveCacheId(prep.cacheId)

        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                externalAudioStream = audioStream,
                externalAudioTrackLabel = resolvedLabel,
                externalAudioTrackId = trackId,
                externalAudioLanguage = resolvedLang,
                externalAudioFormatBadge = badge,
                localAudioUri = null,
                localAudioLabel = null,
                smartAudioMode = prep.resolvedEffectiveMode,
                preparedAudioUri = prep.playableUri,
                preparedAudioHeaders = prep.playableHeaders,
                preparedAudioCacheId = prep.cacheId,
                preparedWindowBaseOffsetMs = prep.windowBaseOffsetMs,
                isProgressiveAudioStream = prep.isProgressiveLiveStream,
                progressiveAudioDataSourceFactory = prep.progressiveDataSourceFactory,
                verifiedExternalAudioActive = false,
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                initialAudioOffsetMs = effectiveOffset,
                lifecycleState = PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO,
                loadingMessage = PlaybackStatusMessages.messageFor(
                    session.contentType,
                    PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO
                ),
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
            )
        }
    }

    fun cancelAudioPreparation(reason: String = "USER_CANCELLED") {
        activeAudioPrepJob?.cancel()
        repository.audioExtractionEngine.cancelActiveExtraction(reason)
    }

    fun markExternalAudioVerified(verified: Boolean, codecBadge: String? = null) {
        val cur = _playerSession.value ?: return
        if (!cur.hasExternalAudio) return
        if (cur.verifiedExternalAudioActive == verified && (codecBadge == null || cur.externalAudioFormatBadge == codecBadge)) {
            return
        }
        _playerSession.update { s ->
            s?.copy(
                verifiedExternalAudioActive = verified,
                externalAudioFormatBadge = codecBadge ?: s.externalAudioFormatBadge
            )
        }
    }

    fun runAutoAudioSync(
        anchorPositionMs: Long,
        primaryDurationMs: Long,
        onResult: (SyncCorrelationResult) -> Unit
    ) {
        val cur = _playerSession.value ?: return
        val videoUrl = cur.primaryStream.url ?: return
        val extAudioUrl = cur.effectiveAudioUrl ?: return
        activeAudioSyncJob?.cancel()
        activeAudioSyncJob = viewModelScope.launch {
            val res = AudioSyncAnalyzer.analyzeSynchronization(
                context = getApplication(),
                primaryVideoUrl = videoUrl,
                primaryVideoHeaders = cur.primaryStream.headers,
                externalAudioPathOrUri = extAudioUrl,
                externalAudioHeaders = cur.effectiveAudioHeaders,
                primaryDurationMs = primaryDurationMs,
                audioDurationMs = audioPrepState.value.sourceDurationMs,
                anchorPositionMs = anchorPositionMs
            )
            onResult(res)
        }
    }

    fun importLocalAudioFile(uriString: String, displayName: String, currentPositionMs: Long) {
        val cur = _playerSession.value ?: return
        if (cur.isLive) return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return

        activeAudioPrepJob?.cancel()
        repository.audioCacheManager.setProtectedActiveCacheId(null)
        NoirLogger.i(NoirLogger.TAG_AUDIO_SOURCE, "Importing local audio file=$displayName pos=${currentPositionMs}ms")
        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                externalAudioStream = null,
                externalAudioTrackLabel = null,
                externalAudioTrackId = "local",
                externalAudioLanguage = displayName.substringBefore('.').take(24),
                externalAudioFormatBadge = null,
                localAudioUri = uriString,
                localAudioLabel = displayName.ifBlank { "Local Audio File" },
                smartAudioMode = SmartAudioMergeMode.LOCAL_FILE,
                preparedAudioUri = null,
                preparedAudioHeaders = emptyMap(),
                preparedAudioCacheId = null,
                preparedWindowBaseOffsetMs = 0L,
                isProgressiveAudioStream = false,
                progressiveAudioDataSourceFactory = null,
                verifiedExternalAudioActive = false,
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                lifecycleState = PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO,
                loadingMessage = "Loading local audio track...",
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
            )
        }
        viewModelScope.launch {
            val saved = repository.getAudioSyncConfig(
                profileId = activeProfileId.value,
                mediaId = cur.media.id,
                season = cur.season,
                episode = cur.episode,
                videoSourceId = cur.primaryStream.id,
                audioSourceId = "local_${uriString.hashCode()}",
                audioTrackId = "local"
            )
            if (saved != null && sessionGuard.isCurrent(sessionId)) {
                _playerSession.update { s ->
                    if (s?.playbackSessionId == sessionId) s.copy(initialAudioOffsetMs = saved.audioOffsetMs) else s
                }
            }
        }
    }

    fun resetToOriginalAudio(currentPositionMs: Long) {
        val cur = _playerSession.value ?: return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return
        activeAudioPrepJob?.cancel()
        activeAudioSyncJob?.cancel()
        repository.audioExtractionEngine.cancelActiveExtraction("SOURCE_CHANGED")
        repository.audioCacheManager.setProtectedActiveCacheId(null)
        NoirLogger.i(NoirLogger.TAG_AUDIO_SOURCE, "Resetting to original embedded audio session=$sessionId pos=${currentPositionMs}ms")
        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                externalAudioStream = null,
                externalAudioTrackLabel = null,
                externalAudioTrackId = null,
                externalAudioLanguage = null,
                externalAudioFormatBadge = null,
                localAudioUri = null,
                localAudioLabel = null,
                preparedAudioUri = null,
                preparedAudioHeaders = emptyMap(),
                preparedAudioCacheId = null,
                preparedWindowBaseOffsetMs = 0L,
                isProgressiveAudioStream = false,
                progressiveAudioDataSourceFactory = null,
                verifiedExternalAudioActive = false,
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                initialAudioOffsetMs = 0L,
                lifecycleState = PlaybackLifecycleState.PREPARING_DIRECT_STREAM,
                loadingMessage = "Restoring original audio...",
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
            )
        }
    }

    fun deleteCachedAudioEntry(cacheId: String) {
        val deleted = repository.audioCacheManager.deleteEntry(cacheId)
        if (!deleted) {
            showMessage("Cannot delete audio currently being played.")
        } else {
            showMessage("Removed cached external audio")
        }
    }

    fun clearTemporaryAudioCache() {
        val count = repository.audioCacheManager.clearTemporaryCache()
        showMessage(
            if (count > 0) "Cleared $count temporary external audio file${if (count == 1) "" else "s"}"
            else "Temporary external audio cache cleared"
        )
    }

    fun playAdjacentEpisode(delta: Int) {
        val cur = _playerSession.value ?: return
        val target = if (delta < 0) cur.previousEpisode else cur.nextEpisode
        if (target == null) return
        NoirLogger.i(NoirLogger.TAG_SESSION, "Switching to adjacent episode S${target.season}E${target.episode}")
        openStreamSheet(
            media = cur.media,
            episodeId = target.id,
            season = target.season,
            episode = target.episode
        )
    }

    fun updatePlaybackProgress(
        sessionId: Long,
        media: MediaItem,
        positionMs: Long,
        durationMs: Long,
        audioOffsetMs: Long,
        lifecycleState: PlaybackLifecycleState,
        hadError: Boolean = false,
        forceCloudFlush: Boolean = false
    ) {
        if (!sessionGuard.isCurrent(sessionId)) {
            NoirLogger.d(NoirLogger.TAG_HISTORY, "Ignored stale progress callback for session=$sessionId")
            return
        }
        val active = _playerSession.value ?: return
        if (active.playbackSessionId != sessionId) return
        if (!ResumePolicy.shouldSaveProgress(active.isLive, lifecycleState, positionMs, durationMs, hadError)) {
            return
        }
        val now = System.currentTimeMillis()
        val shouldPushCloud = forceCloudFlush || (now - lastCloudProgressPushMs) >= 60_000L
        if (shouldPushCloud) lastCloudProgressPushMs = now
        val epoch = active.historyEpochAtStart
        val epId = active.episodeId
        val season = active.season
        val episode = active.episode
        val episodeTitle = active.episodeTitle
        viewModelScope.launch {
            repository.saveWatchProgress(
                profileId = activeProfileId.value,
                progress = WatchProgress(
                    mediaId = media.id,
                    title = media.title,
                    type = media.type,
                    posterUrl = media.posterUrl,
                    backdropUrl = media.backdropUrl,
                    episodeId = epId,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    preferredAudioOffsetMs = audioOffsetMs
                ),
                pushCloud = shouldPushCloud,
                expectedHistoryEpoch = epoch
            )
        }
    }

    fun saveAudioOffset(
        mediaId: String,
        offsetMs: Long,
        languageLabel: String = "Tamil",
        season: Int? = null,
        episode: Int? = null,
        videoSourceId: String? = null,
        audioSourceId: String? = null,
        audioTrackId: String? = null
    ) {
        viewModelScope.launch {
            repository.saveAudioSyncConfig(
                profileId = activeProfileId.value,
                config = AudioSyncConfig(mediaId = mediaId, audioOffsetMs = offsetMs, languageLabel = languageLabel),
                season = season,
                episode = episode,
                videoSourceId = videoSourceId,
                audioSourceId = audioSourceId,
                audioTrackId = audioTrackId
            )
        }
    }

    private fun launchTorrentPreparationForSession(
        sessionId: Long,
        primaryStream: StreamSource,
        season: Int?,
        episode: Int?
    ) {
        activeTorrentPrepJob?.cancel()
        activeTorrentPrepJob = viewModelScope.launch {
            val result = repository.torrentEngine.prepareAndStreamTorrent(
                playbackSessionId = sessionId,
                stream = primaryStream,
                targetSeason = season,
                targetEpisode = episode,
                knownDurationMs = 0L,
                allowLan = settings.value.allowLanHosts
            ) { readyMedia ->
                if (!sessionGuard.isCurrent(sessionId)) return@prepareAndStreamTorrent
                val dsFactory = TorrentMediaDataSource.Factory(repository.torrentEngine, readyMedia)
                _playerSession.update { cur ->
                    if (cur?.playbackSessionId != sessionId) return@update cur
                    cur.copy(
                        primaryStream = cur.primaryStream.copy(
                            url = readyMedia.localHttpUrl,
                            fileName = readyMedia.fileName,
                            sizeBytes = readyMedia.fileSizeBytes,
                            fileIdx = readyMedia.fileIndex
                        ),
                        torrentVideoDataSourceFactory = dsFactory,
                        torrentResolvedLocalUrl = readyMedia.localHttpUrl,
                        torrentSelectedFileName = readyMedia.fileName,
                        resolvedMagnetUri = readyMedia.magnetUri ?: cur.resolvedMagnetUri,
                        torrentErrorCode = null,
                        torrentTechnicalDetails = null,
                        lifecycleState = PlaybackLifecycleState.PREPARING_DIRECT_STREAM,
                        loadingMessage = "Starting playback...",
                        errorMessage = null,
                        sourceVersion = cur.sourceVersion + 1
                    )
                }
            }
            result.onFailure { err ->
                if (err is CancellationException || !sessionGuard.isCurrent(sessionId)) return@onFailure
                val te = err as? TorrentSessionException
                val snap = repository.torrentEngine.telemetry.value
                _playerSession.update { cur ->
                    if (cur?.playbackSessionId != sessionId) return@update cur
                    cur.copy(
                        lifecycleState = PlaybackLifecycleState.ERROR,
                        loadingMessage = null,
                        errorMessage = te?.message ?: err.message ?: "Torrent playback unavailable.",
                        torrentErrorCode = te?.code ?: snap.errorCode,
                        torrentTechnicalDetails = snap.technicalDetails ?: err.stackTraceToString().take(1800)
                    )
                }
            }
        }
    }

    fun retryTorrentPreparation() {
        val cur = _playerSession.value ?: return
        if (cur.contentType != PlaybackContentType.TORRENT || cur.isLive) return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return
        _playerSession.update { s ->
            if (s?.playbackSessionId != sessionId) s
            else s.copy(
                lifecycleState = PlaybackLifecycleState.PREPARING_TORRENT,
                loadingMessage = "Retrying torrent connection...",
                errorMessage = null,
                torrentErrorCode = null,
                torrentTechnicalDetails = null,
                torrentVideoDataSourceFactory = null
            )
        }
        launchTorrentPreparationForSession(sessionId, cur.primaryStream, cur.season, cur.episode)
    }

    fun continueWaitingTorrent() {
        val cur = _playerSession.value ?: return
        repository.torrentEngine.extendWait(cur.playbackSessionId, extraMs = 30_000L)
    }

    fun cancelTorrentPreparation() {
        activeTorrentPrepJob?.cancel()
        repository.torrentEngine.stopStreamingSession()
    }

    fun closePlayer() {
        val prevId = _playerSession.value?.playbackSessionId
        NoirLogger.i(NoirLogger.TAG_SESSION, "Closing player session=$prevId")
        activePlaybackJob?.cancel()
        activeTorrentPrepJob?.cancel()
        activeSubtitlesJob?.cancel()
        activeAudioPrepJob?.cancel()
        activeAudioSyncJob?.cancel()
        repository.torrentEngine.stopStreamingSession()
        repository.audioExtractionEngine.cancelActiveExtraction("PLAYER_RELEASED")
        repository.audioCacheManager.setProtectedActiveCacheId(null)
        sessionGuard.endSession(prevId)
        _resumePrompt.value = null
        _playerSession.value = null
    }

    fun toggleWatchlist(item: MediaItem) {
        val exists = watchlist.value.any { it.id == item.id }
        viewModelScope.launch {
            repository.toggleLibraryBucket(activeProfileId.value, "watchlist", item, add = !exists)
            showMessage(if (exists) "Removed from Watchlist" else "Added to Watchlist")
        }
    }

    fun toggleFavorite(item: MediaItem) {
        val exists = favorites.value.any { it.id == item.id }
        viewModelScope.launch {
            repository.toggleLibraryBucket(activeProfileId.value, "favorites", item, add = !exists)
            showMessage(if (exists) "Removed from Favorites" else "Added to Favorites")
        }
    }

    fun markWatchProgressCompleted(progress: WatchProgress) {
        viewModelScope.launch {
            repository.markWatchProgressCompleted(activeProfileId.value, progress)
            showMessage("Marked \"${progress.title}\" as watched")
        }
    }

    fun removeFromContinueWatching(mediaId: String, season: Int? = null, episode: Int? = null) {
        viewModelScope.launch {
            repository.removeContinueWatching(activeProfileId.value, mediaId, season, episode)
        }
    }

    fun removeMultipleContinueWatching(items: List<WatchProgress>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            items.forEach { prog ->
                repository.removeContinueWatching(activeProfileId.value, prog.mediaId, prog.season, prog.episode)
            }
            showMessage("Removed ${items.size} item${if (items.size == 1) "" else "s"} from Continue Watching")
        }
    }

    fun clearAllContinueWatching() {
        viewModelScope.launch {
            val snapshot = repository.clearAllContinueWatching(activeProfileId.value)
            lastClearedContinueWatching = snapshot
            if (snapshot.isNotEmpty()) {
                _undoBanner.value = UndoBannerState(
                    message = "Cleared Continue Watching (${snapshot.size})",
                    actionLabel = "Undo"
                )
            } else {
                showMessage("Continue Watching cleared")
            }
        }
    }

    fun undoClearContinueWatching() {
        val snapshot = lastClearedContinueWatching
        lastClearedContinueWatching = emptyList()
        _undoBanner.value = null
        if (snapshot.isNotEmpty()) {
            viewModelScope.launch {
                repository.restoreContinueWatchingBatch(activeProfileId.value, snapshot)
                showMessage("Restored Continue Watching")
            }
        }
    }

    fun dismissUndoBanner() {
        _undoBanner.value = null
    }

    fun toggleExtension(ext: ExtensionItem, enabled: Boolean) {
        viewModelScope.launch { repository.toggleExtension(ext, enabled) }
    }

    fun deleteExtension(extId: String) {
        viewModelScope.launch {
            repository.deleteExtension(extId)
            showMessage("Extension removed")
        }
    }

    fun inspectExtensionUrl(url: String) {
        viewModelScope.launch {
            _isInspecting.value = true
            _installPreview.value = null
            runCatching { repository.inspectExtension(url) }
                .onSuccess { _installPreview.value = it }
                .onFailure { showMessage(it.message ?: "Failed to inspect URL") }
            _isInspecting.value = false
        }
    }

    fun confirmInstallPreview() {
        val p = _installPreview.value ?: return
        if (!p.isSupported) return
        viewModelScope.launch {
            val ext = ExtensionItem(
                id = "custom_${p.manifestUrl.hashCode()}",
                name = p.name,
                kind = p.kind,
                manifestUrl = p.manifestUrl,
                version = p.version,
                description = p.description,
                iconUrl = p.iconUrl,
                types = p.types,
                resources = p.resources,
                catalogs = p.catalogs
            )
            repository.upsertExtension(ext)
            if (p.kind == ExtensionKind.M3U) {
                repository.refreshM3uPlaylist(
                    LiveTvPlaylist(id = ext.id, name = ext.name, url = ext.manifestUrl)
                )
            }
            _installPreview.value = null
            showMessage("Installed ${ext.name}")
        }
    }

    fun clearInstallPreview() {
        _installPreview.value = null
    }

    fun exportExtensionsJson(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val backup = repository.exportExtensionsBackup()
            onResult(json.encodeToString(backup))
        }
    }

    fun importExtensionsJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                val backup = json.decodeFromString<ExtensionConfigBackup>(rawJson)
                var count = 0
                (backup.stremioUrls + backup.nuvioRepoUrls + backup.m3uUrls).distinct().forEach { url ->
                    runCatching {
                        val p = repository.inspectExtension(url)
                        if (p.isSupported) {
                            repository.upsertExtension(
                                ExtensionItem(
                                    id = "import_${url.hashCode()}",
                                    name = p.name,
                                    kind = p.kind,
                                    manifestUrl = url,
                                    version = p.version,
                                    description = p.description,
                                    types = p.types,
                                    resources = p.resources,
                                    catalogs = p.catalogs
                                )
                            )
                            count++
                        }
                    }
                }
                showMessage("Imported $count extensions")
            }.onFailure {
                showMessage("Invalid backup JSON format")
            }
        }
    }

    fun refreshPlaylist(playlist: LiveTvPlaylist) {
        viewModelScope.launch {
            showMessage("Refreshing ${playlist.name}...")
            runCatching { repository.refreshM3uPlaylist(playlist) }
                .onSuccess { count -> showMessage("Loaded $count channels from ${playlist.name}") }
                .onFailure { showMessage("Failed to load playlist: ${it.message}") }
        }
    }

    fun addCustomPlaylist(name: String, url: String) {
        viewModelScope.launch {
            val pl = LiveTvPlaylist(
                id = "custom_pl_${url.hashCode()}",
                name = name.ifBlank { "Custom IPTV" },
                url = url.trim(),
                isBuiltIn = false,
                enabled = true
            )
            repository.db.liveTvDao().upsertPlaylist(
                LivePlaylistEntity(pl.id, pl.name, pl.url, isBuiltIn = false, enabled = true)
            )
            refreshPlaylist(pl)
        }
    }

    fun toggleChannelFavorite(channel: LiveTvChannel) {
        viewModelScope.launch {
            repository.setChannelFavorite(channel.id, !channel.isFavorite)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = repository.prefs.updateSettings(transform)
            val uid = currentUser.value?.uid
            if (uid != null && updated.cloudSyncEnabled && updated.syncSettings) {
                runCatching { repository.cloudSync.pushSettings(uid, activeProfileId.value, updated) }
            }
        }
    }

    fun addPersonalServer(server: PersonalServerConfig) {
        viewModelScope.launch {
            repository.prefs.savePersonalServers(personalServers.value + server)
            showMessage("Added ${server.name}")
        }
    }

    fun removePersonalServer(serverId: String) {
        viewModelScope.launch {
            repository.prefs.savePersonalServers(personalServers.value.filterNot { it.id == serverId })
        }
    }

    fun selectProfile(profile: UserProfile) {
        viewModelScope.launch {
            repository.prefs.setActiveProfileId(profile.id)
            showMessage("Switched to ${profile.name}")
        }
    }

    fun addProfile(name: String, avatarHex: String, isKids: Boolean, pin: String?) {
        viewModelScope.launch {
            val p = UserProfile(
                id = "prof_${System.currentTimeMillis()}",
                name = name.trim().ifBlank { "Member" },
                avatarColorHex = avatarHex,
                avatarInitials = name.trim().take(1).uppercase().ifBlank { "N" },
                isKids = isKids,
                pinHash = pin?.takeIf { it.isNotBlank() }?.let { SyncHelpers.hashProfilePin(it) },
                createdAtEpochMs = System.currentTimeMillis(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
            val updated = profiles.value + p
            repository.prefs.saveProfiles(updated)
            val user = currentUser.value
            if (user != null && repository.auth.isUserVerified(user)) {
                runCatching {
                    repository.cloudSync.upsertProfile(user.uid, p, isDefault = false, settings = settings.value)
                }
            }
            showMessage("Profile created")
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun dismissVerificationBanner() {
        _verificationPendingEmail.value = null
    }

    private fun buildFirebaseDiagnostics(): FirebaseConnectionDiagnostics {
        val isAppCfg = repository.auth.isConfigured
        val snap = authSnapshot.value ?: repository.auth.currentUser?.let { with(repository.auth) { it.toSnapshot() } }
        val s = settings.value
        val dbId = repository.cloudSync.currentDatabaseId
        val isEmu = repository.auth.isEmulatorConnected || s.firebaseEmulatorEnabled
        val statusText = when {
            !isAppCfg -> "Setup Needed"
            snap == null -> if (isEmu) "Emulator Ready" else "Firebase Connected"
            !snap.isEmailVerified -> "Verification Pending"
            else -> "Synced & Verified"
        }
        val detailText = when {
            !isAppCfg -> "Place android/app/google-services.json or launch from Firebase project config."
            snap == null -> "Project: ${repository.auth.firebaseProjectId() ?: "local"} · DB: $dbId"
            !snap.isEmailVerified -> "Verify ${snap.email} to enable Firestore cloud writes."
            else -> "Connected to $dbId as ${snap.email}"
        }
        return FirebaseConnectionDiagnostics(
            isAppConfigured = isAppCfg,
            projectId = repository.auth.firebaseProjectId(),
            databaseId = dbId,
            hasWebClientId = repository.auth.hasValidWebClientId(),
            isEmulatorActive = isEmu,
            emulatorHost = if (isEmu) "${s.firebaseEmulatorHost}:${s.firestoreEmulatorPort}" else null,
            isSignedIn = snap != null,
            isEmailVerified = snap?.isEmailVerified == true,
            authProvider = snap?.authProvider,
            statusText = statusText,
            detailText = detailText
        )
    }

    fun signInEmail(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.signInWithEmail(email, password)) {
                is AuthResult.Success -> {
                    val verified = repository.auth.isUserVerified(res.user)
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                    if (verified) {
                        showMessage("Signed in as ${res.user.email}")
                        onSuccess()
                    } else {
                        _verificationPendingEmail.value = res.user.email ?: email.trim()
                        showMessage("Signed in. Verify your email to enable cloud sync.")
                    }
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun registerEmail(
        name: String,
        email: String,
        password: String,
        confirmPassword: String = password,
        onVerificationSent: ((String) -> Unit)? = null,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            val validationError = SyncHelpers.validateRegisterInput(name, email, password, confirmPassword)
            if (validationError != null) {
                _authError.value = validationError
                _isAuthBusy.value = false
                return@launch
            }
            when (val res = repository.auth.registerWithEmail(name, email, password)) {
                is AuthResult.Success -> {
                    val targetEmail = res.user.email ?: email.trim()
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                    if (repository.auth.isUserVerified(res.user)) {
                        showMessage("Account created and signed in!")
                        onSuccess()
                    } else {
                        _verificationPendingEmail.value = targetEmail
                        showMessage("Verification email sent to $targetEmail")
                        if (onVerificationSent != null) {
                            onVerificationSent(targetEmail)
                        } else {
                            onSuccess()
                        }
                    }
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    private suspend fun syncSsoAvatarToActiveProfile(
        snap: AuthUserSnapshot,
        profileId: String = activeProfileId.value
    ): UserProfile {
        val currentList = profiles.value
        val targetId = currentList.find { it.id == profileId }?.id
            ?: currentList.firstOrNull()?.id
            ?: "default"
        val currentTarget = currentList.find { it.id == targetId } ?: UserProfile()
        val desiredUrl = snap.photoUrl?.takeIf { it.isNotBlank() }
        val shouldUpdateName = currentTarget.name == "Guest" && !snap.displayName.isNullOrBlank()
        val updatedName = if (shouldUpdateName) snap.displayName!!.trim().take(40) else currentTarget.name
        val updatedInitials = if (shouldUpdateName) {
            updatedName.take(1).uppercase().ifBlank { currentTarget.avatarInitials }
        } else {
            currentTarget.avatarInitials
        }
        val updatedTarget = currentTarget.copy(
            name = updatedName,
            avatarInitials = updatedInitials,
            avatarUrl = desiredUrl ?: currentTarget.avatarUrl,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        if (updatedTarget != currentTarget) {
            val nextList = if (currentList.any { it.id == targetId }) {
                currentList.map { if (it.id == targetId) updatedTarget else it }
            } else {
                listOf(updatedTarget) + currentList
            }
            repository.prefs.saveProfiles(nextList)
        }
        return updatedTarget
    }

    fun signInGoogle(activityContext: Context, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.signInWithGoogle(activityContext)) {
                is AuthResult.Success -> {
                    val snap = with(repository.auth) { res.user.toSnapshot() }
                    syncSsoAvatarToActiveProfile(snap)
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                    showMessage("Welcome, ${res.user.displayName ?: res.user.email}")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun sendPasswordReset(email: String, onSent: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            repository.auth.sendPasswordResetEmailResult(email)
                .onSuccess { msg ->
                    showMessage(msg)
                    onSent?.invoke(msg)
                }
                .onFailure { err ->
                    _authError.value = err.message ?: "Could not send password reset email"
                }
            _isAuthBusy.value = false
        }
    }

    fun resendVerificationEmail(onSent: (() -> Unit)? = null) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            repository.auth.sendEmailVerification()
                .onSuccess {
                    showMessage("Verification email sent. Check inbox or spam folder.")
                    onSent?.invoke()
                }
                .onFailure { err ->
                    _authError.value = err.message ?: "Could not send verification email"
                }
            _isAuthBusy.value = false
        }
    }

    fun reloadAuthAndSync(onVerified: (() -> Unit)? = null) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            repository.auth.reloadCurrentUser()
                .onSuccess { snap ->
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                    if (snap != null && snap.isEmailVerified) {
                        _verificationPendingEmail.value = null
                        showMessage("Email verified! Cloud sync activated.")
                        onVerified?.invoke()
                    } else if (snap != null) {
                        _authError.value = "Email is still unverified. Click the link in your inbox, then tap Check Again."
                    }
                }
                .onFailure { err ->
                    _authError.value = err.message ?: "Failed to refresh account status"
                }
            _isAuthBusy.value = false
        }
    }

    fun testFirebaseConnection() {
        viewModelScope.launch {
            val res = repository.cloudSync.testDatabaseConnection(authSnapshot.value?.uid)
            _dbTestResult.value = res
            showMessage(res.message)
        }
    }

    fun selectFirestoreDatabase(databaseId: String) {
        val clean = databaseId.trim().ifBlank { SyncHelpers.DEFAULT_FIRESTORE_DATABASE_ID }
        updateSettings { it.copy(firestoreDatabaseId = clean) }
        showMessage("Firestore target database set to $clean")
    }

    fun configureDebugEmulator(
        enabled: Boolean,
        host: String = "10.0.2.2",
        authPort: Int = 9099,
        firestorePort: Int = 8080
    ) {
        updateSettings {
            it.copy(
                firebaseEmulatorEnabled = enabled,
                firebaseEmulatorHost = host.trim().ifBlank { "10.0.2.2" },
                firebaseAuthEmulatorPort = authPort.coerceIn(1, 65535),
                firestoreEmulatorPort = firestorePort.coerceIn(1, 65535)
            )
        }
        showMessage(if (enabled) "Firebase Emulator enabled ($host)" else "Firebase Emulator disabled")
    }

    fun migrateGuestDataNow() {
        val uid = authSnapshot.value?.uid ?: return
        viewModelScope.launch {
            _syncStatus.update { it.copy(state = "syncing", lastError = null) }
            runCatching {
                repository.migrateGuestDataToCloud(uid, activeProfileId.value)
                _guestMigrationPrompt.value = null
                _devices.value = repository.cloudSync.fetchDevices(uid)
                val now = System.currentTimeMillis()
                _syncStatus.update { it.copy(state = "synced", lastSyncedEpochMs = now, lastError = null) }
                showMessage("Local watch history & library migrated to your account")
            }.onFailure { err ->
                _syncStatus.update { it.copy(state = "error", lastError = err.message) }
                showMessage("Migration failed: ${err.message}")
            }
        }
    }

    fun skipGuestMigration() {
        val uid = authSnapshot.value?.uid ?: return
        viewModelScope.launch {
            repository.prefs.markGuestMigratedForUid(uid)
            _guestMigrationPrompt.value = null
        }
    }

    fun signOut() {
        repository.auth.signOut()
        repository.cloudSync.clearListeners()
        _verificationPendingEmail.value = null
        _guestMigrationPrompt.value = null
        _firebaseDiagnostics.value = buildFirebaseDiagnostics()
        viewModelScope.launch {
            val cleared = profiles.value.map { p ->
                if (p.avatarUrl != null) p.copy(avatarUrl = null) else p
            }
            repository.prefs.saveProfiles(cleared)
        }
        showMessage("Signed out")
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            val uid = currentUser.value?.uid ?: return@launch
            repository.cloudSync.deleteAllUserData(uid)
            repository.auth.deleteAccount()
                .onSuccess {
                    _firebaseDiagnostics.value = buildFirebaseDiagnostics()
                    showMessage("Account deleted")
                    onDone()
                }
                .onFailure { showMessage(it.message ?: "Re-authenticate before deleting account") }
        }
    }

    fun triggerManualCloudSync() {
        val snap = authSnapshot.value
        if (snap == null) {
            showMessage("Sign in to enable cloud sync")
            return
        }
        if (!repository.cloudSync.isConfigured) {
            showMessage("Firebase is not configured. Add google-services.json first.")
            return
        }
        if (!snap.isEmailVerified) {
            showMessage("Verify your email (${snap.email}) before syncing to Firestore.")
            return
        }
        viewModelScope.launch {
            _syncStatus.update { it.copy(state = "syncing", lastError = null) }
            runCatching {
                val deviceId = repository.prefs.getOrCreateDeviceId()
                val profileId = activeProfileId.value
                val activeProfile = profiles.value.find { it.id == profileId }
                    ?: profiles.value.firstOrNull()
                    ?: UserProfile()
                val s = settings.value

                repository.cloudSync.ensureBootstrapDocs(
                    uid = snap.uid,
                    email = snap.email,
                    displayName = snap.displayName,
                    authProvider = snap.authProvider,
                    photoUrl = snap.photoUrl,
                    activeProfile = activeProfile,
                    settings = s
                )
                repository.cloudSync.registerDevice(snap.uid, deviceId)
                watchHistory.value.take(20).forEach {
                    repository.cloudSync.pushWatchProgress(snap.uid, profileId, it, deviceId)
                }
                watchlist.value.take(30).forEach {
                    repository.cloudSync.pushLibraryItem(snap.uid, profileId, "watchlist", it)
                }
                favorites.value.take(30).forEach {
                    repository.cloudSync.pushLibraryItem(snap.uid, profileId, "favorites", it)
                }
                if (s.syncAddons) {
                    extensions.value.filter { !it.isBuiltIn }.forEach {
                        repository.cloudSync.pushExtension(snap.uid, it)
                    }
                }
                if (s.syncSettings) {
                    repository.cloudSync.pushSettings(snap.uid, profileId, s)
                }
                repository.pullCloudDataIntoLocal(snap.uid, profileId)
                val now = System.currentTimeMillis()
                repository.prefs.setLastCloudSync(now)
                _devices.value = repository.cloudSync.fetchDevices(snap.uid)
                _syncStatus.update {
                    it.copy(
                        state = "synced",
                        lastSyncedEpochMs = now,
                        lastError = null,
                        databaseId = repository.cloudSync.currentDatabaseId
                    )
                }
                showMessage("Cloud sync complete")
            }.onFailure { err ->
                _syncStatus.update { it.copy(state = "error", lastError = err.message) }
                showMessage("Sync failed: ${err.message}")
            }
        }
    }

    fun createCloudBackup() {
        val snap = authSnapshot.value ?: run {
            showMessage("Sign in to create a cloud backup")
            return
        }
        if (!snap.isEmailVerified) {
            showMessage("Verify your email before creating cloud backups")
            return
        }
        viewModelScope.launch {
            runCatching {
                val deviceId = repository.prefs.getOrCreateDeviceId()
                val profileId = activeProfileId.value
                val activeProfile = profiles.value.find { it.id == profileId }
                    ?: profiles.value.firstOrNull()
                    ?: UserProfile()
                repository.cloudSync.ensureBootstrapDocs(
                    uid = snap.uid,
                    email = snap.email,
                    displayName = snap.displayName,
                    authProvider = snap.authProvider,
                    photoUrl = snap.photoUrl,
                    activeProfile = activeProfile,
                    settings = settings.value
                )
                val entries = watchlist.value.map {
                    mapOf("bucket" to "watchlist", "mediaId" to it.id, "title" to it.title, "type" to it.type.name)
                } + favorites.value.map {
                    mapOf("bucket" to "favorites", "mediaId" to it.id, "title" to it.title, "type" to it.type.name)
                }
                val id = repository.cloudSync.createChunkedBackup(snap.uid, "Manual Backup", entries, deviceId)
                showMessage(if (id != null) "Backup saved ($id)" else "Backup skipped: Firebase not configured")
            }.onFailure { err ->
                showMessage("Backup failed: ${err.message}")
            }
        }
    }

    fun removeDevice(deviceId: String) {
        val uid = currentUser.value?.uid ?: return
        viewModelScope.launch {
            runCatching {
                repository.cloudSync.removeDevice(uid, deviceId)
                _devices.value = repository.cloudSync.fetchDevices(uid)
                showMessage("Device revoked")
            }
        }
    }
}
