package com.company.noir

import com.company.noir.core.BencodeInspector
import com.company.noir.core.SmartSourceRanker
import com.company.noir.core.StreamHealthChecker
import com.company.noir.core.TorrentHealthChecker
import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class StreamHealthCheckerTest {

    @Test
    fun cachesResultsWithinTtlAndRespectsConcurrencyLimits() = runBlocking {
        val directCalls = AtomicInteger(0)
        val activeDirect = AtomicInteger(0)
        val maxObservedDirect = AtomicInteger(0)
        val activeTorrent = AtomicInteger(0)
        val maxObservedTorrent = AtomicInteger(0)

        val checker = StreamHealthChecker(
            probeDirect = { s, _ ->
                val cur = activeDirect.incrementAndGet()
                maxObservedDirect.updateAndGet { prev -> maxOf(prev, cur) }
                delay(40)
                activeDirect.decrementAndGet()
                directCalls.incrementAndGet()
                StreamHealthReport(
                    state = if (s.id.contains("dead")) StreamHealthState.UNAVAILABLE else StreamHealthState.EXCELLENT,
                    latencyMs = 120L,
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            },
            probeTorrent = { _, _ ->
                val cur = activeTorrent.incrementAndGet()
                maxObservedTorrent.updateAndGet { prev -> maxOf(prev, cur) }
                delay(40)
                activeTorrent.decrementAndGet()
                StreamHealthReport(
                    state = StreamHealthState.AVAILABLE,
                    seedersCount = 12,
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
        )

        val streams = (1..8).map { idx ->
            StreamSource(
                id = "d_$idx",
                providerId = "p",
                providerName = "CDN",
                title = "Movie 1080p",
                url = "https://cdn.example.com/v$idx.mp4",
                isDirectPlayable = true
            )
        } + (1..4).map { idx ->
            StreamSource(
                id = "t_$idx",
                providerId = "p2",
                providerName = "Torrentio",
                title = "Movie Torrent",
                infoHash = "0123456789abcdef0123456789abcdef0123456$idx",
                isTorrent = true,
                entryCategory = StreamEntryCategory.TORRENT_SOURCE
            )
        }

        val updatedIds = mutableListOf<String>()
        checker.checkStreamsBatch(
            streams = streams,
            allowLan = false,
            maxDirectConcurrency = 4,
            maxTorrentConcurrency = 2
        ) { id, _ ->
            synchronized(updatedIds) { updatedIds.add(id) }
        }

        assertEquals(12, updatedIds.size)
        assertTrue(maxObservedDirect.get() <= 4)
        assertTrue(maxObservedTorrent.get() <= 2)
        assertEquals(8, directCalls.get())

        // Second check within TTL uses cache without extra network probes
        checker.checkStreamsBatch(streams = streams, allowLan = false) { _, _ -> }
        assertEquals(8, directCalls.get())

        // Force refresh bypasses cache
        checker.checkStreamsBatch(streams = streams, allowLan = false, forceRefresh = true) { _, _ -> }
        assertEquals(16, directCalls.get())
    }

    @Test
    fun parsesBencodedTorrentInfoAndScrapeResponse() {
        val bencode = "d4:infod5:filesld6:lengthi1024e4:pathl9:movie.mkveed6:lengthi512e4:pathl10:sample.mkveee4:name6:PackAbee"
            .toByteArray(StandardCharsets.US_ASCII)
        val ok = BencodeInspector.parseTorrentInfo(bencode, requestedFileIdx = 0, requestedFileName = "movie.mkv")
        assertTrue(ok.isValidBencode)
        assertTrue(ok.matchingFilePresent)
        assertEquals(listOf("movie.mkv", "sample.mkv"), ok.fileNames)

        val badIdx = BencodeInspector.parseTorrentInfo(bencode, requestedFileIdx = 5, requestedFileName = null)
        assertTrue(badIdx.isValidBencode)
        assertFalse(badIdx.matchingFilePresent)

        val hash20 = TorrentHealthChecker.decodeInfoHash20("0123456789abcdef0123456789abcdef01234567")!!
        val prefix = "d5:filesd20:".toByteArray(StandardCharsets.US_ASCII)
        val suffix = "d8:completei27e10:downloadedi100e10:incompletei4eeee".toByteArray(StandardCharsets.US_ASCII)
        val scrapeBytes = prefix + hash20 + suffix
        val scrape = BencodeInspector.parseHttpScrapeResponse(scrapeBytes, hash20)
        assertNotNull(scrape)
        assertEquals(27, scrape?.seeders)
        assertEquals(4, scrape?.leechers)
    }

    @Test
    fun rankerBoostsHealthyMultiAudioTamilAndPenalizesUnavailable() {
        val healthyTamil = StreamSource(
            id = "good",
            providerId = "p1",
            providerName = "InMax",
            title = "Movie 2024 Multi Audio Tamil Telugu 1080p",
            url = "https://cdn.example.com/good.mp4",
            format = StreamFormat.MP4,
            resolutionHeight = 1080,
            languages = listOf("Tamil", "Telugu"),
            hasTamilAudio = true,
            audioState = AudioVerificationState.VERIFIED,
            isDirectPlayable = true,
            healthReport = StreamHealthReport(state = StreamHealthState.EXCELLENT, latencyMs = 150L)
        )
        val deadHigherRes = StreamSource(
            id = "dead4k",
            providerId = "p2",
            providerName = "DeadCDN",
            title = "Movie 2024 4K HDR",
            url = "https://cdn.example.com/dead.mp4",
            format = StreamFormat.MKV,
            resolutionHeight = 2160,
            isDirectPlayable = true,
            healthReport = StreamHealthReport(state = StreamHealthState.UNAVAILABLE, statusCode = 404),
            healthStatus = "dead"
        )
        val ranked = SmartSourceRanker.rankStreams(listOf(deadHigherRes, healthyTamil), StreamSortMode.SMART)
        assertEquals("good", ranked.first().id)
        assertTrue(ranked.first().isBestMatch)
        assertFalse(ranked.last().isBestMatch)
    }
}
