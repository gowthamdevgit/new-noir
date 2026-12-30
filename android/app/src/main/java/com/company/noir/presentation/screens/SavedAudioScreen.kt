package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.TimeFormatters
import com.company.noir.data.local.SavedExternalAudioEntity
import com.company.noir.player.PrivateAudioStorageStats
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SavedAudioSort(val label: String) {
    RECENT("Date"),
    SIZE("Size")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedAudioScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val scope = rememberCoroutineScope()
    val storage = viewModel.repository.externalAudioStorage
    val authSnapshot by viewModel.authSnapshot.collectAsState()
    val userId = authSnapshot?.uid ?: viewModel.activeProfileId.collectAsState().value

    val savedTracks by remember(userId) { storage.observeSavedAudio(userId) }.collectAsState(initial = emptyList())
    var stats by remember { mutableStateOf(PrivateAudioStorageStats()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLanguage by remember { mutableStateOf("All") }
    var sortMode by remember { mutableStateOf(SavedAudioSort.RECENT) }

    val selectedIds = remember { mutableStateListOf<String>() }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var detailsTarget by remember { mutableStateOf<SavedExternalAudioEntity?>(null) }
    var syncTarget by remember { mutableStateOf<SavedExternalAudioEntity?>(null) }

    suspend fun refreshStats() {
        stats = storage.getStorageStats(userId)
    }

    LaunchedEffect(userId, savedTracks.size) {
        refreshStats()
    }

    val availableLanguages = remember(savedTracks) {
        listOf("All") + savedTracks.map { it.language.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filteredTracks = remember(savedTracks, searchQuery, selectedLanguage, sortMode) {
        val q = searchQuery.trim().lowercase(Locale.US)
        savedTracks
            .filter { item ->
                val matchesLang = selectedLanguage == "All" || item.language.equals(selectedLanguage, ignoreCase = true)
                val matchesQuery = q.isEmpty() ||
                    item.movieTitle.lowercase(Locale.US).contains(q) ||
                    item.language.lowercase(Locale.US).contains(q) ||
                    (item.codec?.lowercase(Locale.US)?.contains(q) == true)
                matchesLang && matchesQuery
            }
            .let { list ->
                when (sortMode) {
                    SavedAudioSort.RECENT -> list.sortedByDescending { it.updatedAt }
                    SavedAudioSort.SIZE -> list.sortedByDescending { it.fileSize }
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
            .statusBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (selectedIds.isNotEmpty()) selectedIds.clear() else onBack()
                }
            ) {
                Icon(
                    imageVector = if (selectedIds.isNotEmpty()) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectedIds.isNotEmpty()) "${selectedIds.size} Selected" else "Saved Audio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = "Private in-app storage • Hidden from other apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
            }
            if (selectedIds.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val targets = savedTracks.filter { it.id in selectedIds }
                        scope.launch {
                            storage.deleteTracks(targets)
                            selectedIds.clear()
                            refreshStats()
                            viewModel.showMessage("Deleted ${targets.size} saved audio track(s)")
                        }
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete selected", tint = Color(0xFFEF4444))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Storage Summary Card
            item(key = "storage_summary") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NoirColors.SurfaceSecondary,
                    border = BorderStroke(0.75.dp, NoirColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Storage, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Private Audio Storage",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StorageStatBlock("Saved Tracks", "${stats.savedTrackCount}")
                            StorageStatBlock("Saved Size", formatBytes(stats.totalSavedBytes))
                            StorageStatBlock("Temp Cache", formatBytes(stats.tempCacheBytes))
                            StorageStatBlock("Free Space", formatBytes(stats.availableDeviceBytes))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val freed = storage.clearPreparationCache()
                                        viewModel.repository.audioCacheManager.clearTemporaryCache()
                                        refreshStats()
                                        viewModel.showMessage("Cleared ${formatBytes(freed)} temporary cache")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, NoirColors.Border)
                            ) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("Clear Cache", fontSize = 12.sp, color = Color.White, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showDeleteAllDialog = true },
                                enabled = savedTracks.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, Color(0x66EF4444))
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFEF4444))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete All", fontSize = 12.sp, color = Color(0xFFEF4444), maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Search & Filters
            item(key = "search_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search saved audio by movie, language, or codec...", fontSize = 13.sp, color = NoirColors.TextTertiary) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NoirColors.TextSecondary) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = NoirColors.TextSecondary)
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = NoirColors.Border,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = NoirColors.Card,
                            unfocusedContainerColor = NoirColors.Card
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        availableLanguages.forEach { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang },
                                label = { Text(lang, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        SavedAudioSort.entries.forEach { sort ->
                            FilterChip(
                                selected = sortMode == sort,
                                onClick = { sortMode = sort },
                                label = { Text("Sort: ${sort.label}", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color.White.copy(alpha = 0.16f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            if (filteredTracks.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = NoirColors.TextTertiary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (savedTracks.isEmpty()) "No saved audio tracks yet" else "No matching audio tracks",
                            style = MaterialTheme.typography.titleSmall,
                            color = NoirColors.TextSecondary
                        )
                        Text(
                            text = "Prepared external audio saved for offline reuse appears securely here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextTertiary
                        )
                    }
                }
            } else {
                items(items = filteredTracks, key = { it.id }) { track ->
                    val isSelected = track.id in selectedIds
                    var menuOpen by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) accent.copy(alpha = 0.14f) else NoirColors.Card)
                            .border(
                                width = if (isSelected) 1.dp else 0.75.dp,
                                color = if (isSelected) accent else NoirColors.Border,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        if (isSelected) selectedIds.remove(track.id) else selectedIds.add(track.id)
                                    } else {
                                        detailsTarget = track
                                    }
                                },
                                onLongClick = {
                                    if (isSelected) selectedIds.remove(track.id) else selectedIds.add(track.id)
                                }
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 52.dp, height = 74.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(NoirColors.SurfaceSecondary),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!track.posterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = track.posterUrl,
                                    contentDescription = track.movieTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Default.Audiotrack, contentDescription = null, tint = NoirColors.TextTertiary)
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = track.movieTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val epLabel = if (track.seasonNumber != null && track.episodeNumber != null) {
                                "S${track.seasonNumber} E${track.episodeNumber} • "
                            } else ""
                            val quality = listOfNotNull(track.codec, track.channels).joinToString(" ").ifBlank { "Original Audio" }
                            Text(
                                text = "$epLabel${track.language} • $quality",
                                fontSize = 12.sp,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatBytes(track.fileSize)} • ${formatDate(track.createdAt)} • Offset ${formatOffset(track.audioOffsetMs)}",
                                fontSize = 11.sp,
                                color = NoirColors.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = NoirColors.TextSecondary)
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = NoirColors.Elevated
                            ) {
                                DropdownMenuItem(
                                    text = { Text("View Details", color = Color.White) },
                                    onClick = {
                                        menuOpen = false
                                        detailsTarget = track
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Adjust Synchronization", color = Color.White) },
                                    onClick = {
                                        menuOpen = false
                                        syncTarget = track
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete Audio", color = Color(0xFFEF4444)) },
                                    onClick = {
                                        menuOpen = false
                                        scope.launch {
                                            storage.deleteTrack(track)
                                            refreshStats()
                                            viewModel.showMessage("Deleted ${track.language} audio for ${track.movieTitle}")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text("Delete all saved audio?", color = Color.White) },
            text = {
                Text(
                    "This will permanently remove downloaded audio tracks from Noir and free up device storage.",
                    color = NoirColors.TextSecondary
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllDialog = false
                        scope.launch {
                            storage.deleteAllForUser(userId)
                            refreshStats()
                            viewModel.showMessage("All saved audio tracks deleted")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete All", color = Color.White)
                }
            }
        )
    }

    detailsTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text(target.movieTitle, color = Color.White, maxLines = 2) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("Language", target.language)
                    DetailRow("Codec", target.codec ?: "Unknown")
                    DetailRow("Channels", target.channels ?: "Unknown")
                    if (target.bitrate != null) DetailRow("Bitrate", "${target.bitrate} kbps")
                    DetailRow("Duration", if (target.durationMs > 0L) TimeFormatters.formatDurationMs(target.durationMs) else "Unknown")
                    DetailRow("File Size", formatBytes(target.fileSize))
                    DetailRow("Sync Offset", formatOffset(target.audioOffsetMs))
                    DetailRow("Saved", formatDate(target.createdAt))
                    DetailRow("Storage", "Private app storage")
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsTarget = null }) {
                    Text("Close", color = accent)
                }
            }
        )
    }

    syncTarget?.let { target ->
        var sliderOffset by remember(target.id) { mutableLongStateOf(target.audioOffsetMs) }
        AlertDialog(
            onDismissRequest = { syncTarget = null },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text("Adjust Sync Offset", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${target.movieTitle} • ${target.language}", fontSize = 13.sp, color = NoirColors.TextSecondary)
                    Text("Offset: ${formatOffset(sliderOffset)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent)
                    Slider(
                        value = sliderOffset.toFloat(),
                        onValueChange = { sliderOffset = (it / 50f).toLong() * 50L },
                        valueRange = -5000f..5000f
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { syncTarget = null }) {
                    Text("Cancel", color = Color.White)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            storage.updateSyncOffset(target.id, sliderOffset)
                            syncTarget = null
                            viewModel.showMessage("Saved sync offset: ${formatOffset(sliderOffset)}")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Save", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun StorageStatBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 10.5.sp, color = NoirColors.TextTertiary)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = NoirColors.TextTertiary)
        Text(value, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

private fun formatDate(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown"
    return SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(epochMs))
}

private fun formatOffset(offsetMs: Long): String {
    return if (offsetMs > 0L) "+${offsetMs} ms" else "${offsetMs} ms"
}
