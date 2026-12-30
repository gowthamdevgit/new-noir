package com.company.noir.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.PlaybackTransportType
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.BufferProfile
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.SubtitleStyle
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.VideoColorPreset
import com.company.noir.player.AudioCacheSummary
import com.company.noir.player.AudioVerificationTelemetry
import com.company.noir.player.EmbeddedAudioTrackRef
import com.company.noir.player.TorrentTelemetrySnapshot
import com.company.noir.player.VideoTelemetry
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors

@Composable
fun SheetImmersiveBarsEffect() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, view).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoSourceBottomSheet(
    streams: List<StreamSource>,
    selectedStreamId: String,
    onSelectStream: (StreamSource) -> Unit,
    onRefreshSources: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    ModalBottomSheet(
        onDismissRequest = { /* Persistent drawer: only explicit Close [X] dismisses */ },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        SheetImmersiveBarsEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 18.dp)
        ) {
            SheetHeader(
                title = "Video Source",
                subtitle = "${streams.size} source${if (streams.size == 1) "" else "s"} available · Playback position preserved",
                onAction = onRefreshSources,
                actionIcon = Icons.Default.Refresh,
                actionDesc = "Refresh sources",
                onDismiss = onDismiss
            )
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            if (streams.isEmpty()) {
                NoirEmptyState(
                    title = "No alternate video sources",
                    subtitle = "Tap refresh to query enabled providers for this title.",
                    icon = Icons.Default.HighQuality,
                    actionLabel = "Refresh Sources",
                    onAction = onRefreshSources
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(streams, key = { it.id }) { stream ->
                        val isSelected = stream.id == selectedStreamId
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) accentSoft.copy(alpha = 0.45f) else NoirColors.Card)
                                .border(
                                    width = if (isSelected) 1.2.dp else 0.75.dp,
                                    color = if (isSelected) accent else NoirColors.Border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectStream(stream) }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stream.providerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        MediaBadge("SELECTED", tone = BadgeTone.ACCENT)
                                    }
                                }
                                stream.healthStatus?.let { health ->
                                    val tone = when (health) {
                                        "ok" -> BadgeTone.SUCCESS
                                        "html", "auth_required", "rate_limited", "invalid_content" -> BadgeTone.ERROR
                                        else -> BadgeTone.WARNING
                                    }
                                    val label = if (health == "ok" && stream.latencyMs != null) {
                                        "${stream.latencyMs}ms"
                                    } else {
                                        health.replace('_', ' ')
                                    }
                                    MediaBadge(label, tone = tone)
                                }
                            }

                            Text(
                                text = stream.title.ifBlank { stream.fileName ?: "Video stream" },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                stream.resolution?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.INFO)
                                }
                                stream.hdrTag?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.WARNING)
                                }
                                stream.codec?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.MUTED)
                                }
                                stream.audioCodec?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.MUTED)
                                }
                                stream.audioChannels?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.MUTED)
                                }
                                stream.sizeLabel?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.MUTED)
                                }
                                if (stream.hasTamilAudio) {
                                    TamilAudioBadge()
                                }
                                stream.languages.filterNot { it.equals("Tamil", true) }.take(2).forEach { lang ->
                                    MediaBadge(lang, tone = BadgeTone.MUTED)
                                }
                                if (stream.isCached) {
                                    MediaBadge("CACHED", tone = BadgeTone.SUCCESS)
                                }
                                if (stream.isTorrent && stream.seeders != null) {
                                    MediaBadge("S:${stream.seeders}", tone = BadgeTone.MUTED)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioSourceBottomSheet(
    currentVideoId: String,
    currentVideoLabel: String,
    hasExternalAudio: Boolean,
    activeAudioLabel: String,
    embeddedTracks: List<EmbeddedAudioTrackRef> = emptyList(),
    candidateStreams: List<StreamSource>,
    compatibilityWarning: String?,
    onSelectOriginalAudio: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedAudioTrackRef) -> Unit = {},
    onSelectExternalStream: (StreamSource, String) -> Unit,
    onImportLocalAudio: () -> Unit,
    onOpenAudioSync: () -> Unit,
    onResetToOriginalAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    val externalCandidates = ExternalAudioMatcher.inspectCandidateAudioStreams(
        streams = candidateStreams,
        currentVideoId = currentVideoId
    )

    ModalBottomSheet(
        onDismissRequest = { /* Persistent drawer: only explicit Close [X] dismisses */ },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        SheetImmersiveBarsEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "External Audio & Merge",
                subtitle = "Active: $activeAudioLabel",
                onDismiss = onDismiss
            )
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            if (!compatibilityWarning.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirColors.WarningSoft)
                        .border(0.75.dp, NoirColors.Warning.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = NoirColors.Warning, modifier = Modifier.size(18.dp))
                    Text(
                        text = compatibilityWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFDE68A),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Quick Actions
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioActionTile(
                    icon = Icons.Default.FolderOpen,
                    title = "Select External Audio",
                    subtitle = "Load AAC, AC3, EAC3, FLAC, Opus, MP3, DTS from device storage",
                    selected = false,
                    onClick = onImportLocalAudio
                )
                AudioActionTile(
                    icon = Icons.Default.GraphicEq,
                    title = "Audio Synchronization",
                    subtitle = "Fine-tune delay (-5000ms to +5000ms) & Auto Sync",
                    selected = false,
                    onClick = onOpenAudioSync
                )
                AudioActionTile(
                    icon = Icons.Default.Restore,
                    title = "Restore Original Audio",
                    subtitle = if (hasExternalAudio) "Disable external merge & restore $currentVideoLabel audio" else "Currently using original embedded audio",
                    selected = !hasExternalAudio,
                    onClick = if (hasExternalAudio) onResetToOriginalAudio else onSelectOriginalAudio
                )
            }

            // Merge Audio From Another Source (Tamil prioritized)
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "MERGE AUDIO FROM ANOTHER SOURCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary
                )
                Text(
                    text = "Merges selected audio onto a single Media3 playback clock while preserving original 4K/HDR video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextTertiary
                )
            }

            if (externalCandidates.isEmpty()) {
                Text(
                    text = "No compatible alternate direct streams available for external audio merge.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    externalCandidates.forEach { (stream, trackInfo) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NoirColors.Card)
                                .border(
                                    0.75.dp,
                                    if (trackInfo.isTamil) accent.copy(alpha = 0.55f) else NoirColors.Border,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectExternalStream(stream, trackInfo.label) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${stream.providerName} · ${trackInfo.languageName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (trackInfo.isTamil) TamilAudioBadge()
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                stream.resolution?.takeIf { it.isNotBlank() }?.let {
                                    MediaBadge(it, tone = BadgeTone.MUTED)
                                }
                                trackInfo.codec?.let { MediaBadge(it, tone = BadgeTone.INFO) }
                                trackInfo.channels?.let { MediaBadge(it, tone = BadgeTone.MUTED) }
                                if (stream.isCached) MediaBadge("CACHED", tone = BadgeTone.SUCCESS)
                            }
                            Text(
                                text = stream.title.ifBlank { stream.fileName ?: "Stream" },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioSyncBottomSheet(
    currentVideoLabel: String,
    currentAudioLabel: String,
    hasExternalAudio: Boolean,
    audioOffsetMs: Long,
    compatibilityWarning: String?,
    syncStatusText: String? = null,
    isAutoSyncing: Boolean = false,
    onSetOffsetMs: (Long) -> Unit,
    onAutoSync: () -> Unit,
    onResetSync: () -> Unit,
    onRestoreOriginalAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    ModalBottomSheet(
        onDismissRequest = { /* Persistent drawer: only explicit Close [X] dismisses */ },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        SheetImmersiveBarsEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "Audio Synchronization",
                subtitle = "Saved per movie, episode, video source & audio track",
                onDismiss = onDismiss
            )
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Current Video / Audio Summary
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirColors.Card)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Current Video: $currentVideoLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Current Audio: $currentAudioLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Audio Delay",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${if (audioOffsetMs > 0) "+" else ""}${audioOffsetMs} ms (${TimeFormatters.formatOffsetMs(audioOffsetMs)})",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (audioOffsetMs == 0L) NoirColors.Success else accent
                        )
                    }
                    syncStatusText?.takeIf { it.isNotBlank() }?.let { status ->
                        Text(
                            text = status,
                            fontSize = 11.sp,
                            color = NoirColors.TextSecondary
                        )
                    }
                }

                if (!compatibilityWarning.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NoirColors.WarningSoft)
                            .border(0.75.dp, NoirColors.Warning.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.WarningAmber, null, tint = NoirColors.Warning, modifier = Modifier.size(16.dp))
                        Text(
                            text = compatibilityWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFDE68A),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Slider -5000ms .. +5000ms with explicit Audio Earlier / Audio Later cues
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("← Audio Earlier (-ms)", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = NoirColors.TextSecondary)
                        Text("Audio Later (+ms) →", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = NoirColors.TextSecondary)
                    }
                    Slider(
                        value = audioOffsetMs.coerceIn(-5000L, 5000L).toFloat(),
                        onValueChange = { onSetOffsetMs(it.toLong()) },
                        valueRange = -5000f..5000f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("-5000 ms", fontSize = 10.sp, color = NoirColors.TextTertiary)
                        Text("0 ms", fontSize = 10.sp, color = NoirColors.TextTertiary)
                        Text("+5000 ms", fontSize = 10.sp, color = NoirColors.TextTertiary)
                    }
                }

                // Audio Earlier (-500, -100, -50, -10) and Audio Later (+10, +50, +100, +500)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Audio Earlier", fontSize = 10.5.sp, color = NoirColors.TextTertiary, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(-500L, -100L, -50L, -10L).forEach { delta ->
                                OutlinedButton(
                                    onClick = { onSetOffsetMs((audioOffsetMs + delta).coerceIn(-5000L, 5000L)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.75.dp, NoirColors.Border),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("${delta}ms", fontSize = 11.sp, color = Color.White, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Audio Later", fontSize = 10.5.sp, color = NoirColors.TextTertiary, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10L, 50L, 100L, 500L).forEach { delta ->
                                OutlinedButton(
                                    onClick = { onSetOffsetMs((audioOffsetMs + delta).coerceIn(-5000L, 5000L)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.75.dp, NoirColors.Border),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("+${delta}ms", fontSize = 11.sp, color = Color.White, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAutoSync,
                        enabled = !isAutoSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isAutoSyncing) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isAutoSyncing) "Analysing..." else "Auto Sync", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onResetSync,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Sync, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset", color = Color.White, maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }

                if (hasExternalAudio) {
                    OutlinedButton(
                        onClick = onRestoreOriginalAudio,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Restore, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore Original Audio", color = Color.White, maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }

                Text(
                    text = "Adjustments apply live without restarting playback. Negative advances play automatically on the coordinated audio clock.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = NoirColors.TextTertiary
                )
            }
        }
    }
}

enum class PlayerSettingsCategory(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    SUBTITLES("Subtitles"),
    PLAYBACK("Playback"),
    ADVANCED("Advanced")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsPanel(
    visible: Boolean,
    isLandscape: Boolean,
    currentVideoStream: StreamSource,
    activeResolutionBadge: String?,
    aspectMode: AspectRatioMode,
    colorPreset: VideoColorPreset,
    playbackSpeed: Float,
    sleepTimerMinutes: Int?,
    repeatMode: Int,
    embeddedTracks: List<EmbeddedAudioTrackRef>,
    hasExternalAudio: Boolean,
    activeAudioLabel: String,
    audioOffsetMs: Long,
    subtitles: List<SubtitleTrackInfo>,
    selectedSubtitle: SubtitleTrackInfo?,
    subtitleStyle: SubtitleStyle,
    settings: AppSettings,
    isLive: Boolean,
    transportType: PlaybackTransportType,
    bufferedMs: Long,
    bitrateEstimateMbps: Float?,
    audioTelemetry: AudioVerificationTelemetry,
    videoTelemetry: VideoTelemetry,
    cacheSummary: AudioCacheSummary,
    torrentTelemetry: TorrentTelemetrySnapshot? = null,
    onSelectAspectMode: (AspectRatioMode) -> Unit,
    onSelectColorPreset: (VideoColorPreset) -> Unit,
    onOpenVideoSource: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedAudioTrackRef) -> Unit,
    onOpenSmartAudioMerge: () -> Unit,
    onDownloadAudioOnly: () -> Unit,
    onSelectLocalAudio: () -> Unit,
    onOpenAudioSync: () -> Unit,
    onRestoreOriginalAudio: () -> Unit,
    onSelectSubtitle: (SubtitleTrackInfo?) -> Unit,
    onUpdateSubtitleStyle: ((SubtitleStyle) -> SubtitleStyle) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (Int?) -> Unit,
    onSelectRepeatMode: (Int) -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleGesture: (String, Boolean) -> Unit,
    onEnterPip: () -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onClearTempAudioCache: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val content: @Composable () -> Unit = {
        PlayerSettingsPanelBody(
            isLandscape = isLandscape,
            currentVideoStream = currentVideoStream,
            activeResolutionBadge = activeResolutionBadge,
            aspectMode = aspectMode,
            colorPreset = colorPreset,
            playbackSpeed = playbackSpeed,
            sleepTimerMinutes = sleepTimerMinutes,
            repeatMode = repeatMode,
            embeddedTracks = embeddedTracks,
            hasExternalAudio = hasExternalAudio,
            activeAudioLabel = activeAudioLabel,
            audioOffsetMs = audioOffsetMs,
            subtitles = subtitles,
            selectedSubtitle = selectedSubtitle,
            subtitleStyle = subtitleStyle,
            settings = settings,
            isLive = isLive,
            transportType = transportType,
            bufferedMs = bufferedMs,
            bitrateEstimateMbps = bitrateEstimateMbps,
            audioTelemetry = audioTelemetry,
            videoTelemetry = videoTelemetry,
            cacheSummary = cacheSummary,
            torrentTelemetry = torrentTelemetry,
            onSelectAspectMode = onSelectAspectMode,
            onSelectColorPreset = onSelectColorPreset,
            onOpenVideoSource = onOpenVideoSource,
            onSelectEmbeddedTrack = onSelectEmbeddedTrack,
            onOpenSmartAudioMerge = onOpenSmartAudioMerge,
            onDownloadAudioOnly = onDownloadAudioOnly,
            onSelectLocalAudio = onSelectLocalAudio,
            onOpenAudioSync = onOpenAudioSync,
            onRestoreOriginalAudio = onRestoreOriginalAudio,
            onSelectSubtitle = onSelectSubtitle,
            onUpdateSubtitleStyle = onUpdateSubtitleStyle,
            onSelectSpeed = onSelectSpeed,
            onSelectSleepTimer = onSelectSleepTimer,
            onSelectRepeatMode = onSelectRepeatMode,
            onToggleAutoPlayNext = onToggleAutoPlayNext,
            onToggleGesture = onToggleGesture,
            onEnterPip = onEnterPip,
            onSelectBufferProfile = onSelectBufferProfile,
            onClearTempAudioCache = onClearTempAudioCache,
            onDismiss = onDismiss
        )
    }

    if (isLandscape) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onDismiss)
            )
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp),
                color = NoirColors.SurfaceSecondary.copy(alpha = 0.97f),
                border = BorderStroke(0.75.dp, NoirColors.Border),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .widthIn(min = 340.dp, max = 400.dp)
                    .displayCutoutPadding()
            ) {
                content()
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        )
        ModalBottomSheet(
            onDismissRequest = { /* Persistent drawer: only explicit Close [X] dismisses */ },
            sheetState = sheetState,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
            containerColor = NoirColors.SurfaceSecondary,
            contentColor = Color.White,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            dragHandle = null
        ) {
            SheetImmersiveBarsEffect()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 590.dp)
                    .navigationBarsPadding()
            ) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerSettingsPanelBody(
    isLandscape: Boolean,
    currentVideoStream: StreamSource,
    activeResolutionBadge: String?,
    aspectMode: AspectRatioMode,
    colorPreset: VideoColorPreset,
    playbackSpeed: Float,
    sleepTimerMinutes: Int?,
    repeatMode: Int,
    embeddedTracks: List<EmbeddedAudioTrackRef>,
    hasExternalAudio: Boolean,
    activeAudioLabel: String,
    audioOffsetMs: Long,
    subtitles: List<SubtitleTrackInfo>,
    selectedSubtitle: SubtitleTrackInfo?,
    subtitleStyle: SubtitleStyle,
    settings: AppSettings,
    isLive: Boolean,
    transportType: PlaybackTransportType,
    bufferedMs: Long,
    bitrateEstimateMbps: Float?,
    audioTelemetry: AudioVerificationTelemetry,
    videoTelemetry: VideoTelemetry,
    cacheSummary: AudioCacheSummary,
    torrentTelemetry: TorrentTelemetrySnapshot? = null,
    onSelectAspectMode: (AspectRatioMode) -> Unit,
    onSelectColorPreset: (VideoColorPreset) -> Unit,
    onOpenVideoSource: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedAudioTrackRef) -> Unit,
    onOpenSmartAudioMerge: () -> Unit,
    onDownloadAudioOnly: () -> Unit,
    onSelectLocalAudio: () -> Unit,
    onOpenAudioSync: () -> Unit,
    onRestoreOriginalAudio: () -> Unit,
    onSelectSubtitle: (SubtitleTrackInfo?) -> Unit,
    onUpdateSubtitleStyle: ((SubtitleStyle) -> SubtitleStyle) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (Int?) -> Unit,
    onSelectRepeatMode: (Int) -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleGesture: (String, Boolean) -> Unit,
    onEnterPip: () -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onClearTempAudioCache: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    var activeCategory by remember {
        mutableStateOf(PlayerSettingsCategory.VIDEO)
    }
    val aspectModes = listOf(
        AspectRatioMode.FIT,
        AspectRatioMode.FILL,
        AspectRatioMode.ZOOM,
        AspectRatioMode.STRETCH,
        AspectRatioMode.ORIGINAL,
        AspectRatioMode.RATIO_16_9,
        AspectRatioMode.RATIO_4_3,
        AspectRatioMode.RATIO_21_9
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 14.dp)
    ) {
        SheetHeader(
            title = "Player Settings",
            subtitle = if (isLandscape) "Landscape control drawer" else "Video, audio, subtitles & diagnostics",
            onDismiss = onDismiss
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerSettingsCategory.entries.forEach { cat ->
                NoirFilterChip(
                    label = cat.label,
                    selected = activeCategory == cat,
                    onClick = { activeCategory = cat }
                )
            }
        }
        HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (activeCategory) {
                PlayerSettingsCategory.VIDEO -> {
                    if (!isLive) {
                        AudioActionTile(
                            icon = Icons.Default.HighQuality,
                            title = "Video Source (${currentVideoStream.providerName})",
                            subtitle = "Quality: ${activeResolutionBadge ?: currentVideoStream.resolution ?: "Auto"}${currentVideoStream.hdrTag?.let { " · $it" }.orEmpty()}",
                            selected = false,
                            onClick = {
                                onDismiss()
                                onOpenVideoSource()
                            }
                        )
                    }
                    SettingsLabel("ASPECT RATIO")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        aspectModes.forEach { mode ->
                            NoirFilterChip(label = mode.label, selected = aspectMode == mode, onClick = { onSelectAspectMode(mode) })
                        }
                    }
                    SettingsLabel("COLOR ENHANCEMENT")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoColorPreset.entries.forEach { preset ->
                            NoirFilterChip(label = preset.label, selected = colorPreset == preset, onClick = { onSelectColorPreset(preset) })
                        }
                    }
                    SettingsLabel("DECODER INFORMATION")
                    InfoDetailCard(
                        lines = listOf(
                            "Decoder: ${videoTelemetry.decoderName ?: if (settings.hardwareDecoding) "Hardware MediaCodec" else "Software"}",
                            "Codec: ${videoTelemetry.videoCodecLabel ?: currentVideoStream.codec ?: "Auto"}",
                            "Resolution: ${if (videoTelemetry.width > 0) "${videoTelemetry.width}x${videoTelemetry.height}" else activeResolutionBadge ?: "Adapting"}",
                            "Frame Rate: ${videoTelemetry.frameRate?.let { String.format("%.2f fps", it) } ?: "--"}"
                        )
                    )
                }

                PlayerSettingsCategory.AUDIO -> {
                    if (!isLive && embeddedTracks.isNotEmpty()) {
                        SettingsLabel("EMBEDDED AUDIO LANGUAGES")
                        embeddedTracks.forEach { ref ->
                            val isActive = !hasExternalAudio && ref.isSelected
                            AudioActionTile(
                                icon = Icons.Default.Audiotrack,
                                title = ref.info.languageName,
                                subtitle = ref.info.shortFormatBadge ?: ref.info.codec ?: "Embedded Audio",
                                selected = isActive,
                                onClick = {
                                    if (ref.isSupported) onSelectEmbeddedTrack(ref)
                                }
                            )
                        }
                    }

                    if (!isLive) {
                        SettingsLabel("EXTERNAL AUDIO & EXTRACTION")
                        AudioActionTile(
                            icon = Icons.Default.AutoFixHigh,
                            title = "Smart Audio Merge",
                            subtitle = "Active: $activeAudioLabel · Modes: Auto, Stream, Extract & Cache",
                            selected = hasExternalAudio,
                            onClick = {
                                onDismiss()
                                onOpenSmartAudioMerge()
                            }
                        )
                        AudioActionTile(
                            icon = Icons.Default.Download,
                            title = "Download Audio Only",
                            subtitle = "Extract & store full external audio offline for instant replay",
                            selected = false,
                            onClick = {
                                onDismiss()
                                onDownloadAudioOnly()
                            }
                        )
                        AudioActionTile(
                            icon = Icons.Default.FolderOpen,
                            title = "Select Local Audio File",
                            subtitle = "M4A, AAC, AC3, EAC3, MP3, Opus, FLAC, WAV",
                            selected = false,
                            onClick = onSelectLocalAudio
                        )
                        AudioActionTile(
                            icon = Icons.Default.GraphicEq,
                            title = "Audio Synchronization (${if (audioOffsetMs > 0) "+" else ""}${audioOffsetMs} ms)",
                            subtitle = "Audio Earlier / Later delay calibration & Auto Sync",
                            selected = audioOffsetMs != 0L,
                            onClick = {
                                onDismiss()
                                onOpenAudioSync()
                            }
                        )
                        if (hasExternalAudio) {
                            AudioActionTile(
                                icon = Icons.Default.Restore,
                                title = "Restore Original Audio",
                                subtitle = "Switch back to primary source audio track",
                                selected = false,
                                onClick = onRestoreOriginalAudio
                            )
                        }
                    }

                    SettingsLabel("AUDIO TRACK INFORMATION")
                    InfoDetailCard(
                        lines = listOf(
                            "Active Renderer: ${if (audioTelemetry.isVerifiedProducingAudio) "Verified Active" else "Pending / Probing"}",
                            "Decoder: ${audioTelemetry.decoderName ?: "--"}",
                            "Format: ${audioTelemetry.inputFormatLabel ?: activeAudioLabel}",
                            "Sample Rate / Ch: ${audioTelemetry.sampleRateHz?.let { "${it} Hz" } ?: "--"} · ${audioTelemetry.channelCount?.let { "${it}ch" } ?: "--"}"
                        )
                    )
                }

                PlayerSettingsCategory.SUBTITLES -> {
                    if (!isLive) {
                        SettingsLabel("SUBTITLE TRACK")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NoirFilterChip(label = "Off", selected = selectedSubtitle == null, onClick = { onSelectSubtitle(null) })
                            subtitles.take(12).forEach { sub ->
                                NoirFilterChip(label = sub.label, selected = selectedSubtitle?.id == sub.id, onClick = { onSelectSubtitle(sub) })
                            }
                        }
                    }
                    SettingsLabel("SUBTITLE SIZE (${subtitleStyle.fontSizeSp.toInt()} sp)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(14f, 16f, 18f, 22f, 26f).forEach { sz ->
                            NoirFilterChip(label = "${sz.toInt()}sp", selected = subtitleStyle.fontSizeSp == sz, onClick = {
                                onUpdateSubtitleStyle { it.copy(fontSizeSp = sz) }
                            })
                        }
                    }
                    SettingsLabel("SUBTITLE COLOUR")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("#FFFFFF" to "White", "#FACC15" to "Yellow", "#38BDF8" to "Cyan", "#4ADE80" to "Green").forEach { (hex, name) ->
                            NoirFilterChip(label = name, selected = subtitleStyle.textColorHex.equals(hex, true), onClick = {
                                onUpdateSubtitleStyle { it.copy(textColorHex = hex) }
                            })
                        }
                    }
                    SettingsLabel("SUBTITLE POSITION (BOTTOM OFFSET)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(18 to "Low", 36 to "Standard", 64 to "Raised", 92 to "High").forEach { (pad, lbl) ->
                            NoirFilterChip(label = lbl, selected = subtitleStyle.bottomPaddingDp == pad, onClick = {
                                onUpdateSubtitleStyle { it.copy(bottomPaddingDp = pad) }
                            })
                        }
                    }
                    SettingsLabel("SUBTITLE SYNCHRONIZATION (${subtitleStyle.syncOffsetMs} ms)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-500L, -100L, 0L, 100L, 500L).forEach { step ->
                            val label = if (step == 0L) "Reset 0ms" else if (step > 0) "+${step}ms" else "${step}ms"
                            NoirFilterChip(label = label, selected = step == 0L && subtitleStyle.syncOffsetMs == 0L, onClick = {
                                onUpdateSubtitleStyle {
                                    it.copy(syncOffsetMs = if (step == 0L) 0L else (it.syncOffsetMs + step).coerceIn(-10_000L, 10_000L))
                                }
                            })
                        }
                    }
                }

                PlayerSettingsCategory.PLAYBACK -> {
                    if (!isLive) {
                        SettingsLabel("PLAYBACK SPEED")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                                NoirFilterChip(label = "${spd}x", selected = playbackSpeed == spd, onClick = { onSelectSpeed(spd) })
                            }
                        }
                        SettingsLabel("REPEAT MODE")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Player.REPEAT_MODE_OFF to "Off",
                                Player.REPEAT_MODE_ONE to "Repeat Current",
                                Player.REPEAT_MODE_ALL to "Repeat Queue"
                            ).forEach { (mode, lbl) ->
                                NoirFilterChip(label = lbl, selected = repeatMode == mode, onClick = { onSelectRepeatMode(mode) })
                            }
                        }
                    }
                    SettingsLabel("SLEEP TIMER")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to "Off", 15 to "15m", 30 to "30m", 60 to "60m", 90 to "90m").forEach { (mins, lbl) ->
                            NoirFilterChip(label = lbl, selected = sleepTimerMinutes == mins, onClick = { onSelectSleepTimer(mins) })
                        }
                    }
                    if (!isLive) {
                        NoirSwitchRow("Auto-play Next Episode", checked = settings.autoPlayNextEpisode, onCheckedChange = onToggleAutoPlayNext)
                    }
                    AudioActionTile(
                        icon = Icons.Default.PictureInPictureAlt,
                        title = "Picture-in-Picture",
                        subtitle = "Continue watching in floating mini window",
                        selected = false,
                        onClick = {
                            onDismiss()
                            onEnterPip()
                        }
                    )
                    SettingsLabel("GESTURE CONTROLS")
                    NoirSwitchRow("Left Swipe Brightness", checked = settings.gestures.brightnessSwipe, onCheckedChange = { onToggleGesture("brightness", it) })
                    NoirSwitchRow("Right Swipe Volume", checked = settings.gestures.volumeSwipe, onCheckedChange = { onToggleGesture("volume", it) })
                    NoirSwitchRow("Double-tap Seek (±10s)", checked = settings.gestures.doubleTapSeek, onCheckedChange = { onToggleGesture("double_tap", it) })
                    NoirSwitchRow("Horizontal Swipe Seek", checked = settings.gestures.horizontalSeek, onCheckedChange = { onToggleGesture("horizontal_seek", it) })
                    NoirSwitchRow("Long-press 2x Speed", checked = settings.gestures.longPressSpeed, onCheckedChange = { onToggleGesture("long_press", it) })
                    NoirSwitchRow("Pinch to Zoom", checked = settings.gestures.pinchZoom, onCheckedChange = { onToggleGesture("pinch_zoom", it) })
                }

                PlayerSettingsCategory.ADVANCED -> {
                    SettingsLabel("STREAM & CODEC DETAILS")
                    InfoDetailCard(
                        lines = listOf(
                            "Provider: ${currentVideoStream.providerName}",
                            "Transport: ${transportType.name} · Format: ${currentVideoStream.format.name}",
                            "Video: ${videoTelemetry.videoCodecLabel ?: currentVideoStream.codec ?: "Auto"} (${videoTelemetry.decoderName ?: "Pending"})",
                            "Audio: ${audioTelemetry.inputFormatLabel ?: activeAudioLabel} (${audioTelemetry.decoderName ?: "Pending"})"
                        )
                    )
                    SettingsLabel("NETWORK & BUFFER HEALTH")
                    InfoDetailCard(
                        lines = listOf(
                            "Buffered Ahead: ${TimeFormatters.formatDurationMs(bufferedMs)}",
                            "Bitrate Estimate: ${bitrateEstimateMbps?.let { String.format("%.2f Mbps", it) } ?: "--"}",
                            "Audio Underruns: ${audioTelemetry.underrunCount}"
                        )
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BufferProfile.entries.forEach { prof ->
                            NoirFilterChip(label = prof.name.replace('_', ' '), selected = settings.bufferProfile == prof, onClick = {
                                onSelectBufferProfile(prof)
                            })
                        }
                    }
                    if (currentVideoStream.isTorrent) {
                        SettingsLabel("TORRENT STATISTICS")
                        InfoDetailCard(
                            lines = listOf(
                                "File: ${torrentTelemetry?.selectedFileName ?: currentVideoStream.fileName ?: currentVideoStream.title}",
                                "Peers: ${torrentTelemetry?.connectedPeers ?: 0} connected (${torrentTelemetry?.connectedSeeders ?: 0}S) · Reported: ${currentVideoStream.seeders ?: "--"}",
                                "Speed: ${TimeFormatters.formatBytes(torrentTelemetry?.downloadRateBytesPerSec ?: 0L)}/s · Cached: ${TimeFormatters.formatBytes(torrentTelemetry?.contiguousHeadBytes ?: 0L)}",
                                "Pieces: ${torrentTelemetry?.availablePieceCount ?: 0}/${torrentTelemetry?.totalFilePieces ?: 0} · Tracker: ${torrentTelemetry?.trackerStatus ?: "--"}"
                            )
                        )
                    }
                    SettingsLabel("EXTERNAL AUDIO CACHE (${String.format("%.1f MB", cacheSummary.temporaryBytes / (1024.0 * 1024.0))})")
                    AudioActionTile(
                        icon = Icons.Default.DeleteOutline,
                        title = "Clear Temporary Audio Cache",
                        subtitle = "${cacheSummary.temporaryCount} temp file(s) · Active track & offline downloads protected",
                        selected = false,
                        onClick = onClearTempAudioCache
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = NoirColors.TextTertiary
    )
}

