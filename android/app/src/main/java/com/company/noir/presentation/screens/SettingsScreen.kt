package com.company.noir.presentation.screens

import android.media.MediaCodecList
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.ACCENT_PRESETS
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.parseHexColor
import com.company.noir.presentation.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()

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
        }
    }
}
