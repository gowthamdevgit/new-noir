package com.company.noir.data.remote.firebase

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.company.noir.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean

sealed class AuthResult {
    data class Success(val user: FirebaseUser) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

data class AuthUserSnapshot(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    val authProvider: String,
    val isEmailVerified: Boolean,
    val linkedProviders: List<String> = emptyList()
) {
    val hasGoogleLinked: Boolean
        get() = GoogleAuthProvider.PROVIDER_ID in linkedProviders || authProvider == GoogleAuthProvider.PROVIDER_ID

    val hasPasswordLinked: Boolean
        get() = EmailAuthProvider.PROVIDER_ID in linkedProviders
}

class AuthManager(private val context: Context) {

    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val auth: FirebaseAuth?
        get() = if (isConfigured) FirebaseAuth.getInstance() else null

    val currentUser: FirebaseUser?
        get() = auth?.currentUser

    private val reloadTick = MutableStateFlow(0)

    companion object {
        private val authEmulatorApplied = AtomicBoolean(false)
        @Volatile
        private var activeEmulatorEndpoint: String? = null
    }

    val isEmulatorConnected: Boolean
        get() = authEmulatorApplied.get()

    val authStateFlow: Flow<FirebaseUser?> = if (!isConfigured) {
        flowOf(null)
    } else {
        callbackFlow {
            val firebaseAuth = FirebaseAuth.getInstance()
            val listener = FirebaseAuth.AuthStateListener { state ->
                trySend(state.currentUser)
            }
            firebaseAuth.addAuthStateListener(listener)
            trySend(firebaseAuth.currentUser)
            awaitClose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    /**
     * Emits an updated snapshot both when auth state changes and when `reloadCurrentUser()` runs
     * (crucial when user verifies their email outside the app and returns).
     */
    val authSnapshotFlow: Flow<AuthUserSnapshot?> = combine(authStateFlow, reloadTick) { user, _ ->
        user?.toSnapshot()
    }

    fun FirebaseUser.toSnapshot(): AuthUserSnapshot {
        val providers = providerData
            .map { it.providerId }
            .filter { it == GoogleAuthProvider.PROVIDER_ID || it == EmailAuthProvider.PROVIDER_ID }
            .distinct()
        val provider = resolveAuthProvider(this)
        val verified = isEmailVerified || provider == GoogleAuthProvider.PROVIDER_ID
        return AuthUserSnapshot(
            uid = uid,
            email = email,
            displayName = displayName,
            photoUrl = upgradeGooglePhotoUrl(photoUrl?.toString()),
            authProvider = provider,
            isEmailVerified = verified,
            linkedProviders = providers
        )
    }

    private fun upgradeGooglePhotoUrl(raw: String?): String? {
        val url = raw?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: return null
        return url
            .replace("=s96-c", "=s256-c")
            .replace("/s96-c/", "/s256-c/")
    }

    fun resolveAuthProvider(user: FirebaseUser?): String {
        val hasGoogle = user?.providerData?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
        return if (hasGoogle) "google.com" else "password"
    }

    fun isUserVerified(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return user.isEmailVerified || resolveAuthProvider(user) == "google.com"
    }

    fun hasValidWebClientId(): Boolean {
        val webClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrDefault("")
        return webClientId.isNotBlank() && !webClientId.startsWith("REPLACE_")
    }

    fun firebaseProjectId(): String? {
        if (!isConfigured) return null
        return runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()
    }

    fun configureDebugEmulator(host: String, port: Int): Boolean {
        val instance = auth ?: return false
        val endpoint = "${host.trim().ifBlank { "10.0.2.2" }}:$port"
        if (authEmulatorApplied.get()) {
            return activeEmulatorEndpoint == endpoint
        }
        return runCatching {
            instance.useEmulator(host.trim().ifBlank { "10.0.2.2" }, port)
            authEmulatorApplied.set(true)
            activeEmulatorEndpoint = endpoint
            true
        }.getOrDefault(false)
    }

    suspend fun reloadCurrentUser(): Result<AuthUserSnapshot?> {
        val user = currentUser ?: return Result.success(null)
        return runCatching {
            user.reload().await()
            user.getIdToken(true).await()
            val refreshed = auth?.currentUser ?: user
            reloadTick.value = reloadTick.value + 1
            refreshed.toSnapshot()
        }
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult {
        val instance = auth ?: return AuthResult.Error(
            "Firebase is not configured yet. Add google-services.json (or connect Emulator in debug) to sign in."
        )
        SyncHelpers.validateLoginInput(email, password)?.let { return AuthResult.Error(it) }
        return runCatching {
            val result = instance.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: return AuthResult.Error("Sign-in succeeded without user profile")
            runCatching { user.reload().await() }
            reloadTick.value = reloadTick.value + 1
            AuthResult.Success(auth?.currentUser ?: user)
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun registerWithEmail(name: String, email: String, password: String): AuthResult {
        val instance = auth ?: return AuthResult.Error(
            "Firebase is not configured yet. Add google-services.json (or connect Emulator in debug) to create accounts."
        )
        if (!SyncHelpers.isValidEmail(email)) return AuthResult.Error("Please enter a valid email address.")
        if (password.length < 6) return AuthResult.Error("Password must be at least 6 characters.")
        return runCatching {
            val result = instance.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: return AuthResult.Error("Registration failed")
            if (name.isNotBlank()) {
                user.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()
                ).await()
            }
            runCatching { user.sendEmailVerification().await() }
            runCatching { user.reload().await() }
            reloadTick.value = reloadTick.value + 1
            AuthResult.Success(auth?.currentUser ?: user)
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun signInWithGoogle(activityContext: Context): AuthResult {
        val instance = auth ?: return AuthResult.Error("Firebase is not configured yet.")
        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.isBlank() || webClientId.startsWith("REPLACE_")) {
            return AuthResult.Error(
                "Google Sign-In requires SHA-1/SHA-256 registration in Firebase Console and default_web_client_id in strings.xml."
            )
        }
        return runCatching {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = credentialManager.getCredential(activityContext, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authRes = instance.signInWithCredential(firebaseCred).await()
                val user = authRes.user ?: return AuthResult.Error("Google sign-in returned no user")
                reloadTick.value = reloadTick.value + 1
                AuthResult.Success(user)
            } else {
                AuthResult.Error("Unsupported credential type returned")
            }
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun sendPasswordResetEmailResult(email: String): Result<String> {
        val instance = auth ?: return Result.failure(
            IllegalStateException("Firebase is not configured yet.")
        )
        if (!SyncHelpers.isValidEmail(email)) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        return runCatching {
            instance.sendPasswordResetEmail(email.trim()).await()
            "If an eligible account exists for this email, a password reset link will be sent."
        }.recoverCatching { throw IllegalStateException(mapAuthError(it), it) }
    }

    /**
     * Links an Email/Password credential to the currently authenticated user (e.g., Google SSO user)
     * WITHOUT creating a duplicate Firebase account or changing the UID.
     */
    suspend fun linkEmailPasswordToCurrentUser(newPassword: String): Result<AuthUserSnapshot> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Please sign in first."))
        val email = user.email?.trim()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("No email address found on this account."))
        if (newPassword.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return runCatching {
            val credential = EmailAuthProvider.getCredential(email, newPassword)
            user.linkWithCredential(credential).await()
            user.reload().await()
            val refreshed = auth?.currentUser ?: user
            reloadTick.value = reloadTick.value + 1
            refreshed.toSnapshot()
        }.recoverCatching { err ->
            val mapped = when (err) {
                is FirebaseAuthRecentLoginRequiredException ->
                    "For security, please re-authenticate with Google and try creating your password again."
                is FirebaseAuthUserCollisionException ->
                    "An account with this email credential already exists. Please use password reset or contact support."
                else -> mapAuthError(err)
            }
            throw IllegalStateException(mapped, err)
        }
    }

    /**
     * Reauthenticates the current user via Google Credential Manager so sensitive actions
     * like linking a password or updating password succeed cleanly.
     */
    suspend fun reauthenticateWithGoogle(activityContext: Context): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.isBlank() || webClientId.startsWith("REPLACE_")) {
            return Result.failure(IllegalStateException("Google Sign-In is not configured (missing default_web_client_id)."))
        }
        return runCatching {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = credentialManager.getCredential(activityContext, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                user.reauthenticate(firebaseCred).await()
                user.reload().await()
                reloadTick.value = reloadTick.value + 1
            } else {
                throw IllegalStateException("Unsupported credential type returned.")
            }
        }.recoverCatching { throw IllegalStateException(mapAuthError(it), it) }
    }

    /**
     * Links Google Sign-In to an existing Email/Password account keeping the same UID.
     */
    suspend fun linkGoogleToCurrentUser(activityContext: Context): Result<AuthUserSnapshot> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.isBlank() || webClientId.startsWith("REPLACE_")) {
            return Result.failure(IllegalStateException("Google Sign-In is not configured (missing default_web_client_id)."))
        }
        return runCatching {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = credentialManager.getCredential(activityContext, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                user.linkWithCredential(firebaseCred).await()
                user.reload().await()
                val refreshed = auth?.currentUser ?: user
                reloadTick.value = reloadTick.value + 1
                refreshed.toSnapshot()
            } else {
                throw IllegalStateException("Unsupported credential type returned.")
            }
        }.recoverCatching { err ->
            val mapped = when (err) {
                is FirebaseAuthUserCollisionException ->
                    "This Google account is already linked to another Noir account."
                else -> mapAuthError(err)
            }
            throw IllegalStateException(mapped, err)
        }
    }

    /**
     * Updates the current user's password. If [currentPassword] is provided, reauthenticates first
     * using [EmailAuthProvider] before calling [FirebaseUser.updatePassword].
     */
    suspend fun changePassword(currentPassword: String?, newPassword: String): Result<AuthUserSnapshot> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val email = user.email?.trim()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("No email address associated with this account."))
        if (newPassword.length < 6) {
            return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        }
        return runCatching {
            if (!currentPassword.isNullOrEmpty()) {
                val cred = EmailAuthProvider.getCredential(email, currentPassword)
                user.reauthenticate(cred).await()
            }
            user.updatePassword(newPassword).await()
            user.reload().await()
            val refreshed = auth?.currentUser ?: user
            reloadTick.value = reloadTick.value + 1
            refreshed.toSnapshot()
        }.recoverCatching { err ->
            val mapped = when (err) {
                is FirebaseAuthRecentLoginRequiredException ->
                    "REAUTH_REQUIRED: Please re-authenticate and try again."
                else -> mapAuthError(err)
            }
            throw IllegalStateException(mapped, err)
        }
    }

