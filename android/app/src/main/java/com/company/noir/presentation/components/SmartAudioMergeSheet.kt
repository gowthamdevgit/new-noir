package com.company.noir.presentation.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.TimeFormatters
import com.company.noir.data.local.SavedExternalAudioEntity
import com.company.noir.data.model.SmartAudioMergeMode
import com.company.noir.data.model.StreamSource
import com.company.noir.player.AudioPrepPhase
import com.company.noir.player.ExternalAudioPrepState
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import java.util.Locale

private enum class ExternalAudioFilter(val label: String) {
    RECOMMENDED("Recommended"),
    COMPATIBLE("Compatible"),
    MULTI_AUDIO("Multi Audio"),
    BEST_QUALITY("Best Audio Quality"),
    FASTEST("Fastest Preparation")
}

@OptIn(ExperimentalMaterial3Api::class)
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
    onDismiss: () -> Unit,
    currentMovieTitle: String = "",
    currentMoviePosterUrl: String? = null,
    currentMovieDurationMs: Long = 0L,
    savedAudioTracks: List<SavedExternalAudioEntity> = emptyList(),
    onUseSavedAudio: (SavedExternalAudioEntity) -> Unit = {},
    onDeleteSavedAudio: (SavedExternalAudioEntity) -> Unit = {}
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current

    val content: @Composable (Modifier) -> Unit = { containerModifier ->
        ExternalAudioModalContent(
            modifier = containerModifier,
            accent = accent,
            accentSoft = accentSoft,
            currentVideoStream = currentVideoStream,
            currentVideoQualityLabel = currentVideoQualityLabel,
            currentMovieTitle = currentMovieTitle,
            currentMoviePosterUrl = currentMoviePosterUrl,
            currentMovieDurationMs = currentMovieDurationMs,
            candidateStreams = candidateStreams,
            activeExternalStream = activeExternalStream,
            hasExternalAudio = hasExternalAudio,
            activeAudioLabel = activeAudioLabel,
            audioOffsetMs = audioOffsetMs,
            initialMode = initialMode,
            initialLanguage = initialLanguage,
            prepState = prepState,
            savedAudioTracks = savedAudioTracks,
            onInspectCandidate = onInspectCandidate,
            onPrepareAudio = onPrepareAudio,
            onMergeAndPlay = onMergeAndPlay,
            onApplyPreparedNow = onApplyPreparedNow,
            onCancelPreparation = onCancelPreparation,
            onPickLocalAudio = onPickLocalAudio,
            onOpenManualSync = onOpenManualSync,
            onRestoreOriginalAudio = onRestoreOriginalAudio,
            onUseSavedAudio = onUseSavedAudio,
            onDeleteSavedAudio = onDeleteSavedAudio,
            onDismiss = onDismiss
        )
    }

    if (isLandscape) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Semi-transparent dark scrim keeping video visible behind (tap outside does not dismiss)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
            )
            AnimatedVisibility(
                visible = true,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(0.55f)
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                    color = NoirColors.SurfaceSecondary.copy(alpha = 0.96f),
                    contentColor = Color.White,
                    shadowElevation = 24.dp,
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    content(Modifier.fillMaxSize())
                }
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { target -> target != SheetValue.Hidden }
        )
        ModalBottomSheet(
            onDismissRequest = { /* Persistent drawer: only explicit Close [X] dismisses */ },
            sheetState = sheetState,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            containerColor = NoirColors.SurfaceSecondary,
            contentColor = Color.White,
            dragHandle = null
        ) {
            SheetImmersiveBarsEffect()
            content(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = (configuration.screenHeightDp * 0.88f).dp)
                    .navigationBarsPadding()
            )
        }
    }
}

