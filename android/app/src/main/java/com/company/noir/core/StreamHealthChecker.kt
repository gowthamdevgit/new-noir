package com.company.noir.core

import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class StreamHealthChecker(
    private val probeDirect: suspend (stream: StreamSource, allowLan: Boolean) -> StreamHealthReport,
    private val probeTorrent: suspend (stream: StreamSource, allowLan: Boolean) -> StreamHealthReport
) {
    private val cache = ConcurrentHashMap<String, StreamHealthReport>()

    fun cacheKeyFor(stream: StreamSource): String {
        return when {
            !stream.url.isNullOrBlank() && !stream.isTorrent -> "url:${stream.url.trim()}"
            !stream.infoHash.isNullOrBlank() -> "hash:${stream.infoHash.lowercase(Locale.US)}:${stream.fileIdx ?: 0}"
            !stream.url.isNullOrBlank() -> "turl:${stream.url.trim()}"
            else -> "id:${stream.id}"
        }
    }

    fun getCachedReport(stream: StreamSource, nowMs: Long = System.currentTimeMillis()): StreamHealthReport? {
        val key = cacheKeyFor(stream)
        val entry = cache[key] ?: return null
        if (nowMs - entry.checkedAtEpochMs > CACHE_TTL_MS) {
            cache.remove(key)
            return null
        }
        return entry.copy(isFromCache = true)
    }

    fun invalidateAll() {
        cache.clear()
    }

    fun invalidateForStreams(streams: List<StreamSource>) {
        streams.forEach { cache.remove(cacheKeyFor(it)) }
    }

    suspend fun checkSingle(
        stream: StreamSource,
        allowLan: Boolean,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): StreamHealthReport {
        if (!stream.isPlayableOrTorrent) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                detail = "Non-media provider message",
                checkedAtEpochMs = nowMs
            )
        }
        if (!forceRefresh) {
            getCachedReport(stream, nowMs)?.let { return it }
        }
        val report = if (stream.isTorrent || UrlValidator.isMagnetOrTorrent(stream.url)) {
            probeTorrent(stream, allowLan)
        } else {
            probeDirect(stream, allowLan)
        }
        cache[cacheKeyFor(stream)] = report
        return report
    }

    suspend fun checkStreamsBatch(
        streams: List<StreamSource>,
        allowLan: Boolean,
        forceRefresh: Boolean = false,
        maxDirectConcurrency: Int = 5,
        maxTorrentConcurrency: Int = 2,
        onStreamUpdated: suspend (streamId: String, report: StreamHealthReport) -> Unit
    ) = coroutineScope {
        val eligible = streams.filter { it.isPlayableOrTorrent }
        if (eligible.isEmpty()) return@coroutineScope

        val directSemaphore = Semaphore(maxDirectConcurrency.coerceIn(1, 6))
        val torrentSemaphore = Semaphore(maxTorrentConcurrency.coerceIn(1, 4))

        eligible.map { stream ->
            async {
                val cached = if (!forceRefresh) getCachedReport(stream) else null
                if (cached != null) {
                    onStreamUpdated(stream.id, cached)
                    return@async
                }

                val isTorrent = stream.isTorrent || UrlValidator.isMagnetOrTorrent(stream.url)
                val sem = if (isTorrent) torrentSemaphore else directSemaphore
                val report = sem.withPermit {
                    val fresh = if (isTorrent) {
                        probeTorrent(stream, allowLan)
                    } else {
                        probeDirect(stream, allowLan)
                    }
                    cache[cacheKeyFor(stream)] = fresh
                    fresh
                }
                onStreamUpdated(stream.id, report)
            }
        }.awaitAll()
    }

    companion object {
        // 3 minutes (within requested 2-5 min range)
        const val CACHE_TTL_MS = 180_000L
    }
}
