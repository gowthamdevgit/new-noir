package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.unit.sp
import com.company.noir.BuildConfig
import com.company.noir.core.TimeFormatters
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudSyncScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenRegister: () -> Unit = onOpenAuth
) {
    val user by viewModel.currentUser.collectAsState()
    val authSnap by viewModel.authSnapshot.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val diagnostics by viewModel.firebaseDiagnostics.collectAsState()
    val dbTestResult by viewModel.dbTestResult.collectAsState()
    val guestMigration by viewModel.guestMigrationPrompt.collectAsState()
    val isAuthBusy by viewModel.isAuthBusy.collectAsState()

    val accent = LocalNoirAccent.current
    val configured = diagnostics.isAppConfigured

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
            // Sync Status Card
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
                        text = when {
                            !configured -> "SETUP NEEDED"
                            user != null && authSnap?.isEmailVerified == false -> "VERIFY EMAIL"
                            syncStatus.state == "error" -> "ERROR"
                            user != null -> syncStatus.state.uppercase()
                            else -> "LOCAL ONLY"
                        },
                        tone = when {
                            !configured -> BadgeTone.WARNING
                            syncStatus.state == "error" -> BadgeTone.ERROR
                            user != null && authSnap?.isEmailVerified == false -> BadgeTone.WARNING
                            user != null -> BadgeTone.SUCCESS
                            else -> BadgeTone.MUTED
                        }
                    )
                }

                Text(
                    text = "Last synced: ${TimeFormatters.formatRelativeTime(syncStatus.lastSyncedEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                Text(
                    text = "Est. daily usage: ~${syncStatus.estimatedDailyReads} reads / ~${syncStatus.estimatedDailyWrites} writes",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                syncStatus.lastError?.takeIf { it.isNotBlank() }?.let { errMsg ->
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.Error
                    )
                }

                Spacer(Modifier.height(4.dp))
                when {
                    user == null -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onOpenAuth,
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) { Text("Sign In", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                            OutlinedButton(
                                onClick = onOpenRegister,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NoirColors.Border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) { Text("Register", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        }
                    }
                    authSnap?.isEmailVerified == false -> {
                        EmailVerificationBannerCard(
                            email = user?.email.orEmpty(),
                            isBusy = isAuthBusy,
                            onCheckVerified = { viewModel.reloadAuthAndSync() },
                            onResendVerification = { viewModel.resendVerificationEmail() },
                            onContinueLimited = {}
                        )
                    }
                    else -> {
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
            }

            // Guest Data Migration Card
            guestMigration?.takeIf { it.totalCount > 0 && authSnap?.isEmailVerified == true }?.let { prompt ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(NoirColors.SurfaceSecondary)
                        .border(0.75.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        Text("Migrate Local Guest Data", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Found ${prompt.watchlistCount} watchlist, ${prompt.favoritesCount} favorites, ${prompt.continueWatchingCount} playback entries, and ${prompt.customExtensionsCount} custom extensions on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.migrateGuestDataNow() },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Migrate Now", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        OutlinedButton(
                            onClick = { viewModel.skipGuestMigration() },
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Skip", color = Color.White, maxLines = 1) }
                    }
                }
            }

            // Firebase Database Configuration & Live Test Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Firebase Database Target", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Project: ${diagnostics.projectId ?: "Not configured"} · Active DB: ${diagnostics.databaseId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoirFilterChip(
                        label = "NOIR Named DB",
                        selected = settings.firestoreDatabaseId == SyncHelpers.DEFAULT_FIRESTORE_DATABASE_ID,
                        onClick = { viewModel.selectFirestoreDatabase(SyncHelpers.DEFAULT_FIRESTORE_DATABASE_ID) }
                    )
                    NoirFilterChip(
                        label = "(default)",
                        selected = settings.firestoreDatabaseId == SyncHelpers.STANDARD_FIRESTORE_DATABASE_ID,
                        onClick = { viewModel.selectFirestoreDatabase(SyncHelpers.STANDARD_FIRESTORE_DATABASE_ID) }
                    )
                }

                OutlinedButton(
                    onClick = { viewModel.testFirebaseConnection() },
                    enabled = configured,
                    border = BorderStroke(0.75.dp, NoirColors.Border),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Live Firestore Connection", color = Color.White, fontSize = 12.5.sp)
                }

                dbTestResult?.let { res ->
                    Text(
                        text = res.message,
                        fontSize = 12.sp,
                        color = if (res.reachable) Color(0xFF22C55E) else NoirColors.Error
                    )
                }

                if (BuildConfig.DEBUG && configured) {
                    NoirSwitchRow(
                        title = "Local Firebase Emulator",
                        subtitle = "Connect Auth :9099 & Firestore :8080 (10.0.2.2)",
                        checked = settings.firebaseEmulatorEnabled,
                        onCheckedChange = { viewModel.configureDebugEmulator(it) }
                    )
                }
            }

            // Sync Categories Card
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
                NoirSwitchRow("Watch History & Continue", checked = settings.syncContinueWatching, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncContinueWatching = v, syncWatchHistory = v) } })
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
