package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.CinematicHeroCarousel
import com.company.noir.presentation.components.ContinueWatchingCard
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.NoirWordmarkHeader
import com.company.noir.presentation.components.SkeletonHeroCard
import com.company.noir.presentation.components.SkeletonPosterRow
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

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

            // Continue Watching
            if (continueWatching.isNotEmpty()) {
                item(key = "continue") {
                    Column {
                        NoirSectionHeader(
                            title = "Continue Watching",
                            actionText = "Library",
                            onActionClick = onOpenLibrary
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(continueWatching, key = { it.mediaId }) { prog ->
                                ContinueWatchingCard(
                                    progress = prog,
                                    onResume = {
                                        onPlayMedia(
                                            MediaItem(
                                                id = prog.mediaId,
                                                title = prog.title,
                                                type = prog.type,
                                                posterUrl = prog.posterUrl,
                                                backdropUrl = prog.backdropUrl
                                            )
                                        )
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
}
