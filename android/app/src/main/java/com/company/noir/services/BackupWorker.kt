package com.company.noir.services

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.company.noir.data.local.NoirDatabase
import com.company.noir.data.local.NoirPreferencesDataStore
import com.company.noir.data.model.UserProfile
import com.company.noir.data.remote.firebase.AuthManager
import com.company.noir.data.remote.firebase.CloudSyncService
import kotlinx.coroutines.flow.first

class BackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val auth = AuthManager(applicationContext)
        val prefs = NoirPreferencesDataStore(applicationContext)
        val settings = prefs.settingsFlow.first()
        val isDebug = (applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebug && settings.firebaseEmulatorEnabled) {
            auth.configureDebugEmulator(settings.firebaseEmulatorHost, settings.firebaseAuthEmulatorPort)
        }

        val user = auth.currentUser ?: return Result.success()
        if (!auth.isUserVerified(user)) return Result.success()

        val sync = CloudSyncService(applicationContext)
        if (!sync.isConfigured) return Result.success()
        sync.configureRuntime(
            databaseId = settings.firestoreDatabaseId,
            useEmulator = isDebug && settings.firebaseEmulatorEnabled,
            emulatorHost = settings.firebaseEmulatorHost,
            emulatorPort = settings.firestoreEmulatorPort
        )

        val db = NoirDatabase.getInstance(applicationContext)
        val profileId = prefs.activeProfileIdFlow.first()
        val profiles = prefs.profilesFlow.first()
        val activeProfile = profiles.find { it.id == profileId } ?: profiles.firstOrNull() ?: UserProfile()
        val deviceId = prefs.getOrCreateDeviceId()

        return runCatching {
            sync.ensureBootstrapDocs(
                uid = user.uid,
                email = user.email,
                displayName = user.displayName,
                authProvider = auth.resolveAuthProvider(user),
                activeProfile = activeProfile,
                settings = settings
            )
            val watchlist = db.libraryDao().getBucket(profileId, "watchlist").map {
                mapOf(
                    "bucket" to "watchlist",
                    "mediaId" to it.mediaId,
                    "title" to it.title,
                    "type" to it.type,
                    "posterUrl" to it.posterUrl
                )
            }
            val favorites = db.libraryDao().getBucket(profileId, "favorites").map {
                mapOf(
                    "bucket" to "favorites",
                    "mediaId" to it.mediaId,
                    "title" to it.title,
                    "type" to it.type,
                    "posterUrl" to it.posterUrl
                )
            }
            val combined = watchlist + favorites
            if (combined.isNotEmpty()) {
                sync.createChunkedBackup(
                    uid = user.uid,
                    label = "Scheduled Backup",
                    entries = combined,
                    deviceId = deviceId
                )
            }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
