package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VerifiedUser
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
import androidx.compose.ui.text.input.KeyboardCapitalization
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
fun RegisterScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onAuthenticated: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    val isBusy by viewModel.isAuthBusy.collectAsState()
    val error by viewModel.authError.collectAsState()
    val diagnostics by viewModel.firebaseDiagnostics.collectAsState()
    val pendingVerificationEmail by viewModel.verificationPendingEmail.collectAsState()
    val settings by viewModel.settings.collectAsState()

    val accent = LocalNoirAccent.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var acceptedTerms by rememberSaveable { mutableStateOf(false) }
    var termsError by remember { mutableStateOf<String?>(null) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var sentToEmail by remember { mutableStateOf<String?>(null) }

    val emailInvalid = email.isNotBlank() && !SyncHelpers.isValidEmail(email)
    val confirmMismatch = confirmPassword.isNotBlank() && confirmPassword != password
    val fieldsValid = SyncHelpers.validateRegisterInput(displayName, email, password, confirmPassword) == null
    val canSubmit = !isBusy && fieldsValid && acceptedTerms

    val activePendingEmail = pendingVerificationEmail ?: sentToEmail

    NoirAuthScaffold(
        topTitle = "Create Account",
        heroTitle = "Create your NOIR account",
        heroSubtitle = "Save your watchlist, playback progress, audio mappings, and extensions safely to Cloud Firestore.",
        diagnostics = diagnostics,
        onBack = onBack,
        onClearErrorOnDispose = { viewModel.clearAuthError() },
        onContinueAsGuest = onBack,
        onTestConnection = { viewModel.testFirebaseConnection() },
        onToggleEmulator = { viewModel.configureDebugEmulator(it) },
        emulatorEnabled = settings.firebaseEmulatorEnabled
    ) {
        if (activePendingEmail != null) {
            EmailVerificationBannerCard(
                email = activePendingEmail,
                isBusy = isBusy,
                onCheckVerified = { viewModel.reloadAuthAndSync(onVerified = onAuthenticated) },
                onResendVerification = { viewModel.resendVerificationEmail() },
                onContinueLimited = {
                    viewModel.dismissVerificationBanner()
                    onAuthenticated()
                }
            )
            error?.let { NoirErrorBanner(message = it) }
        } else {
            error?.let { NoirErrorBanner(message = it) }

            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    displayName = it
                    viewModel.clearAuthError()
                },
                label = { Text("Full Name") },
                leadingIcon = {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = NoirColors.TextSecondary)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(16.dp),
                colors = noirTextFieldColors(accent),
                modifier = Modifier.fillMaxWidth()
            )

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
                shape = RoundedCornerShape(16.dp),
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
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(16.dp),
                colors = noirTextFieldColors(accent),
                modifier = Modifier.fillMaxWidth()
            )

            PasswordStrengthBar(password = password)

            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    viewModel.clearAuthError()
                },
                label = { Text("Confirm Password") },
                leadingIcon = {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = NoirColors.TextSecondary)
                },
                trailingIcon = {
                    IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                        Icon(
                            imageVector = if (confirmPasswordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (confirmPasswordVisible) "Hide confirm password" else "Show confirm password",
                            tint = NoirColors.TextSecondary
                        )
                    }
                },
                isError = confirmMismatch,
                supportingText = if (confirmMismatch) {
                    { Text("Passwords do not match", color = NoirColors.Error) }
                } else null,
                visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (!acceptedTerms) {
                            termsError = "Please accept the Terms & Conditions and Privacy Policy to create an account."
                        } else if (canSubmit) {
                            viewModel.registerEmail(
                                name = displayName,
                                email = email,
                                password = password,
                                confirmPassword = confirmPassword,
                                onVerificationSent = { sentToEmail = it },
                                onSuccess = onAuthenticated
                            )
                        }
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                colors = noirTextFieldColors(accent),
                modifier = Modifier.fillMaxWidth()
            )

            TermsAgreementRow(
                checked = acceptedTerms,
                onCheckedChange = {
                    acceptedTerms = it
                    if (it) termsError = null
                },
                errorText = termsError,
                onOpenTerms = { showTermsDialog = true }
            )

            Spacer(Modifier.height(2.dp))

            Button(
                onClick = {
                    focusManager.clearFocus()
                    if (!acceptedTerms) {
                        termsError = "Please accept the Terms & Conditions and Privacy Policy to create an account."
                    } else {
                        viewModel.registerEmail(
                            name = displayName,
                            email = email,
                            password = password,
                            confirmPassword = confirmPassword,
                            onVerificationSent = { sentToEmail = it },
                            onSuccess = onAuthenticated
                        )
                    }
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White.copy(alpha = 0.24f),
                    disabledContentColor = Color.Black.copy(alpha = 0.45f)
                ),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text("Create Account", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = NoirColors.Divider, thickness = 0.5.dp)
                Text("OR", style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                HorizontalDivider(modifier = Modifier.weight(1f), color = NoirColors.Divider, thickness = 0.5.dp)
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
                shape = CircleShape,
                border = BorderStroke(0.75.dp, NoirColors.GlassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = if (diagnostics.hasWebClientId) "Sign up with Google" else "Sign up with Google (Setup Needed)",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Already have an account?",
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextSecondary
            )
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = onNavigateToLogin) {
                Text(
                    text = "Sign In",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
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
