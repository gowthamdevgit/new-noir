package com.company.noir.presentation.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.OttCatalogHelper
import com.company.noir.core.OttDiscoverSpec
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.OttMonetizationType
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.TmdbConnectionState
import com.company.noir.data.model.WatchProgress
import com.company.noir.presentation.components.CinematicHeroCarousel
import com.company.noir.presentation.components.ContinueWatchingCard
import com.company.noir.presentation.components.HomeOverlayHeader
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirGlassIconButton
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.OttPlatformLogoCard
import com.company.noir.presentation.components.SkeletonHeroCard
import com.company.noir.presentation.components.SkeletonOttPlatformRow
import com.company.noir.presentation.components.SkeletonPosterRow
import com.company.noir.presentation.components.Top10IndiaCard
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirRadii
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit,
    onPlayMedia: (MediaItem) -> Unit,
    onOpenAnime: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenOttProvider: (OttProviderInfo) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenIntegrations: () -> Unit,
    scrollToTopTrigger: Int = 0
) {
    val feed by viewModel.homeFeed.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeProfileId by viewModel.activeProfileId.collectAsState()
    val authSnapshot by viewModel.authSnapshot.collectAsState()
    val extensions by viewModel.extensions.collectAsState()
    val tmdbStatus by viewModel.tmdbStatus.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val sectionViewAll by viewModel.sectionViewAll.collectAsState()

    val watchlistIds = remember(watchlist) { watchlist.map { it.id }.toSet() }
    val activeProfile = remember(profiles, activeProfileId) {
        profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
    }
    val watchRegion = settings.preferredWatchRegion.ifBlank { "IN" }
    val today = remember { LocalDate.now().toString() }
    val defaultMon = remember { setOf(OttMonetizationType.FLATRATE, OttMonetizationType.FREE, OttMonetizationType.ADS) }
    val accent = LocalNoirAccent.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val isHeaderScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 140
        }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    val shareMedia: (MediaItem) -> Unit = { media ->
        val shareText = buildString {
            append(media.title)
            media.year?.let { append(" ($it)") }
            append(" — Check it out on NOIR")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ${media.title}"))
        }
    }

    var showHeaderMenu by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var longPressedItem by remember { mutableStateOf<WatchProgress?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showAllPlatformsSheet by remember { mutableStateOf(false) }

    val hasNotifications = remember(tmdbStatus.state, feed.ottProvidersError, syncStatus.lastError, extensions) {
        tmdbStatus.state != TmdbConnectionState.CONNECTED ||
            feed.ottProvidersError != null ||
            syncStatus.lastError != null ||
            extensions.none { it.enabled }
    }

    fun toMediaItem(prog: WatchProgress): MediaItem = MediaItem(
        id = prog.mediaId,
        title = prog.title,
        type = prog.type,
        posterUrl = prog.posterUrl,
        backdropUrl = prog.backdropUrl,
        seasonNumber = prog.season,
        episodeNumber = prog.episode
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 0.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 02. Cinematic Featured Banner
            item(key = "hero", contentType = "hero") {
                if (feed.isLoading && feed.heroItems.isEmpty()) {
                    SkeletonHeroCard()
                } else if (feed.heroItems.isNotEmpty()) {
                    CinematicHeroCarousel(
                        items = feed.heroItems,
                        watchlistIds = watchlistIds,
                        onPlay = onPlayMedia,
                        onDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onOttProviderClick = onOpenOttProvider
                    )
                }
            }

            // Error Banner
            feed.error?.let { err ->
                item(key = "error") {
                    NoirErrorBanner(message = err, onRetry = { viewModel.loadHomeFeed() })
                }
            }

            // 03. Explore OTT Platforms
            item(key = "ott_platforms") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NoirSectionHeader(
                        title = "Explore OTT Platforms",
                        subtitle = "Streaming in $watchRegion • Hold to pin favourite",
                        actionText = if (feed.ottProviders.isNotEmpty()) "View All" else null,
                        onActionClick = { showAllPlatformsSheet = true }
                    )
                    when {
                        feed.isLoading && feed.ottProviders.isEmpty() -> {
                            SkeletonOttPlatformRow()
                        }

                        feed.ottProviders.isNotEmpty() -> {
                            val uniqueProviders = remember(feed.ottProviders) {
                                OttCatalogHelper.dedupeAndCleanProviders(feed.ottProviders)
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uniqueProviders.take(24),
                                    key = { "ott_${it.providerId}" },
                                    contentType = { "ott_logo" }
                                ) { provider ->
                                    OttPlatformLogoCard(
                                        provider = provider,
                                        isFavorite = provider.providerId in settings.favoriteOttProviderIds,
                                        onClick = { onOpenOttProvider(provider) },
                                        onLongClick = { viewModel.toggleFavoriteOttProvider(provider) }
                                    )
                                }
                            }
                        }

                        settings.tmdbApiKey.isBlank() -> {
                            Surface(
                                onClick = onOpenIntegrations,
                                shape = RoundedCornerShape(16.dp),
                                color = NoirColors.Card,
                                border = BorderStroke(0.75.dp, NoirColors.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Key,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Connect TMDB for India OTT Platforms",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Save your TMDB key in Integrations to browse Netflix, Prime Video, JioHotstar, Sony LIV & regional platforms.",
                                            fontSize = 11.5.sp,
                                            color = NoirColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        feed.ottProvidersError != null -> {
                            NoirErrorBanner(
                                message = feed.ottProvidersError ?: "Failed to load OTT platforms",
                                onRetry = { viewModel.loadHomeFeed() }
                            )
                        }
                    }
                }
            }

            // 04. Continue Watching (hidden automatically when empty)
            if (continueWatching.isNotEmpty()) {
                item(key = "continue") {
                    Column {
                        NoirSectionHeader(
                            title = "Continue Watching",
                            actionText = if (selectionMode) null else "View All",
                            onActionClick = if (selectionMode) null else onOpenLibrary,
                            trailingContent = {
                                if (selectionMode) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            val toRemove = continueWatching.filter { it.uniqueKey in selectedKeys }
                                            viewModel.removeMultipleContinueWatching(toRemove)
                                            selectionMode = false
                                            selectedKeys = emptySet()
                                        }) {
                                            Text(
                                                "Delete (${selectedKeys.size})",
                                                color = Color(0xFFF87171),
                                                fontSize = 12.sp
                                            )
                                        }
                                        TextButton(onClick = {
                                            selectionMode = false
                                            selectedKeys = emptySet()
                                        }) {
                                            Text("Cancel", color = NoirColors.TextSecondary, fontSize = 12.sp)
                                        }
                                    }
                                } else {
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(NoirColors.Card)
                                                .border(0.6.dp, NoirColors.Border, CircleShape)
                                                .clickable { showHeaderMenu = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "Continue Watching options",
                                                tint = NoirColors.TextSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showHeaderMenu,
                                            onDismissRequest = { showHeaderMenu = false },
                                            shape = RoundedCornerShape(16.dp),
                                            containerColor = Color(0xF5111116),
                                            tonalElevation = 0.dp,
                                            shadowElevation = 18.dp,
                                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                                            modifier = Modifier.widthIn(min = 192.dp)
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Default.VideoLibrary, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                },
                                                text = { Text("View All", color = Color.White, fontSize = 13.sp) },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                                onClick = { showHeaderMenu = false; onOpenLibrary() }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Default.History, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(16.dp))
                                                },
                                                text = { Text("Manage History", color = Color(0xFFE4E4E7), fontSize = 13.sp) },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                                onClick = { showHeaderMenu = false; onOpenLibrary() }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Default.CheckBox, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(16.dp))
                                                },
                                                text = { Text("Select Multiple", color = Color(0xFFE4E4E7), fontSize = 13.sp) },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                                onClick = {
                                                    showHeaderMenu = false
                                                    selectionMode = true
                                                    selectedKeys = emptySet()
                                                }
                                            )
                                            HorizontalDivider(
                                                color = Color.White.copy(alpha = 0.08f),
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                                                },
                                                text = { Text("Clear All", color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                                onClick = {
                                                    showHeaderMenu = false
                                                    showClearAllDialog = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(continueWatching, key = { it.uniqueKey }, contentType = { "cw_card" }) { prog ->
                                val item = toMediaItem(prog)
                                val isSel = prog.uniqueKey in selectedKeys
                                ContinueWatchingCard(
                                    progress = prog,
                                    onResume = {
                                        viewModel.openStreamSheet(item, prog.episodeId, prog.season, prog.episode)
                                    },
                                    onStartFromBeginning = {
                                        viewModel.openStreamSheet(item, prog.episodeId, prog.season, prog.episode, startFromBeginning = true)
                                    },
                                    onViewDetails = { onOpenDetails(item) },
                                    onMarkAsWatched = { viewModel.markWatchProgressCompleted(prog) },
                                    onRemove = {
                                        viewModel.removeFromContinueWatching(prog.mediaId, prog.season, prog.episode)
                                    },
                                    onLongPress = { longPressedItem = prog },
                                    selectionMode = selectionMode,
                                    selected = isSel,
                                    onToggleSelect = {
                                        selectedKeys = if (isSel) selectedKeys - prog.uniqueKey else selectedKeys + prog.uniqueKey
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 05. Trending Today
            if (feed.isLoading || feed.trendingToday.isNotEmpty()) {
                item(key = "trending_today") {
                    HomeMediaSectionRow(
                        title = "Trending Today",
                        keyPrefix = "tt",
                        items = feed.trendingToday,
                        isLoading = feed.isLoading && feed.trendingToday.isEmpty(),
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onPlay = onPlayMedia,
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onShare = shareMedia,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Trending Today",
                                initialItems = feed.trendingToday
                            )
                        }
                    )
                }
            }

            // 06. Latest OTT Releases
            if (feed.isLoadingOttSections || feed.latestOttReleases.isNotEmpty()) {
                item(key = "latest_ott") {
                    HomeMediaSectionRow(
                        title = "Latest OTT Releases",
                        keyPrefix = "lott",
                        items = feed.latestOttReleases,
                        isLoading = feed.isLoadingOttSections && feed.latestOttReleases.isEmpty(),
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Latest OTT Releases",
                                initialItems = feed.latestOttReleases,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = false,
                                    sortByMovie = "primary_release_date.desc",
                                    releaseDateLte = today,
                                    minVotes = 10,
                                    digitalReleaseOnly = true,
                                    monetizations = defaultMon
                                )
                            )
                        }
                    )
                }
            }

            // 07. Top 10 in India
            if (feed.isLoading || feed.top10India.isNotEmpty()) {
                item(key = "top10_india") {
                    Column {
                        NoirSectionHeader(
                            title = "Top 10 in India",
                            actionText = if (feed.top10India.isNotEmpty()) "View All" else null,
                            onActionClick = {
                                viewModel.openSectionViewAll(
                                    title = "Top 10 in India",
                                    initialItems = feed.top10India
                                )
                            }
                        )
                        if (feed.isLoading && feed.top10India.isEmpty()) {
                            SkeletonPosterRow()
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(
                                    items = feed.top10India.take(10),
                                    key = { idx, item -> "top10_${idx}_${item.id}" }
                                ) { index, item ->
                                    Top10IndiaCard(
                                        rank = index + 1,
                                        item = item,
                                        onClick = { onOpenDetails(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 08. Latest Tamil Movies
            if (feed.isLoading || feed.tamilPicks.isNotEmpty()) {
                item(key = "tamil") {
                    HomeMediaSectionRow(
                        title = "Latest Tamil Movies",
                        keyPrefix = "ta",
                        items = feed.tamilPicks,
                        isLoading = feed.isLoading && feed.tamilPicks.isEmpty(),
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Latest Tamil Movies",
                                initialItems = feed.tamilPicks,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = false,
                                    sortByMovie = "primary_release_date.desc",
                                    originalLanguage = "ta",
                                    releaseDateLte = today,
                                    minVotes = 3
                                )
                            )
                        }
                    )
                }
            }

            // 09. Tamil Dubbed Movies (strictly verified items only)
            if (feed.tamilDubbedMovies.isNotEmpty()) {
                item(key = "tamil_dubbed") {
                    HomeMediaSectionRow(
                        title = "Tamil Dubbed Movies",
                        keyPrefix = "tadub",
                        items = feed.tamilDubbedMovies,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Tamil Dubbed Movies",
                                initialItems = feed.tamilDubbedMovies
                            )
                        }
                    )
                }
            }

            // 10. Trending Web Series
            if (feed.isLoading || feed.trendingSeries.isNotEmpty()) {
                item(key = "series") {
                    HomeMediaSectionRow(
                        title = "Trending Web Series",
                        keyPrefix = "sr",
                        items = feed.trendingSeries,
                        isLoading = feed.isLoading && feed.trendingSeries.isEmpty(),
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Trending Web Series",
                                initialItems = feed.trendingSeries,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = true,
                                    sortByTv = "popularity.desc"
                                )
                            )
                        }
                    )
                }
            }

            // 11. Top IMDb Rated Movies (explicitly falls back to TMDB title if verified IMDb unavailable)
            if (feed.isLoadingOttSections || feed.topImdbMovies.isNotEmpty()) {
                val imdbTitle = if (feed.topImdbMoviesVerified) "Top IMDb Rated Movies" else "Top Rated Movies on TMDB"
                item(key = "top_imdb") {
                    HomeMediaSectionRow(
                        title = imdbTitle,
                        subtitle = if (feed.topImdbMoviesVerified) "Verified IMDb scores" else "TMDB community ratings",
                        keyPrefix = "imdb",
                        items = feed.topImdbMovies,
                        isLoading = feed.isLoadingOttSections && feed.topImdbMovies.isEmpty(),
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = imdbTitle,
                                initialItems = feed.topImdbMovies,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = false,
                                    sortByMovie = "vote_average.desc",
                                    minVotes = 500
                                )
                            )
                        }
                    )
                }
            }

            // 12. Popular on Netflix
            if (feed.popularOnNetflix.isNotEmpty()) {
                item(key = "popular_netflix") {
                    HomeMediaSectionRow(
                        title = "Popular on Netflix",
                        keyPrefix = "nflx",
                        items = feed.popularOnNetflix,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        actionText = if (feed.netflixProvider != null) "Explore" else "View All",
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            val p = feed.netflixProvider
                            if (p != null) onOpenOttProvider(p)
                            else viewModel.openSectionViewAll("Popular on Netflix", feed.popularOnNetflix)
                        }
                    )
                }
            }

            // 13. Popular on Prime Video
            if (feed.popularOnPrime.isNotEmpty()) {
                item(key = "popular_prime") {
                    HomeMediaSectionRow(
                        title = "Popular on Prime Video",
                        keyPrefix = "prime",
                        items = feed.popularOnPrime,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        actionText = if (feed.primeProvider != null) "Explore" else "View All",
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            val p = feed.primeProvider
                            if (p != null) onOpenOttProvider(p)
                            else viewModel.openSectionViewAll("Popular on Prime Video", feed.popularOnPrime)
                        }
                    )
                }
            }

            // 14. Popular on JioHotstar
            if (feed.popularOnJioHotstar.isNotEmpty()) {
                item(key = "popular_hotstar") {
                    HomeMediaSectionRow(
                        title = "Popular on JioHotstar",
                        keyPrefix = "hotstar",
                        items = feed.popularOnJioHotstar,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        actionText = if (feed.jioHotstarProvider != null) "Explore" else "View All",
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            val p = feed.jioHotstarProvider
                            if (p != null) onOpenOttProvider(p)
                            else viewModel.openSectionViewAll("Popular on JioHotstar", feed.popularOnJioHotstar)
                        }
                    )
                }
            }

            // 15. Popular on Sony LIV
            if (feed.popularOnSonyLiv.isNotEmpty()) {
                item(key = "popular_sonyliv") {
                    HomeMediaSectionRow(
                        title = "Popular on Sony LIV",
                        keyPrefix = "sonyliv",
                        items = feed.popularOnSonyLiv,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        actionText = if (feed.sonyLivProvider != null) "Explore" else "View All",
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            val p = feed.sonyLivProvider
                            if (p != null) onOpenOttProvider(p)
                            else viewModel.openSectionViewAll("Popular on Sony LIV", feed.popularOnSonyLiv)
                        }
                    )
                }
            }

            // 16. Latest Malayalam Movies
            if (feed.latestMalayalamMovies.isNotEmpty()) {
                item(key = "latest_malayalam") {
                    HomeMediaSectionRow(
                        title = "Latest Malayalam Movies",
                        keyPrefix = "ml",
                        items = feed.latestMalayalamMovies,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Latest Malayalam Movies",
                                initialItems = feed.latestMalayalamMovies,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = false,
                                    sortByMovie = "primary_release_date.desc",
                                    originalLanguage = "ml",
                                    releaseDateLte = today,
                                    minVotes = 3
                                )
                            )
                        }
                    )
                }
            }

            // 17. Latest Telugu Movies
            if (feed.latestTeluguMovies.isNotEmpty()) {
                item(key = "latest_telugu") {
                    HomeMediaSectionRow(
                        title = "Latest Telugu Movies",
                        keyPrefix = "te",
                        items = feed.latestTeluguMovies,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Latest Telugu Movies",
                                initialItems = feed.latestTeluguMovies,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = false,
                                    sortByMovie = "primary_release_date.desc",
                                    originalLanguage = "te",
                                    releaseDateLte = today,
                                    minVotes = 3
                                )
                            )
                        }
                    )
                }
            }

            // 18. Trending Anime
            if (feed.isLoading || feed.topAnime.isNotEmpty()) {
                item(key = "anime") {
                    Column {
                        NoirSectionHeader(
                            title = "Trending Anime",
                            actionText = "Anime Hub",
                            onActionClick = onOpenAnime
                        )
                        if (feed.isLoading && feed.topAnime.isEmpty()) {
                            SkeletonPosterRow()
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(feed.topAnime, key = { "an_${it.id}" }, contentType = { "poster_card" }) { item ->
                                    NoirPosterCard(
                                        item = item,
                                        width = 136.dp,
                                        inWatchlist = item.id in watchlistIds,
                                        onToggleWatchlist = { viewModel.toggleWatchlist(item) },
                                        onPlay = { onPlayMedia(item) },
                                        onToggleFavorite = { viewModel.toggleFavorite(item) },
                                        onShare = { shareMedia(item) },
                                        onClick = { onOpenDetails(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 19. Korean Dramas
            if (feed.koreanDramas.isNotEmpty()) {
                item(key = "korean_dramas") {
                    HomeMediaSectionRow(
                        title = "Korean Dramas",
                        keyPrefix = "ko",
                        items = feed.koreanDramas,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Korean Dramas",
                                initialItems = feed.koreanDramas,
                                discoverSpec = OttDiscoverSpec(
                                    isTv = true,
                                    sortByTv = "popularity.desc",
                                    originalLanguage = "ko"
                                )
                            )
                        }
                    )
                }
            }

            // 20. Action and Thriller
            if (feed.actionAndThriller.isNotEmpty()) {
                item(key = "action_thriller") {
                    HomeMediaSectionRow(
                        title = "Action and Thriller",
                        keyPrefix = "act",
                        items = feed.actionAndThriller,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Action and Thriller",
                                initialItems = feed.actionAndThriller
                            )
                        }
                    )
                }
            }

            // 21. Recommended for You
            if (feed.recommendedForYou.isNotEmpty()) {
                item(key = "recommended") {
                    HomeMediaSectionRow(
                        title = "Recommended for You",
                        keyPrefix = "rec",
                        items = feed.recommendedForYou,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Recommended for You",
                                initialItems = feed.recommendedForYou
                            )
                        }
                    )
                }
            }

            // 22. Upcoming Movies
            if (feed.upcomingMovies.isNotEmpty()) {
                item(key = "upcoming") {
                    HomeMediaSectionRow(
                        title = "Upcoming Movies",
                        keyPrefix = "upc",
                        items = feed.upcomingMovies,
                        isLoading = false,
                        watchlistIds = watchlistIds,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onViewAll = {
                            viewModel.openSectionViewAll(
                                title = "Upcoming Movies",
                                initialItems = feed.upcomingMovies
                            )
                        }
                    )
                }
            }

            // Watchlist row
            if (watchlist.isNotEmpty()) {
                item(key = "watchlist") {
                    Column {
                        NoirSectionHeader(
                            title = "From Your Watchlist",
                            actionText = "Library",
                            onActionClick = onOpenLibrary
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(watchlist, key = { "wl_${it.id}" }, contentType = { "poster_card" }) { item ->
                                NoirPosterCard(
                                    item = item,
                                    width = 136.dp,
                                    inWatchlist = true,
                                    onToggleWatchlist = { viewModel.toggleWatchlist(item) },
                                    onPlay = { onPlayMedia(item) },
                                    onToggleFavorite = { viewModel.toggleFavorite(item) },
                                    onShare = { shareMedia(item) },
                                    onClick = { onOpenDetails(item) }
                                )
                            }
                        }
                    }
                }
            }

            // Empty fallback when catalogs are all empty
            if (!feed.isLoading &&
                feed.error == null &&
                feed.tamilPicks.isEmpty() &&
                feed.trendingToday.isEmpty() &&
                feed.trendingMovies.isEmpty() &&
                feed.trendingSeries.isEmpty() &&
                feed.topAnime.isEmpty()
            ) {
                item(key = "empty") {
                    Spacer(Modifier.height(8.dp))
                    NoirEmptyState(
                        title = "No Catalog Content Yet",
                        subtitle = "Install or enable a catalog add-on in Extensions to load movies, series, and Tamil collections.",
                        icon = Icons.Default.PlayArrow,
                        actionLabel = "Manage Extensions",
                        onAction = onOpenExtensions
                    )
                }
            }

            if (feed.ottProviders.isNotEmpty()) {
                item(key = "home_attribution") {
                    Text(
                        text = "Streaming provider availability ($watchRegion) via TMDB & JustWatch.",
                        fontSize = 11.sp,
                        color = NoirColors.TextTertiary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }

        // 01. Transparent Overlay Header transitioning to dark surface on scroll
        HomeOverlayHeader(
            isScrolled = isHeaderScrolled,
            profileInitials = activeProfile?.avatarInitials ?: "N",
            profileColorHex = activeProfile?.avatarColorHex ?: "#FF334B",
            profilePhotoUrl = authSnapshot?.photoUrl ?: activeProfile?.avatarUrl,
            hasNotifications = hasNotifications,
            onLogoClick = { coroutineScope.launch { listState.animateScrollToItem(0) } },
            onSearchClick = onOpenExplore,
            onNotificationsClick = { showNotificationsSheet = true },
            onProfileClick = onOpenProfile,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showAllPlatformsSheet) {
        AllOttPlatformsSheet(
            providers = remember(feed.ottProviders) {
                OttCatalogHelper.dedupeAndCleanProviders(feed.ottProviders)
            },
            favoriteIds = settings.favoriteOttProviderIds.toSet(),
            watchRegion = watchRegion,
            accent = accent,
            onSelectProvider = {
                showAllPlatformsSheet = false
                onOpenOttProvider(it)
            },
            onToggleFavorite = { viewModel.toggleFavoriteOttProvider(it) },
            onDismiss = { showAllPlatformsSheet = false }
        )
    }

    if (showNotificationsSheet) {
        HomeNotificationsSheet(
            tmdbMessage = tmdbStatus.message,
            tmdbConnected = tmdbStatus.state == TmdbConnectionState.CONNECTED,
            enabledAddonsCount = extensions.count { it.enabled },
            totalAddonsCount = extensions.size,
            syncState = syncStatus.state,
            syncError = syncStatus.lastError,
            ottError = feed.ottProvidersError,
            accent = accent,
            onRefreshHome = {
                showNotificationsSheet = false
                viewModel.loadHomeFeed()
            },
            onOpenIntegrations = {
                showNotificationsSheet = false
                onOpenIntegrations()
            },
            onOpenExtensions = {
                showNotificationsSheet = false
                onOpenExtensions()
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    if (sectionViewAll.isOpen) {
        SectionViewAllSheet(
            state = sectionViewAll,
            watchlistIds = watchlistIds,
            accent = accent,
            onOpenDetails = {
                viewModel.closeSectionViewAll()
                onOpenDetails(it)
            },
            onToggleWatchlist = { viewModel.toggleWatchlist(it) },
            onLoadMore = { viewModel.loadMoreSectionViewAll() },
            onDismiss = { viewModel.closeSectionViewAll() }
        )
    }

    // Clear All Confirmation Dialog
    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            titleContentColor = Color.White,
            textContentColor = NoirColors.TextSecondary,
            title = { Text("Clear Continue Watching?") },
            text = {
                Text("This clears all saved playback progress in Continue Watching. Your downloads, watchlist, favorites, addons, and preferences will not be deleted.")
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel", color = NoirColors.TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        selectionMode = false
                        selectedKeys = emptySet()
                        viewModel.clearAllContinueWatching()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) {
                    Text("Clear All")
                }
            }
        )
    }

    // Long-Press Material 3 Action Sheet
    longPressedItem?.let { prog ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val item = toMediaItem(prog)
        val frac = (prog.percentage / 100.0).toFloat().coerceIn(0f, 1f)
        ModalBottomSheet(
            onDismissRequest = { longPressedItem = null },
            sheetState = sheetState,
            containerColor = NoirColors.SurfaceSecondary,
            contentColor = Color.White,
            scrimColor = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NoirColors.Elevated)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(10.dp))
                    ) {
                        AsyncImage(
                            model = prog.posterUrl ?: prog.backdropUrl,
                            contentDescription = prog.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(prog.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (prog.season != null && prog.episode != null) {
                            Text(
                                text = "Season ${prog.season} · Episode ${prog.episode}${prog.episodeTitle?.let { " · $it" }.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val remainingLabel = if (prog.durationMs > 0L) {
                            "${TimeFormatters.formatDurationMs(prog.remainingMs)} remaining"
                        } else ""
                        Text(
                            text = listOf("${prog.percentage.toInt()}% watched", remainingLabel).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextTertiary
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .background(accent)
                            )
                        }
                    }
                }

                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

                ContinueActionRow(Icons.Default.PlayArrow, "Resume Playback", Color.White) {
                    longPressedItem = null
                    viewModel.openStreamSheet(item, prog.episodeId, prog.season, prog.episode)
                }
                ContinueActionRow(Icons.Default.Replay, "Start from Beginning", Color.White) {
                    longPressedItem = null
                    viewModel.openStreamSheet(item, prog.episodeId, prog.season, prog.episode, startFromBeginning = true)
                }
                ContinueActionRow(Icons.Default.Info, "View Details", Color.White) {
                    longPressedItem = null
                    onOpenDetails(item)
                }
                ContinueActionRow(Icons.Default.CheckCircleOutline, "Mark as Watched", Color.White) {
                    longPressedItem = null
                    viewModel.markWatchProgressCompleted(prog)
                }
                ContinueActionRow(Icons.Default.DeleteOutline, "Remove from Continue Watching", Color(0xFFF87171)) {
                    longPressedItem = null
                    viewModel.removeFromContinueWatching(prog.mediaId, prog.season, prog.episode)
                }
            }
        }
    }
}