@Composable
private fun ExternalAudioModalContent(
    modifier: Modifier,
    accent: Color,
    accentSoft: Color,
    currentVideoStream: StreamSource,
    currentVideoQualityLabel: String,
    currentMovieTitle: String,
    currentMoviePosterUrl: String?,
    currentMovieDurationMs: Long,
    candidateStreams: List<StreamSource>,
    activeExternalStream: StreamSource?,
    hasExternalAudio: Boolean,
    activeAudioLabel: String,
    audioOffsetMs: Long,
    initialMode: SmartAudioMergeMode,
    initialLanguage: String,
    prepState: ExternalAudioPrepState,
    savedAudioTracks: List<SavedExternalAudioEntity>,
    onInspectCandidate: (StreamSource) -> Unit,
    onPrepareAudio: (StreamSource, SmartAudioMergeMode, String, String?, Boolean) -> Unit,
    onMergeAndPlay: (StreamSource, SmartAudioMergeMode, String, String?, Boolean) -> Unit,
    onApplyPreparedNow: (StreamSource, ExternalAudioPrepState) -> Unit,
    onCancelPreparation: () -> Unit,
    onPickLocalAudio: () -> Unit,
    onOpenManualSync: () -> Unit,
    onRestoreOriginalAudio: () -> Unit,
    onUseSavedAudio: (SavedExternalAudioEntity) -> Unit,
    onDeleteSavedAudio: (SavedExternalAudioEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Streams", "Saved Audio", "Sync")
    val languages = remember { listOf("All", "Tamil", "Telugu", "Malayalam", "Hindi", "English") }

    var selectedLangFilter by remember {
        mutableStateOf(
            languages.firstOrNull { it.equals(initialLanguage, ignoreCase = true) } ?: "All"
        )
    }
    var selectedSortFilter by remember { mutableStateOf(ExternalAudioFilter.RECOMMENDED) }
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }

    val allCandidates = remember(candidateStreams, currentVideoStream.id) {
        ExternalAudioMatcher.inspectCandidateAudioStreams(
            streams = candidateStreams,
            currentVideoId = currentVideoStream.id
        )
    }

    val filteredCandidates = remember(allCandidates, selectedLangFilter, selectedSortFilter) {
        val byLang = if (selectedLangFilter == "All") {
            allCandidates
        } else {
            allCandidates.filter { (_, info) ->
                info.languageName?.contains(selectedLangFilter, ignoreCase = true) == true
            }
        }
        when (selectedSortFilter) {
            ExternalAudioFilter.RECOMMENDED -> byLang
            ExternalAudioFilter.COMPATIBLE -> byLang.filter { it.second.isSupported || it.second.codec != null }
            ExternalAudioFilter.MULTI_AUDIO -> byLang.filter {
                it.first.title.contains("multi", ignoreCase = true) ||
                    it.first.title.contains("dual", ignoreCase = true)
            }
            ExternalAudioFilter.BEST_QUALITY -> byLang.sortedByDescending { it.second.codec?.contains("EAC3", true) == true || it.second.codec?.contains("ATMOS", true) == true }
            ExternalAudioFilter.FASTEST -> byLang.sortedByDescending { it.second.isExternalStream }
        }.ifEmpty { byLang }
    }

    var selectedCandidate by remember(activeExternalStream?.id, allCandidates) {
        mutableStateOf(activeExternalStream ?: allCandidates.firstOrNull()?.first)
    }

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

    val targetLang = if (selectedLangFilter == "All") initialLanguage.ifBlank { "Tamil" } else selectedLangFilter

    Column(modifier = modifier) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "External Audio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = if (hasExternalAudio) "Active: $activeAudioLabel"
                    else "Choose an audio track from another source.",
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

        // Tabs
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = accent
                )
            },
            divider = { HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp) }
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = if (index == 1 && savedAudioTracks.isNotEmpty()) "$title (${savedAudioTracks.size})" else title,
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == index) Color.White else NoirColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        // Scrollable Body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Preparation Progress Card (shown whenever active or ready)
            if (isPreparing || prepState.phase == AudioPrepPhase.READY || prepState.phase == AudioPrepPhase.FAILED) {
                PreparationProgressCard(
                    prepState = prepState,
                    accent = accent,
                    onCancel = onCancelPreparation,
                    onPlayWhenReady = {
                        selectedCandidate?.let { onApplyPreparedNow(it, prepState) }
                    },
                    onStreamDirectly = {
                        selectedCandidate?.let {
                            onMergeAndPlay(it, SmartAudioMergeMode.DIRECT_STREAM, targetLang, prepState.selectedTrack?.id, true)
                        }
                    }
                )
            }

            when (selectedTab) {
                0 -> {
                    // Compact Current Video Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = NoirColors.Card,
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 44.dp, height = 62.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NoirColors.SurfaceSecondary),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!currentMoviePosterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = currentMoviePosterUrl,
                                        contentDescription = currentMovieTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.Audiotrack, null, tint = NoirColors.TextTertiary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("CURRENT VIDEO", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = NoirColors.TextTertiary)
                                Text(
                                    text = currentMovieTitle.ifBlank { currentVideoStream.providerName },
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val vSpecs = listOfNotNull(
                                    currentVideoQualityLabel.takeIf { it.isNotBlank() },
                                    currentVideoStream.codec,
                                    currentVideoStream.hdrTag
                                ).joinToString(" • ").ifBlank { currentVideoStream.providerName }
                                Text(vSpecs, fontSize = 11.5.sp, color = NoirColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (currentMovieDurationMs > 0L) {
                                    Text(
                                        "Duration: ${TimeFormatters.formatDurationMs(currentMovieDurationMs)}",
                                        fontSize = 11.sp,
                                        color = NoirColors.TextTertiary
                                    )
                                }
                            }
                        }
                    }

                    // Horizontal Language Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterPill(
                                label = lang,
                                selected = selectedLangFilter == lang,
                                accent = accent,
                                onClick = { selectedLangFilter = lang }
                            )
                        }
                    }

                    // Sort / Attribute Filters
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExternalAudioFilter.entries.forEach { filter ->
                            FilterPill(
                                label = filter.label,
                                selected = selectedSortFilter == filter,
                                accent = accent,
                                onClick = { selectedSortFilter = filter }
                            )
                        }
                    }

                    // Local File Picker shortcut
                    OutlinedButton(
                        onClick = {
                            selectedMode = SmartAudioMergeMode.LOCAL_FILE
                            onPickLocalAudio()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Audio File from Device", color = Color.White, fontSize = 12.5.sp)
                    }

                    // Source Cards
                    if (filteredCandidates.isEmpty()) {
                        Text(
                            text = "No matching external audio sources found for this filter.",
                            fontSize = 12.5.sp,
                            color = NoirColors.TextTertiary,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        filteredCandidates.forEach { (stream, info) ->
                            val isSelected = selectedCandidate?.id == stream.id
                            val isRecommended = info.isExternalStream || info.languageName.equals(targetLang, true)
                            Surface(
                                onClick = { selectedCandidate = stream },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) accentSoft.copy(alpha = 0.25f) else NoirColors.Card,
                                border = BorderStroke(
                                    width = if (isSelected) 1.25.dp else 0.75.dp,
                                    color = if (isSelected) accent else NoirColors.Border
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isSelected) accent else NoirColors.TextTertiary,
                                        modifier = Modifier.padding(top = 2.dp).size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = info.languageName ?: stream.providerName,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isRecommended) {
                                                Text(
                                                    text = "Recommended",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accent,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(accent.copy(alpha = 0.16f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        val audioSpecLine = listOfNotNull(
                                            info.codec,
                                            info.channels
                                        ).joinToString(" • ")
                                        if (audioSpecLine.isNotBlank()) {
                                            Text(audioSpecLine, fontSize = 12.sp, color = NoirColors.TextPrimary)
                                        }
                                        val srcLine = listOfNotNull(
                                            stream.providerName.takeIf { it.isNotBlank() },
                                            stream.resolution?.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (srcLine.isNotBlank()) {
                                            Text("Source: $srcLine", fontSize = 11.sp, color = NoirColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (info.isExternalStream) {
                                            Text(
                                                text = "✓ Direct Audio Stream",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF4ADE80)
                                            )
                                        } else {
                                            Text(
                                                text = "Container extraction • Compatible timeline",
                                                fontSize = 10.5.sp,
                                                color = NoirColors.TextTertiary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Saved Audio Tab
                    if (savedAudioTracks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Audiotrack, null, tint = NoirColors.TextTertiary, modifier = Modifier.size(38.dp))
                            Text("No saved audio for this title", color = NoirColors.TextSecondary, fontSize = 13.sp)
                            Text("Download an external audio track to reuse it instantly offline.", color = NoirColors.TextTertiary, fontSize = 11.5.sp)
                        }
                    } else {
                        savedAudioTracks.forEach { saved ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = NoirColors.Card,
                                border = BorderStroke(0.75.dp, NoirColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val spec = listOfNotNull(saved.language, saved.codec, saved.channels).joinToString(" • ")
                                    Text(spec, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    val dur = if (saved.durationMs > 0L) " • ${TimeFormatters.formatDurationMs(saved.durationMs)}" else ""
                                    Text("${formatBytesCompact(saved.fileSize)}$dur", fontSize = 11.5.sp, color = NoirColors.TextSecondary)
                                    Text("✓ Available offline  •  Offset ${if (saved.audioOffsetMs >= 0) "+" else ""}${saved.audioOffsetMs} ms", fontSize = 11.sp, color = Color(0xFF4ADE80))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onUseSavedAudio(saved) },
                                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Use Audio", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        OutlinedButton(
                                            onClick = { onDeleteSavedAudio(saved) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(0.75.dp, Color(0x66EF4444))
                                        ) {
                                            Icon(Icons.Default.Delete, null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Sync Tab
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = NoirColors.Card,
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Current Audio Sync Offset", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text(
                                text = "${if (audioOffsetMs >= 0L) "+" else ""}$audioOffsetMs ms",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = "Use fine manual sync if the external audio track starts earlier or later due to opening logos or different editions.",
                                fontSize = 12.sp,
                                color = NoirColors.TextSecondary
                            )
                            Button(
                                onClick = onOpenManualSync,
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open Audio Sync Controls", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Sticky Bottom Action Bar
        HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NoirColors.SurfaceSecondary)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isPreparing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCancelPreparation,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    val pct = (prepState.progressFraction.coerceIn(0f, 1f) * 100).toInt()
                    Button(
                        onClick = { selectedCandidate?.let { onApplyPreparedNow(it, prepState) } },
                        enabled = prepState.isReadyToPlay,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.3f).height(46.dp)
                    ) {
                        Text(
                            text = if (prepState.isReadyToPlay) "Merge & Play" else "Preparing ${pct}%",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            } else if (prepState.phase == AudioPrepPhase.READY && selectedCandidate != null) {
                Button(
                    onClick = { onApplyPreparedNow(selectedCandidate!!, prepState) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Merge & Play", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cand = selectedCandidate ?: return@OutlinedButton
                            onPrepareAudio(cand, SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY, targetLang, prepState.selectedTrack?.id, false)
                        },
                        enabled = selectedCandidate != null,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1.1f).height(46.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.Download, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Extract $targetLang Only", color = Color.White, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            val cand = selectedCandidate ?: return@Button
                            onMergeAndPlay(cand, SmartAudioMergeMode.PROGRESSIVE_EXTRACT, targetLang, prepState.selectedTrack?.id, true)
                        },
                        enabled = selectedCandidate != null,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).height(46.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Prepare Audio", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            if (hasExternalAudio) {
                TextButton(
                    onClick = onRestoreOriginalAudio,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Restore, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore Original Audio", color = NoirColors.TextSecondary, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun PreparationProgressCard(
    prepState: ExternalAudioPrepState,
    accent: Color,
    onCancel: () -> Unit,
    onPlayWhenReady: () -> Unit,
    onStreamDirectly: () -> Unit = {}
) {
    val pct = (prepState.progressFraction.coerceIn(0f, 1f) * 100).toInt()
    val isFailed = prepState.phase == AudioPrepPhase.FAILED
    val stages = listOf(
        "Source connected" to (prepState.phase.ordinal > AudioPrepPhase.CONNECTING.ordinal),
        "${prepState.targetLanguage} audio detected" to (prepState.phase.ordinal > AudioPrepPhase.DETECTING_TRACKS.ordinal),
        "Extracting audio" to (prepState.phase.ordinal >= AudioPrepPhase.PREPARING_BUFFER.ordinal),
        "Preparing synchronization" to (prepState.phase.ordinal >= AudioPrepPhase.READY.ordinal),
        "Ready to play" to (prepState.phase == AudioPrepPhase.READY)
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFailed) Color(0x33EF4444) else NoirColors.Card,
        border = BorderStroke(0.75.dp, if (isFailed) Color(0x88EF4444) else accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFailed) "Preparation Failed" else "Preparing ${prepState.targetLanguage} Audio",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isFailed) Color(0xFFFCA5A5) else Color.White
                )
                if (!isFailed && prepState.progressFraction > 0f) {
                    Text("$pct%", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = accent)
                }
            }

            if (isFailed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.WarningAmber, null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                    Text(prepState.errorMessage ?: "Unable to prepare audio stream.", fontSize = 12.sp, color = Color(0xFFFECACA))
                }
                if ("Stream Directly" in prepState.suggestedFallbacks) {
                    Button(
                        onClick = onStreamDirectly,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                    ) {
                        Text("Stream Directly (No Offline Save)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                LinearProgressIndicator(
                    progress = { prepState.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.12f)
                )
                val bytesInfo = buildString {
                    if (prepState.downloadedBytes > 0L) append(formatBytesCompact(prepState.downloadedBytes))
                    if (prepState.totalBytesKnown != null && prepState.totalBytesKnown > 0L) {
                        append(" / ${formatBytesCompact(prepState.totalBytesKnown)}")
                    }
                    if (prepState.networkBytesPerSec > 0L) {
                        if (isNotEmpty()) append(" • ")
                        append("${formatBytesCompact(prepState.networkBytesPerSec)}/s")
                    }
                    if (prepState.cachedDurationMs > 0L) {
                        if (isNotEmpty()) append(" • ")
                        append("${TimeFormatters.formatDurationMs(prepState.cachedDurationMs)} ready")
                    }
                }
                if (bytesInfo.isNotBlank()) {
                    Text(bytesInfo, fontSize = 11.sp, color = NoirColors.TextSecondary)
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    stages.forEach { (label, done) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (done) Color(0xFF4ADE80) else NoirColors.TextTertiary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = if (done) Color.White else NoirColors.TextTertiary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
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
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (selected) {
                Icon(Icons.Default.Check, null, tint = accent, modifier = Modifier.size(13.dp))
            }
            Text(
                text = label,
                fontSize = 11.5.sp,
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
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
