package com.company.noir.presentation.screens

import android.media.MediaCodecList
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.ButtonDefaults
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
import com.company.noir.BuildConfig
import com.company.noir.R
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.ACCENT_PRESETS
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.SUPPORTED_AUDIO_LANGUAGES
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirGroupedDivider
import com.company.noir.presentation.components.NoirGroupedRow
import com.company.noir.presentation.components.NoirGroupedSection
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopAppBar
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
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Account & Cloud DB (iOS Grouped Section)
            NoirGroupedSection(header = "Account & Cloud Sync") {
                NoirGroupedRow(
                    icon = Icons.Default.Security,
                    title = if (authSnapshot == null) "Sign In / Register" else "Account & Security",
                    subtitle = authSnapshot?.email ?: firebaseDiagnostics.detailText,
                    trailingText = firebaseDiagnostics.statusText,
                    onClick = if (authSnapshot == null) onOpenLogin else onOpenAccountSecurity
                )
                NoirGroupedDivider()
                NoirGroupedRow(
                    icon = Icons.Default.CloudSync,
                    title = "Firebase Diagnostics",
                    subtitle = "Connection health & sync controls",
                    onClick = onOpenCloudSync
                )
            }

            // Accent Color Presets
            NoirGroupedSection(header = "Appearance") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Accent Color", style = MaterialTheme.typography.titleMedium, color = Color.White)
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
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(preset.hex))
                                        .border(
                                            width = if (active) 2.5.dp else 1.dp,
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.16f),
                                            shape = CircleShape
                                        )
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = preset.name.substringBefore(" "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (active) Color.White else NoirColors.TextMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Playback & Audio
            NoirGroupedSection(header = "Playback & Audio") {
                NoirSwitchRow(
                    title = "Prioritize Tamil Audio",
                    subtitle = "Rank Tamil native & dubbed streams first",
                    checked = settings.prioritizeTamilAudio,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(prioritizeTamilAudio = v) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Preferred Audio Language", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "Automatically selects this embedded audio track when available unless overridden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextMuted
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
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Hardware Video Decoding",
                    subtitle = "Use device MediaCodec hardware pipelines",
                    checked = settings.hardwareDecoding,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(hardwareDecoding = v) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Auto-play Next Episode",
                    checked = settings.autoPlayNextEpisode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoPlayNextEpisode = v) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Show P2P Torrent Sources",
                    subtitle = "Display infoHash links for external clients",
                    checked = settings.showExternalTorrents,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showExternalTorrents = v) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Allow Local / LAN Addresses",
                    subtitle = "Enable for local Jellyfin or Emby home servers",
                    checked = settings.allowLanHosts,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(allowLanHosts = v) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Data Saver Mode",
                    subtitle = "Prefer smaller 720p streams on cellular",
                    checked = settings.dataSaverMode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(dataSaverMode = v) } }
                )
            }

            // Completion Threshold & Default Aspect Ratio
            NoirGroupedSection(header = "Defaults") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Continue Watching Completion Threshold", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "Titles watched past this percentage are automatically marked completed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextMuted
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
                    Spacer(Modifier.height(2.dp))
                    Text("Default Aspect Ratio", style = MaterialTheme.typography.titleMedium, color = Color.White)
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
            }

            // Player Gestures
            NoirGroupedSection(header = "Player Gestures") {
                NoirSwitchRow(
                    title = "Left Swipe Brightness",
                    subtitle = "Swipe up/down on left side to adjust screen brightness",
                    checked = settings.gestures.brightnessSwipe,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(brightnessSwipe = v)) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Right Swipe Volume",
                    subtitle = "Swipe up/down on right side to adjust media volume",
                    checked = settings.gestures.volumeSwipe,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(volumeSwipe = v)) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Double-tap Seek (±10s)",
                    checked = settings.gestures.doubleTapSeek,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(doubleTapSeek = v)) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Horizontal Swipe Seek",
                    checked = settings.gestures.horizontalSeek,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(horizontalSeek = v)) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Long-press 2x Speed",
                    checked = settings.gestures.longPressSpeed,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(longPressSpeed = v)) } }
                )
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Pinch to Zoom",
                    checked = settings.gestures.pinchZoom,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gestures = it.gestures.copy(pinchZoom = v)) } }
                )
            }

            // Device Decoder Capabilities
            NoirGroupedSection(header = "Device Decoders") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Reported by Android MediaCodecList", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        supportedDecoders.forEach { codec ->
                            MediaBadge(codec, tone = BadgeTone.MUTED)
                        }
                    }
                }
            }

            // Storage & External Audio Cache
            NoirGroupedSection(header = "Storage & External Audio Cache") {
                NoirGroupedRow(
                    icon = Icons.Default.Storage,
                    title = "Manage Saved Audio",
                    subtitle = "Temp: ${formatMb(audioCacheSummary.temporaryBytes)} · Offline: ${formatMb(audioCacheSummary.permanentBytes)}",
                    onClick = onOpenSavedAudio
                )
                NoirGroupedDivider(startPadding = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Temporary Cache Limit", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextMuted)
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
                }
                NoirGroupedDivider(startPadding = 16.dp)
                NoirSwitchRow(
                    title = "Automatic LRU Cleanup",
                    subtitle = "Evict oldest unused temporary audio when limit is reached (never removes active playback or permanent downloads)",
                    checked = settings.audioCacheAutoCleanup,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(audioCacheAutoCleanup = v) } }
                )

                if (audioCacheSummary.entries.isNotEmpty()) {
                    NoirGroupedDivider(startPadding = 16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        audioCacheSummary.entries.take(8).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.4f))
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
                                        color = NoirColors.TextMuted,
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
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.clearTemporaryAudioCache() },
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Temporary Audio", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // About NOIR
            NoirGroupedSection(header = "About") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.noir_logo),
                        contentDescription = "NOIR Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("NOIR", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} · AMOLED Edition",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextSecondary
                        )
                        Text(
                            text = "Streaming availability powered by TMDB & JustWatch.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextMuted
                        )
                    }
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