    suspend fun sendPasswordReset(email: String): AuthResult {
        val instance = auth ?: return AuthResult.Error("Firebase is not configured yet.")
        return runCatching {
            instance.sendPasswordResetEmail(email.trim()).await()
            val user = instance.currentUser
            if (user != null) AuthResult.Success(user)
            else AuthResult.Error("Password reset email sent to ${email.trim()}")
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun sendEmailVerification(): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.sendEmailVerification().await()
            Unit
        }
    }

    suspend fun updateDisplayName(name: String): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.updateProfile(
                UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()
            ).await()
            reloadTick.value = reloadTick.value + 1
            Unit
        }
    }

    fun signOut() {
        auth?.signOut()
        reloadTick.value = reloadTick.value + 1
    }

    suspend fun deleteAccount(): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.delete().await()
            reloadTick.value = reloadTick.value + 1
            Unit
        }
    }

    private fun mapAuthError(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("INVALID_LOGIN_CREDENTIALS", true) ||
                msg.contains("INVALID_CREDENTIAL", true) ||
                msg.contains("wrong-password", true) ||
                msg.contains("user-not-found", true) ||
                msg.contains("USER_NOT_FOUND", true) ||
                msg.contains("invalid password", true) -> "Incorrect email or password."
            msg.contains("email address is already in use", true) ||
                msg.contains("EMAIL_EXISTS", true) -> "An account with this email already exists."
            msg.contains("badly formatted", true) ||
                msg.contains("INVALID_EMAIL", true) -> "Please enter a valid email address."
            msg.contains("network error", true) ||
                msg.contains("network-request-failed", true) -> "Network connection lost. Please try again."
            msg.contains("too many requests", true) ||
                msg.contains("TOO_MANY_ATTEMPTS_TRY_LATER", true) -> "Too many attempts. Please wait a moment and try again."
            msg.contains("user-disabled", true) ||
                msg.contains("USER_DISABLED", true) -> "This account has been disabled."
            msg.contains("OPERATION_NOT_ALLOWED", true) -> "Email/Password sign-in is not enabled in Firebase Authentication Console."
            msg.contains("CONFIGURATION_NOT_FOUND", true) -> "Firebase Authentication is not configured for this project yet."
            msg.contains("weak password", true) || msg.contains("at least 6 characters", true) ->
                "Password must be at least 6 characters."
            msg.contains("canceled", true) || msg.contains("cancelled", true) -> "Sign-in was canceled."
            else -> msg.ifBlank { "Authentication failed. Please try again." }
        }
    }
}
