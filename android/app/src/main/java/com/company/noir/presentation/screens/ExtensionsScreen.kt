package com.company.noir.presentation.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.core.ExtensionHealthChecker
import com.company.noir.core.ExtensionHealthResult
import com.company.noir.core.ExtensionHealthStatus
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.components.NoirTopNotificationManager
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val extensions by viewModel.extensions.collectAsState()
    val preview by viewModel.installPreview.collectAsState()
    val isInspecting by viewModel.isInspecting.collectAsState()
    val accent = LocalNoirAccent.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var installUrl by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJson by remember { mutableStateOf("") }

    val jsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    importJson = content
                    showImportDialog = true
                    NoirTopNotificationManager.success("File Loaded", "Ready to import JSON extension file.")
                } else {
                    NoirTopNotificationManager.warning("Empty File", "The selected file contains no text.")
                }
            }.onFailure { err ->
                NoirTopNotificationManager.error("Read Failed", err.localizedMessage ?: "Unable to read selected file.")
            }
        }
    }

    val healthResults = remember { mutableStateMapOf<String, ExtensionHealthResult>() }
    var checkAllJob by remember { mutableStateOf<Job?>(null) }
    var isCheckingAll by remember { mutableStateOf(false) }
    var checkedCount by remember { mutableIntStateOf(0) }
    var checkTotal by remember { mutableIntStateOf(0) }
    var diagnosticsTarget by remember { mutableStateOf<ExtensionItem?>(null) }

    fun testSingle(ext: ExtensionItem) {
        scope.launch {
            val prev = healthResults[ext.id]
            healthResults[ext.id] = ExtensionHealthResult(
                extensionId = ext.id,
                status = ExtensionHealthStatus.CHECKING,
                sanitizedHostname = ExtensionHealthChecker.sanitizeHost(ext.manifestUrl),
                diagnosticMessage = "Testing manifest and functional endpoint..."
            )
            val res = ExtensionHealthChecker.checkExtension(ext, prev)
            healthResults[ext.id] = res
        }
    }

    fun checkAll() {
        checkAllJob?.cancel()
        val targets = extensions.toList()
        if (targets.isEmpty()) return
        isCheckingAll = true
        checkedCount = 0
        checkTotal = targets.size
        targets.forEach { ext ->
            if (ext.enabled) {
                healthResults[ext.id] = ExtensionHealthResult(
                    extensionId = ext.id,
                    status = ExtensionHealthStatus.CHECKING,
                    sanitizedHostname = ExtensionHealthChecker.sanitizeHost(ext.manifestUrl)
                )
            }
        }
        checkAllJob = scope.launch {
            val sem = Semaphore(4)
            targets.map { ext ->
                async {
                    sem.withPermit {
                        val res = ExtensionHealthChecker.checkExtension(ext, healthResults[ext.id])
                        healthResults[ext.id] = res
                        checkedCount += 1
                    }
                }
            }.awaitAll()
            isCheckingAll = false
            val working = healthResults.values.count { it.status == ExtensionHealthStatus.WORKING || it.status == ExtensionHealthStatus.ONLINE }
            val authOrSetup = healthResults.values.count { it.status.needsAttention }
            val offline = healthResults.values.count { it.status.isBrokenOrOffline }
            NoirTopNotificationManager.success(
                title = "Extension Check Completed",
                message = "$working working • $authOrSetup needs attention • $offline offline"
            )
        }
    }

    val workingCount = extensions.count { ext ->
        val s = healthResults[ext.id]?.status
        s == ExtensionHealthStatus.WORKING || s == ExtensionHealthStatus.ONLINE
    }
    val needsAttentionCount = extensions.count { ext ->
        healthResults[ext.id]?.status?.needsAttention == true
    }
    val offlineCount = extensions.count { ext ->
        healthResults[ext.id]?.status?.isBrokenOrOffline == true
    }

    val filtered = remember(extensions, selectedTab, searchQuery, healthResults.toMap()) {
        val q = searchQuery.trim().lowercase(Locale.US)
        extensions.filter { ext ->
            val st = healthResults[ext.id]?.status
            val matchesTab = when (selectedTab) {
                "Working" -> st == ExtensionHealthStatus.WORKING || st == ExtensionHealthStatus.ONLINE
                "Needs Setup" -> st?.needsAttention == true
                "Offline" -> st?.isBrokenOrOffline == true
                "Stremio" -> ext.kind == ExtensionKind.STREMIO
                "Nuvio" -> ext.kind == ExtensionKind.NUVIO
                "IPTV" -> ext.kind == ExtensionKind.M3U
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                ext.name.lowercase(Locale.US).contains(q) ||
                ExtensionHealthChecker.sanitizeHost(ext.manifestUrl).contains(q)
            matchesTab && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirTopAppBar(
            title = "Extensions",
            subtitle = "${extensions.size} configured sources",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showImportDialog = true }) {
                    Icon(Icons.Default.Upload, contentDescription = "Import JSON", tint = NoirColors.TextSecondary)
                }
                IconButton(onClick = {
                    viewModel.exportExtensionsJson { backupJson ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("NOIR Extensions Backup", backupJson))
                        viewModel.showMessage("Copied backup JSON to clipboard")
                    }
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Export JSON", tint = NoirColors.TextSecondary)
                }
            }
        )

        // Add manifest / playlist bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = installUrl,
                onValueChange = { installUrl = it },
                placeholder = { Text("Paste manifest.json or .m3u URL", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = noirTextFieldColors(accent),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { if (installUrl.isNotBlank()) viewModel.inspectExtensionUrl(installUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(52.dp)
            ) {
                if (isInspecting) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Default.Add, contentDescription = "Inspect", modifier = Modifier.size(20.dp))
                }
            }
        }

        // Health Summary Card + Check All Extensions button
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = NoirColors.Card,
            border = BorderStroke(0.75.dp, NoirColors.Border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HealthSummaryMetric("Total", "${extensions.size}", Color.White)
                    HealthSummaryMetric("Working", "$workingCount", Color(0xFF4ADE80))
                    HealthSummaryMetric("Needs Setup", "$needsAttentionCount", Color(0xFFFBBF24))
                    HealthSummaryMetric("Offline", "$offlineCount", Color(0xFFF87171))
                }
                if (isCheckingAll) {
                    val progress = if (checkTotal > 0) checkedCount.toFloat() / checkTotal.toFloat() else 0f
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = accent,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "Checking extensions... $checkedCount/$checkTotal",
                        fontSize = 11.5.sp,
                        color = NoirColors.TextSecondary
                    )
                }
                Button(
                    onClick = {
                        if (isCheckingAll) {
                            checkAllJob?.cancel()
                            isCheckingAll = false
                        } else {
                            checkAll()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCheckingAll) Color(0xFF3F1D1D) else accent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Icon(
                        imageVector = if (isCheckingAll) Icons.Default.Stop else Icons.Default.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isCheckingAll) "Cancel Check" else "Check All Extensions",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Working", "Needs Setup", "Offline", "Stremio", "Nuvio", "IPTV", "Discover").forEach { tab ->
                NoirFilterChip(
                    label = tab,
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab }
                )
            }
        }

        if (selectedTab != "Discover") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search extensions by name or host...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = noirTextFieldColors(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (selectedTab == "Discover") {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(viewModel.repository.api.discoverExtensions, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                MediaBadge(item.badge, tone = BadgeTone.MUTED)
                            }
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { viewModel.inspectExtensionUrl(item.manifestUrl) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Install", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { ext ->
                    val health = healthResults[ext.id]
                    val status = if (!ext.enabled) ExtensionHealthStatus.DISABLED else health?.status ?: ExtensionHealthStatus.NOT_TESTED
                    val statusColor = healthStatusColor(status)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, if (status.needsAttention) statusColor.copy(alpha = 0.45f) else NoirColors.Border, RoundedCornerShape(16.dp))
                            .clickable { diagnosticsTarget = ext }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(ext.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MediaBadge(ext.kind.name, tone = BadgeTone.MUTED)
                                    if (ext.isBuiltIn) MediaBadge("BUILT-IN", tone = BadgeTone.INFO)
                                    if (ext.isRegionalTamil) TamilAudioBadge()
                                    Text(
                                        text = status.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(statusColor.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Switch(
                                checked = ext.enabled,
                                onCheckedChange = { viewModel.toggleExtension(ext, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = accent,
                                    checkedBorderColor = accent,
                                    uncheckedThumbColor = NoirColors.TextSecondary,
                                    uncheckedTrackColor = NoirColors.Elevated,
                                    uncheckedBorderColor = NoirColors.Border
                                )
                            )
                        }

                        if (health != null && status != ExtensionHealthStatus.DISABLED) {
                            val metaLine = buildString {
                                if (health.latencyMs > 0L) append("${health.latencyMs} ms")
                                if (health.httpStatusCode != null) {
                                    if (isNotEmpty()) append(" • ")
                                    append("HTTP ${health.httpStatusCode}")
                                }
                                if (health.validStreamCount > 0) {
                                    if (isNotEmpty()) append(" • ")
                                    append("${health.validStreamCount} valid")
                                }
                            }
                            if (metaLine.isNotBlank()) {
                                Text(metaLine, fontSize = 11.sp, color = NoirColors.TextTertiary)
                            }
                            if (health.diagnosticMessage.isNotBlank()) {
                                Text(health.diagnosticMessage, fontSize = 11.5.sp, color = if (status.needsAttention || status.isBrokenOrOffline) statusColor else NoirColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        } else if (ext.description.isNotBlank()) {
                            Text(ext.description, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { testSingle(ext) },
                                enabled = status != ExtensionHealthStatus.CHECKING,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, NoirColors.Border),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                if (status == ExtensionHealthStatus.CHECKING) {
                                    CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(13.dp))
                                } else {
                                    Icon(Icons.Default.Refresh, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                                Spacer(Modifier.width(5.dp))
                                Text("Test", fontSize = 11.5.sp, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { diagnosticsTarget = ext },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, NoirColors.Border),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Diagnostics", fontSize = 11.5.sp, color = NoirColors.TextSecondary)
                            }
                            Spacer(Modifier.weight(1f))
                            if (!ext.isBuiltIn) {
                                IconButton(onClick = { viewModel.deleteExtension(ext.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Persistent Diagnostics Drawer
    diagnosticsTarget?.let { target ->
        val health = healthResults[target.id]
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        )
        ModalBottomSheet(
            onDismissRequest = { /* Persistent drawer: close via X button */ },
            sheetState = sheetState,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
            containerColor = NoirColors.SurfaceSecondary,
            contentColor = Color.White,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Text(ExtensionHealthChecker.sanitizeHost(target.manifestUrl), fontSize = 12.sp, color = NoirColors.TextTertiary)
                    }
                    IconButton(onClick = { diagnosticsTarget = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                    }
                }
                HorizontalDivider(color = NoirColors.BorderSubtle)
                DiagRow("Status", (health?.status ?: ExtensionHealthStatus.NOT_TESTED).label)
                DiagRow("Version", target.version)
                DiagRow("Type", target.kind.name)
                DiagRow("Manifest Valid", if (health?.manifestValid == true) "Yes" else if (health == null) "Not checked" else "No")
                DiagRow("Functional Test", health?.functionalTestStatus ?: "Not run")
                DiagRow("Authentication", health?.authenticationStatus ?: "Unknown")
                if (health?.httpStatusCode != null) DiagRow("HTTP Code", "${health.httpStatusCode}")
                if (health != null && health.latencyMs > 0L) DiagRow("Latency", "${health.latencyMs} ms")
                if (health != null && health.supportedResources.isNotEmpty()) DiagRow("Resources", health.supportedResources.joinToString(", "))
                if (health != null && health.diagnosticMessage.isNotBlank()) {
                    HorizontalDivider(color = NoirColors.BorderSubtle)
                    Text("Diagnosis", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NoirColors.TextTertiary)
                    Text(health.diagnosticMessage, fontSize = 13.sp, color = Color.White)
                    if (health.recommendedAction.isNotBlank()) {
                        Text(health.recommendedAction, fontSize = 12.sp, color = accent)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { testSingle(target) },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test Again", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            val summary = buildString {
                                appendLine("Extension: ${target.name} (${target.kind.name})")
                                appendLine("Host: ${ExtensionHealthChecker.sanitizeHost(target.manifestUrl)}")
                                appendLine("Status: ${(health?.status ?: ExtensionHealthStatus.NOT_TESTED).label}")
                                appendLine("HTTP: ${health?.httpStatusCode ?: "N/A"} | Latency: ${health?.latencyMs ?: 0}ms")
                                appendLine("Functional: ${health?.functionalTestStatus ?: "Not run"}")
                                appendLine("Diagnosis: ${health?.diagnosticMessage ?: "None"}")
                            }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("NOIR Diagnostics", summary))
                            NoirTopNotificationManager.success("Copied", "Sanitized diagnostics copied to clipboard.")
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy Info", color = Color.White)
                    }
                }
            }
        }
    }

    preview?.let { p ->
        AlertDialog(
            onDismissRequest = { viewModel.clearInstallPreview() },
            containerColor = NoirColors.SurfaceSecondary,
            titleContentColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text(p.name, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MediaBadge(p.kind.name, tone = BadgeTone.MUTED)
                    Text(p.description, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    p.warning?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = NoirColors.Warning)
                    }
                }
            },
            confirmButton = {
                if (p.isSupported) {
                    Button(
                        onClick = { viewModel.confirmInstallPreview(); installUrl = "" },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Install", maxLines = 1) }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearInstallPreview() }) {
                    Text("Close", color = NoirColors.TextSecondary)
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            titleContentColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Import Extension Backup", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { jsonFilePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload JSON File from Device", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(
                        value = importJson,
                        onValueChange = { importJson = it },
                        placeholder = { Text("{\"schemaVersion\":1,\"stremioUrls\":[...]}") },
                        minLines = 5,
                        maxLines = 8,
                        shape = RoundedCornerShape(12.dp),
                        colors = noirTextFieldColors(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importExtensionsJson(importJson)
                        importJson = ""
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Import", maxLines = 1) }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel", color = NoirColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun HealthSummaryMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 10.5.sp, color = NoirColors.TextTertiary)
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = NoirColors.TextTertiary)
        Text(value, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

private fun healthStatusColor(status: ExtensionHealthStatus): Color = when (status) {
    ExtensionHealthStatus.WORKING, ExtensionHealthStatus.ONLINE -> Color(0xFF4ADE80)
    ExtensionHealthStatus.CONFIG_REQUIRED, ExtensionHealthStatus.NO_RESULTS -> Color(0xFFFBBF24)
    ExtensionHealthStatus.AUTH_REQUIRED, ExtensionHealthStatus.ACCESS_DENIED, ExtensionHealthStatus.RATE_LIMITED -> Color(0xFFFB923C)
    ExtensionHealthStatus.OFFLINE, ExtensionHealthStatus.INVALID_MANIFEST, ExtensionHealthStatus.SERVER_ERROR -> Color(0xFFF87171)
    ExtensionHealthStatus.CHECKING -> Color(0xFF60A5FA)
    ExtensionHealthStatus.NOT_TESTED, ExtensionHealthStatus.DISABLED -> Color(0xFFA1A1AA)
}
