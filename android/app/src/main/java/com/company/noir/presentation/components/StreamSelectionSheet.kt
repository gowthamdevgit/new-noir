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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.ProviderFetchStatus
import com.company.noir.data.model.ProviderNotice
import com.company.noir.data.model.StreamEntryCategory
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
    onUseAsExternalAudio: (StreamSource) -> Unit,
    onRetrySearch: () -> Unit = {},
    onManageProviders: () -> Unit = {}
) {
    if (!state.isOpen) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = LocalNoirAccent.current
    var showStatuses by remember { mutableStateOf(false) }

    val validStreams = remember(state.streams) {
        state.streams.filter { it.isPlayableOrTorrent }
    }
    val filters = listOf("All", "Direct", "Tamil", "4K", "1080p", "Cached", "HDR", "P2P")
    val filteredStreams = remember(validStreams, state.activeFilter) {
        validStreams.filter { s ->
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

    val allNotices = remember(state.statuses) {
        state.statuses.flatMap { it.notices }
    }
    val stremioStreamStatuses = remember(state.statuses) {
        state.statuses.filter { it.status != "unsupported_kind" && it.status != "disabled" }
    }
    val okCount = remember(stremioStreamStatuses) { stremioStreamStatuses.count { it.status == "ok" } }
    val issueCount = remember(state.statuses) { state.statuses.count { it.isErrorOrBlocked || it.notices.isNotEmpty() } }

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
                .heightIn(min = 380.dp, max = 700.dp)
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
                    if (!state.animeMappingSummary.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = state.animeMappingSummary,
                            fontSize = 10.5.sp,
                            color = NoirColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                            if (state.rejectedCount > 0) append(" · ${state.rejectedCount} filtered")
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
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Retry Search", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onManageProviders,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, NoirColors.Border),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Manage Providers", fontSize = 12.sp, color = Color.White, maxLines = 1, softWrap = false)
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
                        subtitle = "Try clearing the \"${state.activeFilter}\" filter to view all ${validStreams.size} valid streams.",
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
            .border(
                0.75.dp,
                if (stream.isBestMatch) accent.copy(alpha = 0.55f) else NoirColors.Border,
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            if (stream.isBestMatch) {
                MediaBadge(text = "BEST MATCH", tone = BadgeTone.ACCENT)
            }
            stream.healthStatus?.let { h ->
                val (badgeText, tone) = when (h) {
                    "ok" -> "READY ${stream.latencyMs ?: 0}ms" to BadgeTone.SUCCESS
                    "html" -> "HTML PAGE" to BadgeTone.ERROR
                    "auth_required" -> "AUTH" to BadgeTone.WARNING
                    "rate_limited" -> "RATE LIMIT" to BadgeTone.WARNING
                    "invalid_content" -> "NOT MEDIA" to BadgeTone.ERROR
                    else -> "DEAD" to BadgeTone.ERROR
                }
                MediaBadge(text = badgeText, tone = tone)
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
