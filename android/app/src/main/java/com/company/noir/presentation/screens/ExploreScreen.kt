package com.company.noir.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit,
    onOpenAnime: () -> Unit,
    scrollToTopTrigger: Int = 0
) {
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val feed by viewModel.homeFeed.collectAsState()
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val gridState = rememberLazyGridState()

    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("All") }
    var filtersOpen by remember { mutableStateOf(false) }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            gridState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@LaunchedEffect
        delay(320)
        viewModel.search(trimmed)
    }

    val baseItems = remember(query, searchResults, feed) {
        if (query.isNotBlank() && searchResults.isNotEmpty()) {
            searchResults
        } else {
            (feed.tamilPicks + feed.trendingMovies + feed.trendingSeries + feed.topAnime).distinctBy { it.id }
        }
    }
    val displayed = remember(baseItems, selectedFilter) {
        baseItems.filter { item ->
            when (selectedFilter) {
                "Tamil" -> item.isTamilNative || item.isTamilDubbed
                "Movies" -> item.type == MediaType.MOVIE
                "Series" -> item.type == MediaType.SERIES
                "Anime" -> item.type == MediaType.ANIME
                else -> true
            }
        }
    }

    val quickCategories = remember {
        listOf("Tamil", "Action", "Anime", "Sci-Fi", "Thriller", "Horror", "Comedy")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        // Sticky header matching web app
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.92f))
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.displaySmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = onOpenAnime,
                    shape = CircleShape,
                    color = NoirColors.GlassBackground,
                    border = BorderStroke(0.75.dp, NoirColors.GlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Anime Hub",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.isBlank()) viewModel.search("")
                    },
                    placeholder = {
                        Text(
                            text = "Search movies, series, anime...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 14.sp,
                            color = NoirColors.TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = NoirColors.TextSecondary, modifier = Modifier.size(19.dp))
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; viewModel.search("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = NoirColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.search(query.trim()) }),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = { filtersOpen = !filtersOpen },
                    shape = CircleShape,
                    color = if (filtersOpen || selectedFilter != "All") Color.White else NoirColors.GlassBackground,
                    border = BorderStroke(
                        0.75.dp,
                        if (filtersOpen || selectedFilter != "All") Color.White else NoirColors.GlassBorder
                    ),
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Filters",
                            tint = if (filtersOpen || selectedFilter != "All") Color.Black else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = filtersOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NoirColors.SurfaceSecondary)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "TYPE & LANGUAGE",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirColors.TextTertiary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("All", "Tamil", "Movies", "Series", "Anime").forEach { f ->
                            NoirFilterChip(
                                label = f,
                                selected = selectedFilter == f,
                                onClick = { selectedFilter = f }
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

        // Category quick strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickCategories.forEach { cat ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NoirColors.Surface)
                        .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
                        .clickable {
                            if (cat == "Anime") {
                                onOpenAnime()
                            } else {
                                query = cat
                                viewModel.search(cat)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = cat,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE4E4E7),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Recent searches
        if (query.isBlank() && searchHistory.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = NoirColors.TextTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "RECENT SEARCHES",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirColors.TextTertiary
                        )
                    }
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.clearSearchHistory() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    searchHistory.take(8).forEach { past ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(NoirColors.Surface)
                                .border(0.75.dp, NoirColors.Divider, CircleShape)
                                .clickable { query = past; viewModel.search(past) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = past,
                                fontSize = 12.sp,
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        when {
            isSearching -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Searching Seetiyo, Cinemeta & AniList...",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            displayed.isEmpty() -> {
                NoirEmptyState(
                    title = if (query.isNotBlank()) "No matching titles" else "Discover Something New",
                    subtitle = if (query.isNotBlank()) {
                        "Try another spelling or relax your active filters."
                    } else {
                        "Search across movies, web series, and anime."
                    },
                    icon = Icons.Default.Search
                )
            }
            else -> {
                Text(
                    text = if (query.isNotBlank()) {
                        "${displayed.size} RESULTS FOR \"${query.trim().uppercase()}\""
                    } else {
                        "BROWSE CATALOG (${displayed.size})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(displayed, key = { it.id }, contentType = { "poster_card" }) { item ->
                        NoirPosterCard(
                            item = item,
                            width = null,
                            onClick = { onOpenDetails(item) }
                        )
                    }
                }
            }
        }
    }
}
