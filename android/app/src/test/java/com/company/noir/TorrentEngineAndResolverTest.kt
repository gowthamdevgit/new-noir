package com.company.noir

import com.company.noir.core.LogRedactor
import com.company.noir.core.TorrentErrorCode
import com.company.noir.core.TorrentFileDescriptor
import com.company.noir.core.TorrentMagnetResolver
import com.company.noir.core.TorrentPieceScheduler
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSource
import com.company.noir.player.LocalTorrentHttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentEngineAndResolverTest {

    private fun sampleTorrentStream(
        url: String? = null,
        infoHash: String? = null,
        fileIdx: Int? = null,
        fileName: String? = null,
        trackers: List<String> = emptyList(),
        title: String = "Big Buck Bunny 1080p",
        description: String = ""
    ) = StreamSource(
        id = "tor-1",
        providerId = "torrentio",
        providerName = "Torrentio",
        title = title,
        description = description,
        url = url,
        infoHash = infoHash,
        fileIdx = fileIdx,
        fileName = fileName,
        format = StreamFormat.MAGNET,
        entryCategory = StreamEntryCategory.TORRENT_SOURCE,
        isTorrent = true,
        seeders = 42,
        trackerUrls = trackers
    )

    @Test
    fun resolve_preservesTrackersWithoutDoubleEncoding() {
        val rawMagnet = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567" +
            "&dn=Big+Buck+Bunny&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337%2Fannounce"
        val resolved = TorrentMagnetResolver.resolve(sampleTorrentStream(url = rawMagnet))

        assertTrue(resolved.isValid)
        assertEquals("0123456789abcdef0123456789abcdef01234567", resolved.normalizedInfoHash)
        assertEquals("Big Buck Bunny", resolved.displayName)
        assertFalse(resolved.isPrivateHint)
        val magnet = resolved.magnetUri.orEmpty()
        assertFalse("Magnet must not be double-encoded", magnet.contains("%253A", ignoreCase = true))
        assertTrue(magnet.contains("tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337%2Fannounce", ignoreCase = true))
    }

    @Test
    fun resolve_rawInfoHashBuildsCanonicalMagnetWithFileIdx() {
        val hash = "ABCDEF0123456789ABCDEF0123456789ABCDEF01"
        val resolved = TorrentMagnetResolver.resolve(
            sampleTorrentStream(infoHash = hash, fileIdx = 3, fileName = "movie.mkv")
        )

        assertTrue(resolved.isValid)
        assertEquals(hash.lowercase(), resolved.normalizedInfoHash)
        assertEquals(3, resolved.requestedFileIdx)
        val magnet = resolved.magnetUri.orEmpty()
        assertTrue(magnet.startsWith("magnet:?xt=urn:btih:${hash.lowercase()}"))
        assertTrue(magnet.contains("&so=3"))
        assertTrue(resolved.trackers.isNotEmpty())
    }

    @Test
    fun resolve_base32InfoHashAccepted() {
        val base32 = "MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U"
        val resolved = TorrentMagnetResolver.resolve(sampleTorrentStream(infoHash = base32))
        assertTrue(resolved.isValid)
        assertNotNull(resolved.magnetUri)
    }

    @Test
    fun resolve_privateTrackerExcludesPublicFallbackTrackers() {
        val passkeyTracker = "https://private.example.org/announce?passkey=secret1234567890"
        val resolved = TorrentMagnetResolver.resolve(
            sampleTorrentStream(
                infoHash = "1111111111111111111111111111111111111111",
                trackers = listOf(passkeyTracker),
                title = "Movie [Private]"
            )
        )

        assertTrue(resolved.isValid)
        assertTrue(resolved.isPrivateHint)
        assertEquals(listOf(passkeyTracker), resolved.trackers)
        TorrentMagnetResolver.PUBLIC_FALLBACK_TRACKERS.forEach { pub ->
            assertFalse("Private torrent must not inject public tracker $pub", pub in resolved.trackers)
        }
    }

    @Test
    fun resolve_rejectsMalformedMagnetAndZeroHash() {
        val badMagnet = TorrentMagnetResolver.resolve(sampleTorrentStream(url = "magnet:?dn=missing_xt"))
        assertFalse(badMagnet.isValid)
        assertEquals(TorrentErrorCode.INVALID_MAGNET, badMagnet.errorCode)

        val badHash = TorrentMagnetResolver.resolve(sampleTorrentStream(infoHash = "not-a-valid-hash"))
        assertFalse(badHash.isValid)
        assertEquals(TorrentErrorCode.INVALID_INFO_HASH, badHash.errorCode)
    }

    @Test
    fun resolve_acceptsDotTorrentUrl() {
        val resolved = TorrentMagnetResolver.resolve(
            sampleTorrentStream(url = "https://archive.org/download/sample/sample.torrent")
        )
        assertTrue(resolved.isValid)
        assertEquals("https://archive.org/download/sample/sample.torrent", resolved.torrentFileUrl)
    }

    @Test
    fun selectVideoFile_prefersSeasonEpisodeAndSkipsSamplesAndArchives() {
        val files = listOf(
            TorrentFileDescriptor(0, "Show/Sample/S02E05-sample.mkv", 25L * 1024L * 1024L),
            TorrentFileDescriptor(1, "Show/S02E04.mkv", 900L * 1024L * 1024L),
            TorrentFileDescriptor(2, "Show/S02E05.mkv", 850L * 1024L * 1024L),
            TorrentFileDescriptor(3, "Show/extras.txt", 1200L)
        )
        val epPick = TorrentMagnetResolver.selectVideoFile(
            files = files,
            targetSeason = 2,
            targetEpisode = 5
        )
        assertEquals(2, epPick.selectedFile?.index)

        val largestPick = TorrentMagnetResolver.selectVideoFile(files = files)
        assertEquals(1, largestPick.selectedFile?.index)

        val archivePick = TorrentMagnetResolver.selectVideoFile(
            files = listOf(TorrentFileDescriptor(0, "Movie.part1.rar", 500L * 1024L * 1024L))
        )
        assertNull(archivePick.selectedFile)
        assertEquals(TorrentErrorCode.CONTAINER_UNSUPPORTED, archivePick.errorCode)
    }

    @Test
    fun pieceScheduler_prioritizesStartupHeadAndEofTailAndCountsContiguousBytes() {
        val pieceLen = 1024 * 1024 // 1 MiB
        val fileSize = 20L * 1024L * 1024L // 20 MiB
        val window = TorrentPieceScheduler.computeInitialStartupWindow(
            fileOffsetBytes = 0L,
            fileSizeBytes = fileSize,
            pieceLength = pieceLen,
            totalTorrentPieces = 20
        )

        assertTrue(0 in window.headPieces)
        assertTrue(18 in window.tailPieces || 19 in window.tailPieces)
        assertTrue(19 in window.allInitialPieces)

        val contiguous = TorrentPieceScheduler.countContiguousAvailableBytes(
            fileOffsetBytes = 0L,
            fileSizeBytes = fileSize,
            fromBytePosition = 0L,
            pieceLength = pieceLen,
            totalTorrentPieces = 20
        ) { p -> p == 0 || p == 1 || p == 5 } // piece 2 missing -> stops at 2 MiB
        assertEquals(2L * 1024L * 1024L, contiguous)

        assertEquals(
            0L,
            TorrentPieceScheduler.estimateBufferedDurationMs(
                contiguousBytes = contiguous,
                fileSizeBytes = fileSize,
                knownDurationMs = 0L
            )
        )
        assertTrue(
            TorrentPieceScheduler.estimateBufferedDurationMs(
                contiguousBytes = contiguous,
                fileSizeBytes = fileSize,
                knownDurationMs = 100_000L
            ) == 10_000L
        )
    }

    @Test
    fun pieceScheduler_scalesLookaheadWithSpeed() {
        val slow = TorrentPieceScheduler.computeAdaptiveReadAheadPieces(
            fileOffsetBytes = 0L,
            fileSizeBytes = 100L * 1024L * 1024L,
            bytePositionInFile = 0L,
            pieceLength = 1024 * 1024,
            totalTorrentPieces = 100,
            downloadSpeedBytesPerSec = 100L * 1024L
        )
        val fast = TorrentPieceScheduler.computeAdaptiveReadAheadPieces(
            fileOffsetBytes = 0L,
            fileSizeBytes = 100L * 1024L * 1024L,
            bytePositionInFile = 0L,
            pieceLength = 1024 * 1024,
            totalTorrentPieces = 100,
            downloadSpeedBytesPerSec = 8L * 1024L * 1024L
        )
        assertTrue(fast.size > slow.size)
    }

    @Test
    fun httpRangeParser_handlesPartialOpenSuffixAndInvalidRanges() {
        assertEquals(0L to 1023L, LocalTorrentHttpServer.parseHttpRange("bytes=0-1023", 5000L))
        assertEquals(1000L to 4999L, LocalTorrentHttpServer.parseHttpRange("bytes=1000-", 5000L))
        assertEquals(4500L to 4999L, LocalTorrentHttpServer.parseHttpRange("bytes=-500", 5000L))
        assertEquals(0L to 4999L, LocalTorrentHttpServer.parseHttpRange("bytes=0-99999", 5000L))
        assertNull(LocalTorrentHttpServer.parseHttpRange("bytes=6000-7000", 5000L))
        assertNull(LocalTorrentHttpServer.parseHttpRange("items=0-10", 5000L))
    }

    @Test
    fun logRedactor_stripsTrackerPasskeys() {
        val raw = "https://tracker.private.org/announce?passkey=topsecret98765&uploaded=0"
        val redacted = LogRedactor.redactUrl(raw)
        assertFalse(redacted.contains("topsecret98765"))
        assertTrue(redacted.contains("[REDACTED]"))
    }
}
