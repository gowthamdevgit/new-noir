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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.SmartAudioMergeMode
import com.company.noir.data.model.StreamSource
import com.company.noir.player.AudioPrepPhase
import com.company.noir.player.ExternalAudioPrepState
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartAudioMergeSheet(
    currentVideoStream: StreamSource,
    currentVideoQualityLabel: String,
    candidateStreams: List<StreamSource>,
    activeExternalStream: StreamSource?,
    hasExternalAudio: Boolean,
    activeAudioLabel: String,
    audioOffsetMs: Long,
    initialMode: SmartAudioMergeMode,
    initialLanguage: String,
    prepState: ExternalAudioPrepState,
    onInspectCandidate: (StreamSource) -> Unit,
    onPrepareAudio: (StreamSource, SmartAudioMergeMode, String, String?, Boolean) -> Unit,
    onMergeAndPlay: (StreamSource, SmartAudioMergeMode, String, String?, Boolean) -> Unit,
    onApplyPreparedNow: (StreamSource, ExternalAudioPrepState) -> Unit,
    onCancelPreparation: () -> Unit,
    onPickLocalAudio: () -> Unit,
    onOpenManualSync: () -> Unit,
    onRestoreOriginalAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val externalCandidates = remember(candidateStreams, currentVideoStream.id) {
        ExternalAudioMatcher.inspectCandidateAudioStreams(
            streams = candidateStreams,
            currentVideoId = currentVideoStream.id
        )
    }

    var selectedCandidate by remember(activeExternalStream?.id, externalCandidates) {
        mutableStateOf(
            activeExternalStream
                ?: externalCandidates.firstOrNull()?.first
        )
    }
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }
    var targetLanguage by remember(initialLanguage) { mutableStateOf(initialLanguage.ifBlank { "Tamil" }) }
    var selectedTrackId by remember(prepState.discoveredTracks) {
        mutableStateOf(
            prepState.selectedTrack?.id
                ?: prepState.discoveredTracks.firstOrNull {
                    it.isSupported && ExternalAudioMatcher.matchesPreferredLanguage(it, targetLanguage)
                }?.id
                ?: prepState.discoveredTracks.firstOrNull { it.isSupported }?.id
        )
    }
    var autoSyncEnabled by remember { mutableStateOf(true) }

    LaunchedEffect(selectedCandidate?.id) {
        val candidate = selectedCandidate ?: return@LaunchedEffect
        if (selectedMode != SmartAudioMergeMode.LOCAL_FILE) {
            onInspectCandidate(candidate)
        }
    }

    val isPreparing = prepState.phase == AudioPrepPhase.CONNECTING ||
        prepState.phase == AudioPrepPhase.DETECTING_TRACKS ||
        prepState.phase == AudioPrepPhase.EXTRACTING ||
        prepState.phase == AudioPrepPhase.TRANSCODING_COMPAT ||
        prepState.phase == AudioPrepPhase.PREPARING_BUFFER ||
        prepState.phase == AudioPrepPhase.ANALYSING_SYNC ||
        prepState.phase == AudioPrepPhase.APPLYING_TIMESTAMP_CORRECTION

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
                .padding(top = 14.dp, bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SMART AUDIO MERGE",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = if (hasExternalAudio) "Active: $activeAudioLabel" else "Preserve original video & merge another language track",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                }
            }
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Current Video vs Selected External Audio Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("CURRENT VIDEO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NoirColors.TextTertiary)
                        val vSpecs = listOfNotNull(
                            currentVideoQualityLabel.takeIf { it.isNotBlank() },
                            currentVideoStream.hdrTag,
                            currentVideoStream.codec
                        ).joinToString(" · ").ifBlank { "Primary Video" }
                        Text(vSpecs, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(currentVideoStream.providerName, fontSize = 11.sp, color = NoirColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    val activeCandidateInfo = externalCandidates.firstOrNull { it.first.id == selectedCandidate?.id }?.second
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentSoft.copy(alpha = 0.25f))
                            .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("SELECTED AUDIO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent)
                        val chosenTrack = prepState.selectedTrack
                        val aSpecs = if (selectedMode == SmartAudioMergeMode.LOCAL_FILE) {
                            "Local Storage File"
                        } else {
                            listOfNotNull(
                                chosenTrack?.languageName ?: activeCandidateInfo?.languageName ?: targetLanguage,
                                prepState.audioCodec ?: activeCandidateInfo?.codec,
                                prepState.audioChannels ?: activeCandidateInfo?.channels
                            ).joinToString(" · ").ifBlank { "Select source" }
                        }
                        Text(aSpecs, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (selectedMode == SmartAudioMergeMode.LOCAL_FILE) "SAF Audio"
                            else selectedCandidate?.providerName ?: "No Source 2 chosen",
                            fontSize = 11.sp,
                            color = NoirColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Candidate Source 2 Picker
                if (externalCandidates.isNotEmpty() && selectedMode != SmartAudioMergeMode.LOCAL_FILE) {
                    Text("SOURCE 2 CANDIDATES", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        externalCandidates.forEach { (stream, info) ->
                            val isSel = selectedCandidate?.id == stream.id
                            Surface(
                                onClick = { selectedCandidate = stream },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) accentSoft.copy(alpha = 0.45f) else NoirColors.Card,
                                border = BorderStroke(if (isSel) 1.2.dp else 0.75.dp, if (isSel) accent else NoirColors.Border)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "${stream.providerName} · ${info.languageName}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (info.isTamil) {
                                            MediaBadge("TA", tone = BadgeTone.ACCENT)
                                        }
                                    }
                                    val sub = listOfNotNull(
                                        stream.resolution,
                                        info.codec,
                                        info.channels,
                                        stream.sizeLabel
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, fontSize = 10.5.sp, color = NoirColors.TextSecondary, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                } else if (externalCandidates.isEmpty()) {
                    Text(
                        text = "No secondary HTTP stream candidates detected for this title. You can still load a local Tamil/other audio file below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary
                    )
                }

                // Audio Playback Method (All 5 Modes)
                Text("AUDIO PLAYBACK METHOD", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmartAudioMergeMode.entries.forEach { mode ->
                        val active = selectedMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) accentSoft.copy(alpha = 0.35f) else NoirColors.Card)
                                .border(0.75.dp, if (active) accent else NoirColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable {
                                    if (mode == SmartAudioMergeMode.LOCAL_FILE) {
                                        onPickLocalAudio()
                                    } else {
                                        selectedMode = mode
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (active) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (active) accent else NoirColors.TextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text(mode.subtitle, fontSize = 11.sp, color = NoirColors.TextTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Audio Language / Discovered Tracks inside Source 2
                if (selectedMode != SmartAudioMergeMode.LOCAL_FILE) {
                    Text("AUDIO LANGUAGE", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                    if (prepState.discoveredTracks.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            prepState.discoveredTracks.forEach { track ->
                                val selected = (selectedTrackId == track.id) ||
                                    (selectedTrackId == null && ExternalAudioMatcher.matchesPreferredLanguage(track, targetLanguage))
                                FilterChipBadge(
                                    label = buildString {
                                        append(track.languageName)
                                        track.shortFormatBadge?.let { append(" · $it") }
                                        if (!track.isSupported) append(" (Compat)")
                                    },
                                    selected = selected,
                                    accent = accent,
                                    onClick = {
                                        selectedTrackId = track.id
                                        targetLanguage = track.languageName
                                    }
                                )
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Tamil", "Telugu", "Malayalam", "Hindi", "English").forEach { lang ->
                                FilterChipBadge(
                                    label = lang,
                                    selected = targetLanguage.equals(lang, true),
                                    accent = accent,
                                    onClick = { targetLanguage = lang }
                                )
                            }
                        }
                    }
                }

                // Live Preparation Progress & Measurable Telemetry
                if (prepState.phase != AudioPrepPhase.IDLE) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NoirColors.Card)
                            .border(
                                0.75.dp,
                                when (prepState.phase) {
                                    AudioPrepPhase.FAILED -> NoirColors.Error.copy(alpha = 0.6f)
                                    AudioPrepPhase.READY -> NoirColors.Success.copy(alpha = 0.55f)
                                    else -> NoirColors.Border
                                },
                                RoundedCornerShape(14.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prepState.stepMessage.ifBlank { prepState.phase.name },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when (prepState.phase) {
                                    AudioPrepPhase.FAILED -> Color(0xFFF87171)
                                    AudioPrepPhase.READY -> NoirColors.Success
                                    else -> Color.White
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (prepState.progressFraction > 0f) {
                                Text(
                                    text = "${(prepState.progressFraction * 100).toInt()}%",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }

                        if (isPreparing) {
                            if (prepState.progressFraction > 0f) {
                                LinearProgressIndicator(
                                    progress = { prepState.progressFraction.coerceIn(0f, 1f) },
                                    color = accent,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = accent,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }

                        val stats = buildList {
                            prepState.audioCodec?.let { add(it) }
                            prepState.audioBitrateKbps?.let { add("${it} kbps") }
                            prepState.audioChannels?.let { add(it) }
                            if (prepState.downloadedBytes > 0L) {
                                val dl = formatBytesCompact(prepState.downloadedBytes)
                                val tot = prepState.totalBytesKnown?.let { " / ${formatBytesCompact(it)}" }.orEmpty()
                                add("$dl$tot")
                            }
                            if (prepState.cachedDurationMs > 0L) {
                                add("Cached ${TimeFormatters.formatDurationMs(prepState.cachedDurationMs)}")
                            }
                            if (prepState.networkBytesPerSec > 0L) {
                                add("${formatBytesCompact(prepState.networkBytesPerSec)}/s")
                            }
                            prepState.detectedOffsetMs?.let {
                                add("Offset ${if (it > 0) "+" else ""}${it}ms")
                            }
                        }
                        if (stats.isNotEmpty()) {
                            Text(
                                text = stats.joinToString(" · "),
                                fontSize = 11.sp,
                                color = NoirColors.TextSecondary
                            )
                        }

                        prepState.interleaveBandwidthWarning?.let { warn ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, null, tint = NoirColors.Warning, modifier = Modifier.size(15.dp))
                                Text(warn, fontSize = 11.sp, color = Color(0xFFFDE68A))
                            }
                        }

                        prepState.syncDetail?.let { sd ->
                            Text(sd, fontSize = 11.sp, color = NoirColors.TextSecondary)
                        }

                        prepState.errorMessage?.let { err ->
                            Text(err, fontSize = 11.5.sp, color = Color(0xFFFCA5A5))
                            if (prepState.suggestedFallbacks.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    prepState.suggestedFallbacks.forEach { action ->
                                        OutlinedButton(
                                            onClick = {
                                                val cand = selectedCandidate
                                                when (action) {
                                                    "Retry" -> if (cand != null) onPrepareAudio(cand, selectedMode, targetLanguage, selectedTrackId, autoSyncEnabled)
                                                    "Use Direct Audio Streaming" -> {
                                                        selectedMode = SmartAudioMergeMode.DIRECT_STREAM
                                                        if (cand != null) onMergeAndPlay(cand, SmartAudioMergeMode.DIRECT_STREAM, targetLanguage, selectedTrackId, autoSyncEnabled)
                                                    }
                                                    "Download Audio Only" -> {
                                                        selectedMode = SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY
                                                        if (cand != null) onPrepareAudio(cand, SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY, targetLanguage, selectedTrackId, autoSyncEnabled)
                                                    }
                                                    "Select Local Audio" -> onPickLocalAudio()
                                                    "Restore Original Audio" -> onRestoreOriginalAudio()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(action, fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Synchronization Controls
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Synchronization", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text(
                            text = "Audio Delay: ${if (audioOffsetMs > 0) "+" else ""}${audioOffsetMs} ms · Waveform + PTS lock",
                            fontSize = 11.sp,
                            color = NoirColors.TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenManualSync,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Manual Sync", fontSize = 11.sp, color = Color.White)
                        }
                        Switch(
                            checked = autoSyncEnabled,
                            onCheckedChange = { autoSyncEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                        )
                    }
                }
            }

            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            // Bottom Action Buttons: [Prepare Audio / Cancel], [Merge & Play], [Restore Original Audio]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPreparing) {
                    OutlinedButton(
                        onClick = onCancelPreparation,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Error.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Cancel", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (selectedMode == SmartAudioMergeMode.LOCAL_FILE) {
                                onPickLocalAudio()
                            } else {
                                selectedCandidate?.let {
                                    onPrepareAudio(it, selectedMode, targetLanguage, selectedTrackId, autoSyncEnabled)
                                }
                            }
                        },
                        enabled = selectedCandidate != null || selectedMode == SmartAudioMergeMode.LOCAL_FILE,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Prepare Audio", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                Button(
                    onClick = {
                        if (selectedMode == SmartAudioMergeMode.LOCAL_FILE) {
                            onPickLocalAudio()
                        } else {
                            val cand = selectedCandidate ?: return@Button
                            if (prepState.isReadyToPlay && prepState.selectedTrack?.id == selectedTrackId) {
                                onApplyPreparedNow(cand, prepState)
                            } else {
                                onMergeAndPlay(cand, selectedMode, targetLanguage, selectedTrackId, autoSyncEnabled)
                            }
                        }
                    },
                    enabled = (selectedCandidate != null || selectedMode == SmartAudioMergeMode.LOCAL_FILE) && !isPreparing,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.25f).height(46.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Merge & Play", fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            if (hasExternalAudio) {
                OutlinedButton(
                    onClick = onRestoreOriginalAudio,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, NoirColors.BorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Restore, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore Original Audio", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun FilterChipBadge(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else NoirColors.Card,
        border = BorderStroke(if (selected) 1.1.dp else 0.75.dp, if (selected) accent else NoirColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (selected) {
                Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(14.dp))
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
