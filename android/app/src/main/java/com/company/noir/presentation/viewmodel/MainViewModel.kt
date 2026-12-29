package com.company.noir.presentation.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.BuiltinExtensions
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.NoirLogger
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
import com.company.noir.data.local.LivePlaylistEntity
import com.company.noir.data.model.AppRemoteConfig
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.DeviceRecord
import com.company.noir.data.model.EpisodeItem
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
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.SyncStatusSummary
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.AuthResult
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.data.repository.NoirRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class HomeFeedState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val heroItems: List<MediaItem> = emptyList(),
    val tamilPicks: List<MediaItem> = emptyList(),
    val trendingMovies: List<MediaItem> = emptyList(),
    val trendingSeries: List<MediaItem> = emptyList(),
    val topAnime: List<MediaItem> = emptyList()
)

data class PlayerSession(
    val playbackSessionId: Long = 0L,
    val media: MediaItem,
    val primaryStream: StreamSource,
    val externalAudioStream: StreamSource? = null,
    val externalAudioTrackLabel: String? = null,
    val localAudioUri: String? = null,
    val localAudioLabel: String? = null,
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
        get() = !externalAudioStream?.url.isNullOrBlank() || !localAudioUri.isNullOrBlank()

    val effectiveAudioUrl: String?
        get() = localAudioUri?.takeIf { it.isNotBlank() } ?: externalAudioStream?.url?.takeIf { it.isNotBlank() }

    val effectiveAudioHeaders: Map<String, String>
        get() = if (!localAudioUri.isNullOrBlank()) emptyMap() else externalAudioStream?.headers.orEmpty()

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
    val startFromBeginning: Boolean = false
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

    private val sessionGuard = PlaybackSessionGuard()
    private var activePlaybackJob: Job? = null
    private var activeSubtitlesJob: Job? = null
    private var activeStreamFetchJob: Job? = null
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
            currentUser.collect { user ->
                repository.cloudSync.clearListeners()
                if (user != null && repository.cloudSync.isConfigured) {
                    val deviceId = repository.prefs.getOrCreateDeviceId()
                    runCatching {
                        repository.cloudSync.upsertUserRoot(user.uid, user.email, user.displayName)
                        repository.cloudSync.registerDevice(user.uid, deviceId)
                        _devices.value = repository.cloudSync.fetchDevices(user.uid)
                        val remoteProfiles = repository.cloudSync.fetchProfiles(user.uid)
                        if (remoteProfiles.isNotEmpty()) {
                            repository.prefs.saveProfiles(remoteProfiles)
                        }
                    }
                    repository.cloudSync.listenContinueWatching(user.uid, activeProfileId.value) { remoteList ->
                        viewModelScope.launch {
                            remoteList.forEach { remote ->
                                repository.saveWatchProgress(activeProfileId.value, remote, pushCloud = false)
                            }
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
        viewModelScope.launch {
            _homeFeed.update { it.copy(isLoading = true, error = null) }
            val allExts = BuiltinExtensions.ALL_EXTENSIONS
            val seetiyo = allExts.find { it.id == "community.seetiyo" }
            val cinemeta = allExts.find { it.id == "com.linvo.cinemeta" }
            val regional = allExts.find { it.id == "org.nuvio.regionalcatalog" }

            val tamilDeferred = async {
                runCatching {
                    seetiyo?.let { repository.api.fetchStremioCatalog(it, "movie", "ta_latest") }.orEmpty()
                }.getOrElse {
                    runCatching {
                        regional?.let { repository.api.fetchStremioCatalog(it, "movie", "regional.movie.ta.popular") }.orEmpty()
                    }.getOrDefault(emptyList())
                }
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

            val tamil = tamilDeferred.await()
            val movies = moviesDeferred.await()
            val series = seriesDeferred.await()
            val anime = animeDeferred.await()
            val heroes = (tamil.take(3) + movies.take(3) + anime.take(2)).filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }

            _homeFeed.value = HomeFeedState(
                isLoading = false,
                error = if (tamil.isEmpty() && movies.isEmpty() && series.isEmpty() && anime.isEmpty()) {
                    "Could not reach discovery catalogs. Check your connection and retry."
                } else null,
                heroItems = heroes.take(6),
                tamilPicks = tamil.take(20),
                trendingMovies = movies.take(20),
                trendingSeries = series.take(20),
                topAnime = anime
            )
        }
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
        _selectedMedia.value = item
        viewModelScope.launch {
            _isLoadingDetails.value = true
            val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "com.linvo.cinemeta" }
            val enriched = when {
                item.type == MediaType.ANIME || item.anilistId != null -> {
                    runCatching { repository.enrichAnimeMedia(item) }.getOrNull()
                }
                cinemeta != null && item.id.startsWith("tt") -> {
                    val targetType = if (item.type == MediaType.SERIES) "series" else "movie"
                    runCatching { repository.api.fetchStremioMeta(cinemeta, targetType, item.id) }.getOrNull()
                }
                else -> null
            }
            if (enriched != null) {
                _selectedMedia.value = enriched.copy(
                    isTamilNative = item.isTamilNative || enriched.isTamilNative,
                    posterUrl = enriched.posterUrl ?: item.posterUrl,
                    backdropUrl = enriched.backdropUrl ?: item.backdropUrl
                )
            }
            _isLoadingDetails.value = false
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
            val ranked = SmartSourceRanker.rankStreams(
                batch.streams,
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
        openStreamSheet(
            media = media,
            episodeId = current.episodeId,
            season = current.season,
            episode = current.episode
        )
    }

    fun closeStreamSheet() {
        _streamSheet.update { it.copy(isOpen = false) }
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

    fun probeStreamHealth(stream: StreamSource) {
        val url = stream.url ?: return
        viewModelScope.launch {
            val (status, latency) = repository.api.probeStreamHealth(url, stream.headers, settings.value.allowLanHosts)
            _streamSheet.update { state ->
                val updated = state.streams.map {
                    if (it.id == stream.id) it.copy(healthStatus = status, latencyMs = latency) else it
                }
                val ranked = SmartSourceRanker.rankStreams(
                    updated,
                    sortMode = state.sortMode,
                    prefs = SmartRankPreferences(
                        preferredLanguage = settings.value.preferredAudioLanguage,
                        prioritizeTamil = settings.value.prioritizeTamilAudio
                    )
                )
                state.copy(streams = ranked)
            }
            val msg = when (status) {
                "ok" -> "Stream reachable (${latency}ms)"
                "html" -> "URL returned an HTML page, not playable video"
                "auth_required" -> "Authentication required for this stream"
                "rate_limited" -> "Provider rate limit exceeded"
                "invalid_content" -> "URL did not return playable media"
                else -> "Stream unreachable"
            }
            showMessage(msg)
        }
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
        activeSubtitlesJob?.cancel()
        _resumePrompt.value = null
        _streamSheet.update { it.copy(isOpen = false) }

        val contentType = PlaybackClassifier.classifyContentType(primaryStream, media.type)
        val transportType = PlaybackClassifier.classifyTransportType(primaryStream, contentType)
        val initialState = PlaybackClassifier.initialPreparingState(contentType)
        val sessionId = sessionGuard.startSession(contentType)
        val historyEpoch = repository.currentHistoryEpoch()
        val isLive = contentType == PlaybackContentType.LIVE_TV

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
        activeSubtitlesJob?.cancel()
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
        val newContentType = PlaybackClassifier.classifyContentType(newStream, cur.media.type)
        val newTransport = PlaybackClassifier.classifyTransportType(newStream, newContentType)
        val prepState = PlaybackClassifier.initialPreparingState(newContentType)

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
                contentType = newContentType,
                transportType = newTransport,
                lifecycleState = prepState,
                loadingMessage = PlaybackStatusMessages.messageFor(newContentType, prepState),
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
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
        val cur = _playerSession.value ?: return
        if (cur.isLive) return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return

        val resolvedLabel = trackLabel ?: ExternalAudioMatcher.buildAudioSourceLabel(audioStream)
        NoirLogger.i(
            NoirLogger.TAG_AUDIO_SOURCE,
            "Merging external audio session=$sessionId audioStream=${audioStream.id} label=$resolvedLabel pos=${currentPositionMs}ms",
            audioStream.url
        )
        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                externalAudioStream = audioStream,
                externalAudioTrackLabel = resolvedLabel,
                localAudioUri = null,
                localAudioLabel = null,
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                lifecycleState = PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO,
                loadingMessage = PlaybackStatusMessages.messageFor(
                    session.contentType,
                    PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO
                ),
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
                audioSourceId = audioStream.id
            )
            if (!sessionGuard.isCurrent(sessionId)) return@launch
            _playerSession.update { s ->
                if (s?.playbackSessionId == sessionId) {
                    s.copy(initialAudioOffsetMs = saved?.audioOffsetMs ?: 0L)
                } else s
            }
        }
    }

    fun importLocalAudioFile(uriString: String, displayName: String, currentPositionMs: Long) {
        val cur = _playerSession.value ?: return
        if (cur.isLive) return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return

        NoirLogger.i(NoirLogger.TAG_AUDIO_SOURCE, "Importing local audio file=$displayName pos=${currentPositionMs}ms")
        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                externalAudioStream = null,
                externalAudioTrackLabel = null,
                localAudioUri = uriString,
                localAudioLabel = displayName.ifBlank { "Local Audio File" },
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                lifecycleState = PlaybackLifecycleState.PREPARING_EXTERNAL_AUDIO,
                loadingMessage = "Loading local audio track...",
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
            )
        }
    }

    fun resetToOriginalAudio(currentPositionMs: Long) {
        val cur = _playerSession.value ?: return
        val sessionId = cur.playbackSessionId
        if (!sessionGuard.isCurrent(sessionId)) return
        NoirLogger.i(NoirLogger.TAG_AUDIO_SOURCE, "Resetting to original embedded audio session=$sessionId pos=${currentPositionMs}ms")
        _playerSession.update { session ->
            if (session == null || session.playbackSessionId != sessionId) return@update session
            session.copy(
                externalAudioStream = null,
                externalAudioTrackLabel = null,
                localAudioUri = null,
                localAudioLabel = null,
                initialPositionMs = currentPositionMs.coerceAtLeast(0L),
                initialAudioOffsetMs = 0L,
                lifecycleState = PlaybackLifecycleState.PREPARING_DIRECT_STREAM,
                loadingMessage = "Restoring original audio...",
                errorMessage = null,
                sourceVersion = session.sourceVersion + 1
            )
        }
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
        audioSourceId: String? = null
    ) {
        viewModelScope.launch {
            repository.saveAudioSyncConfig(
                profileId = activeProfileId.value,
                config = AudioSyncConfig(mediaId = mediaId, audioOffsetMs = offsetMs, languageLabel = languageLabel),
                season = season,
                episode = episode,
                videoSourceId = videoSourceId,
                audioSourceId = audioSourceId
            )
        }
    }

    fun closePlayer() {
        val prevId = _playerSession.value?.playbackSessionId
        NoirLogger.i(NoirLogger.TAG_SESSION, "Closing player session=$prevId")
        activePlaybackJob?.cancel()
        activeSubtitlesJob?.cancel()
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
            currentUser.value?.uid?.let { uid ->
                runCatching { repository.cloudSync.upsertProfile(uid, p) }
            }
            showMessage("Profile created")
        }
    }

    fun signInEmail(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.signInWithEmail(email, password)) {
                is AuthResult.Success -> {
                    showMessage("Signed in as ${res.user.email}")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun registerEmail(name: String, email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.registerWithEmail(name, email, password)) {
                is AuthResult.Success -> {
                    showMessage("Account created. Check your email to verify.")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun signInGoogle(activityContext: Context, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.signInWithGoogle(activityContext)) {
                is AuthResult.Success -> {
                    showMessage("Welcome, ${res.user.displayName ?: res.user.email}")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            when (val res = repository.auth.sendPasswordReset(email)) {
                is AuthResult.Success -> showMessage("Password reset email sent")
                is AuthResult.Error -> showMessage(res.message)
            }
        }
    }

    fun signOut() {
        repository.auth.signOut()
        repository.cloudSync.clearListeners()
        showMessage("Signed out")
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            val uid = currentUser.value?.uid ?: return@launch
            repository.cloudSync.deleteAllUserData(uid)
            repository.auth.deleteAccount()
                .onSuccess {
                    showMessage("Account deleted")
                    onDone()
                }
                .onFailure { showMessage(it.message ?: "Re-authenticate before deleting account") }
        }
    }

    fun triggerManualCloudSync() {
        val uid = currentUser.value?.uid
        if (uid == null) {
            showMessage("Sign in to enable cloud sync")
            return
        }
        viewModelScope.launch {
            _syncStatus.update { it.copy(state = "syncing", lastError = null) }
            runCatching {
                val deviceId = repository.prefs.getOrCreateDeviceId()
                repository.cloudSync.registerDevice(uid, deviceId)
                watchHistory.value.take(20).forEach {
                    repository.cloudSync.pushWatchProgress(uid, activeProfileId.value, it)
                }
                watchlist.value.take(30).forEach {
                    repository.cloudSync.pushLibraryItem(uid, activeProfileId.value, "watchlist", it)
                }
                favorites.value.take(30).forEach {
                    repository.cloudSync.pushLibraryItem(uid, activeProfileId.value, "favorites", it)
                }
                val now = System.currentTimeMillis()
                repository.prefs.setLastCloudSync(now)
                _devices.value = repository.cloudSync.fetchDevices(uid)
                _syncStatus.update { it.copy(state = "synced", lastSyncedEpochMs = now) }
                showMessage("Cloud sync complete")
            }.onFailure { err ->
                _syncStatus.update { it.copy(state = "error", lastError = err.message) }
                showMessage("Sync failed: ${err.message}")
            }
        }
    }

    fun createCloudBackup() {
        val uid = currentUser.value?.uid ?: run {
            showMessage("Sign in to create a cloud backup")
            return
        }
        viewModelScope.launch {
            val entries = watchlist.value.map {
                mapOf("bucket" to "watchlist", "mediaId" to it.id, "title" to it.title, "type" to it.type.name)
            } + favorites.value.map {
                mapOf("bucket" to "favorites", "mediaId" to it.id, "title" to it.title, "type" to it.type.name)
            }
            val id = repository.cloudSync.createChunkedBackup(uid, "Manual Backup", entries)
            showMessage(if (id != null) "Backup saved ($id)" else "Backup skipped: Firebase not configured")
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
