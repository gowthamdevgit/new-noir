package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit,
    scrollToTopTrigger: Int = 0
) {
    val watchlist by viewModel.watchlist.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.watchHistory.collectAsState()
    val accent = LocalNoirAccent.current
    var tab by remember { mutableStateOf("Watchlist") }
    val watchlistGridState = rememberLazyGridState()
    val favoritesGridState = rememberLazyGridState()
    val historyListState = rememberLazyListState()

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            when (tab) {
                "Watchlist" -> watchlistGridState.animateScrollToItem(0)
                "Favorites" -> favoritesGridState.animateScrollToItem(0)
                "History" -> historyListState.animateScrollToItem(0)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.92f))
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                softWrap = false
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NoirFilterChip(
                    label = "Watchlist",
                    selected = tab == "Watchlist",
                    leadingIcon = Icons.Default.Bookmark,
                    count = watchlist.size,
                    onClick = { tab = "Watchlist" }
                )
                NoirFilterChip(
                    label = "Favorites",
                    selected = tab == "Favorites",
                    leadingIcon = Icons.Default.Favorite,
                    count = favorites.size,
                    onClick = { tab = "Favorites" }
                )
                NoirFilterChip(
                    label = "History",
                    selected = tab == "History",
                    leadingIcon = Icons.Default.History,
                    count = history.size,
                    onClick = { tab = "History" }
                )
            }
        }

        HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

        when (tab) {
            "Watchlist" -> {
                if (watchlist.isEmpty()) {
                    NoirEmptyState(
                        title = "Watchlist is empty",
                        subtitle = "Tap the bookmark icon on any movie, series, or anime to save it for later.",
                        icon = Icons.Default.Bookmark
                    )
                } else {
                    LazyVerticalGrid(
                        state = watchlistGridState,
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(watchlist, key = { it.id }, contentType = { "poster_card" }) { item ->
                            NoirPosterCard(item = item, width = null, onClick = { onOpenDetails(item) })
                        }
                    }
                }
            }
            "Favorites" -> {
                if (favorites.isEmpty()) {
                    NoirEmptyState(
                        title = "No favorites yet",
                        subtitle = "Mark your favorite titles from any details page.",
                        icon = Icons.Default.Favorite
                    )
                } else {
                    LazyVerticalGrid(
                        state = favoritesGridState,
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(favorites, key = { it.id }, contentType = { "poster_card" }) { item ->
                            NoirPosterCard(item = item, width = null, onClick = { onOpenDetails(item) })
                        }
                    }
                }
            }
            "History" -> {
                if (history.isEmpty()) {
                    NoirEmptyState(
                        title = "No watch history",
                        subtitle = "Your recently watched titles and resume timestamps will appear here.",
                        icon = Icons.Default.History
                    )
                } else {
                    LazyColumn(
                        state = historyListState,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(history, key = { it.uniqueKey }, contentType = { "history_row" }) { prog ->
                            val frac = (prog.percentage / 100.0).toFloat().coerceIn(0f, 1f)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NoirColors.Card)
                                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                                    .clickable {
                                        onOpenDetails(
                                            MediaItem(
                                                id = prog.mediaId,
                                                title = prog.title,
                                                type = prog.type,
                                                posterUrl = prog.posterUrl,
                                                backdropUrl = prog.backdropUrl
                                            )
                                        )
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 68.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(NoirColors.Elevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!prog.posterUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = prog.posterUrl,
                                            contentDescription = prog.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.Movie, contentDescription = null, tint = NoirColors.TextTertiary)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = prog.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${prog.percentage.toInt()}% · ${TimeFormatters.formatRelativeTime(prog.lastWatchedEpochMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirColors.TextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.1f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                                .fillMaxHeight()
                                                .background(accent)
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.removeFromContinueWatching(prog.mediaId, prog.season, prog.episode) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove",
                                        tint = NoirColors.TextTertiary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
