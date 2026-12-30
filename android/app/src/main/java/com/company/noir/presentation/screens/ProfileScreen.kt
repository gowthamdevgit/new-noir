package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirGlassIconButton
import com.company.noir.presentation.components.NoirGroupedDivider
import com.company.noir.presentation.components.NoirGroupedRow
import com.company.noir.presentation.components.NoirGroupedSection
import com.company.noir.presentation.components.NoirProfileAvatar
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onOpenAuth: () -> Unit,
    onOpenRegister: () -> Unit = onOpenAuth,
    onOpenProfiles: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenIntegrations: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val user by viewModel.currentUser.collectAsState()
    val authSnap by viewModel.authSnapshot.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val isBusy by viewModel.isAuthBusy.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeProfileId by viewModel.activeProfileId.collectAsState()
    val activeProfile = profiles.find { it.id == activeProfileId } ?: profiles.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        // Minimal AMOLED Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
            NoirGlassIconButton(
                icon = Icons.Default.Settings,
                contentDescription = "Settings",
                onClick = onOpenSettings,
                size = 38.dp,
                iconSize = 19.dp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Centered circular avatar identity directly on pure #000000
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NoirProfileAvatar(
                    photoUrl = authSnap?.photoUrl ?: activeProfile?.avatarUrl,
                    initials = activeProfile?.avatarInitials ?: "N",
                    colorHex = activeProfile?.avatarColorHex ?: "#FF334B",
                    size = 76.dp,
                    cornerRadius = 38.dp
                )
                Text(
                    text = user?.displayName ?: activeProfile?.name ?: "Guest",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        user == null -> "Local guest mode"
                        authSnap?.isEmailVerified == false -> user?.email.orEmpty()
                        else -> user?.email ?: "Connected to ${syncStatus.databaseId}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MediaBadge(
                    text = when {
                        authSnap == null -> "LOCAL"
                        !authSnap!!.isEmailVerified -> "VERIFY EMAIL"
                        else -> "SYNCED"
                    },
                    tone = when {
                        authSnap == null -> BadgeTone.MUTED
                        !authSnap!!.isEmailVerified -> BadgeTone.WARNING
                        else -> BadgeTone.SUCCESS
                    }
                )

                Spacer(Modifier.height(2.dp))

                if (user == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenAuth,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text(
                                text = "Sign In",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenRegister,
                            border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text(
                                text = "Create Account",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenProfiles,
                        border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                        shape = CircleShape,
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text(
                            text = "Manage Account",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (user != null && authSnap?.isEmailVerified == false) {
                EmailVerificationBannerCard(
                    email = user?.email.orEmpty(),
                    isBusy = isBusy,
                    onCheckVerified = { viewModel.reloadAuthAndSync() },
                    onResendVerification = { viewModel.resendVerificationEmail() },
                    onContinueLimited = onOpenCloudSync
                )
            }

            // iOS Grouped Account Section (#1C1C1E rounded 18dp on #000000)
            NoirGroupedSection(header = "Account & Profiles") {
                NoirGroupedRow(
                    icon = Icons.Default.Groups,
                    title = "Switch Profile",
                    subtitle = "Active: ${activeProfile?.name ?: "Guest"}",
                    onClick = onOpenProfiles
                )
                NoirGroupedDivider()
                NoirGroupedRow(
                    icon = Icons.Default.CloudSync,
                    title = "Cloud Sync & Devices",
                    subtitle = "Firestore backup & multi-device sync",
                    onClick = onOpenCloudSync
                )
            }

            // iOS Grouped Sources & System Section
            NoirGroupedSection(header = "Sources & System") {
                NoirGroupedRow(
                    icon = Icons.Default.Extension,
                    title = "Extensions",
                    subtitle = "Stremio, Nuvio repos & M3U playlists",
                    onClick = onOpenExtensions
                )
                NoirGroupedDivider()
                NoirGroupedRow(
                    icon = Icons.Default.Key,
                    title = "Integrations",
                    subtitle = "TMDB, MDBList, Jellyfin & Emby",
                    onClick = onOpenIntegrations
                )
                NoirGroupedDivider()
                NoirGroupedRow(
                    icon = Icons.Default.Settings,
                    title = "Settings",
                    subtitle = "Theme, playback, codecs & privacy",
                    onClick = onOpenSettings
                )
            }

            if (user != null) {
                NoirGroupedSection {
                    NoirGroupedRow(
                        icon = Icons.Default.Logout,
                        title = "Sign Out",
                        subtitle = "Return to local guest mode",
                        iconBg = NoirColors.ErrorSoft,
                        iconTint = NoirColors.Error,
                        titleColor = NoirColors.Error,
                        showChevron = false,
                        onClick = { viewModel.signOut() }
                    )
                }
            }
        }
    }
}
