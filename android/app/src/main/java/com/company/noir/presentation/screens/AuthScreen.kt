package com.company.noir.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.BuildConfig
import com.company.noir.R
import com.company.noir.data.model.FirebaseConnectionDiagnostics
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopAppBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun AuthScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onAuthenticated: () -> Unit,
    onOpenRegister: () -> Unit = {}
) {
    LoginScreen(
        viewModel = viewModel,
        onBack = onBack,
        onAuthenticated = onAuthenticated,
        onNavigateToRegister = onOpenRegister
    )
}

@Composable
fun NoirAuthScaffold(
    topTitle: String,
    heroTitle: String,
    heroSubtitle: String,
    diagnostics: FirebaseConnectionDiagnostics,
    onBack: () -> Unit,
    onClearErrorOnDispose: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onTestConnection: () -> Unit,
    onToggleEmulator: (Boolean) -> Unit,
    emulatorEnabled: Boolean,
    allowGuestAccess: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = LocalNoirAccent.current
    DisposableEffect(Unit) {
        onDispose { onClearErrorOnDispose() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background)
    ) {
        // Ultra-subtle neutral AMOLED specular sheen behind header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.06f),
                            Color.White.copy(alpha = 0.015f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            NoirTopAppBar(
                title = topTitle,
                onBack = onBack,
                actions = {
                    FirebaseStatusChip(diagnostics = diagnostics)
                    Spacer(Modifier.width(12.dp))
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Branded Logo + Title Header
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0A0A0A))
                            .border(0.75.dp, NoirColors.GlassBorder, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.noir_logo),
                            contentDescription = "NOIR Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(52.dp)
                        )
                    }
                    Text(
                        text = heroTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = heroSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }

                // Main Auth Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(NoirColors.Surface)
                        .border(0.75.dp, NoirColors.GlassBorder, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )

                FirebaseDiagnosticNoticeCard(
                    diagnostics = diagnostics,
                    emulatorEnabled = emulatorEnabled,
                    onTestConnection = onTestConnection,
                    onToggleEmulator = onToggleEmulator
                )

                if (allowGuestAccess) {
                    TextButton(onClick = onContinueAsGuest) {
                        Text(
                            text = "Continue as Guest",
                            color = NoirColors.TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FirebaseStatusChip(diagnostics: FirebaseConnectionDiagnostics) {
    val (label, tone) = when {
        !diagnostics.isAppConfigured -> "NO CONFIG" to BadgeTone.WARNING
        diagnostics.isEmulatorActive -> "EMULATOR" to BadgeTone.ACCENT
        diagnostics.isSignedIn && diagnostics.isEmailVerified -> "FIREBASE OK" to BadgeTone.SUCCESS
        diagnostics.isSignedIn -> "VERIFY EMAIL" to BadgeTone.WARNING
        else -> "READY" to BadgeTone.SUCCESS
    }
    MediaBadge(text = label, tone = tone)
}

@Composable
fun EmailVerificationBannerCard(
    email: String,
    isBusy: Boolean,
    onCheckVerified: () -> Unit,
    onResendVerification: () -> Unit,
    onContinueLimited: () -> Unit
) {
    val accent = LocalNoirAccent.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1A150B))
            .border(0.85.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MarkEmailRead,
                    contentDescription = null,
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Verify your email to enable Firestore sync",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = "Verification link sent to $email. Firestore rules require email verification before saving cloud data.",
                    fontSize = 12.sp,
                    color = NoirColors.TextSecondary
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onCheckVerified,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Text("I've Verified", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onResendVerification,
                enabled = !isBusy,
                border = BorderStroke(0.75.dp, NoirColors.Border),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Resend", color = Color.White, fontSize = 12.5.sp, maxLines = 1)
            }
        }
        TextButton(
            onClick = onContinueLimited,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Continue to app now", fontSize = 12.sp, color = NoirColors.TextSecondary)
        }
    }
}

@Composable
fun PasswordStrengthBar(password: String) {
    if (password.isEmpty()) return
    val score = SyncHelpers.passwordStrengthScore(password)
    val label = SyncHelpers.passwordStrengthLabel(score)
    val activeColor = when (score) {
        0, 1 -> NoirColors.Error
        2 -> Color(0xFFF59E0B)
        3 -> Color(0xFF38BDF8)
        else -> Color(0xFF22C55E)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(4) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (idx < score.coerceAtLeast(1)) activeColor else NoirColors.BorderSubtle)
                )
            }
        }
        Text(
            text = "Password strength: $label (min. 6 characters)",
            fontSize = 11.5.sp,
            color = NoirColors.TextSecondary
        )
    }
}