@Composable
private fun InfoDetailCard(lines: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NoirColors.Card)
            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        lines.forEach { line ->
            Text(
                text = line,
                fontSize = 11.5.sp,
                color = NoirColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsBottomSheet(
    aspectMode: AspectRatioMode,
    colorPreset: VideoColorPreset,
    playbackSpeed: Float,
    sleepTimerMinutes: Int?,
    settings: AppSettings,
    isLive: Boolean,
    onSelectAspectMode: (AspectRatioMode) -> Unit,
    onSelectColorPreset: (VideoColorPreset) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (Int?) -> Unit,
    onToggleGesture: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    val aspectModes = listOf(
        AspectRatioMode.FIT,
        AspectRatioMode.FILL,
        AspectRatioMode.ZOOM,
        AspectRatioMode.STRETCH,
        AspectRatioMode.ORIGINAL,
        AspectRatioMode.RATIO_16_9,
        AspectRatioMode.RATIO_4_3
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        SheetImmersiveBarsEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "Player Settings",
                subtitle = "Display, aspect ratio & touch gestures",
                onDismiss = onDismiss
            )
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("ASPECT RATIO", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    aspectModes.forEach { mode ->
                        NoirFilterChip(
                            label = mode.label,
                            selected = aspectMode == mode,
                            onClick = { onSelectAspectMode(mode) }
                        )
                    }
                }

                if (!isLive) {
                    Text("PLAYBACK SPEED", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                            NoirFilterChip(
                                label = "${spd}x",
                                selected = playbackSpeed == spd,
                                onClick = { onSelectSpeed(spd) }
                            )
                        }
                    }
                }

                Text("COLOR PRESET", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoColorPreset.entries.forEach { preset ->
                        NoirFilterChip(
                            label = preset.label,
                            selected = colorPreset == preset,
                            onClick = { onSelectColorPreset(preset) }
                        )
                    }
                }

                Text("SLEEP TIMER", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(null to "Off", 15 to "15m", 30 to "30m", 60 to "60m", 90 to "90m").forEach { (mins, label) ->
                        NoirFilterChip(
                            label = label,
                            selected = sleepTimerMinutes == mins,
                            onClick = { onSelectSleepTimer(mins) }
                        )
                    }
                }
            }

            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                text = "GESTURES",
                style = MaterialTheme.typography.labelSmall,
                color = NoirColors.TextTertiary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            NoirSwitchRow(
                title = "Left Swipe Brightness",
                checked = settings.gestures.brightnessSwipe,
                onCheckedChange = { onToggleGesture("brightness", it) }
            )
            NoirSwitchRow(
                title = "Right Swipe Volume",
                checked = settings.gestures.volumeSwipe,
                onCheckedChange = { onToggleGesture("volume", it) }
            )
            NoirSwitchRow(
                title = "Double-tap Seek (±10s)",
                checked = settings.gestures.doubleTapSeek,
                onCheckedChange = { onToggleGesture("double_tap", it) }
            )
            NoirSwitchRow(
                title = "Horizontal Swipe Seek",
                checked = settings.gestures.horizontalSeek,
                onCheckedChange = { onToggleGesture("horizontal_seek", it) }
            )
            NoirSwitchRow(
                title = "Long-press 2x Speed",
                checked = settings.gestures.longPressSpeed,
                onCheckedChange = { onToggleGesture("long_press", it) }
            )
            NoirSwitchRow(
                title = "Pinch to Zoom",
                checked = settings.gestures.pinchZoom,
                onCheckedChange = { onToggleGesture("pinch_zoom", it) }
            )
        }
    }
}

@Composable
private fun SheetHeader(
    title: String,
    subtitle: String? = null,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    actionDesc: String? = null,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onAction != null && actionIcon != null) {
            IconButton(onClick = onAction) {
                Icon(actionIcon, contentDescription = actionDesc, tint = NoirColors.TextSecondary)
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
        }
    }
}

@Composable
private fun AudioActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentSoft.copy(alpha = 0.45f) else NoirColors.Card,
        border = BorderStroke(if (selected) 1.2.dp else 0.75.dp, if (selected) accent else NoirColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent.copy(alpha = 0.22f) else NoirColors.Elevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) accent else Color.White, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = NoirColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = "Selected", tint = accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}