@Composable
private fun ContinueActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = NoirColors.Card,
        border = BorderStroke(0.75.dp, NoirColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, color = tint, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun HomeMediaSectionRow(
    title: String,
    keyPrefix: String,
    items: List<MediaItem>,
    isLoading: Boolean,
    watchlistIds: Set<String>,
    subtitle: String? = null,
    actionText: String = "View All",
    onOpenDetails: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onPlay: ((MediaItem) -> Unit)? = null,
    onToggleFavorite: ((MediaItem) -> Unit)? = null,
    onShare: ((MediaItem) -> Unit)? = null,
    onViewAll: (() -> Unit)? = null
) {
    Column {
        NoirSectionHeader(
            title = title,
            subtitle = subtitle,
            actionText = if (!isLoading && items.isNotEmpty() && onViewAll != null) actionText else null,
            onActionClick = onViewAll
        )
        if (isLoading) {
            SkeletonPosterRow()
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { "${keyPrefix}_${it.id}" }, contentType = { "poster_card" }) { item ->
                    NoirPosterCard(
                        item = item,
                        width = 136.dp,
                        inWatchlist = item.id in watchlistIds,
                        onToggleWatchlist = { onToggleWatchlist(item) },
                        onPlay = onPlay?.let { cb -> { cb(item) } },
                        onToggleFavorite = onToggleFavorite?.let { cb -> { cb(item) } },
                        onShare = onShare?.let { cb -> { cb(item) } },
                        onClick = { onOpenDetails(item) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllOttPlatformsSheet(
    providers: List<OttProviderInfo>,
    favoriteIds: Set<Int>,
    watchRegion: String,
    accent: Color,
    onSelectProvider: (OttProviderInfo) -> Unit,
    onToggleFavorite: (OttProviderInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var search by remember { mutableStateOf("") }
    val filtered = remember(providers, search) {
        val clean = search.trim()
        if (clean.isEmpty()) providers
        else providers.filter { it.providerName.contains(clean, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 680.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("OTT Platforms ($watchRegion)", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(
                        text = "${providers.size} platforms • Tap to explore, hold to pin favourite",
                        fontSize = 11.5.sp,
                        color = NoirColors.TextSecondary
                    )
                }
                NoirGlassIconButton(
                    icon = Icons.Outlined.Clear,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp
                )
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter OTT platforms...", fontSize = 13.sp) },
                singleLine = true,
                shape = CircleShape,
                colors = noirTextFieldColors(accent),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                gridItems(filtered, key = { "all_ott_${it.providerId}" }) { provider ->
                    val isFav = provider.providerId in favoriteIds
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        OttPlatformLogoCard(
                            provider = provider,
                            isFavorite = isFav,
                            onClick = { onSelectProvider(provider) },
                            onLongClick = { onToggleFavorite(provider) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeNotificationsSheet(
    tmdbMessage: String,
    tmdbConnected: Boolean,
    enabledAddonsCount: Int,
    totalAddonsCount: Int,
    syncState: String,
    syncError: String?,
    ottError: String?,
    accent: Color,
    onRefreshHome: () -> Unit,
    onOpenIntegrations: () -> Unit,
    onOpenExtensions: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Notifications, contentDescription = null, tint = Color.White)
                    Text("Activity & Service Status", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                NoirGlassIconButton(
                    icon = Icons.Outlined.Clear,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp
                )
            }
            HorizontalDivider(color = NoirColors.Divider, thickness = 0.5.dp)

            NotificationStatusCard(
                icon = Icons.Outlined.Key,
                title = "TMDB & OTT Providers",
                subtitle = ottError ?: tmdbMessage,
                badge = if (tmdbConnected && ottError == null) "Connected" else "Setup / Check",
                accent = if (tmdbConnected && ottError == null) Color(0xFF22C55E) else accent,
                onClick = onOpenIntegrations
            )

            NotificationStatusCard(
                icon = Icons.Default.Extension,
                title = "Streaming Add-ons",
                subtitle = "$enabledAddonsCount of $totalAddonsCount sources active",
                badge = "Manage",
                accent = accent,
                onClick = onOpenExtensions
            )

            NotificationStatusCard(
                icon = Icons.Outlined.CloudSync,
                title = "Cloud Sync",
                subtitle = syncError ?: "Status: $syncState",
                badge = syncState.replaceFirstChar { it.uppercase() },
                accent = accent,
                onClick = onRefreshHome
            )

            OutlinedButton(
                onClick = onRefreshHome,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, NoirColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Refresh Home Catalog", color = Color.White)
            }
        }
    }
}

@Composable
private fun NotificationStatusCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = NoirColors.Card,
        border = BorderStroke(0.75.dp, NoirColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(subtitle, fontSize = 12.sp, color = NoirColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = badge,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}
