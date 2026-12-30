package com.company.noir.player

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.company.noir.data.local.SavedExternalAudioDao
import com.company.noir.data.local.SavedExternalAudioEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class PrivateAudioStorageStats(
    val savedTrackCount: Int = 0,
    val totalSavedBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val availableDeviceBytes: Long = 0L
)

/**
 * Manages strictly app-private external audio storage inside:
 * - Persistent audio: `filesDir/external_audio/{userId}/{contentId}/{audioTrackId}/`
 * - Temporary prep cache: `cacheDir/audio_preparation/`
 *
 * Never stores audio in public Downloads, Music, Gallery, or shared external storage.
 * All metadata, relative paths, and sync offsets live in Room ([SavedExternalAudioDao]).
 */
class ExternalAudioStorageManager(
    context: Context,
    private val dao: SavedExternalAudioDao
) {
    private val appContext = context.applicationContext

    private val persistentRoot: File
        get() = File(appContext.filesDir, "external_audio").apply { mkdirs() }

    val tempPreparationRoot: File
        get() = File(appContext.cacheDir, "audio_preparation").apply { mkdirs() }

    fun observeSavedAudio(userId: String): Flow<List<SavedExternalAudioEntity>> =
        dao.observeForUser(sanitizeSegment(userId))

    fun observeSavedAudioForContent(userId: String, contentId: String): Flow<List<SavedExternalAudioEntity>> =
        dao.observeForContent(sanitizeSegment(userId), sanitizeSegment(contentId))

    fun buildStableId(
        userId: String,
        contentId: String,
        sourceIdentifier: String,
        audioTrackId: String
    ): String {
        val raw = "${sanitizeSegment(userId)}|${contentId.trim()}|${sourceIdentifier.trim()}|${audioTrackId.trim().lowercase()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    fun buildRelativePath(
        userId: String,
        contentId: String,
        audioTrackId: String,
        fileName: String = "audio.mka"
    ): String {
        val u = sanitizeSegment(userId)
        val c = sanitizeSegment(contentId)
        val t = sanitizeSegment(audioTrackId)
        val f = sanitizeSegment(fileName.ifBlank { "audio.mka" }, allowDot = true)
        return "external_audio/$u/$c/$t/$f"
    }

    fun resolvePrivateFile(relativePath: String): File {
        val rootCanonical = appContext.filesDir.canonicalFile
        val resolved = File(appContext.filesDir, relativePath).canonicalFile
        require(resolved.path.startsWith(rootCanonical.path)) {
            "Unsafe relative audio path rejected"
        }
        return resolved
    }

    suspend fun findExistingReady(
        userId: String,
        contentId: String,
        sourceIdentifier: String,
        audioTrackId: String
    ): SavedExternalAudioEntity? = withContext(Dispatchers.IO) {
        val existing = dao.findByStableKey(
            userId = sanitizeSegment(userId),
            contentId = contentId,
            sourceIdentifier = sourceIdentifier,
            audioTrackId = audioTrackId
        ) ?: return@withContext null

        val file = runCatching { resolvePrivateFile(existing.relativeFilePath) }.getOrNull()
        if (existing.downloadStatus == "READY" && file != null && file.exists() && file.length() > 64L) {
            Log.i(TAG_STORAGE, "Reusing saved private audio id=${existing.id} size=${file.length()}")
            existing
        } else {
            null
        }
    }

    suspend fun saveAudioFileToPrivateStorage(
        sourceFile: File,
        userId: String,
        contentId: String,
        tmdbId: Int?,
        imdbId: String?,
        movieTitle: String,
        posterUrl: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        sourceIdentifier: String,
        audioTrackId: String,
        language: String,
        codec: String?,
        channels: String?,
        bitrate: Int?,
        durationMs: Long,
        audioOffsetMs: Long
    ): Result<SavedExternalAudioEntity> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 64L) {
                "Source audio file is missing or incomplete."
            }
            val avail = availableDeviceBytes()
            if (avail != Long.MAX_VALUE && avail < sourceFile.length() + MIN_FREE_SPACE_BUFFER) {
                throw IllegalStateException("Insufficient private storage to save this audio track.")
            }

            val safeUser = sanitizeSegment(userId)
            val ext = sourceFile.extension.lowercase().ifBlank { "mka" }
            val relPath = buildRelativePath(safeUser, contentId, audioTrackId, "audio.$ext")
            val destFile = resolvePrivateFile(relPath)
            destFile.parentFile?.mkdirs()

            if (sourceFile.canonicalPath != destFile.canonicalPath) {
                sourceFile.copyTo(destFile, overwrite = true)
            }

            val id = buildStableId(safeUser, contentId, sourceIdentifier, audioTrackId)
            val now = System.currentTimeMillis()
            val entity = SavedExternalAudioEntity(
                id = id,
                userId = safeUser,
                contentId = contentId,
                tmdbId = tmdbId,
                imdbId = imdbId,
                movieTitle = movieTitle,
                posterUrl = posterUrl,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                sourceIdentifier = sourceIdentifier,
                audioTrackId = audioTrackId,
                language = language,
                codec = codec,
                channels = channels,
                bitrate = bitrate,
                durationMs = durationMs,
                audioOffsetMs = audioOffsetMs,
                relativeFilePath = relPath,
                fileSize = destFile.length(),
                downloadStatus = "READY",
                downloadedBytes = destFile.length(),
                createdAt = now,
                updatedAt = now,
                lastPlayedAt = now
            )
            dao.upsert(entity)
            Log.i(TAG_DB, "Saved external audio record id=$id user=$safeUser size=${destFile.length()}")
            entity
        }
    }

    suspend fun deleteTrack(entity: SavedExternalAudioEntity): Boolean = withContext(Dispatchers.IO) {
        val file = runCatching { resolvePrivateFile(entity.relativeFilePath) }.getOrNull()
        file?.delete()
        // Remove empty parent directories up to persistentRoot
        var parent = file?.parentFile
        while (parent != null && parent.canonicalPath != persistentRoot.canonicalPath && parent.list().isNullOrEmpty()) {
            val next = parent.parentFile
            parent.delete()
            parent = next
        }
        dao.deleteById(entity.id, entity.userId)
        Log.i(TAG_STORAGE, "Deleted saved external audio id=${entity.id}")
        true
    }

    suspend fun deleteTracks(entities: List<SavedExternalAudioEntity>) = withContext(Dispatchers.IO) {
        if (entities.isEmpty()) return@withContext
        entities.forEach { entity ->
            val file = runCatching { resolvePrivateFile(entity.relativeFilePath) }.getOrNull()
            file?.delete()
            var parent = file?.parentFile
            while (parent != null && parent.canonicalPath != persistentRoot.canonicalPath && parent.list().isNullOrEmpty()) {
                val next = parent.parentFile
                parent.delete()
                parent = next
            }
        }
        entities.groupBy { it.userId }.forEach { (uid, list) ->
            dao.deleteByIds(list.map { it.id }, uid)
        }
        Log.i(TAG_STORAGE, "Deleted ${entities.size} saved external audio tracks")
    }

    suspend fun deleteAllForUser(userId: String) = withContext(Dispatchers.IO) {
        val safeUser = sanitizeSegment(userId)
        val userDir = File(persistentRoot, safeUser)
        if (userDir.exists()) {
            userDir.deleteRecursively()
        }
        dao.deleteAllForUser(safeUser)
        Log.i(TAG_STORAGE, "Deleted all saved external audio for user=$safeUser")
    }

    suspend fun clearPreparationCache(): Long = withContext(Dispatchers.IO) {
        val freed = directorySizeBytes(tempPreparationRoot)
        if (tempPreparationRoot.exists()) {
            tempPreparationRoot.listFiles()?.forEach { it.deleteRecursively() }
        }
        Log.i(TAG_STORAGE, "Cleared audio preparation cache freed=${freed}B")
        freed
    }

    suspend fun cleanupOrphanFiles(): Int = withContext(Dispatchers.IO) {
        val validPaths = dao.getAllRelativePaths()
            .mapNotNull { runCatching { resolvePrivateFile(it).canonicalPath }.getOrNull() }
            .toSet()
        var removed = 0
        persistentRoot.walkBottomUp().forEach { file ->
            if (file.isFile && file.canonicalPath !in validPaths) {
                if (file.delete()) removed++
            } else if (file.isDirectory && file.canonicalPath != persistentRoot.canonicalPath && file.list().isNullOrEmpty()) {
                file.delete()
            }
        }
        if (removed > 0) {
            Log.i(TAG_STORAGE, "Cleaned $removed orphaned private audio files")
        }
        removed
    }

    suspend fun getStorageStats(userId: String): PrivateAudioStorageStats = withContext(Dispatchers.IO) {
        val items = dao.getAllForUser(sanitizeSegment(userId))
        val savedBytes = items.sumOf { item ->
            runCatching { resolvePrivateFile(item.relativeFilePath).length() }
                .getOrDefault(0L)
                .takeIf { it > 0L } ?: item.fileSize
        }
        PrivateAudioStorageStats(
            savedTrackCount = items.size,
            totalSavedBytes = savedBytes,
            tempCacheBytes = directorySizeBytes(tempPreparationRoot),
            availableDeviceBytes = availableDeviceBytes()
        )
    }

    suspend fun updateSyncOffset(id: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        dao.updateSyncOffset(id, offsetMs)
        Log.d(TAG_DB, "Updated saved audio sync offset id=$id offset=${offsetMs}ms")
    }

    suspend fun touchLastPlayed(id: String) = withContext(Dispatchers.IO) {
        dao.updateLastPlayed(id)
    }

    fun availableDeviceBytes(): Long {
        return runCatching {
            appContext.filesDir.mkdirs()
            StatFs(appContext.filesDir.absolutePath).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun sanitizeSegment(raw: String, allowDot: Boolean = false): String {
        val allowed = if (allowDot) Regex("[^a-zA-Z0-9._-]") else Regex("[^a-zA-Z0-9_-]")
        return raw.trim().ifBlank { "default" }.replace(allowed, "_").take(64)
    }

    companion object {
        const val TAG_STORAGE = "NOIR_AUDIO_STORAGE"
        const val TAG_DB = "NOIR_AUDIO_DATABASE"
        private const val MIN_FREE_SPACE_BUFFER = 32L * 1024L * 1024L
    }
}
