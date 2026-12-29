package com.company.noir.presentation.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.WatchProgress
import com.company.noir.presentation.components.CinematicHeroCarousel
import com.company.noir.presentation.components.ContinueWatchingCard
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.NoirWordmarkHeader
import com.company.noir.presentation.components.SkeletonHeroCard
import com.company.noir.presentation.components.SkeletonPosterRow
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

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
    onOpenLibrary: () -> Unit
) {
    val feed by viewModel.homeFeed.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val watchlistIds = remember(watchlist) { watchlist.map { it.id }.toSet() }
    val accent = LocalNoirAccent.current

    var showHeaderMenu by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var longPressedItem by remember { mutableStateOf<WatchProgress?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }

    fun toMediaItem(prog: WatchProgress): MediaItem = MediaItem(
        id = prog.mediaId,
        title = prog.title,
        type = prog.type,
        posterUrl = prog.posterUrl,
        backdropUrl = prog.backdropUrl,
        seasonNumber = prog.season,
        episodeNumber = prog.episode
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirWordmarkHeader(
            onExtensionsClick = onOpenExtensions,
            onRefreshClick = { viewModel.loadHomeFeed() },
            onSearchClick = onOpenExplore,
            isRefreshing = feed.isLoading,
            extensionsIcon = Icons.Default.Extension,
            searchIcon = Icons.Default.Search
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Hero Carousel
            item(key = "hero") {
                if (feed.isLoading && feed.heroItems.isEmpty()) {
                    SkeletonHeroCard()
                } else if (feed.heroItems.isNotEmpty()) {
                    CinematicHeroCarousel(
                        items = feed.heroItems,
                        watchlistIds = watchlistIds,
                        onPlay = onPlayMedia,
                        onDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) }
                    )
                }
            }

            // Error Banner
            feed.error?.let { err ->
                item(key = "error") {
                    NoirErrorBanner(message = err, onRetry = { viewModel.loadHomeFeed() })
                }
            }

            // Continue Watching (hidden automatically when empty)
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
                                        IconButton(
                                            onClick = { showHeaderMenu = true },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "Continue Watching options",
                                                tint = NoirColors.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showHeaderMenu,
                                            onDismissRequest = { showHeaderMenu = false },
                                            modifier = Modifier.background(NoirColors.Elevated)
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("View All", color = Color.White) },
                                                onClick = { showHeaderMenu = false; onOpenLibrary() }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Manage History", color = Color.White) },
                                                onClick = { showHeaderMenu = false; onOpenLibrary() }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Select Multiple", color = Color.White) },
                                                onClick = {
                                                    showHeaderMenu = false
                                                    selectionMode = true
                                                    selectedKeys = emptySet()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Clear All", color = Color(0xFFF87171)) },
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
                            items(continueWatching, key = { it.uniqueKey }) { prog ->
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

            // Tamil Picks
            if (feed.isLoading || feed.tamilPicks.isNotEmpty()) {
                item(key = "tamil") {
                    Column {
                        NoirSectionHeader(
                            title = "Tamil Picks",
                            actionText = "Explore",
                            onActionClick = onOpenExplore
                        )
                        if (feed.isLoading && feed.tamilPicks.isEmpty()) {
                            SkeletonPosterRow()
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(feed.tamilPicks, key = { "ta_${it.id}" }) { item ->
                                    NoirPosterCard(item = item, width = 142.dp, onClick = { onOpenDetails(item) })
                                }
                            }
                        }
                    }
                }
            }

            // Trending Movies
            if (feed.isLoading || feed.trendingMovies.isNotEmpty()) {
                item(key = "movies") {
                    Column {
                        NoirSectionHeader(
                            title = "Trending Movies",
                            actionText = "Explore",
                            onActionClick = onOpenExplore
                        )
                        if (feed.isLoading && feed.trendingMovies.isEmpty()) {
                            SkeletonPosterRow()
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(feed.trendingMovies, key = { "mv_${it.id}" }) { item ->
                                    NoirPosterCard(item = item, width = 142.dp, onClick = { onOpenDetails(item) })
                                }
                            }
                        }
                    }
                }
            }

            // Trending Series
            if (feed.isLoading || feed.trendingSeries.isNotEmpty()) {
                item(key = "series") {
                    Column {
                        NoirSectionHeader(
                            title = "Trending Series",
                            actionText = "Explore",
                            onActionClick = onOpenExplore
                        )
                        if (feed.isLoading && feed.trendingSeries.isEmpty()) {
                            SkeletonPosterRow()
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(feed.trendingSeries, key = { "sr_${it.id}" }) { item ->
                                    NoirPosterCard(item = item, width = 142.dp, onClick = { onOpenDetails(item) })
                                }
                            }
                        }
                    }
                }
            }

            // Top Anime
            if (feed.isLoading || feed.topAnime.isNotEmpty()) {
                item(key = "anime") {
                    Column {
                        NoirSectionHeader(
                            title = "Top Anime",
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
                                items(feed.topAnime, key = { "an_${it.id}" }) { item ->
                                    NoirPosterCard(item = item, width = 142.dp, onClick = { onOpenDetails(item) })
                                }
                            }
                        }
                    }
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
                            items(watchlist, key = { "wl_${it.id}" }) { item ->
                                NoirPosterCard(item = item, width = 142.dp, onClick = { onOpenDetails(item) })
                            }
                        }
                    }
                }
            }

            // Empty fallback when catalogs are all empty
            if (!feed.isLoading &&
                feed.error == null &&
                feed.tamilPicks.isEmpty() &&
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
        }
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
            contentColor = Color.White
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
