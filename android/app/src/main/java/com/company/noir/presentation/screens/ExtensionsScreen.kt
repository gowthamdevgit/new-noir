package com.company.noir.presentation.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.company.noir.data.model.ExtensionKind
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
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

    var selectedTab by remember { mutableStateOf("All") }
    var installUrl by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJson by remember { mutableStateOf("") }

    val filtered = remember(extensions, selectedTab) {
        extensions.filter { ext ->
            when (selectedTab) {
                "Stremio" -> ext.kind == ExtensionKind.STREMIO
                "Nuvio" -> ext.kind == ExtensionKind.NUVIO
                "IPTV" -> ext.kind == ExtensionKind.M3U
                else -> true
            }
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Stremio", "Nuvio", "IPTV", "Discover").forEach { tab ->
                NoirFilterChip(
                    label = tab,
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                MediaBadge(item.badge, tone = BadgeTone.MUTED)
                            }
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = ext.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    MediaBadge(ext.kind.name, tone = BadgeTone.MUTED)
                                    if (ext.isBuiltIn) MediaBadge("BUILT-IN", tone = BadgeTone.INFO)
                                    if (ext.isRegionalTamil) TamilAudioBadge()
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
                            if (!ext.isBuiltIn) {
                                Spacer(Modifier.width(2.dp))
                                IconButton(onClick = { viewModel.deleteExtension(ext.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                        if (ext.description.isNotBlank()) {
                            Text(
                                text = ext.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
