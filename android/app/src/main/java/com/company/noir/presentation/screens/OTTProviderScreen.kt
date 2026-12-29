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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.OttNavigationTab
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.OttContentTypeFilter
import com.company.noir.data.model.OttFilterState
import com.company.noir.data.model.OttMonetizationType
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.OttSortBy
import com.company.noir.data.model.OttYearPreset
import com.company.noir.data.model.TmdbGenreInfo
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.SkeletonPosterRow
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.theme.parseHexColor
import com.company.noir.presentation.viewmodel.MainViewModel
import com.company.noir.presentation.viewmodel.SectionViewAllState
import java.time.LocalDate

private val OTT_LANGUAGE_OPTIONS = listOf(
    "ta" to "Tamil",
    "te" to "Telugu",
    "ml" to "Malayalam",
    "hi" to "Hindi",
    "kn" to "Kannada",
    "en" to "English",
    "ja" to "Japanese",
    "ko" to "Korean"
)

private val OTT_MIN_RATINGS = listOf(
    null to "Any",
    9.0f to "9.0+",
    8.5f to "8.5+",
    8.0f to "8.0+",
    7.5f to "7.5+",
    7.0f to "7.0+",
    6.0f to "6.0+"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OTTProviderScreen(
    providerId: Int,
    providerName: String,
    providerLogo: String?,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetails: (MediaItem) -> Unit
) {
    val state by viewModel.ottProviderState.collectAsState()
    LaunchedEffect(providerId) {
        val current = state.provider
        if (current == null || current.providerId != providerId) {
            viewModel.openOttProvider(
                OttProviderInfo(
                    providerId = providerId,
                    providerName = providerName,
                    logoUrl = providerLogo
                )
            )
        }
    }
    OTTProviderScreen(
        viewModel = viewModel,
        onBack = onBack,
        onOpenDetails = onOpenDetails
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OTTProviderScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetails: (MediaItem) -> Unit
) {
    val state by viewModel.ottProviderState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val sectionViewAll by viewModel.sectionViewAll.collectAsState()

    val provider = state.provider
    val fallbackAccent = LocalNoirAccent.current
    val providerAccent = remember(provider?.accentHex, fallbackAccent) {
        provider?.accentHex?.let { parseHexColor(it, fallbackAccent) } ?: fallbackAccent
    }
    val watchlistIds = remember(watchlist) { watchlist.map { it.id }.toSet() }
    val isFavorite = provider != null && provider.providerId in settings.favoriteOttProviderIds
    val watchRegion = settings.preferredWatchRegion.ifBlank { "IN" }

    var searchExpanded by remember(provider?.providerId) { mutableStateOf(false) }
    var filterSheetOpen by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    val activeFilterCount = remember(state.filterState, state.isFilterActive) {
        computeActiveOttFilterCount(state.filterState)
    }

    val visibleCategories = remember(state.categories, state.selectedTab) {
        if (state.selectedTab == OttNavigationTab.ALL) {
            state.categories
        } else {
            state.categories.filter { state.selectedTab in it.categoryTabs }
        }
    }

    val listState = rememberLazyListState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        // Subtle cinematic backdrop artwork fading smoothly into AMOLED black
        if (!state.heroBackdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = state.heroBackdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .alpha(0.32f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            providerAccent.copy(alpha = 0.24f),
                            NoirColors.Background.copy(alpha = 0.68f),
                            NoirColors.Background
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Platform Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                if (!provider?.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = provider?.logoUrl,
                        contentDescription = provider?.providerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(providerAccent.copy(alpha = 0.22f))
                            .border(0.75.dp, providerAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = provider?.providerName?.take(2)?.uppercase() ?: "OT",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = provider?.providerName ?: "OTT Platform",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Available in $watchRegion",
                        fontSize = 11.5.sp,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded && state.searchQuery.isNotBlank()) {
                            viewModel.searchInsideOttProvider("")
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Outlined.Clear else Icons.Outlined.Search,
                        contentDescription = "Search platform",
                        tint = if (searchExpanded) providerAccent else Color.White
                    )
                }

                Surface(
                    onClick = { filterSheetOpen = true },
                    shape = CircleShape,
                    color = if (state.isFilterActive || activeFilterCount > 0) {
                        providerAccent.copy(alpha = 0.22f)
                    } else {
                        NoirColors.Card.copy(alpha = 0.85f)
                    },
                    border = BorderStroke(
                        0.75.dp,
                        if (state.isFilterActive || activeFilterCount > 0) providerAccent else NoirColors.Border
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Filter titles",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        if (state.isFilterActive && activeFilterCount > 0) {
                            Text(
                                text = activeFilterCount.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                if (provider != null) {
                    IconButton(onClick = { viewModel.toggleFavoriteOttProvider(provider) }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove favourite platform" else "Favourite platform",
                            tint = if (isFavorite) providerAccent else Color.White
                        )
                    }
                }
            }

            // Collapsible in-platform search bar
            AnimatedVisibility(
                visible = searchExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = { viewModel.searchInsideOttProvider(it) },
                    placeholder = {
                        Text(
                            text = "Search titles on ${provider?.providerName ?: "platform"}...",
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    colors = noirTextFieldColors(providerAccent),
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.searchInsideOttProvider("") }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Platform Navigation Tabs (shown when neither actively searching nor viewing custom filtered grid)
            if (state.searchQuery.isBlank() && !state.isFilterActive && state.availableTabs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.availableTabs.forEach { tab ->
                        val selected = state.selectedTab == tab
                        Surface(
                            onClick = { viewModel.selectOttTab(tab) },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) providerAccent else NoirColors.Card.copy(alpha = 0.85f),
                            border = BorderStroke(
                                0.75.dp,
                                if (selected) providerAccent else NoirColors.Border
                            )
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Active Filter Banner
            if (state.searchQuery.isBlank() && state.isFilterActive) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = NoirColors.Card,
                    border = BorderStroke(0.75.dp, providerAccent.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Filtered Catalog (${state.filteredItems.size} loaded)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = buildFilterSummaryText(state.filterState),
                                fontSize = 11.sp,
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { filterSheetOpen = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Edit", fontSize = 12.sp, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { viewModel.resetOttFilter() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Reset", fontSize = 12.sp, color = providerAccent)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

            // Main Content Area
            when {
                state.searchQuery.isNotBlank() -> {
                    OttProviderSearchResultsBody(
                        providerName = provider?.providerName ?: "platform",
                        isSearching = state.isSearching,
                        results = state.searchResults,
                        watchlistIds = watchlistIds,
                        accent = providerAccent,
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) }
                    )
                }

                state.isFilterActive -> {
                    OttFilteredGridBody(
                        items = state.filteredItems,
                        isLoading = state.isLoadingFiltered,
                        isLoadingMore = state.isLoadingMoreFiltered,
                        canLoadMore = state.canLoadMoreFiltered,
                        watchlistIds = watchlistIds,
                        accent = providerAccent,
                        watchRegion = watchRegion,
                        onLoadMore = { viewModel.loadMoreOttFiltered() },
                        onResetFilters = { viewModel.resetOttFilter() },
                        onOpenDetails = onOpenDetails,
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) }
                    )
                }

                state.isLoading && state.categories.isEmpty() -> {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 0.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(4) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .width(180.dp)
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(NoirColors.SkeletonBase)
                                )
                                SkeletonPosterRow()
                            }
                        }
                    }
                }

                state.error != null && visibleCategories.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NoirEmptyState(
                                title = "Could not load catalog",
                                subtitle = state.error ?: "Unable to fetch titles for this platform.",
                                icon = Icons.Outlined.Movie
                            )
                            if (provider != null) {
                                Button(
                                    onClick = { viewModel.openOttProvider(provider) },
                                    colors = ButtonDefaults.buttonColors(containerColor = providerAccent),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry", color = Color.White)
                                }
                            }
                        }
                    }
                }

                visibleCategories.isEmpty() -> {
                    NoirEmptyState(
                        title = "No titles in ${state.selectedTab.label}",
                        subtitle = "Try another tab or open Filters to explore more categories.",
                        icon = Icons.Outlined.FilterList
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        items(
                            items = visibleCategories,
                            key = { "cat:${it.id}" }
                        ) { section ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                val subtitle = when {
                                    section.isImdbSection && section.isVerifiedImdb -> "Verified IMDb Ratings"
                                    section.isImdbSection && !section.isVerifiedImdb -> "Sorted by TMDB Score"
                                    else -> null
                                }
                                NoirSectionHeader(
                                    title = section.title,
                                    subtitle = subtitle,
                                    actionText = if (section.items.size > 4 || section.discoverSpec != null) "View All" else null,
                                    onActionClick = {
                                        viewModel.openSectionViewAll(
                                            title = section.title,
                                            initialItems = section.items,
                                            discoverSpec = section.discoverSpec,
                                            provider = provider
                                        )
                                    }
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = section.items,
                                        key = { "${section.id}:${it.id}" }
                                    ) { media ->
                                        NoirPosterCard(
                                            item = media,
                                            onClick = { onOpenDetails(media) },
                                            width = 136.dp,
                                            inWatchlist = media.id in watchlistIds,
                                            onToggleWatchlist = { viewModel.toggleWatchlist(media) }
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "tmdb_justwatch_attribution") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = NoirColors.SurfaceSecondary,
                                border = BorderStroke(0.5.dp, NoirColors.BorderSubtle)
                            ) {
                                Text(
                                    text = "Watch availability for $watchRegion is sourced dynamically from TMDB & JustWatch. Ratings show IMDb scores when verified or TMDB community scores otherwise.",
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = NoirColors.TextTertiary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (filterSheetOpen) {
        OttAdvancedFilterSheet(
            initialFilter = state.filterState,
            movieGenres = state.movieGenres,
            tvGenres = state.tvGenres,
            accent = providerAccent,
            onDismiss = { filterSheetOpen = false },
            onReset = {
                filterSheetOpen = false
                viewModel.resetOttFilter()
            },
            onApply = { updated ->
                filterSheetOpen = false
                viewModel.applyOttFilter(updated)
            }
        )
    }

    if (sectionViewAll.isOpen) {
        SectionViewAllSheet(
            state = sectionViewAll,
            watchlistIds = watchlistIds,
            accent = providerAccent,
            onOpenDetails = {
                viewModel.closeSectionViewAll()
                onOpenDetails(it)
            },
            onToggleWatchlist = { viewModel.toggleWatchlist(it) },
            onLoadMore = { viewModel.loadMoreSectionViewAll() },
            onDismiss = { viewModel.closeSectionViewAll() }
        )
    }
}

@Composable
private fun OttProviderSearchResultsBody(
    providerName: String,
    isSearching: Boolean,
    results: List<MediaItem>,
    watchlistIds: Set<String>,
    accent: Color,
    onOpenDetails: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit
) {
    when {
        isSearching -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accent)
            }
        }

        results.isEmpty() -> {
            NoirEmptyState(
                title = "No matching titles on $providerName",
                subtitle = "Try another keyword or clear search to browse categories.",
                icon = Icons.Outlined.Search
            )
        }

        else -> {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 122.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                items(results, key = { "search:${it.id}" }) { item ->
                    NoirPosterCard(
                        item = item,
                        onClick = { onOpenDetails(item) },
                        width = 132.dp,
                        inWatchlist = item.id in watchlistIds,
                        onToggleWatchlist = { onToggleWatchlist(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OttFilteredGridBody(
    items: List<MediaItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    canLoadMore: Boolean,
    watchlistIds: Set<String>,
    accent: Color,
    watchRegion: String,
    onLoadMore: () -> Unit,
    onResetFilters: () -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit
) {
    val gridState = rememberLazyGridState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, canLoadMore, isLoadingMore) {
        if (shouldLoadMore && canLoadMore && !isLoadingMore) {
            onLoadMore()
        }
    }

    when {
        isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accent)
            }
        }

        items.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    NoirEmptyState(
                        title = "No titles match these filters",
                        subtitle = "No titles in $watchRegion matched your active language, rating, year, or genre constraints.",
                        icon = Icons.Outlined.Tune
                    )
                    Button(
                        onClick = onResetFilters,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Reset Filters", color = Color.White)
                    }
                }
            }
        }

        else -> {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 122.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                items(items, key = { "filtered:${it.id}" }) { item ->
                    NoirPosterCard(
                        item = item,
                        onClick = { onOpenDetails(item) },
                        width = 132.dp,
                        inWatchlist = item.id in watchlistIds,
                        onToggleWatchlist = { onToggleWatchlist(item) }
                    )
                }

                if (isLoadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OttAdvancedFilterSheet(
    initialFilter: OttFilterState,
    movieGenres: List<TmdbGenreInfo>,
    tvGenres: List<TmdbGenreInfo>,
    accent: Color,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onApply: (OttFilterState) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    var customFromText by remember(initialFilter) { mutableStateOf(initialFilter.customYearFrom?.toString().orEmpty()) }
    var customToText by remember(initialFilter) { mutableStateOf(initialFilter.customYearTo?.toString().orEmpty()) }

    val availableGenres = remember(movieGenres, tvGenres) {
        (movieGenres + tvGenres)
            .distinctBy { it.name.lowercase() }
            .sortedBy { it.name }
    }
    val currentYear = remember { LocalDate.now().year }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter & Sort OTT Catalog",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "Close",
                    fontSize = 13.sp,
                    color = NoirColors.TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Content Type
                FilterGroupSection("CONTENT TYPE") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OttContentTypeFilter.entries.forEach { type ->
                            NoirFilterChip(
                                label = contentTypeLabel(type),
                                selected = draft.contentType == type,
                                onClick = { draft = draft.copy(contentType = type) }
                            )
                        }
                    }
                }

                // Languages
                FilterGroupSection("LANGUAGE") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NoirFilterChip(
                            label = "Any",
                            selected = draft.languages.isEmpty(),
                            onClick = { draft = draft.copy(languages = emptySet()) }
                        )
                        OTT_LANGUAGE_OPTIONS.forEach { (code, name) ->
                            val selected = code in draft.languages
                            NoirFilterChip(
                                label = name,
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.languages - code else draft.languages + code
                                    draft = draft.copy(languages = next)
                                }
                            )
                        }
                    }
                }

                // Release Year
                FilterGroupSection("RELEASE YEAR") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OttYearPreset.entries.forEach { preset ->
                            NoirFilterChip(
                                label = yearPresetLabel(preset, currentYear),
                                selected = draft.yearPreset == preset,
                                onClick = { draft = draft.copy(yearPreset = preset) }
                            )
                        }
                    }
                    if (draft.yearPreset == OttYearPreset.CUSTOM) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customFromText,
                                onValueChange = { raw ->
                                    val clean = raw.filter { it.isDigit() }.take(4)
                                    customFromText = clean
                                    draft = draft.copy(customYearFrom = clean.toIntOrNull())
                                },
                                label = { Text("From Year", fontSize = 12.sp) },
                                placeholder = { Text("2018") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = noirTextFieldColors(accent),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customToText,
                                onValueChange = { raw ->
                                    val clean = raw.filter { it.isDigit() }.take(4)
                                    customToText = clean
                                    draft = draft.copy(customYearTo = clean.toIntOrNull())
                                },
                                label = { Text("To Year", fontSize = 12.sp) },
                                placeholder = { Text(currentYear.toString()) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = noirTextFieldColors(accent),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Minimum Rating
                FilterGroupSection("MINIMUM RATING") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OTT_MIN_RATINGS.forEach { (value, label) ->
                            NoirFilterChip(
                                label = label,
                                selected = draft.minRating == value,
                                onClick = { draft = draft.copy(minRating = value) }
                            )
                        }
                    }
                }

                // Sort By
                FilterGroupSection("SORT BY") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OttSortBy.entries.forEach { mode ->
                            NoirFilterChip(
                                label = sortByLabel(mode),
                                selected = draft.sortBy == mode,
                                onClick = { draft = draft.copy(sortBy = mode) }
                            )
                        }
                    }
                }

                // Monetization
                FilterGroupSection("ACCESS TYPE") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OttMonetizationType.entries.forEach { mon ->
                            val selected = mon in draft.monetizations
                            NoirFilterChip(
                                label = monetizationLabel(mon),
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.monetizations - mon else draft.monetizations + mon
                                    draft = draft.copy(
                                        monetizations = next.ifEmpty { setOf(OttMonetizationType.FLATRATE) }
                                    )
                                }
                            )
                        }
                    }
                }

                // Genres (dynamic TMDB genres)
                if (availableGenres.isNotEmpty()) {
                    FilterGroupSection("GENRES") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableGenres.forEach { genre ->
                                val selected = genre.id in draft.genreIds
                                NoirFilterChip(
                                    label = genre.name,
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected) draft.genreIds - genre.id else draft.genreIds + genre.id
                                        draft = draft.copy(genreIds = next)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, NoirColors.Border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Reset", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onApply(draft) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .height(48.dp)
                ) {
                    Text("Apply Filters", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun FilterGroupSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = NoirColors.TextTertiary,
            letterSpacing = 0.8.sp
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionViewAllSheet(
    state: SectionViewAllState,
    watchlistIds: Set<String>,
    accent: Color,
    onOpenDetails: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gridState = rememberLazyGridState()
    val shouldLoadMore by remember(state.items.size, state.canLoadMore) {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, state.canLoadMore, state.isLoadingMore) {
        if (shouldLoadMore && state.canLoadMore && !state.isLoadingMore) {
            onLoadMore()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 720.dp)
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
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.canLoadMore) "${state.items.size} titles • Scroll for more" else "${state.items.size} titles",
                        fontSize = 11.5.sp,
                        color = NoirColors.TextSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Clear, contentDescription = "Close", tint = Color.White)
                }
            }
            HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 122.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(state.items, key = { "viewall:${it.id}" }) { item ->
                    NoirPosterCard(
                        item = item,
                        onClick = { onOpenDetails(item) },
                        width = 132.dp,
                        inWatchlist = item.id in watchlistIds,
                        onToggleWatchlist = { onToggleWatchlist(item) }
                    )
                }

                if (state.isLoadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun contentTypeLabel(type: OttContentTypeFilter): String = when (type) {
    OttContentTypeFilter.ALL -> "All"
    OttContentTypeFilter.MOVIES -> "Movies"
    OttContentTypeFilter.SERIES -> "TV Series"
    OttContentTypeFilter.ANIME -> "Anime"
}

private fun yearPresetLabel(preset: OttYearPreset, currentYear: Int): String = when (preset) {
    OttYearPreset.ANY -> "Any Year"
    OttYearPreset.CURRENT_YEAR -> currentYear.toString()
    OttYearPreset.PREVIOUS_YEAR -> (currentYear - 1).toString()
    OttYearPreset.LAST_5_YEARS -> "Last 5 Years"
    OttYearPreset.CUSTOM -> "Custom Range"
}

private fun sortByLabel(sortBy: OttSortBy): String = when (sortBy) {
    OttSortBy.LATEST_RELEASED -> "Latest Released"
    OttSortBy.MOST_POPULAR -> "Most Popular"
    OttSortBy.HIGHEST_IMDB -> "Highest IMDb Rating"
    OttSortBy.HIGHEST_TMDB -> "Highest TMDB Rating"
    OttSortBy.MOST_VOTED -> "Most Voted"
    OttSortBy.ALPHABETICAL -> "Alphabetical"
}

private fun monetizationLabel(mon: OttMonetizationType): String = when (mon) {
    OttMonetizationType.FLATRATE -> "Subscription"
    OttMonetizationType.FREE -> "Free"
    OttMonetizationType.ADS -> "Ads"
    OttMonetizationType.RENT -> "Rent"
    OttMonetizationType.BUY -> "Buy"
}

private fun computeActiveOttFilterCount(filter: OttFilterState): Int {
    var count = 0
    if (filter.contentType != OttContentTypeFilter.ALL) count++
    if (filter.languages.isNotEmpty()) count++
    if (filter.yearPreset != OttYearPreset.ANY) count++
    if (filter.minRating != null) count++
    if (filter.genreIds.isNotEmpty()) count++
    if (filter.sortBy != OttSortBy.MOST_POPULAR) count++
    if (filter.monetizations != setOf(OttMonetizationType.FLATRATE)) count++
    return count
}

private fun buildFilterSummaryText(filter: OttFilterState): String {
    val parts = buildList {
        if (filter.contentType != OttContentTypeFilter.ALL) add(contentTypeLabel(filter.contentType))
        if (filter.languages.isNotEmpty()) {
            add(filter.languages.joinToString(", ") { code ->
                OTT_LANGUAGE_OPTIONS.firstOrNull { it.first == code }?.second ?: code.uppercase()
            })
        }
        filter.minRating?.let { add("${it}+ Rating") }
        if (filter.genreIds.isNotEmpty()) add("${filter.genreIds.size} Genres")
        add(sortByLabel(filter.sortBy))
    }
    return parts.joinToString(" • ")
}
