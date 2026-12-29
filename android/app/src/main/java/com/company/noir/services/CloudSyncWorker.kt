package com.company.noir.services

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.company.noir.data.local.NoirDatabase
import com.company.noir.data.local.NoirPreferencesDataStore
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.AuthManager
import com.company.noir.data.remote.firebase.CloudSyncService
import kotlinx.coroutines.flow.first

class CloudSyncWorker(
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
        if (!settings.cloudSyncEnabled) return Result.success()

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
            sync.registerDevice(user.uid, deviceId)
            if (settings.syncContinueWatching || settings.syncWatchHistory) {
                val localProgress = db.watchProgressDao().getAll(profileId).take(15)
                localProgress.forEach { entity ->
                    sync.pushWatchProgress(
                        uid = user.uid,
                        profileId = profileId,
                        progress = WatchProgress(
                            mediaId = entity.mediaId,
                            title = entity.title,
                            type = runCatching { MediaType.valueOf(entity.type) }.getOrDefault(MediaType.MOVIE),
                            posterUrl = entity.posterUrl,
                            backdropUrl = entity.backdropUrl,
                            season = entity.season,
                            episode = entity.episode,
                            episodeTitle = entity.episodeTitle,
                            positionMs = entity.positionMs,
                            durationMs = entity.durationMs,
                            percentage = entity.percentage,
                            completed = entity.completed,
                            lastWatchedEpochMs = entity.lastWatchedEpochMs,
                            updatedByDeviceId = entity.updatedByDeviceId,
                            preferredAudioOffsetMs = entity.preferredAudioOffsetMs
                        ),
                        deviceId = deviceId
                    )
                }
            }
            prefs.setLastCloudSync(System.currentTimeMillis())
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
