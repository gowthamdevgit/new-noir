package com.company.noir.presentation.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.VideoColorPreset
import com.company.noir.player.EmbeddedAudioTrackRef
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors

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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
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
    embeddedTracks: List<EmbeddedAudioTrackRef>,
    candidateStreams: List<StreamSource>,
    compatibilityWarning: String?,
    onSelectOriginalAudio: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedAudioTrackRef) -> Unit,
    onSelectExternalStream: (StreamSource, String) -> Unit,
    onImportLocalAudio: () -> Unit,
    onOpenAudioSync: () -> Unit,
    onResetToOriginalAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val externalCandidates = ExternalAudioMatcher.inspectCandidateAudioStreams(
        streams = candidateStreams,
        currentVideoId = currentVideoId
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "Audio Source",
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
                    icon = Icons.Default.Audiotrack,
                    title = "Original Audio",
                    subtitle = "Use default embedded audio from $currentVideoLabel",
                    selected = !hasExternalAudio,
                    onClick = onSelectOriginalAudio
                )
                AudioActionTile(
                    icon = Icons.Default.FolderOpen,
                    title = "Import Local Audio File",
                    subtitle = "Load AAC, AC3, EAC3, FLAC, Opus, MP3, DTS from device",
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
                if (hasExternalAudio) {
                    AudioActionTile(
                        icon = Icons.Default.Restore,
                        title = "Reset to Original Audio",
                        subtitle = "Disable external audio merge and restore Source 1 track",
                        selected = false,
                        onClick = onResetToOriginalAudio
                    )
                }
            }

            // Embedded Audio Tracks
            if (embeddedTracks.isNotEmpty() && !hasExternalAudio) {
                HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                Text(
                    text = "EMBEDDED AUDIO TRACKS",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    embeddedTracks.forEach { ref ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (ref.isSelected) accentSoft.copy(alpha = 0.45f) else NoirColors.Card)
                                .border(
                                    0.75.dp,
                                    if (ref.isSelected) accent else NoirColors.Border,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectEmbeddedTrack(ref) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = ref.info.languageName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (ref.info.isTamil) TamilAudioBadge()
                                }
                                Text(
                                    text = ref.info.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (ref.isSelected) {
                                Icon(Icons.Default.Check, contentDescription = "Selected", tint = accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // External Audio from Another Stream (Tamil prioritized)
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "SELECT AUDIO FROM ANOTHER STREAM",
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
    onSetOffsetMs: (Long) -> Unit,
    onAutoSync: () -> Unit,
    onResetSync: () -> Unit,
    onRestoreOriginalAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                title = "Audio Synchronization",
                subtitle = "Saved per movie, episode & source combination",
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

                // Slider -5000ms .. +5000ms
                Column {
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
                        Text("-5000ms", fontSize = 10.sp, color = NoirColors.TextTertiary)
                        Text("0ms", fontSize = 10.sp, color = NoirColors.TextTertiary)
                        Text("+5000ms", fontSize = 10.sp, color = NoirColors.TextTertiary)
                    }
                }

                // Fine & coarse nudge buttons: -10/+10, -50/+50, -100/+100, -500/+500
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(-500L, -100L, -50L, -10L, 10L, 50L, 100L, 500L).forEach { delta ->
                        OutlinedButton(
                            onClick = { onSetOffsetMs((audioOffsetMs + delta).coerceIn(-5000L, 5000L)) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (delta > 0) "+${delta}ms" else "${delta}ms",
                                fontSize = 11.sp,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAutoSync,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Sync", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onResetSync,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Sync, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Sync", color = Color.White, maxLines = 1, softWrap = false, fontSize = 12.sp)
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
                    text = "Positive delay buffers PCM audio on the active player clock. Negative delay clips leading external audio samples. Encoded passthrough (raw AC3/EAC3/DTS) may bypass PCM delay on some devices.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = NoirColors.TextTertiary
                )
            }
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
