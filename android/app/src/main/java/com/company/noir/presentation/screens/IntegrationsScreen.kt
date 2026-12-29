package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.core.TmdbCredentialHelper
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.TmdbConnectionState
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun IntegrationsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val servers by viewModel.personalServers.collectAsState()
    val tmdbStatus by viewModel.tmdbStatus.collectAsState()
    val accent = LocalNoirAccent.current

    var tmdbKey by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
    var revealTmdb by remember { mutableStateOf(false) }
    var mdblistKey by remember(settings.mdblistApiKey) { mutableStateOf(settings.mdblistApiKey) }
    var openSubKey by remember(settings.openSubtitlesApiKey) { mutableStateOf(settings.openSubtitlesApiKey) }
    var serverName by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var serverToken by remember { mutableStateOf("") }

    val detectedTmdbMethod = remember(tmdbKey) {
        TmdbCredentialHelper.parse(tmdbKey)?.authMethod?.displayLabel
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        NoirTopAppBar(
            title = "Integrations",
            subtitle = "Optional metadata keys & personal servers",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Metadata Keys", style = MaterialTheme.typography.titleMedium)
                Text("Stored locally on this device only · Supports TMDB v3 API key or v4 Read Access Token", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = tmdbKey,
                    onValueChange = { tmdbKey = it },
                    label = { Text("TMDB API Key or Read Access Token") },
                    visualTransformation = if (revealTmdb) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealTmdb = !revealTmdb }) {
                            Icon(
                                imageVector = if (revealTmdb) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (revealTmdb) "Hide key" else "Show key"
                            )
                        }
                    },
                    supportingText = if (detectedTmdbMethod != null) {
                        { Text("Detected: $detectedTmdbMethod", fontSize = 11.sp, color = NoirColors.TextSecondary) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                if (tmdbStatus.state != TmdbConnectionState.UNCONFIGURED) {
                    val (bgColor, strokeColor, textColor, isErr) = when (tmdbStatus.state) {
                        TmdbConnectionState.CONNECTED -> listOf(NoirColors.SuccessSoft, NoirColors.Success.copy(alpha = 0.45f), Color(0xFF4ADE80), false)
                        TmdbConnectionState.VALIDATING -> listOf(NoirColors.InfoSoft, NoirColors.Info.copy(alpha = 0.45f), Color(0xFF7DD3FC), false)
                        TmdbConnectionState.RATE_LIMITED -> listOf(NoirColors.WarningSoft, NoirColors.Warning.copy(alpha = 0.45f), NoirColors.Warning, true)
                        else -> listOf(NoirColors.ErrorSoft, NoirColors.Error.copy(alpha = 0.45f), Color(0xFFF87171), true)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bgColor as Color)
                            .border(0.75.dp, strokeColor as Color, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (tmdbStatus.state == TmdbConnectionState.VALIDATING) {
                            CircularProgressIndicator(color = textColor as Color, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                        } else {
                            Icon(
                                imageVector = if (isErr as Boolean) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = textColor as Color,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = buildString {
                                append(tmdbStatus.message)
                                tmdbStatus.authTypeLabel?.let { append(" · $it") }
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = mdblistKey,
                    onValueChange = { mdblistKey = it },
                    label = { Text("MDBList API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openSubKey,
                    onValueChange = { openSubKey = it },
                    label = { Text("OpenSubtitles API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        viewModel.saveTmdbApiKey(
                            rawKey = tmdbKey,
                            otherMdblistKey = mdblistKey,
                            otherOpenSubKey = openSubKey
                        )
                    },
                    enabled = tmdbStatus.state != TmdbConnectionState.VALIDATING,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    if (tmdbStatus.state == TmdbConnectionState.VALIDATING) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Testing TMDB Key...", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    } else {
                        Text("Verify & Save Local Keys", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NoirColors.SurfaceSecondary)
                    .border(0.75.dp, NoirColors.Border, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Personal Media Server", style = MaterialTheme.typography.titleMedium)
                Text("Connect Jellyfin or Emby libraries", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = serverName,
                    onValueChange = { serverName = it },
                    label = { Text("Server Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Base URL (https://...)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverToken,
                    onValueChange = { serverToken = it },
                    label = { Text("Access Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (serverUrl.isNotBlank()) {
                            viewModel.addPersonalServer(
                                PersonalServerConfig(
                                    id = "srv_${System.currentTimeMillis()}",
                                    name = serverName.ifBlank { "My Media Server" },
                                    serverType = "JELLYFIN",
                                    baseUrl = serverUrl.trim(),
                                    accessToken = serverToken.trim()
                                )
                            )
                            serverName = ""
                            serverUrl = ""
                            serverToken = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) { Text("Add Server", fontWeight = FontWeight.SemiBold, maxLines = 1) }

                servers.forEach { srv ->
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
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = srv.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            MediaBadge(srv.serverType, tone = BadgeTone.INFO)
                        }
                        IconButton(onClick = { viewModel.removePersonalServer(srv.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
}
