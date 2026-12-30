package com.company.noir.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.ProviderFetchStatus
import com.company.noir.data.model.ProviderNotice
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.buildStreamBadges
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirRadii
import com.company.noir.presentation.viewmodel.StreamSheetState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StreamSelectionSheet(
    state: StreamSheetState,
    onDismiss: () -> Unit,
    onSortChange: (StreamSortMode) -> Unit,
    onFilterChange: (String) -> Unit,
    onProbeHealth: (StreamSource) -> Unit,
    onCheckAll: () -> Unit = {},
    onCheckAgain: () -> Unit = {},
    onCancelChecks: () -> Unit = {},
    onRetryFailedChecks: () -> Unit = {},
    onToggleAvailableOnly: (Boolean) -> Unit = {},
    onToggleIncludeUnverified: (Boolean) -> Unit = {},
    onPlayStream: (StreamSource) -> Unit,
    onUseAsExternalAudio: (StreamSource) -> Unit,
    onRetrySearch: () -> Unit = {},
    onManageProviders: () -> Unit = {}
) {
    if (!state.isOpen) return
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val streamListState = rememberLazyListState()
    var showStatuses by remember { mutableStateOf(false) }

    LaunchedEffect(state.isCheckingAll, state.hasCompletedHealthSweep, state.sortMode, state.activeFilter, state.availableOnlyFilter) {
        if (streamListState.firstVisibleItemIndex > 0 || streamListState.firstVisibleItemScrollOffset > 0) {
            streamListState.scrollToItem(0)
        }
    }

    val validStreams = remember(state.streams) {
        state.streams.filter { it.isPlayableOrTorrent }
    }
    val filters = listOf("All", "Direct", "Tamil", "4K", "1080p", "Cached", "HDR", "P2P")
    val filteredStreams = remember(
        validStreams,
        state.activeFilter,
        state.availableOnlyFilter,
        state.includeUnverifiedInAvailableOnly
    ) {
        validStreams.filter { s ->
            val matchesQualityFilter = when (state.activeFilter) {
                "Direct" -> s.isDirectPlayable
                "Tamil" -> s.hasTamilAudio
                "4K" -> s.resolutionHeight >= 2160
                "1080p" -> s.resolutionHeight in 1080..2159
                "Cached" -> s.isCached
                "HDR" -> !s.hdrTag.isNullOrBlank()
                "P2P" -> s.isTorrent
                else -> true
            }
            if (!matchesQualityFilter) return@filter false
            if (!state.availableOnlyFilter) return@filter true

            when (s.healthReport?.state) {
                StreamHealthState.EXCELLENT,
                StreamHealthState.AVAILABLE,
                StreamHealthState.READY_TO_BUFFER,
                StreamHealthState.PEERS_CONNECTED,
                StreamHealthState.METADATA_VERIFIED,
                StreamHealthState.P2P_AVAILABLE,
                StreamHealthState.BUFFERING,
                StreamHealthState.SLOW,
                StreamHealthState.UNSTABLE -> true
                StreamHealthState.UNAVAILABLE,
                StreamHealthState.UNSUPPORTED -> false
                StreamHealthState.CHECKING -> true
                StreamHealthState.STALLED,
                StreamHealthState.UNKNOWN,
                null -> state.includeUnverifiedInAvailableOnly
            }
        }
    }

    val allNotices = remember(state.statuses) {
        state.statuses.flatMap { it.notices }
    }
    val stremioStreamStatuses = remember(state.statuses) {
        state.statuses.filter { it.status != "unsupported_kind" && it.status != "disabled" }
    }
    val okCount = remember(stremioStreamStatuses) { stremioStreamStatuses.count { it.status == "ok" } }
    val issueCount = remember(state.statuses) { state.statuses.count { it.isErrorOrBlocked || it.notices.isNotEmpty() } }

    ModalBottomSheet(
        onDismissRequest = { /* Persistent drawer: only explicit Close [X] dismisses */ },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = NoirColors.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 720.dp)
                .padding(bottom = 18.dp)
        ) {
            // Header: Select Stream [Close] + Movie Name + Providers & Streams counts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "SELECT STREAM",
                        color = accent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = state.media?.title.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!state.animeMappingSummary.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = state.animeMappingSummary,
                            fontSize = 10.5.sp,
                            color = NoirColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Providers: $okCount/${stremioStreamStatuses.size} active",
                            fontSize = 11.sp,
                            color = NoirColors.TextSecondary,
                            maxLines = 1
                        )
                        Text(
                            text = if (filteredStreams.size == validStreams.size) {
                                "Streams: ${validStreams.size}"
                            } else {
                                "Streams: ${filteredStreams.size}/${validStreams.size}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                NoirGlassIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 38.dp,
                    iconSize = 18.dp,
                    tint = Color.White
                )
            }

            // Primary Action Bar: [ Check All ] [ Available Only ] [ Refresh ]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (state.isCheckingAll) {
                            onCancelChecks()
                        } else {
                            scope.launch { streamListState.scrollToItem(0) }
                            onCheckAll()
                        }
                    },
                    enabled = validStreams.isNotEmpty() && !state.isLoading,
                    shape = CircleShape,
                    color = if (state.isCheckingAll) NoirColors.ErrorSoft else Color.White,
                    border = if (state.isCheckingAll) BorderStroke(1.dp, NoirColors.Error.copy(alpha = 0.5f)) else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.isCheckingAll) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = Color(0xFFFF6961), modifier = Modifier.size(15.dp))
                            Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFF6961), maxLines = 1, softWrap = false)
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                            Text("Check All", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.Black, maxLines = 1, softWrap = false)
                        }
                    }
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleAvailableOnly(!state.availableOnlyFilter)
                    },
                    enabled = validStreams.isNotEmpty(),
                    shape = CircleShape,
                    color = if (state.availableOnlyFilter) Color.White else NoirColors.Surface,
                    border = BorderStroke(0.75.dp, if (state.availableOnlyFilter) Color.White else NoirColors.GlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterAlt,
                            contentDescription = null,
                            tint = if (state.availableOnlyFilter) Color.Black else NoirColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Available",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.availableOnlyFilter) Color.Black else NoirColors.TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    onClick = onRetrySearch,
                    enabled = !state.isLoading,
                    shape = CircleShape,
                    color = NoirColors.Surface,
                    border = BorderStroke(0.75.dp, NoirColors.GlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text("Refresh", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, softWrap = false)
                    }
                }

                if (state.availableOnlyFilter) {
                    Surface(
                        onClick = { onToggleIncludeUnverified(!state.includeUnverifiedInAvailableOnly) },
                        shape = CircleShape,
                        color = if (state.includeUnverifiedInAvailableOnly) NoirColors.InfoSoft else NoirColors.Surface,
                        border = BorderStroke(
                            0.75.dp,
                            if (state.includeUnverifiedInAvailableOnly) NoirColors.Info.copy(alpha = 0.5f) else NoirColors.GlassBorder
                        )
                    ) {
                        Text(
                            text = if (state.includeUnverifiedInAvailableOnly) "+ Unknown" else "Include Unknown",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (state.includeUnverifiedInAvailableOnly) Color(0xFF7DD3FC) else NoirColors.TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // Live Check Progress or Completion Summary Banner
            AnimatedVisibility(
                visible = state.isCheckingAll || state.hasCompletedHealthSweep,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val total = state.checkingTotal.coerceAtLeast(validStreams.size)
                val completed = state.checkingCompleted.coerceIn(0, total)
                val remaining = (total - completed).coerceAtLeast(0)
                val unknownTotal = (total - state.checkingAvailableCount - state.checkingUnavailableCount).coerceAtLeast(state.checkingUnknownCount)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirColors.Card)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.isCheckingAll) {
                        val progress by animateFloatAsState(
                            targetValue = if (total > 0) completed.toFloat() / total.toFloat() else 0f,
                            animationSpec = tween(220),
                            label = "checkProgress"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Checking streams... $completed/$total",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = "Remaining: $remaining",
                                fontSize = 11.sp,
                                color = NoirColors.TextTertiary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Available: ${state.checkingAvailableCount}", fontSize = 11.sp, color = Color(0xFF4ADE80))
                            Text("Unavailable: ${state.checkingUnavailableCount}", fontSize = 11.sp, color = Color(0xFFF87171))
                            Text("Unknown: ${state.checkingUnknownCount}", fontSize = 11.sp, color = NoirColors.TextSecondary)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("✓ ${state.checkingAvailableCount} Available", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4ADE80))
                            Text("✕ ${state.checkingUnavailableCount} Unavailable", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF87171))
                            Text("? $unknownTotal Unknown", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NoirColors.TextSecondary)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onToggleAvailableOnly(!state.availableOnlyFilter) },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.75.dp, if (state.availableOnlyFilter) accent else NoirColors.Border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = if (state.availableOnlyFilter) "Show All Streams" else "Show Available Only",
                                    fontSize = 11.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            OutlinedButton(
                                onClick = onCheckAgain,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(0.75.dp, NoirColors.Border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Check Again", fontSize = 11.sp, color = Color.White, maxLines = 1, softWrap = false)
                            }
                            if (state.checkingUnavailableCount + unknownTotal > 0) {
                                OutlinedButton(
                                    onClick = onRetryFailedChecks,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.75.dp, NoirColors.Border),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Retry Failed", fontSize = 11.sp, color = NoirColors.Warning, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        Text(
                            text = "Accessibility check verifies source response only; uninterrupted playback is not guaranteed.",
                            fontSize = 10.sp,
                            color = NoirColors.TextTertiary
                        )
                    }
                }
            }

            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.75.dp)

            // Sort + Filter strips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (validStreams.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StreamSortMode.entries.forEach { mode ->
                            val label = when (mode) {
                                StreamSortMode.SMART -> "Smart Rank"
                                StreamSortMode.QUALITY -> "Quality"
                                StreamSortMode.TAMIL_FIRST -> "Multi Audio"
                                StreamSortMode.FASTEST -> "Fastest"
                                StreamSortMode.SMALLEST -> "Smallest"
                            }
                            NoirFilterChip(
                                label = label,
                                selected = state.sortMode == mode,
                                onClick = { onSortChange(mode) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filters.forEach { f ->
                            val active = state.activeFilter == f
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else NoirColors.Surface)
                                    .border(0.75.dp, if (active) Color.White else NoirColors.GlassBorder, CircleShape)
                                    .clickable { onFilterChange(f) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = f,
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Color.Black else NoirColors.TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Summary & collapsible Provider Status row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val summaryText = when {
                        state.isLoading && validStreams.isEmpty() -> "Querying providers..."
                        validStreams.isEmpty() -> buildString {
                            append("0 playable streams")
                            if (state.rejectedCount > 0) append(" · ${state.rejectedCount} filtered")
                        }
                        filteredStreams.size == validStreams.size -> buildString {
                            append("${validStreams.size} ${if (validStreams.size == 1) "source" else "sources"} available")
                            if (state.rejectedCount > 0) append(" · ${state.rejectedCount} non-stream filtered")
                        }
                        else -> "Showing ${filteredStreams.size} of ${validStreams.size} sources"
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    if (state.statuses.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (issueCount > 0 && okCount == 0) NoirColors.ErrorSoft else NoirColors.Card)
                                .border(
                                    0.75.dp,
                                    if (issueCount > 0 && okCount == 0) NoirColors.Error.copy(alpha = 0.4f) else NoirColors.Border,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { showStatuses = !showStatuses }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Provider Status ($okCount/${stremioStreamStatuses.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (issueCount > 0 && okCount == 0) Color(0xFFF87171) else NoirColors.TextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = if (showStatuses) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = NoirColors.TextTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Expandable Provider Diagnostics & Separated Notices
                AnimatedVisibility(
                    visible = showStatuses && state.statuses.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "diag_header") {
                            Text(
                                text = "PROVIDER DIAGNOSTICS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = NoirColors.TextTertiary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(state.statuses, key = { "st_${it.providerId}" }) { st ->
                            ProviderDiagnosticRow(st)
                        }
                        if (allNotices.isNotEmpty()) {
                            item(key = "notice_header") {
                                Text(
                                    text = "PROVIDER MESSAGES & REQUIREMENTS (${allNotices.size})",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = NoirColors.Warning,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }
                            items(allNotices, key = { "n_${it.providerId}_${it.title.hashCode()}_${it.reason.hashCode()}" }) { notice ->
                                ProviderNoticeCard(notice)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            when {
                state.isLoading && validStreams.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("Querying configured providers...", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("Validating media URLs and filtering non-stream notices.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                validStreams.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(NoirColors.Card)
                                .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = NoirColors.TextSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "No playable streams found.",
                            style = MaterialTheme.typography.titleLarge,
                            color = NoirColors.TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        val subtitle = buildString {
                            if (state.rejectedCount > 0) {
                                append("Filtered out ${state.rejectedCount} non-playable provider ${if (state.rejectedCount == 1) "message" else "messages"} (announcements, auth prompts, config errors, or links). ")
                            }
                            append("Check Provider Status for diagnostics or manage your add-ons.")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onRetrySearch,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Retry Search", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onManageProviders,
                                shape = CircleShape,
                                border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Manage Providers", fontSize = 12.5.sp, color = Color.White, maxLines = 1, softWrap = false)
                            }
                        }
                        if (state.statuses.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showStatuses = true },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, NoirColors.BorderSubtle),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NoirColors.Warning, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("View Provider Errors", fontSize = 11.5.sp, color = NoirColors.TextSecondary, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                filteredStreams.isEmpty() -> {
                    NoirEmptyState(
                        title = "No matching streams",
                        subtitle = if (state.availableOnlyFilter) {
                            "No verified available streams match your filters yet. Try enabling Include Unknown or turning off Available Only."
                        } else {
                            "Try clearing the \"${state.activeFilter}\" filter to view all ${validStreams.size} valid streams."
                        },
                        icon = Icons.Default.Extension
                    )
                }
                else -> {
                    LazyColumn(
                        state = streamListState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredStreams, key = { it.id }, contentType = { "stream_source" }) { stream ->
                            StreamSourceCard(
                                stream = stream,
                                accent = accent,
                                onPlay = { onPlayStream(stream) },
                                onProbe = { onProbeHealth(stream) },
                                onExternalAudio = { onUseAsExternalAudio(stream) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderDiagnosticRow(st: ProviderFetchStatus) {
    val (bg, fg, label, icon) = when (st.status) {
        "ok" -> Quad(NoirColors.SuccessSoft, Color(0xFF4ADE80), "ACTIVE · ${st.streamCount}", Icons.Default.CheckCircle)
        "auth_required" -> Quad(NoirColors.WarningSoft, NoirColors.Warning, "AUTH", Icons.Default.Warning)
        "needs_config" -> Quad(NoirColors.WarningSoft, NoirColors.Warning, "CONFIG", Icons.Default.Settings)
        "rate_limited" -> Quad(NoirColors.WarningSoft, NoirColors.Warning, "RATE LIMIT", Icons.Default.Warning)
        "error", "timeout" -> Quad(NoirColors.ErrorSoft, Color(0xFFF87171), st.status.uppercase(), Icons.Default.ErrorOutline)
        "incompatible" -> Quad(NoirColors.Card, NoirColors.TextTertiary, "SKIPPED", Icons.Default.ErrorOutline)
        "unsupported_kind" -> Quad(NoirColors.Card, NoirColors.TextTertiary, "UNSUPPORTED", Icons.Default.ErrorOutline)
        "disabled" -> Quad(NoirColors.Card, NoirColors.TextTertiary, "DISABLED", Icons.Default.ErrorOutline)
        else -> Quad(NoirColors.Card, NoirColors.TextSecondary, "EMPTY", Icons.Default.CheckCircle)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NoirColors.Card)
            .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
            Text(
                text = st.providerName,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = NoirColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, softWrap = false)
            }
        }
        val metaLine = buildString {
            st.httpStatus?.let { append("HTTP $it · ") }
            if (st.latencyMs > 0L) append("${st.latencyMs}ms · ")
            if (!st.requestType.isNullOrBlank() && !st.requestId.isNullOrBlank()) {
                append("${st.requestType}/${st.requestId}")
            }
            if (st.rejectedCount > 0) {
                if (isNotEmpty()) append(" · ")
                append("${st.rejectedCount} filtered")
            }
        }
        if (metaLine.isNotBlank()) {
            Text(metaLine, fontSize = 10.sp, color = NoirColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!st.message.isNullOrBlank()) {
            Text(st.message, fontSize = 10.5.sp, color = NoirColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ProviderNoticeCard(notice: ProviderNotice) {
    val categoryLabel = when (notice.category) {
        StreamEntryCategory.AUTH_REQUIRED -> "AUTH REQUIRED"
        StreamEntryCategory.CONFIGURATION_ERROR -> "CONFIG ERROR"
        StreamEntryCategory.PROMOTIONAL_CONTENT -> "PROMO / DONATION"
        StreamEntryCategory.EXTERNAL_LINK -> "EXTERNAL LINK"
        else -> "ANNOUNCEMENT"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NoirColors.WarningSoft.copy(alpha = 0.35f))
            .border(0.75.dp, NoirColors.Warning.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = notice.providerName,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = NoirColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = categoryLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = NoirColors.Warning,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(notice.title, fontSize = 11.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (notice.detail.isNotBlank()) {
            Text(notice.detail, fontSize = 10.sp, color = NoirColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun StreamSourceCard(
    stream: StreamSource,
    accent: Color,
    onPlay: () -> Unit,
    onProbe: () -> Unit,
    onExternalAudio: () -> Unit
) {
    val badges = remember(stream) { buildStreamBadges(stream) }
    val haptic = LocalHapticFeedback.current
    var showTechDetails by remember { mutableStateOf(false) }
    val report = stream.healthReport
    val healthState = report?.state ?: when (stream.healthStatus) {
        "ok" -> StreamHealthState.AVAILABLE
        "unstable" -> StreamHealthState.UNSTABLE
        "dead", "html", "auth_required", "rate_limited", "invalid_content" -> StreamHealthState.UNAVAILABLE
        else -> StreamHealthState.UNKNOWN
    }

    val (dotColor, statusText, statusTone) = when (healthState) {
        StreamHealthState.EXCELLENT -> Triple(NoirColors.Success, "Excellent${report?.latencyMs?.let { " · ${it}ms" }.orEmpty()}", BadgeTone.SUCCESS)
        StreamHealthState.AVAILABLE -> Triple(NoirColors.Success, "Available${report?.latencyMs?.let { " · ${it}ms" }.orEmpty()}", BadgeTone.SUCCESS)
        StreamHealthState.READY_TO_BUFFER -> Triple(NoirColors.Success, "Ready", BadgeTone.SUCCESS)
        StreamHealthState.PEERS_CONNECTED -> Triple(NoirColors.Success, "Peers", BadgeTone.SUCCESS)
        StreamHealthState.METADATA_VERIFIED -> Triple(NoirColors.Info, "Verified", BadgeTone.INFO)
        StreamHealthState.P2P_AVAILABLE -> Triple(NoirColors.Info, "P2P Ready", BadgeTone.INFO)
        StreamHealthState.BUFFERING -> Triple(NoirColors.Info, "Buffering", BadgeTone.INFO)
        StreamHealthState.SLOW -> Triple(NoirColors.Warning, "Slow${report?.latencyMs?.let { " · ${it}ms" }.orEmpty()}", BadgeTone.WARNING)
        StreamHealthState.UNSTABLE -> Triple(Color(0xFFF97316), "Unstable", BadgeTone.WARNING)
        StreamHealthState.STALLED -> Triple(Color(0xFFF97316), "Stalled", BadgeTone.WARNING)
        StreamHealthState.UNAVAILABLE -> Triple(NoirColors.Error, "Unavailable", BadgeTone.ERROR)
        StreamHealthState.UNSUPPORTED -> Triple(NoirColors.Error, "Unsupported", BadgeTone.ERROR)
        StreamHealthState.CHECKING -> Triple(NoirColors.Info, "Checking...", BadgeTone.INFO)
        StreamHealthState.UNKNOWN -> Triple(NoirColors.TextTertiary, "Unknown", BadgeTone.MUTED)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NoirRadii.Card))
            .background(NoirColors.Surface)
            .border(
                0.75.dp,
                when {
                    healthState == StreamHealthState.UNAVAILABLE -> NoirColors.Error.copy(alpha = 0.30f)
                    stream.isBestMatch -> Color.White.copy(alpha = 0.28f)
                    else -> NoirColors.GlassBorder
                },
                RoundedCornerShape(NoirRadii.Card)
            )
            .combinedClickable(
                onClick = onPlay,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showTechDetails = !showTechDetails
                }
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (healthState == StreamHealthState.CHECKING) {
                        CircularProgressIndicator(
                            color = NoirColors.Info,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(10.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Text(
                        text = stream.providerName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (stream.isBestMatch) {
                        MediaBadge(text = "BEST", tone = BadgeTone.ACCENT)
                    }
                    MediaBadge(text = statusText, tone = statusTone)
                }

                Text(
                    text = stream.title.replace(Regex("\\s+"), " ").trim(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 19.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Crisp white circular Play button
            Surface(
                onClick = onPlay,
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = if (stream.isTorrent && !stream.isCached) "Stream P2P" else "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        if (badges.isNotEmpty() || stream.languages.isNotEmpty() || !stream.audioChannels.isNullOrBlank() || (stream.isTorrent && stream.seeders != null)) {
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                badges.forEach { badge ->
                    MediaBadge(
                        text = badge,
                        tone = if (badge.equals("Tamil", true)) BadgeTone.ACCENT else BadgeTone.MUTED
                    )
                }
                stream.languages.filterNot { it.equals("Tamil", true) }.take(2).forEach { lang ->
                    MediaBadge(text = lang, tone = BadgeTone.MUTED)
                }
                stream.audioChannels?.takeIf { it.isNotBlank() }?.let { ch ->
                    MediaBadge(text = ch, tone = BadgeTone.MUTED)
                }
                if (stream.isTorrent) {
                    val sCount = report?.seedersCount ?: stream.seeders
                    val pCount = report?.peerCount
                    if (sCount != null) {
                        MediaBadge(
                            text = if (pCount != null && pCount > sCount) "S:$sCount P:$pCount" else "S:$sCount",
                            tone = if (sCount > 0) BadgeTone.INFO else BadgeTone.WARNING
                        )
                    }
                }
            }
        }

        // Secondary compact actions row
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (stream.isDirectPlayable) {
                Surface(
                    onClick = onExternalAudio,
                    shape = CircleShape,
                    color = NoirColors.Elevated,
                    border = BorderStroke(0.75.dp, NoirColors.GlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = NoirColors.TextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Use as Audio 2",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Surface(
                onClick = onProbe,
                shape = CircleShape,
                color = NoirColors.Elevated,
                border = BorderStroke(0.75.dp, NoirColors.GlassBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NetworkCheck,
                        contentDescription = "Check stream health",
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Check",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (showTechDetails) "Hide info" else "Hold for info",
                fontSize = 10.5.sp,
                color = NoirColors.TextTertiary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { showTechDetails = !showTechDetails }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Long-press / expandable technical details (smart score, full health timestamp & diagnostic detail)
        AnimatedVisibility(
            visible = showTechDetails,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(0.75.dp, NoirColors.Divider, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val scoreLine = buildString {
                    if (stream.smartScore >= 1.0) append("Smart score: ${stream.smartScore.toInt()}/100")
                    if (stream.resolutionHeight > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("${stream.resolutionHeight}p")
                    }
                    if (!stream.codec.isNullOrBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(stream.codec)
                    }
                    if (!stream.sizeLabel.isNullOrBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(stream.sizeLabel)
                    }
                }
                if (scoreLine.isNotBlank()) {
                    Text(scoreLine, fontSize = 11.sp, color = NoirColors.TextSecondary)
                }
                if (report != null && (!report.detail.isNullOrBlank() || report.checkedAtEpochMs > 0L)) {
                    val checkedAgo = if (report.checkedAtEpochMs > 0L) {
                        val secs = ((System.currentTimeMillis() - report.checkedAtEpochMs) / 1000L).coerceAtLeast(0L)
                        when {
                            secs < 10L -> "Just now"
                            secs < 60L -> "${secs}s ago"
                            else -> "${secs / 60L}m ago"
                        }
                    } else null
                    val healthInfoLine = listOfNotNull(
                        report.detail?.takeIf { it.isNotBlank() },
                        checkedAgo?.let { "Checked $it" }
                    ).joinToString(" · ")
                    if (healthInfoLine.isNotBlank()) {
                        Text(
                            text = healthInfoLine,
                            fontSize = 10.5.sp,
                            color = if (healthState == StreamHealthState.UNAVAILABLE) Color(0xFFFF8A80) else NoirColors.TextTertiary
                        )
                    }
                }
            }
        }
    }
}
