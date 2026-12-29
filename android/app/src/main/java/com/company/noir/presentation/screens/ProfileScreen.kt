package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirProfileAvatar
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.parseHexColor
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
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirTopAppBar(
            title = "Profile",
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = NoirColors.TextSecondary)
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .padding(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Account Summary Card matching web app
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoirProfileAvatar(
                        photoUrl = authSnap?.photoUrl ?: activeProfile?.avatarUrl,
                        initials = activeProfile?.avatarInitials ?: "N",
                        colorHex = activeProfile?.avatarColorHex ?: "#FF334B",
                        size = 54.dp,
                        cornerRadius = 16.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = user?.displayName ?: activeProfile?.name ?: "Guest",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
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
                        }
                        Text(
                            text = when {
                                user == null -> "Local guest mode · Sign in to sync across devices"
                                authSnap?.isEmailVerified == false -> "${user?.email ?: ""} · Verify email to enable cloud sync"
                                else -> user?.email ?: "Connected to ${syncStatus.databaseId}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (user == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenAuth,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = "Sign In",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = onOpenRegister,
                            border = BorderStroke(1.dp, NoirColors.Border),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = "Create Account",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else if (authSnap?.isEmailVerified == false) {
                    EmailVerificationBannerCard(
                        email = user?.email.orEmpty(),
                        isBusy = isBusy,
                        onCheckVerified = { viewModel.reloadAuthAndSync() },
                        onResendVerification = { viewModel.resendVerificationEmail() },
                        onContinueLimited = onOpenCloudSync
                    )
                }
            }

            // Account & Profiles Group
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
            ) {
                Text(
                    text = "ACCOUNT & PROFILES",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                )
                ProfileRowItem(Icons.Default.Groups, "Switch Profile", "Active: ${activeProfile?.name ?: "Guest"}", accent, accentSoft, onOpenProfiles)
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                ProfileRowItem(Icons.Default.CloudSync, "Cloud Sync & Devices", "Firestore backup & multi-device sync", accent, accentSoft, onOpenCloudSync)
            }

            // Sources & System Group
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
            ) {
                Text(
                    text = "SOURCES & SYSTEM",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                )
                ProfileRowItem(Icons.Default.Extension, "Extensions", "Stremio, Nuvio repos & M3U playlists", accent, accentSoft, onOpenExtensions)
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                ProfileRowItem(Icons.Default.Key, "Integrations", "TMDB, MDBList, Jellyfin & Emby", accent, accentSoft, onOpenIntegrations)
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                ProfileRowItem(Icons.Default.Settings, "Settings", "Theme, playback, codecs & privacy", accent, accentSoft, onOpenSettings)
                if (user != null) {
                    HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                    ProfileRowItem(Icons.Default.Logout, "Sign Out", "Return to local guest mode", NoirColors.Error, NoirColors.ErrorSoft) {
                        viewModel.signOut()
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg)
                .border(0.75.dp, iconTint.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = NoirColors.TextTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}
