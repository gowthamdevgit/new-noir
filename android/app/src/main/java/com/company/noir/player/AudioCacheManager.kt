package com.company.noir.player

import android.content.Context
import android.os.StatFs
import com.company.noir.core.NoirLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

@Serializable
data class AudioCacheEntry(
    val cacheId: String,
    val mediaId: String,
    val mediaTitle: String,
    val sourceStreamId: String,
    val trackId: String,
    val languageName: String,
    val codec: String? = null,
    val channels: String? = null,
    val bitrateKbps: Int? = null,
    val durationMs: Long = 0L,
    val filePath: String,
    val sizeBytes: Long = 0L,
    val isPermanentDownload: Boolean = false,
    val isComplete: Boolean = false,
    val isConvertedFallback: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val lastAccessedEpochMs: Long = System.currentTimeMillis()
)

data class AudioCacheSummary(
    val entries: List<AudioCacheEntry> = emptyList(),
    val temporaryBytes: Long = 0L,
    val permanentBytes: Long = 0L,
    val temporaryCount: Int = 0,
    val permanentCount: Int = 0,
    val availableStorageBytes: Long = 0L,
    val maxTemporaryBytes: Long = 512L * 1024L * 1024L
)

/**
 * Manages temporary extracted external audio cache (with LRU eviction) and permanent
 * downloaded audio tracks inside app-specific storage.
 *
 * Guarantees:
 * - Never deletes or evicts an entry currently marked active ([protectedActiveCacheId]).
 * - Validates partial/corrupted files before reuse.
 * - Checks free storage before starting extraction.
 * - Keeps intentionally downloaded audio separate from temporary LRU cache.
 */
