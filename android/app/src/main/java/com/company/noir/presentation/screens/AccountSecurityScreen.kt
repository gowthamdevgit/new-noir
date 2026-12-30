package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSecurityScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onSignedOut: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authSnapshot by viewModel.authSnapshot.collectAsState()
    val authManager = viewModel.repository.auth

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCreatePasswordSheet by remember { mutableStateOf(false) }
    var showChangePasswordSheet by remember { mutableStateOf(false) }

    val user = authSnapshot
    val hasGoogle = user?.hasGoogleLinked == true
    val hasPassword = user?.hasPasswordLinked == true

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
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Account & Security",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = "Manage sign-in methods and password",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x2622C55E),
                    border = BorderStroke(0.75.dp, Color(0x6622C55E)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(msg, color = Color(0xFF4ADE80), fontSize = 12.5.sp, modifier = Modifier.padding(12.dp))
                }
            }
            errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x26EF4444),
                    border = BorderStroke(0.75.dp, Color(0x66EF4444)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(err, color = Color(0xFFFCA5A5), fontSize = 12.5.sp, modifier = Modifier.padding(12.dp))
                }
            }

            // Profile Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NoirColors.SurfaceSecondary,
                border = BorderStroke(0.75.dp, NoirColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(NoirColors.Card),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!user?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user?.photoUrl,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.Person, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(28.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = user?.displayName?.takeIf { it.isNotBlank() } ?: "Noir Account",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = user?.email ?: "Not signed in",
                            fontSize = 13.sp,
                            color = NoirColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = if (user?.isEmailVerified == true) Icons.Default.CheckCircle else Icons.Default.Email,
                                contentDescription = null,
                                tint = if (user?.isEmailVerified == true) Color(0xFF4ADE80) else NoirColors.Warning,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (user?.isEmailVerified == true) "Email Verified" else "Email Not Verified",
                                fontSize = 11.sp,
                                color = if (user?.isEmailVerified == true) Color(0xFF4ADE80) else NoirColors.Warning
                            )
                        }
                    }
                }
            }

            // Sign-in Methods Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NoirColors.SurfaceSecondary,
                border = BorderStroke(0.75.dp, NoirColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "SIGN-IN METHODS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = NoirColors.TextTertiary,
                        letterSpacing = 1.sp
                    )
                    ProviderStatusRow("Google", if (hasGoogle) "Connected" else "Not connected", hasGoogle)
                    HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)
                    ProviderStatusRow("Email and Password", if (hasPassword) "Configured" else "Not configured", hasPassword)
                }
            }

            // Security Options Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NoirColors.SurfaceSecondary,
                border = BorderStroke(0.75.dp, NoirColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, null, tint = accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "SECURITY OPTIONS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = NoirColors.TextTertiary,
                            letterSpacing = 1.sp
                        )
                    }

                    if (user != null && !hasPassword) {
                        Button(
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                showCreatePasswordSheet = true
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create Password", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (user != null && hasPassword) {
                        Button(
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                showChangePasswordSheet = true
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Change Password", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (user != null && !hasGoogle) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    errorMessage = null
                                    statusMessage = null
                                    val res = authManager.linkGoogleToCurrentUser(context)
                                    res.onSuccess {
                                        statusMessage = "Google account connected successfully."
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Failed to connect Google account."
                                    }
                                    isBusy = false
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("Connect Google Account", color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (user?.email != null && hasPassword) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    errorMessage = null
                                    statusMessage = null
                                    val res = authManager.sendPasswordResetEmailResult(user.email!!)
                                    res.onSuccess { msg -> statusMessage = msg }
                                        .onFailure { err -> errorMessage = err.message }
                                    isBusy = false
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Default.Email, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send Password Reset Link", color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (user != null && !user.isEmailVerified) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    errorMessage = null
                                    val res = authManager.sendEmailVerification()
                                    res.onSuccess { statusMessage = "Verification email sent to ${user.email}." }
                                        .onFailure { err -> errorMessage = err.message }
                                    isBusy = false
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, NoirColors.Border),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Default.MarkEmailRead, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Verify Email", color = Color.White, fontWeight = FontWeight.Medium)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.signOut()
                            onSignedOut()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, Color(0x66EF4444)),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out", color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showCreatePasswordSheet && user != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var showNew by remember { mutableStateOf(false) }
        var showConfirm by remember { mutableStateOf(false) }
        var localError by remember { mutableStateOf<String?>(null) }
        var needsReauth by remember { mutableStateOf(false) }
        val strength = computePasswordStrength(newPass)

        ModalBottomSheet(
            onDismissRequest = { if (!isBusy) showCreatePasswordSheet = false },
            sheetState = sheetState,
            containerColor = NoirColors.SurfaceSecondary,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Create Password", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Create a Noir password to sign in using your email without Google. Your Google sign-in stays connected.",
                    fontSize = 12.5.sp,
                    color = NoirColors.TextSecondary
                )
                OutlinedTextField(
                    value = user.email.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Registered Email") },
                    singleLine = true,
                    colors = noirTextFieldColors(accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it; localError = null },
                    label = { Text("New Password") },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showNew = !showNew }) {
                            Icon(if (showNew) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = noirTextFieldColors(accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                PasswordStrengthBar(strength)
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it; localError = null },
                    label = { Text("Confirm Password") },
                    visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showConfirm = !showConfirm }) {
                            Icon(if (showConfirm) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = noirTextFieldColors(accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                localError?.let { Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp) }

                if (needsReauth && hasGoogle) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                val res = authManager.reauthenticateWithGoogle(context)
                                res.onSuccess {
                                    needsReauth = false
                                    localError = "Re-authenticated with Google. Tap Create Password again."
                                }.onFailure { err ->
                                    localError = err.message
                                }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Re-authenticate with Google", color = Color.White)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { showCreatePasswordSheet = false },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = NoirColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            if (newPass.length < 6) {
                                localError = "Password must be at least 6 characters."
                                return@Button
                            }
                            if (newPass != confirmPass) {
                                localError = "Passwords do not match."
                                return@Button
                            }
                            scope.launch {
                                isBusy = true
                                localError = null
                                val res = authManager.linkEmailPasswordToCurrentUser(newPass)
                                res.onSuccess {
                                    showCreatePasswordSheet = false
                                    statusMessage = "Password created successfully. You can now sign in with Google or your email and password."
                                }.onFailure { err ->
                                    val msg = err.message ?: "Failed to create password."
                                    localError = msg
                                    if (msg.contains("re-authenticate", ignoreCase = true)) {
                                        needsReauth = true
                                    }
                                }
                                isBusy = false
                            }
                        },
                        enabled = !isBusy && newPass.isNotBlank() && confirmPass.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).height(46.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        else Text("Create Password", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showChangePasswordSheet && user != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var currentPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var localError by remember { mutableStateOf<String?>(null) }
        val strength = computePasswordStrength(newPass)

        ModalBottomSheet(
            onDismissRequest = { if (!isBusy) showChangePasswordSheet = false },
            sheetState = sheetState,
            containerColor = NoirColors.SurfaceSecondary,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Change Password", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                OutlinedTextField(
                    value = currentPass,
                    onValueChange = { currentPass = it; localError = null },
                    label = { Text("Current Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = noirTextFieldColors(accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it; localError = null },
                    label = { Text("New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = noirTextFieldColors(accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                PasswordStrengthBar(strength)
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it; localError = null },
                    label = { Text("Confirm New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = noirTextFieldColors(accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                localError?.let { Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp) }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { showChangePasswordSheet = false },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = NoirColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            if (newPass.length < 6) {
                                localError = "New password must be at least 6 characters."
                                return@Button
                            }
                            if (newPass != confirmPass) {
                                localError = "New passwords do not match."
                                return@Button
                            }
                            scope.launch {
                                isBusy = true
                                localError = null
                                val res = authManager.changePassword(
                                    currentPassword = currentPass.takeIf { it.isNotEmpty() },
                                    newPassword = newPass
                                )
                                res.onSuccess {
                                    showChangePasswordSheet = false
                                    statusMessage = "Your password has been updated successfully."
                                }.onFailure { err ->
                                    localError = err.message ?: "Failed to update password."
                                }
                                isBusy = false
                            }
                        },
                        enabled = !isBusy && newPass.isNotBlank() && confirmPass.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f).height(46.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        else Text("Update Password", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ProviderStatusRow(title: String, status: String, connected: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(
            text = status,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (connected) Color(0xFF4ADE80) else NoirColors.TextTertiary
        )
    }
}

private fun computePasswordStrength(password: String): Pair<Float, String> {
    if (password.isEmpty()) return 0f to ""
    var score = 0
    if (password.length >= 6) score++
    if (password.length >= 10) score++
    if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    return when {
        score <= 1 -> 0.25f to "Weak"
        score == 2 -> 0.5f to "Fair"
        score == 3 || score == 4 -> 0.75f to "Good"
        else -> 1f to "Strong"
    }
}

@Composable
private fun PasswordStrengthBar(strength: Pair<Float, String>) {
    val (fraction, label) = strength
    if (label.isEmpty()) return
    val color = when {
        fraction <= 0.25f -> Color(0xFFEF4444)
        fraction <= 0.5f -> Color(0xFFF59E0B)
        fraction <= 0.75f -> Color(0xFF38BDF8)
        else -> Color(0xFF4ADE80)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { fraction },
            color = color,
            trackColor = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
        )
        Text("Strength: $label (min 6 characters)", fontSize = 11.sp, color = color)
    }
}
