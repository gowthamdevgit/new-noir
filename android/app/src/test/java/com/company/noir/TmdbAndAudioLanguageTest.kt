package com.company.noir

import com.company.noir.core.DetectedAudioTrackInfo
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.RawStreamPayload
import com.company.noir.core.StreamResponseValidator
import com.company.noir.core.TmdbAuthMethod
import com.company.noir.core.TmdbCredentialHelper
import com.company.noir.core.TmdbImageSize
import com.company.noir.core.TmdbImageUrls
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbAndAudioLanguageTest {

    @Test
    fun distinguishesTmdbV3KeyAndV4ReadAccessToken() {
        val v3 = TmdbCredentialHelper.parse("  0123456789abcdef0123456789abcdef  ")
        assertNotNull(v3)
        assertEquals(TmdbAuthMethod.V3_API_KEY, v3?.authMethod)
        assertEquals("0123456789abcdef0123456789abcdef", v3?.token)

        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIxMjM0NTYiLCJzdWIiOiJhYmMifQ.signature_part_here"
        val bearer = TmdbCredentialHelper.parse("Bearer $jwt")
        assertNotNull(bearer)
        assertEquals(TmdbAuthMethod.BEARER_READ_ACCESS_TOKEN, bearer?.authMethod)
        assertEquals(jwt, bearer?.token)

        assertNull(TmdbCredentialHelper.parse("   "))
        assertNull(TmdbCredentialHelper.parse(null))
    }

    @Test
    fun buildsNullSafeTmdbImageUrlsWithSupportedSizes() {
        assertNull(TmdbImageUrls.build(null, TmdbImageSize.W185))
        assertNull(TmdbImageUrls.build("", TmdbImageSize.W342))
        assertNull(TmdbImageUrls.build("null", TmdbImageSize.W500))
        assertEquals(
            "https://image.tmdb.org/t/p/w185/abc.jpg",
            TmdbImageUrls.build("/abc.jpg", TmdbImageSize.W185)
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            TmdbImageUrls.build("abc.jpg", TmdbImageSize.W342)
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w1280/back.jpg",
            TmdbImageUrls.build("/back.jpg", TmdbImageSize.W1280)
        )
        assertEquals(
            "https://image.tmdb.org/t/p/original/orig.jpg",
            TmdbImageUrls.build("/orig.jpg", TmdbImageSize.ORIGINAL)
        )
    }

    @Test
    fun mapsAllRequiredAudioLanguageCodesAndFormats() {
        val expected = mapOf(
            "ta" to "Tamil",
            "tam" to "Tamil",
            "ta-IN" to "Tamil",
            "te" to "Telugu",
            "tel" to "Telugu",
            "ml" to "Malayalam",
            "mal" to "Malayalam",
            "hi" to "Hindi",
            "hin" to "Hindi",
            "kn" to "Kannada",
            "kan" to "Kannada",
            "en" to "English",
            "eng" to "English",
            "en-US" to "English",
            "ja" to "Japanese",
            "jpn" to "Japanese",
            "ko" to "Korean",
            "kor" to "Korean",
            "und" to "Unknown"
        )
        expected.forEach { (code, name) ->
            assertEquals(name, ExternalAudioMatcher.languageDisplayName(code))
        }

        assertEquals("EAC3 5.1", ExternalAudioMatcher.buildCompactFormatBadge("audio/eac3", null, 6))
        assertEquals("AAC 2.0", ExternalAudioMatcher.buildCompactFormatBadge("audio/mp4a-latm", null, 2))
        assertEquals("Dolby 5.1", ExternalAudioMatcher.buildCompactFormatBadge("audio/ac3", null, 6))

        val tamTrack = DetectedAudioTrackInfo(
            id = "t1",
            label = "Tamil · EAC3 5.1",
            languageCode = "tam",
            languageName = "Tamil",
            codec = "EAC3",
            channels = "5.1",
            isTamil = true
        )
        assertTrue(ExternalAudioMatcher.matchesPreferredLanguage(tamTrack, "Tamil"))
        assertFalse(ExternalAudioMatcher.matchesPreferredLanguage(tamTrack, "Malayalam"))
    }

    @Test
    fun filtersConfigurationAndPromotionalNoticesAndValidatesHlsAndDash() {
        val ext = ExtensionItem(
            id = "test",
            name = "Test",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://addon.example.com/manifest.json",
            resources = listOf("stream"),
            types = listOf("movie")
        )
        val body = """
            {
              "streams": [
                {"name": "Setup", "title": "Configuration required to unlock sources"},
                {"name": "Promo", "title": "Promotional advertisement - visit external website", "externalUrl": "https://promo.example.org"}
              ]
            }
        """.trimIndent()
        val parsed = StreamResponseValidator.parseHttpStreamResponse(body, "application/json", 200, ext)
        assertTrue(parsed.streams.isEmpty())
        assertEquals(2, parsed.rejectedCount)

        val hlsMedia = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXTINF:6.0,
            segment_0.ts
        """.trimIndent()
        val hlsRes = StreamResponseValidator.assessHlsManifest(hlsMedia, "https://cdn.example.com/hls/index.m3u8")
        assertTrue(hlsRes.isValid)
        assertFalse(hlsRes.isMasterPlaylist)
        assertEquals("https://cdn.example.com/hls/segment_0.ts", hlsRes.sampleChildOrSegmentUrl)

        val hlsHtml = "<!DOCTYPE html><html><body>Expired</body></html>"
        assertFalse(StreamResponseValidator.assessHlsManifest(hlsHtml, "https://cdn.example.com/hls/index.m3u8").isValid)

        val dash = """<MPD xmlns="urn:mpeg:dash:schema:mpd:2011"><Period><AdaptationSet><BaseURL>init.mp4</BaseURL></AdaptationSet></Period></MPD>"""
        val dashRes = StreamResponseValidator.assessDashManifest(dash, "https://cdn.example.com/dash/stream.mpd")
        assertTrue(dashRes.isValid)
        assertEquals("https://cdn.example.com/dash/init.mp4", dashRes.sampleChildOrSegmentUrl)
    }
}
