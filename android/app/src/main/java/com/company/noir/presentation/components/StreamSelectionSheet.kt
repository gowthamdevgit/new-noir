package com.company.noir.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.buildStreamBadges
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.StreamSheetState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StreamSelectionSheet(
    state: StreamSheetState,
    onDismiss: () -> Unit,
    onSortChange: (StreamSortMode) -> Unit,
    onFilterChange: (String) -> Unit,
    onProbeHealth: (StreamSource) -> Unit,
    onPlayStream: (StreamSource) -> Unit,
    onUseAsExternalAudio: (StreamSource) -> Unit
) {
    if (!state.isOpen) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = LocalNoirAccent.current
    var showStatuses by remember { mutableStateOf(false) }

    val filters = listOf("All", "Direct", "Tamil", "4K", "1080p", "Cached", "HDR", "P2P")
    val filteredStreams = remember(state.streams, state.activeFilter) {
        state.streams.filter { s ->
            when (state.activeFilter) {
                "Direct" -> s.isDirectPlayable
                "Tamil" -> s.hasTamilAudio
                "4K" -> s.resolutionHeight >= 2160
                "1080p" -> s.resolutionHeight in 1080..2159
                "Cached" -> s.isCached
                "HDR" -> !s.hdrTag.isNullOrBlank()
                "P2P" -> s.isTorrent
                else -> true
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = NoirColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.18f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 680.dp)
                .padding(bottom = 18.dp)
        ) {
            // Header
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
                }
                Surface(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    color = NoirColors.Card,
                    border = BorderStroke(1.dp, NoirColors.Border),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = NoirColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StreamSortMode.entries.forEach { mode ->
                        val label = when (mode) {
                            StreamSortMode.SMART -> "Recommended"
                            StreamSortMode.QUALITY -> "Quality"
                            StreamSortMode.TAMIL_FIRST -> "Tamil First"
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
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) Color.White else NoirColors.Card)
                                .border(0.75.dp, if (active) Color.White else NoirColors.Border, RoundedCornerShape(8.dp))
                                .clickable { onFilterChange(f) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = f,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.Black else NoirColors.TextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Summary & collapsible provider status row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isLoading && state.streams.isEmpty()) {
                            "Querying providers..."
                        } else if (filteredStreams.size == state.streams.size) {
                            "${state.streams.size} ${if (state.streams.size == 1) "source" else "sources"} available"
                        } else {
                            "Showing ${filteredStreams.size} of ${state.streams.size} sources"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    if (state.statuses.isNotEmpty()) {
                        val okCount = state.statuses.count { it.status == "ok" }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(NoirColors.Card)
                                .border(0.75.dp, NoirColors.Border, RoundedCornerShape(8.dp))
                                .clickable { showStatuses = !showStatuses }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Providers $okCount/${state.statuses.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = NoirColors.TextSecondary,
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

                AnimatedVisibility(
                    visible = showStatuses && state.statuses.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.statuses.forEach { st ->
                            val isOk = st.status == "ok"
                            val isErr = st.status != "ok" && st.status != "empty"
                            val bg = when {
                                isOk -> NoirColors.SuccessSoft
                                isErr -> NoirColors.ErrorSoft
                                else -> NoirColors.Card
                            }
                            val fg = when {
                                isOk -> Color(0xFF4ADE80)
                                isErr -> Color(0xFFF87171)
                                else -> NoirColors.TextSecondary
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .border(0.75.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isErr) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${st.providerName} (${st.streamCount})",
                                    fontSize = 10.5.sp,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            when {
                state.isLoading && state.streams.isEmpty() -> {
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
                            Text("Only live results from your add-ons are listed.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                filteredStreams.isEmpty() -> {
                    NoirEmptyState(
                        title = "No matching streams",
                        subtitle = state.error ?: "Try another filter or verify your enabled add-ons in Extensions.",
                        icon = Icons.Default.Extension
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredStreams, key = { it.id }) { stream ->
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreamSourceCard(
    stream: StreamSource,
    accent: Color,
    onPlay: () -> Unit,
    onProbe: () -> Unit,
    onExternalAudio: () -> Unit
) {
    val badges = remember(stream) { buildStreamBadges(stream) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NoirColors.Card)
            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stream.providerName,
                style = MaterialTheme.typography.labelMedium,
                color = NoirColors.TextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            stream.healthStatus?.let { h ->
                MediaBadge(
                    text = if (h == "ok") "READY ${stream.latencyMs ?: 0}ms" else "DEAD",
                    tone = if (h == "ok") BadgeTone.SUCCESS else BadgeTone.ERROR
                )
            }
            if (stream.smartScore >= 1.0) {
                MediaBadge(
                    text = "${stream.smartScore.toInt()}/100",
                    tone = BadgeTone.MUTED
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stream.title.replace(Regex("\\s+"), " ").trim(),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (badges.isNotEmpty()) {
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
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPlay,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (stream.isTorrent && !stream.isCached) "Open P2P" else "Play",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            if (stream.isDirectPlayable) {
                OutlinedButton(
                    onClick = onExternalAudio,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(1.dp, NoirColors.Border),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Audio 2",
                        fontSize = 11.5.sp,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Surface(
                    onClick = onProbe,
                    shape = RoundedCornerShape(12.dp),
                    color = NoirColors.Elevated,
                    border = BorderStroke(1.dp, NoirColors.Border),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.NetworkCheck,
                            contentDescription = "Probe health",
                            tint = NoirColors.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}