@Composable
fun ForgotPasswordDialog(
    initialEmail: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSendReset: (String) -> Unit
) {
    val accent = LocalNoirAccent.current
    var resetEmail by remember(initialEmail) { mutableStateOf(initialEmail) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoirColors.SurfaceSecondary,
        titleContentColor = Color.White,
        textContentColor = NoirColors.TextSecondary,
        title = { Text("Reset Password", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the email linked to your NOIR account. We will send a Firebase password reset link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                OutlinedTextField(
                    value = resetEmail,
                    onValueChange = {
                        resetEmail = it
                        validationError = null
                    },
                    label = { Text("Email Address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = noirTextFieldColors(accent),
                    modifier = Modifier.fillMaxWidth()
                )
                validationError?.let {
                    Text(it, color = NoirColors.Error, fontSize = 12.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = NoirColors.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!SyncHelpers.isValidEmail(resetEmail)) {
                        validationError = "Please enter a valid email address."
                    } else {
                        onSendReset(resetEmail.trim())
                    }
                },
                enabled = !isBusy && resetEmail.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
            ) {
                Text("Send Reset Link")
            }
        }
    )
}

@Composable
private fun FirebaseDiagnosticNoticeCard(
    diagnostics: FirebaseConnectionDiagnostics,
    emulatorEnabled: Boolean,
    onTestConnection: () -> Unit,
    onToggleEmulator: (Boolean) -> Unit
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    var expanded by remember(diagnostics.isAppConfigured) { mutableStateOf(!diagnostics.isAppConfigured) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NoirColors.Card)
            .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (diagnostics.isAppConfigured) accentSoft else NoirColors.ErrorSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (diagnostics.isAppConfigured) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = if (diagnostics.isAppConfigured) accent else NoirColors.Error,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Firebase DB · ${diagnostics.statusText}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = diagnostics.detailText,
                    fontSize = 11.5.sp,
                    color = NoirColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (expanded) "Hide" else "Details",
                fontSize = 11.5.sp,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storage,
                        contentDescription = null,
                        tint = NoirColors.TextTertiary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Target DB: ${diagnostics.databaseId}",
                        fontSize = 11.5.sp,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!diagnostics.isAppConfigured) {
                    Text(
                        text = "To activate Firebase Auth & Firestore:\n1. Download google-services.json from Firebase Console (package com.company.noir).\n2. Place it at android/app/google-services.json.\n3. Add your Web Client ID in strings.xml for Google Sign-In.",
                        fontSize = 11.5.sp,
                        color = NoirColors.TextSecondary,
                        lineHeight = 16.sp
                    )
                } else {
                    OutlinedButton(
                        onClick = onTestConnection,
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Test Firestore Connection", color = Color.White, fontSize = 12.sp)
                    }
                }

                if (BuildConfig.DEBUG && diagnostics.isAppConfigured) {
                    NoirSwitchRow(
                        title = "Use Local Firebase Emulator",
                        subtitle = "Auth :9099 & Firestore :8080 on 10.0.2.2",
                        checked = emulatorEnabled,
                        onCheckedChange = onToggleEmulator
                    )
                }
            }
        }
    }
}

@Composable
fun TermsAgreementRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    errorText: String?,
    onOpenTerms: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val annotated = buildAnnotatedString {
        append("I agree to NOIR's ")
        withStyle(
            SpanStyle(
                color = accent,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline
            )
        ) {
            append("Terms & Conditions")
        }
        append(" and ")
        withStyle(
            SpanStyle(
                color = accent,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline
            )
        ) {
            append("Privacy Policy")
        }
        append(".")
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NoirColors.Card)
                .border(
                    width = 0.75.dp,
                    color = when {
                        errorText != null -> NoirColors.Error.copy(alpha = 0.65f)
                        checked -> accent.copy(alpha = 0.45f)
                        else -> NoirColors.BorderSubtle
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable { onCheckedChange(!checked) }
                .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = accent,
                    uncheckedColor = NoirColors.TextSecondary,
                    checkmarkColor = Color.White
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = annotated,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = NoirColors.TextPrimary
                )
                Text(
                    text = "Tap to view Terms & Privacy Policy",
                    fontSize = 11.sp,
                    color = accent,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable(onClick = onOpenTerms)
                )
            }
        }
        errorText?.let { msg ->
            Text(
                text = msg,
                fontSize = 11.5.sp,
                color = NoirColors.Error,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
fun TermsAndPrivacyDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoirColors.SurfaceSecondary,
        titleContentColor = Color.White,
        textContentColor = NoirColors.TextSecondary,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Terms & Privacy Policy", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Account & Cloud Sync",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = "When you sign in via Email/Password or Google SSO, NOIR stores your profile, watchlist, favorites, watch progress, and non-sensitive settings in Cloud Firestore under your authenticated UID. Email accounts must be verified before writing cloud data.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Text(
                    text = "2. Credentials & Media Privacy",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = "Personal API keys (TMDB, MDBList, OpenSubtitles) and direct stream URLs/tokens are stored locally on your device and stripped before Firestore backups or audio mapping sync.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Text(
                    text = "3. User Add-ons & Attribution",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = "You are responsible for the third-party extensions and media sources you configure. Movie/TV metadata and OTT availability use TMDB & JustWatch APIs without endorsement.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = NoirColors.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Accept & Continue", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