class AudioCacheManager(
    private val context: Context? = null,
    private val customRootDir: File? = null
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val tempDir: File by lazy {
        val base = customRootDir ?: context?.cacheDir ?: File(System.getProperty("java.io.tmpdir"), "noir")
        File(base, "noir_external_audio_temp").apply { mkdirs() }
    }

    private val downloadDir: File by lazy {
        val base = customRootDir ?: context?.filesDir ?: File(System.getProperty("java.io.tmpdir"), "noir")
        File(base, "noir_downloaded_audio").apply { mkdirs() }
    }

    private val indexFile: File by lazy {
        val base = customRootDir ?: context?.filesDir ?: File(System.getProperty("java.io.tmpdir"), "noir")
        base.mkdirs()
        File(base, "noir_audio_cache_index.json")
    }

    @Volatile
    private var protectedActiveCacheId: String? = null

    @Volatile
    private var maxTempBytes: Long = DEFAULT_MAX_TEMP_BYTES

    private val entries = LinkedHashMap<String, AudioCacheEntry>()

    private val _summary = MutableStateFlow(AudioCacheSummary())
    val summary: StateFlow<AudioCacheSummary> = _summary.asStateFlow()

    init {
        loadIndex()
    }

    fun setMaxTemporaryBytes(bytes: Long) {
        maxTempBytes = bytes.coerceAtLeast(64L * 1024L * 1024L)
        synchronized(lock) {
            evictTemporaryToLimitLocked(maxTempBytes)
            publishSummaryLocked()
        }
    }

    fun setProtectedActiveCacheId(cacheId: String?) {
        protectedActiveCacheId = cacheId
    }

    fun buildCacheId(
        mediaId: String,
        sourceStreamId: String,
        trackKey: String,
        isPermanent: Boolean
    ): String {
        val raw = "${mediaId.trim()}|${sourceStreamId.trim()}|${trackKey.trim().lowercase()}|${if (isPermanent) "perm" else "temp"}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun targetFileFor(cacheId: String, isPermanent: Boolean, ext: String = "mka"): File {
        val dir = if (isPermanent) downloadDir else tempDir
        dir.mkdirs()
        return File(dir, "$cacheId.$ext")
    }

    fun findReusableReadyEntry(
        mediaId: String,
        sourceStreamId: String,
        trackKey: String
    ): AudioCacheEntry? = synchronized(lock) {
        val permId = buildCacheId(mediaId, sourceStreamId, trackKey, isPermanent = true)
        val tempId = buildCacheId(mediaId, sourceStreamId, trackKey, isPermanent = false)

        val candidates = listOfNotNull(entries[permId], entries[tempId])
        for (entry in candidates) {
            if (!entry.isComplete) continue
            val file = File(entry.filePath)
            if (isValidAudioContainerFile(file)) {
                val touched = entry.copy(lastAccessedEpochMs = System.currentTimeMillis())
                entries[entry.cacheId] = touched
                saveIndexLocked()
                NoirLogger.i(NoirLogger.TAG_AUDIO_CACHE, "Reusing cached audio entry=${entry.cacheId} (${entry.sizeBytes} bytes)")
                publishSummaryLocked()
                return touched
            } else {
                NoirLogger.w(NoirLogger.TAG_AUDIO_CACHE, "Removing invalid/corrupt cache entry=${entry.cacheId}")
                file.delete()
                entries.remove(entry.cacheId)
                saveIndexLocked()
            }
        }
        null
    }

    fun upsertEntry(entry: AudioCacheEntry, enforceLru: Boolean = true) = synchronized(lock) {
        entries[entry.cacheId] = entry
        if (enforceLru) {
            evictTemporaryToLimitLocked(maxTempBytes)
        }
        saveIndexLocked()
        publishSummaryLocked()
    }

    fun deleteEntry(cacheId: String): Boolean = synchronized(lock) {
        if (cacheId == protectedActiveCacheId) {
            NoirLogger.w(NoirLogger.TAG_AUDIO_CACHE, "Blocked deleting active playing cache entry=$cacheId")
            return false
        }
        val removed = entries.remove(cacheId) ?: return false
        runCatching { File(removed.filePath).delete() }
        saveIndexLocked()
        publishSummaryLocked()
        NoirLogger.i(NoirLogger.TAG_AUDIO_CACHE, "Deleted cached audio entry=$cacheId")
        return true
    }

    fun clearTemporaryCache(): Int = synchronized(lock) {
        var count = 0
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val (id, entry) = iter.next()
            if (!entry.isPermanentDownload && id != protectedActiveCacheId) {
                runCatching { File(entry.filePath).delete() }
                iter.remove()
                count++
            }
        }
        // Clean orphaned files inside tempDir not referenced by protected entry
        val protectedPath = protectedActiveCacheId?.let { entries[it]?.filePath }
        tempDir.listFiles()?.forEach { f ->
            if (f.absolutePath != protectedPath) {
                f.delete()
            }
        }
        saveIndexLocked()
        publishSummaryLocked()
        NoirLogger.i(NoirLogger.TAG_AUDIO_CACHE, "Cleared temporary audio cache removed=$count")
        count
    }

    fun pruneInvalidEntries(): Int = synchronized(lock) {
        var removed = 0
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val (id, entry) = iter.next()
            if (id == protectedActiveCacheId) continue
            val file = File(entry.filePath)
            if (!entry.isComplete || !isValidAudioContainerFile(file)) {
                runCatching { file.delete() }
                iter.remove()
                removed++
            }
        }
        if (removed > 0) {
            saveIndexLocked()
            publishSummaryLocked()
        }
        removed
    }

    fun refreshSummary() = synchronized(lock) {
        publishSummaryLocked()
    }

    fun availableStorageBytes(): Long {
        return runCatching {
            tempDir.mkdirs()
            StatFs(tempDir.absolutePath).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    }

    fun hasEnoughStorage(requiredBytes: Long): Boolean {
        val avail = availableStorageBytes()
        if (avail == Long.MAX_VALUE) return true
        return avail >= (requiredBytes.coerceAtLeast(0L) + MIN_FREE_SPACE_SAFETY_BYTES)
    }

    fun isValidAudioContainerFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 64L) return false
        val header = ByteArray(12)
        val read = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        if (read < 4) return false

        // Check EBML/Matroska, MP4/M4A ftyp, FLAC, Ogg, RIFF/WAV, ID3 MP3, or ADTS AAC
        val isEbml = header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        val isFtyp = read >= 8 && header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        val isFlac = header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte()
        val isOgg = header[0] == 'O'.code.toByte() && header[1] == 'g'.code.toByte() &&
            header[2] == 'g'.code.toByte() && header[3] == 'S'.code.toByte()
        val isRiff = header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte()
        val isId3 = header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()
        val isAdtsOrMp3Sync = (header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xE0) == 0xE0
        return isEbml || isFtyp || isFlac || isOgg || isRiff || isId3 || isAdtsOrMp3Sync
    }

    private fun evictTemporaryToLimitLocked(limitBytes: Long) {
        var totalTemp = entries.values
            .filter { !it.isPermanentDownload }
            .sumOf { File(it.filePath).length().takeIf { len -> len > 0L } ?: it.sizeBytes }

        if (totalTemp <= limitBytes) return

        val victims = entries.values
            .filter { !it.isPermanentDownload && it.cacheId != protectedActiveCacheId }
            .sortedBy { it.lastAccessedEpochMs }

        for (victim in victims) {
            if (totalTemp <= limitBytes) break
            val actualLen = File(victim.filePath).length().takeIf { it > 0L } ?: victim.sizeBytes
            runCatching { File(victim.filePath).delete() }
            entries.remove(victim.cacheId)
            totalTemp = (totalTemp - actualLen).coerceAtLeast(0L)
            NoirLogger.i(NoirLogger.TAG_AUDIO_CACHE, "LRU evicted temp audio=${victim.cacheId} freed=${actualLen}B")
        }
    }

    private fun loadIndex() = synchronized(lock) {
        val raw = runCatching {
            if (indexFile.exists()) indexFile.readText() else null
        }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val loaded = runCatching { json.decodeFromString<List<AudioCacheEntry>>(raw) }.getOrNull().orEmpty()
            loaded.forEach { e ->
                if (File(e.filePath).exists()) {
                    entries[e.cacheId] = e
                }
            }
        }
        publishSummaryLocked()
    }

    private fun saveIndexLocked() {
        runCatching {
            val tmp = File(indexFile.parentFile, "${indexFile.name}.tmp")
            tmp.writeText(json.encodeToString(entries.values.toList()))
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    private fun publishSummaryLocked() {
        val list = entries.values
            .filter { File(it.filePath).exists() }
            .sortedByDescending { it.lastAccessedEpochMs }
        val tempList = list.filter { !it.isPermanentDownload }
        val permList = list.filter { it.isPermanentDownload }
        val tempBytes = tempList.sumOf { File(it.filePath).length().takeIf { len -> len > 0L } ?: it.sizeBytes }
        val permBytes = permList.sumOf { File(it.filePath).length().takeIf { len -> len > 0L } ?: it.sizeBytes }
        _summary.value = AudioCacheSummary(
            entries = list,
            temporaryBytes = tempBytes,
            permanentBytes = permBytes,
            temporaryCount = tempList.size,
            permanentCount = permList.size,
            availableStorageBytes = availableStorageBytes(),
            maxTemporaryBytes = maxTempBytes
        )
    }

    companion object {
        const val DEFAULT_MAX_TEMP_BYTES = 512L * 1024L * 1024L
        private const val MIN_FREE_SPACE_SAFETY_BYTES = 32L * 1024L * 1024L
    }
}
