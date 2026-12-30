package com.company.noir.presentation.screens

import android.media.MediaCodecList
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import com.company.noir.BuildConfig
import com.company.noir.R
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.ACCENT_PRESETS
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.SUPPORTED_AUDIO_LANGUAGES
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.parseHexColor
import com.company.noir.presentation.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit = {},
    onOpenCloudSync: () -> Unit = {},
    onOpenSavedAudio: () -> Unit = {},
    onOpenAccountSecurity: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsState()
    val audioCacheSummary by viewModel.audioCacheSummary.collectAsState()
    val authSnapshot by viewModel.authSnapshot.collectAsState()
    val firebaseDiagnostics by viewModel.firebaseDiagnostics.collectAsState()
    val accent = LocalNoirAccent.current

    LaunchedEffect(Unit) {
        viewModel.repository.audioCacheManager.refreshSummary()
    }

    val supportedDecoders = remember {
        runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos
                .filter { !it.isEncoder }
                .flatMap { info -> info.supportedTypes.toList() }
                .filter { it.startsWith("video/") || it.startsWith("audio/") }
                .map { it.substringAfter('/').uppercase() }
                .distinct()
                .sorted()
                .take(16)
        }.getOrDefault(listOf("AVC", "HEVC", "VP9", "AV1", "AAC", "OPUS"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirTopAppBar(
            title = "Settings",
            subtitle = "Theme, playback & device codecs",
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
            // Account & Firebase Cloud Sync Quick Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Account & Cloud DB", style = MaterialTheme.typography.titleMedium)
                    MediaBadge(
                        text = firebaseDiagnostics.statusText.uppercase(),
                        tone = when {
                            !firebaseDiagnostics.isAppConfigured -> BadgeTone.WARNING
                            authSnapshot == null -> BadgeTone.MUTED
                            authSnapshot?.isEmailVerified == false -> BadgeTone.WARNING
                            else -> BadgeTone.SUCCESS
                        }
                    )
                }
                Text(
                    text = authSnapshot?.email ?: firebaseDiagnostics.detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = if (authSnapshot == null) onOpenLogin else onOpenAccountSecurity,
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (authSnapshot == null) "Sign In / Register" else "Account & Security",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenCloudSync,
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Firebase Diagnostics",
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Accent Color Presets with FlowRow so narrow phones never clip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Accent Color", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ACCENT_PRESETS.forEach { preset ->
                        val active = settings.accentHex.equals(preset.hex, true)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.updateSettings { it.copy(accentHex = preset.hex) }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(preset.hex))
                                    .border(
                                        width = if (active) 2.5.dp else 1.dp,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.14f),
                                        shape = CircleShape
                                    )
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = preset.name.substringBefore(" "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) Color.White else NoirColors.TextTertiary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Playback Preferences
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
            ) {
                Text(
                    text = "PLAYBACK & AUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                )
                NoirSwitchRow(
                    title = "Prioritize Tamil Audio",
                    subtitle = "Rank Tamil native & dubbed streams first",
                    checked = settings.prioritizeTamilAudio,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(prioritizeTamilAudio = v) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Preferred Audio Language", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Automatically selects this embedded audio track when available unless overridden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextTertiary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SUPPORTED_AUDIO_LANGUAGES.take(8).forEach { lang ->
                            NoirFilterChip(
                                label = lang,
                                selected = settings.preferredAudioLanguage.equals(lang, ignoreCase = true),
                                onClick = { viewModel.updateSettings { it.copy(preferredAudioLanguage = lang) } }
                            )
                        }
                    }
                }
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Hardware Video Decoding",
                    subtitle = "Use device MediaCodec hardware pipelines",
                    checked = settings.hardwareDecoding,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(hardwareDecoding = v) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Auto-play Next Episode",
                    checked = settings.autoPlayNextEpisode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoPlayNextEpisode = v) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Show P2P Torrent Sources",
                    subtitle = "Display infoHash links for external clients",
                    checked = settings.showExternalTorrents,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showExternalTorrents = v) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Allow Local / LAN Addresses",
                    subtitle = "Enable for local Jellyfin or Emby home servers",
                    checked = settings.allowLanHosts,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(allowLanHosts = v) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Data Saver Mode",
                    subtitle = "Prefer smaller 720p streams on cellular",
                    checked = settings.dataSaverMode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(dataSaverMode = v) } }
                )
            }

            // Completion Threshold & Default Aspect Ratio
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Continue Watching Completion Threshold", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Titles watched past this percentage are automatically marked completed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextTertiary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(85, 90, 95, 98).forEach { pct ->
                        NoirFilterChip(
                            label = "$pct%",
                            selected = settings.completionThresholdPercent == pct,
                            onClick = { viewModel.updateSettings { it.copy(completionThresholdPercent = pct) } }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Default Aspect Ratio", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        AspectRatioMode.FIT,
                        AspectRatioMode.FILL,
                        AspectRatioMode.ZOOM,
                        AspectRatioMode.STRETCH,
                        AspectRatioMode.ORIGINAL,
                        AspectRatioMode.RATIO_16_9,
                        AspectRatioMode.RATIO_4_3
                    ).forEach { mode ->
                        NoirFilterChip(
                            label = mode.label,
                            selected = settings.defaultAspectRatio == mode,
                            onClick = { viewModel.updateSettings { it.copy(defaultAspectRatio = mode) } }
                        )
                    }
                }
            }

            // Player Gestures
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
            ) {
                Text(
                    text = "PLAYER GESTURES",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                )
                NoirSwitchRow(
                    title = "Left Swipe Brightness",
                    subtitle = "Swipe up/down on left side to adjust screen brightness",
                    checked = settings.gestures.brightnessSwipe,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(brightnessSwipe = v)) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Right Swipe Volume",
                    subtitle = "Swipe up/down on right side to adjust media volume",
                    checked = settings.gestures.volumeSwipe,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(volumeSwipe = v)) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Double-tap Seek (±10s)",
                    checked = settings.gestures.doubleTapSeek,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(doubleTapSeek = v)) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Horizontal Swipe Seek",
                    checked = settings.gestures.horizontalSeek,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(horizontalSeek = v)) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Long-press 2x Speed",
                    checked = settings.gestures.longPressSpeed,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(longPressSpeed = v)) } }
                )
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                NoirSwitchRow(
                    title = "Pinch to Zoom",
                    checked = settings.gestures.pinchZoom,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(pinchZoom = v)) } }
                )
            }

            // Device Decoder Capabilities
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Device Decoder Capabilities", style = MaterialTheme.typography.titleMedium)
                Text("Reported directly by Android MediaCodecList", style = MaterialTheme.typography.bodySmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    supportedDecoders.forEach { codec ->
                        MediaBadge(codec, tone = BadgeTone.MUTED)
                    }
                }
            }

            // Storage -> External Audio Cache Management
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "STORAGE · EXTERNAL AUDIO CACHE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary
                )
                Text("External Audio Cache", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Temp cache: ${formatMb(audioCacheSummary.temporaryBytes)} (${audioCacheSummary.temporaryCount} tracks) · Downloaded offline: ${formatMb(audioCacheSummary.permanentBytes)} (${audioCacheSummary.permanentCount})",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenSavedAudio,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.75.dp, accent.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "Manage Saved Audio",
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text("Temporary Cache Limit", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextTertiary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(256L, 512L, 1024L, 2048L).forEach { mb ->
                        val bytes = mb * 1024L * 1024L
                        NoirFilterChip(
                            label = if (mb >= 1024L) "${mb / 1024} GB" else "$mb MB",
                            selected = settings.audioCacheMaxBytes == bytes,
                            onClick = { viewModel.updateSettings { it.copy(audioCacheMaxBytes = bytes) } }
                        )
                    }
                }

                NoirSwitchRow(
                    title = "Automatic LRU Cleanup",
                    subtitle = "Evict oldest unused temporary audio when limit is reached (never removes active playback or permanent downloads)",
                    checked = settings.audioCacheAutoCleanup,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(audioCacheAutoCleanup = v) } }
                )

                if (audioCacheSummary.entries.isNotEmpty()) {
                    HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)
                    audioCacheSummary.entries.take(8).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(NoirColors.Card)
                                .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.mediaTitle} · ${entry.languageName}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detail = listOfNotNull(
                                    entry.codec,
                                    entry.channels,
                                    formatMb(entry.sizeBytes),
                                    entry.durationMs.takeIf { it > 0L }?.let { TimeFormatters.formatDurationMs(it) },
                                    if (entry.isPermanentDownload) "Downloaded" else "Temp Cache"
                                ).joinToString(" · ")
                                Text(
                                    text = detail,
                                    fontSize = 11.sp,
                                    color = NoirColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.deleteCachedAudioEntry(entry.cacheId) }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete cached audio",
                                    tint = NoirColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.clearTemporaryAudioCache() },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.75.dp, NoirColors.Border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Temporary Audio", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // About Noir with official PNG logo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.noir_logo),
                    contentDescription = "NOIR Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("NOIR", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} · AMOLED Media & OTT Discovery",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary
                    )
                    Text(
                        text = "Streaming availability data powered by TMDB & JustWatch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextTertiary
                    )
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format("%.2f GB", mb / 1024.0)
    } else {
        String.format("%.1f MB", mb)
    }
}
