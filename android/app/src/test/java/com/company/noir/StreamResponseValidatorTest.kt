package com.company.noir

import com.company.noir.core.Ranking
import com.company.noir.core.RawStreamPayload
import com.company.noir.core.StreamResponseValidator
import com.company.noir.core.UrlValidator
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResponseValidatorTest {

    private val testExtension = ExtensionItem(
        id = "com.test.addon",
        name = "Test Addon",
        kind = ExtensionKind.STREMIO,
        manifestUrl = "https://addon.example.com/manifest.json",
        resources = listOf("stream"),
        types = listOf("movie", "series", "anime")
    )

    @Test
    fun rejectsAllSevenReportedInvalidAddonMessages() {
        val json = """
            {
              "streams": [
                {
                  "name": "Addon Notice",
                  "title": "Please reinstall the addon",
                  "externalUrl": "https://addon.example.com/configure"
                },
                {
                  "name": "Auth Gate",
                  "title": "Free users now sign in with Discord",
                  "url": "https://discord.com/oauth2/authorize?client_id=123"
                },
                {
                  "name": "Support",
                  "title": "Donation needed to keep servers online",
                  "externalUrl": "https://ko-fi.com/someaddon"
                },
                {
                  "name": "Community",
                  "title": "Join the Discord server for updates",
                  "url": "https://discord.gg/abcdef"
                },
                {
                  "name": "Premium",
                  "title": "Subscription required for 4K HD Tamil streams",
                  "url": "https://addon.example.com/subscribe"
                },
                {
                  "name": "Setup",
                  "title": "Configure your addon before watching",
                  "externalUrl": "https://addon.example.com/configure"
                },
                {
                  "name": "Limit",
                  "title": "Rate limit exceeded. Try again later."
                }
              ]
            }
        """.trimIndent()

        val parsed = StreamResponseValidator.parseHttpStreamResponse(
            body = json,
            contentType = "application/json",
            httpStatus = 200,
            extension = testExtension
        )

        assertTrue("Expected zero playable streams", parsed.streams.isEmpty())
        assertEquals(7, parsed.rawStreamCount)
        assertEquals(7, parsed.rejectedCount)
        assertEquals(7, parsed.notices.size)

        val categories = parsed.notices.map { it.category }
        assertTrue(categories.contains(StreamEntryCategory.PROVIDER_ANNOUNCEMENT))
        assertTrue(categories.contains(StreamEntryCategory.AUTH_REQUIRED))
        assertTrue(categories.contains(StreamEntryCategory.PROMOTIONAL_CONTENT))
        assertTrue(categories.contains(StreamEntryCategory.CONFIGURATION_ERROR))
    }

    @Test
    fun preservesValidDirectAndTorrentStreamsWhileFilteringNoise() {
        val validSha1 = "0123456789abcdef0123456789abcdef01234567"
        val json = """
            {
              "streams": [
                {
                  "name": "CDN Direct",
                  "title": "Leo.2023.1080p.WEB-DL.Tamil.AAC.mp4",
                  "url": "https://cdn.validmedia.example/stream/leo-1080p.mp4"
                },
                {
                  "name": "Adaptive HLS",
                  "title": "Master Playlist 720p",
                  "url": "https://edge.validmedia.example/hls/master.m3u8"
                },
                {
                  "name": "Torrentio [RD+]",
                  "title": "Movie.2024.2160p.HEVC.HDR.mkv\n👤 42 💾 12.5 GB",
                  "infoHash": "$validSha1",
                  "fileIdx": 0,
                  "behaviorHints": {
                    "filename": "Movie.2024.2160p.HEVC.HDR.mkv",
                    "videoSize": 13421772800
                  }
                },
                {
                  "name": "Bad Entry",
                  "title": "Join the Discord server",
                  "url": "https://discord.gg/noirtest"
                },
                {
                  "name": "External Site",
                  "title": "Watch on official site",
                  "externalUrl": "https://example.org/watch/123"
                }
              ]
            }
        """.trimIndent()

        val parsed = StreamResponseValidator.parseHttpStreamResponse(
            body = json,
            contentType = "application/json",
            httpStatus = 200,
            extension = testExtension
        )

        assertEquals(3, parsed.streams.size)
        assertEquals(2, parsed.rejectedCount)
        assertEquals(2, parsed.notices.size)
        assertEquals(StreamEntryCategory.PLAYABLE_MEDIA, parsed.streams[0].entryCategory)
        assertEquals(StreamFormat.MP4, parsed.streams[0].format)
        assertTrue(parsed.streams[0].isDirectPlayable)
        assertEquals(StreamFormat.HLS, parsed.streams[1].format)
        assertEquals(StreamEntryCategory.TORRENT_SOURCE, parsed.streams[2].entryCategory)
        assertTrue(parsed.streams[2].isTorrent)
        assertTrue(parsed.streams[2].isCached)
        assertEquals(2160, parsed.streams[2].resolutionHeight)
        assertEquals(42, parsed.streams[2].seeders)
    }

    @Test
    fun rejectsHtmlWebpagesAndPlaceholderVideosAndInvalidHashes() {
        val htmlPage = StreamResponseValidator.classifyAndValidate(
            RawStreamPayload(
                name = "Web",
                title = "Movie Stream",
                url = "https://stream.example.com/watch/movie.html"
            )
        )
        assertFalse(htmlPage.isPlayableListEligible)
        assertEquals(StreamEntryCategory.EXTERNAL_LINK, htmlPage.category)

        val placeholderVideo = StreamResponseValidator.classifyAndValidate(
            RawStreamPayload(
                name = "Addon",
                title = "Notice",
                url = "https://cdn.example.com/assets/no_streams_announcement.mp4"
            )
        )
        assertFalse(placeholderVideo.isPlayableListEligible)
        assertEquals(StreamEntryCategory.PROVIDER_ANNOUNCEMENT, placeholderVideo.category)

        val invalidHash = StreamResponseValidator.classifyAndValidate(
            RawStreamPayload(
                name = "Broken",
                title = "Missing infohash",
                infoHash = "0000000000000000000000000000000000000000"
            )
        )
        assertFalse(invalidHash.isPlayableListEligible)

        val bareRoot = StreamResponseValidator.classifyAndValidate(
            RawStreamPayload(
                name = "Homepage",
                title = "Addon",
                url = "https://example.com/"
            )
        )
        assertFalse(bareRoot.isPlayableListEligible)
        assertEquals(StreamEntryCategory.EXTERNAL_LINK, bareRoot.category)

        val youtubeOnly = StreamResponseValidator.classifyAndValidate(
            RawStreamPayload(
                name = "Trailer",
                title = "Official Trailer",
                ytId = "dQw4w9WgXcQ"
            )
        )
        assertFalse(youtubeOnly.isPlayableListEligible)
        assertEquals(StreamEntryCategory.EXTERNAL_LINK, youtubeOnly.category)
    }

    @Test
    fun rejectsHttpHtmlAuthAndRateLimitResponses() {
        val htmlResp = StreamResponseValidator.parseHttpStreamResponse(
            body = "<!DOCTYPE html><html><head><title>Configure Addon</title></head><body>Please configure</body></html>",
            contentType = "text/html; charset=utf-8",
            httpStatus = 200,
            extension = testExtension
        )
        assertTrue(htmlResp.streams.isEmpty())
        assertEquals("needs_config", htmlResp.providerStatusOverride)

        val authResp = StreamResponseValidator.parseHttpStreamResponse(
            body = """{"error":"API key required"}""",
            contentType = "application/json",
            httpStatus = 401,
            extension = testExtension
        )
        assertTrue(authResp.streams.isEmpty())
        assertEquals("auth_required", authResp.providerStatusOverride)

        val rateResp = StreamResponseValidator.parseHttpStreamResponse(
            body = """{"message":"Rate limit exceeded"}""",
            contentType = "application/json",
            httpStatus = 429,
            extension = testExtension
        )
        assertTrue(rateResp.streams.isEmpty())
        assertEquals("rate_limited", rateResp.providerStatusOverride)
    }

    @Test
    fun probeAssessmentRejectsHtmlAndJsonEvenOnHttp200() {
        val html = StreamResponseValidator.assessProbeResponse(
            httpStatus = 200,
            contentType = "text/html",
            bodySnippet = "<html><body>Sign in</body></html>",
            url = "https://cdn.example.com/file"
        )
        assertFalse(html.isPlayableMedia)
        assertEquals("html", html.status)

        val jsonErr = StreamResponseValidator.assessProbeResponse(
            httpStatus = 200,
            contentType = "application/json",
            bodySnippet = """{"error":"expired"}""",
            url = "https://cdn.example.com/file"
        )
        assertFalse(jsonErr.isPlayableMedia)
        assertEquals("invalid_content", jsonErr.status)

        val hls = StreamResponseValidator.assessProbeResponse(
            httpStatus = 200,
            contentType = "application/vnd.apple.mpegurl",
            bodySnippet = "#EXTM3U\n#EXT-X-VERSION:3",
            url = "https://cdn.example.com/master.m3u8"
        )
        assertTrue(hls.isPlayableMedia)
        assertEquals("ok", hls.status)
    }

    @Test
    fun validatesBase32AndMagnetHashesStrictly() {
        assertTrue(UrlValidator.isValidInfoHash("0123456789abcdef0123456789abcdef01234567"))
        assertTrue(UrlValidator.isValidInfoHash("ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"))
        assertFalse(UrlValidator.isValidInfoHash("0000000000000000000000000000000000000000"))
        assertFalse(UrlValidator.isValidInfoHash("not-a-hash"))
        assertTrue(UrlValidator.isValidMagnetUri("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Movie"))
        assertFalse(UrlValidator.isValidMagnetUri("magnet:?xt=urn:btih:invalid"))
    }

    @Test
    fun doesNotFabricateFakeQualityOrCachedState() {
        assertEquals(0, Ranking.parseResolutionHeight("Join the Discord server via Hdhub"))
        assertNull(Ranking.parseAudioCodec("Donation needed"))

        val uncached = StreamResponseValidator.parseHttpStreamResponse(
            body = """
                {
                  "streams": [
                    {
                      "name": "Torrentio",
                      "title": "Sample Release (Not cached - download required)",
                      "infoHash": "fedcba9876543210fedcba9876543210fedcba98"
                    }
                  ]
                }
            """.trimIndent(),
            contentType = "application/json",
            httpStatus = 200,
            extension = testExtension
        )
        assertEquals(1, uncached.streams.size)
        assertFalse(uncached.streams.first().isCached)
        assertEquals(0, uncached.streams.first().resolutionHeight)
        assertNull(uncached.streams.first().resolution)
    }
}
