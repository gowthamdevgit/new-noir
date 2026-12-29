package com.company.noir

import com.company.noir.core.SmartSourceRanker
import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSourceRankerTest {

    @Test
    fun ranksVerifiedTamilDirectAboveUncachedTorrent() {
        val tamilDirect = StreamSource(
            id = "s1",
            providerId = "p1",
            providerName = "InMax",
            title = "1080p Tamil Direct",
            url = "https://example.com/a.mp4",
            format = StreamFormat.MP4,
            resolutionHeight = 1080,
            hasTamilAudio = true,
            audioState = AudioVerificationState.VERIFIED,
            isDirectPlayable = true
        )
        val torrent = StreamSource(
            id = "s2",
            providerId = "p2",
            providerName = "Torrentio",
            title = "4K English P2P",
            infoHash = "0123456789abcdef0123456789abcdef01234567",
            format = StreamFormat.MAGNET,
            resolutionHeight = 2160,
            isTorrent = true,
            isCached = false
        )
        val ranked = SmartSourceRanker.rankStreams(listOf(torrent, tamilDirect), StreamSortMode.SMART)
        assertEquals("s1", ranked.first().id)
        assertTrue(ranked.first().isBestMatch)
        assertFalse(ranked.last().isBestMatch)
    }

    @Test
    fun sortsByResolutionInQualityMode() {
        val hd = StreamSource("a", "p", "P", "720p", url = "https://example.com/720.mp4", resolutionHeight = 720, isDirectPlayable = true)
        val uhd = StreamSource("b", "p", "P", "4K", url = "https://example.com/4k.mp4", resolutionHeight = 2160, isDirectPlayable = true)
        val ranked = SmartSourceRanker.rankStreams(listOf(hd, uhd), StreamSortMode.QUALITY)
        assertEquals("b", ranked.first().id)
    }

    @Test
    fun excludesAnnouncementsAndAuthNoticesBeforeRankingAndBestMatch() {
        val notice = StreamSource(
            id = "n1",
            providerId = "p1",
            providerName = "Addon",
            title = "Join the Discord server",
            url = "https://discord.gg/test",
            entryCategory = StreamEntryCategory.PROMOTIONAL_CONTENT,
            resolutionHeight = 2160,
            hasTamilAudio = true,
            audioState = AudioVerificationState.VERIFIED,
            isDirectPlayable = false
        )
        val authMsg = StreamSource(
            id = "a1",
            providerId = "p2",
            providerName = "Addon",
            title = "Free users now sign in with Discord",
            entryCategory = StreamEntryCategory.AUTH_REQUIRED
        )
        val ranked = SmartSourceRanker.rankStreams(listOf(notice, authMsg), StreamSortMode.SMART)
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun neverAwardsBestMatchToDeadOrHtmlStream() {
        val dead = StreamSource(
            id = "d1",
            providerId = "p1",
            providerName = "Broken",
            title = "1080p Dead Link",
            url = "https://example.com/dead.mp4",
            resolutionHeight = 1080,
            isDirectPlayable = true,
            healthStatus = "html"
        )
        val ranked = SmartSourceRanker.rankStreams(listOf(dead), StreamSortMode.SMART)
        assertEquals(1, ranked.size)
        assertFalse(ranked.first().isBestMatch)
    }
}
