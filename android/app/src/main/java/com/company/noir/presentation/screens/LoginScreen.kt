package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirTextFieldColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun LoginScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onAuthenticated: () -> Unit,
    onNavigateToRegister: () -> Unit
) {
    val isBusy by viewModel.isAuthBusy.collectAsState()
    val error by viewModel.authError.collectAsState()
    val diagnostics by viewModel.firebaseDiagnostics.collectAsState()
    val pendingVerificationEmail by viewModel.verificationPendingEmail.collectAsState()
    val settings by viewModel.settings.collectAsState()

    val accent = LocalNoirAccent.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var acceptedTerms by rememberSaveable { mutableStateOf(false) }
    var termsError by remember { mutableStateOf<String?>(null) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var resetConfirmation by remember { mutableStateOf<String?>(null) }

    val emailInvalid = email.isNotBlank() && !SyncHelpers.isValidEmail(email)
    val fieldsValid = SyncHelpers.isValidEmail(email) && password.length >= 6
    val canSubmit = !isBusy && fieldsValid && acceptedTerms

    NoirAuthScaffold(
        topTitle = "Sign In",
        heroTitle = "Welcome back to NOIR",
        heroSubtitle = "Sign in with Firebase to sync Continue Watching, library, profiles, and audio offsets.",
        diagnostics = diagnostics,
        onBack = onBack,
        onClearErrorOnDispose = { viewModel.clearAuthError() },
        onContinueAsGuest = onBack,
        onTestConnection = { viewModel.testFirebaseConnection() },
        onToggleEmulator = { viewModel.configureDebugEmulator(it) },
        emulatorEnabled = settings.firebaseEmulatorEnabled
    ) {
        pendingVerificationEmail?.let { pendingEmail ->
            EmailVerificationBannerCard(
                email = pendingEmail,
                isBusy = isBusy,
                onCheckVerified = { viewModel.reloadAuthAndSync(onVerified = onAuthenticated) },
                onResendVerification = { viewModel.resendVerificationEmail() },
                onContinueLimited = {
                    viewModel.dismissVerificationBanner()
                    onAuthenticated()
                }
            )
        }

        error?.let { NoirErrorBanner(message = it) }

        resetConfirmation?.let { msg ->
            Text(
                text = msg,
                fontSize = 12.5.sp,
                color = Color(0xFF22C55E),
                fontWeight = FontWeight.Medium
            )
        }

        OutlinedTextField(
            value = email,
            onValueChange = {
                email = it
                viewModel.clearAuthError()
            },
            label = { Text("Email Address") },
            leadingIcon = {
                Icon(Icons.Outlined.Email, contentDescription = null, tint = NoirColors.TextSecondary)
            },
            isError = emailInvalid,
            supportingText = if (emailInvalid) {
                { Text("Enter a valid email address", color = NoirColors.Error) }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(14.dp),
            colors = noirTextFieldColors(accent),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = password,
            onValueChange = {
                password = it
                viewModel.clearAuthError()
            },
            label = { Text("Password") },
            leadingIcon = {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = NoirColors.TextSecondary)
            },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                        tint = NoirColors.TextSecondary
                    )
                }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (!acceptedTerms) {
                        termsError = "Please tick the Terms & Conditions checkbox before signing in."
                    } else if (canSubmit) {
                        viewModel.signInEmail(email, password, onAuthenticated)
                    }
                }
            ),
            shape = RoundedCornerShape(14.dp),
            colors = noirTextFieldColors(accent),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = { showForgotDialog = true }) {
                Text(
                    text = "Forgot password?",
                    fontSize = 12.5.sp,
                    color = accent,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        TermsAgreementRow(
            checked = acceptedTerms,
            onCheckedChange = {
                acceptedTerms = it
                if (it) termsError = null
            },
            errorText = termsError,
            onOpenTerms = { showTermsDialog = true }
        )

        Button(
            onClick = {
                focusManager.clearFocus()
                if (!acceptedTerms) {
                    termsError = "Please accept the Terms & Conditions and Privacy Policy to sign in."
                } else {
                    viewModel.signInEmail(email, password, onAuthenticated)
                }
            },
            enabled = !isBusy && fieldsValid && acceptedTerms,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text("Sign In", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = NoirColors.BorderSubtle, thickness = 0.75.dp)
            Text("OR", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
            HorizontalDivider(modifier = Modifier.weight(1f), color = NoirColors.BorderSubtle, thickness = 0.75.dp)
        }

        OutlinedButton(
            onClick = {
                if (!acceptedTerms) {
                    termsError = "Please accept the Terms & Conditions and Privacy Policy before continuing with Google."
                } else {
                    viewModel.signInGoogle(context, onAuthenticated)
                }
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, NoirColors.Border),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = if (diagnostics.hasWebClientId) "Continue with Google" else "Continue with Google (Setup Needed)",
                color = Color.White,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }

        Spacer(Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "New to NOIR?",
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextSecondary
            )
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = onNavigateToRegister) {
                Text(
                    text = "Create Account",
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showForgotDialog) {
        ForgotPasswordDialog(
            initialEmail = email,
            isBusy = isBusy,
            onDismiss = { showForgotDialog = false },
            onSendReset = { targetEmail ->
                viewModel.sendPasswordReset(targetEmail) { confirmation ->
                    resetConfirmation = confirmation
                    showForgotDialog = false
                }
            }
        )
    }

    if (showTermsDialog) {
        TermsAndPrivacyDialog(
            onAccept = {
                acceptedTerms = true
                termsError = null
                showTermsDialog = false
            },
            onDismiss = { showTermsDialog = false }
        )
    }
}
