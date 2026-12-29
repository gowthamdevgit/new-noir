package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun AnimeScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDetails: (MediaItem) -> Unit
) {
    val feed by viewModel.homeFeed.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirTopAppBar(
            title = "Anime Hub",
            subtitle = "Powered by AniList",
            onBack = onBack,
            actions = {
                IconButton(onClick = { viewModel.loadHomeFeed() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = NoirColors.TextSecondary)
                }
            }
        )

        if (feed.topAnime.isEmpty()) {
            NoirEmptyState(
                title = "No anime loaded yet",
                subtitle = "Check your connection and retry loading from AniList.",
                icon = Icons.Default.AutoAwesome,
                actionLabel = "Refresh",
                onAction = { viewModel.loadHomeFeed() }
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(feed.topAnime, key = { it.id }) { anime ->
                    NoirPosterCard(
                        item = anime,
                        width = null,
                        onClick = { onOpenDetails(anime) }
                    )
                }
            }
        }
    }
}
