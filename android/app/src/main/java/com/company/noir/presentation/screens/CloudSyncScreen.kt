package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.company.noir.core.TimeFormatters
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun CloudSyncScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit
) {
    val user by viewModel.currentUser.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val accent = LocalNoirAccent.current
    val configured = viewModel.repository.cloudSync.isConfigured

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirTopAppBar(
            title = "Cloud Sync",
            subtitle = "Firestore backup & multi-device sync",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sync Status", style = MaterialTheme.typography.titleMedium)
                    MediaBadge(
                        text = if (!configured) "SETUP NEEDED" else syncStatus.state.uppercase(),
                        tone = if (user != null && configured) BadgeTone.SUCCESS else BadgeTone.MUTED
                    )
                }
                Text(
                    text = "Last synced: ${TimeFormatters.formatRelativeTime(syncStatus.lastSyncedEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                Text(
                    text = "Est. daily usage: ~${syncStatus.estimatedDailyReads} reads / ~${syncStatus.estimatedDailyWrites} writes",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(4.dp))
                if (user == null) {
                    Button(
                        onClick = onOpenAuth,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) { Text("Sign In to Sync", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.triggerManualCloudSync() },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) { Text("Sync Now", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        OutlinedButton(
                            onClick = { viewModel.createCloudBackup() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NoirColors.Border),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) { Text("Backup", color = Color.White, maxLines = 1) }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
            ) {
                Text(
                    text = "SYNC CATEGORIES",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                )
                NoirSwitchRow("Cloud Sync Enabled", checked = settings.cloudSyncEnabled, onCheckedChange = { v -> viewModel.updateSettings { it.copy(cloudSyncEnabled = v) } })
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow("Watch History & Continue", checked = settings.syncContinueWatching, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncContinueWatching = v) } })
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow("Watchlist & Favorites", checked = settings.syncWatchlist, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncWatchlist = v, syncFavorites = v) } })
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow("Extensions & Manifests", checked = settings.syncAddons, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncAddons = v) } })
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow("Audio Sync Offsets", subtitle = "Never uploads stream URLs or tokens", checked = settings.syncAudioMappings, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncAudioMappings = v) } })
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow("Search History", checked = settings.syncSearchHistory, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncSearchHistory = v) } })
            }

            if (devices.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(NoirColors.SurfaceSecondary)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Registered Devices (${devices.size})", style = MaterialTheme.typography.titleMedium)
                    devices.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NoirColors.Card)
                                .border(0.75.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = dev.deviceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${dev.platform} · ${TimeFormatters.formatRelativeTime(dev.lastActiveEpochMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.removeDevice(dev.deviceId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Revoke device", tint = NoirColors.TextTertiary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
