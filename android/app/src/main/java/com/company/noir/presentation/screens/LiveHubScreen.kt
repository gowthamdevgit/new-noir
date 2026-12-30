package com.company.noir.presentation.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.LivePulseBadge
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirGlassIconButton
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveHubScreen(
    viewModel: MainViewModel,
    onPlayChannel: (LiveTvChannel) -> Unit,
    scrollToTopTrigger: Int = 0
) {
    val channels by viewModel.liveChannels.collectAsState()
    val playlists by viewModel.livePlaylists.collectAsState()
    val accent = LocalNoirAccent.current
    val listState = rememberLazyListState()

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    var selectedTab by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistUrl by remember { mutableStateOf("") }

    val filtered = remember(channels, selectedTab) {
        channels.filter { ch ->
            when (selectedTab) {
                "Tamil" -> ch.isTamil
                "Sports" -> ch.isSports
                "Favorites" -> ch.isFavorite
                "News" -> ch.group.contains("news", true)
                else -> true
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = "Live Hub",
                        style = MaterialTheme.typography.displaySmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${channels.size} channels · ${playlists.size} playlists",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoirGlassIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Refresh playlists",
                        onClick = { playlists.forEach { viewModel.refreshPlaylist(it) } },
                        size = 38.dp,
                        iconSize = 18.dp
                    )
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add M3U", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (playlists.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(NoirColors.Surface)
                                .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
                                .clickable { viewModel.refreshPlaylist(pl) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = pl.name,
                                fontSize = 11.sp,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = pl.channelCount.toString(),
                                fontSize = 10.5.sp,
                                color = NoirColors.TextTertiary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Tamil", "Sports", "Favorites", "News").forEach { tab ->
                    NoirFilterChip(
                        label = tab,
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab }
                    )
                }
            }
        }

        HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)

        if (filtered.isEmpty()) {
            NoirEmptyState(
                title = "No live channels loaded",
                subtitle = "Tap refresh to fetch channels from your built-in Tamil & Sports iptv-org playlists.",
                icon = Icons.Default.LiveTv,
                actionLabel = "Load Playlists",
                onAction = { playlists.forEach { viewModel.refreshPlaylist(it) } }
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }, contentType = { "channel_row" }) { ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(NoirColors.Surface)
                            .border(0.75.dp, NoirColors.GlassBorder, RoundedCornerShape(18.dp))
                            .clickable { onPlayChannel(ch) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NoirColors.Elevated)
                                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!ch.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ch.logoUrl,
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                )
                            } else {
                                Icon(Icons.Default.LiveTv, contentDescription = null, tint = NoirColors.TextTertiary)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = ch.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ch.currentProgram?.title?.takeIf { it.isNotBlank() }?.let { progTitle ->
                                Text(
                                    text = progTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                maxLines = 1
                            ) {
                                LivePulseBadge()
                                if (ch.isTamil) TamilAudioBadge()
                                if (ch.isSports) MediaBadge("SPORTS", tone = BadgeTone.WARNING)
                                MediaBadge(ch.group, tone = BadgeTone.MUTED)
                            }
                        }
                        IconButton(onClick = { viewModel.toggleChannelFavorite(ch) }) {
                            Icon(
                                imageVector = if (ch.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (ch.isFavorite) accent else NoirColors.TextTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            titleContentColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Add M3U Playlist", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Playlist Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = noirTextFieldColors(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPlaylistUrl,
                        onValueChange = { newPlaylistUrl = it },
                        label = { Text("M3U URL (http/https)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = noirTextFieldColors(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPlaylistUrl.isNotBlank()) {
                            viewModel.addCustomPlaylist(newPlaylistName, newPlaylistUrl)
                            newPlaylistName = ""
                            newPlaylistUrl = ""
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Add & Load", maxLines = 1) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = NoirColors.TextSecondary)
                }
            }
        )
    }
}
