package com.company.noir

import com.company.noir.core.AspectRatioLayoutMath
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.GestureMath
import com.company.noir.core.HistoryKeyBuilder
import com.company.noir.core.NoirLogger
import com.company.noir.core.PlaybackClassifier
import com.company.noir.core.PlaybackContentType
import com.company.noir.core.PlaybackLifecycleState
import com.company.noir.core.PlaybackSessionGuard
import com.company.noir.core.PlaybackStatusMessages
import com.company.noir.core.ResumeDecision
import com.company.noir.core.ResumePolicy
import com.company.noir.core.VerticalGestureSide
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.SyncHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionAndHistoryTest {

    @Test
    fun newTorrentStartsAtZeroAndNeverInheritsDifferentMovie() {
        val previousMovie = WatchProgress(
            mediaId = "tt1111111",
            title = "Movie A",
            type = MediaType.MOVIE,
            positionMs = 2_400_000L,
            durationMs = 5_400_000L,
            completed = false
        )
        val decision = ResumePolicy.decide(
            isLive = false,
            isSameActiveSessionSwitch = false,
            currentActivePositionMs = 2_400_000L,
            explicitStartFromBeginning = false,
            savedProgress = previousMovie,
            targetMediaId = "tt2222222",
            targetSeason = null,
            targetEpisode = null
        )
        assertEquals(ResumeDecision.StartAtZero, decision)
    }

    @Test
    fun differentEpisodeNeverReusesPreviousEpisodeTimestamp() {
        val ep1 = WatchProgress(
            mediaId = "tt9999999",
            title = "Show X",
            type = MediaType.SERIES,
            season = 1,
            episode = 1,
            positionMs = 900_000L,
            durationMs = 2_700_000L,
            completed = false
        )
        val decision = ResumePolicy.decide(
            isLive = false,
            isSameActiveSessionSwitch = false,
            currentActivePositionMs = 0L,
            explicitStartFromBeginning = false,
            savedProgress = ep1,
            targetMediaId = "tt9999999",
            targetSeason = 1,
            targetEpisode = 2
        )
        assertEquals(ResumeDecision.StartAtZero, decision)
    }

    @Test
    fun previouslyWatchedTitlePromptsResumeUnlessStartFromBeginning() {
        val saved = WatchProgress(
            mediaId = "tt1234567",
            title = "Vikram",
            type = MediaType.MOVIE,
            positionMs = 1_200_000L,
            durationMs = 9_000_000L,
            completed = false
        )
        val prompt = ResumePolicy.decide(
            isLive = false,
            isSameActiveSessionSwitch = false,
            currentActivePositionMs = 0L,
            explicitStartFromBeginning = false,
            savedProgress = saved,
            targetMediaId = "tt1234567",
            targetSeason = null,
            targetEpisode = null
        )
        assertTrue(prompt is ResumeDecision.PromptResume)
        assertEquals(1_200_000L, (prompt as ResumeDecision.PromptResume).savedPositionMs)

        val restart = ResumePolicy.decide(
            isLive = false,
            isSameActiveSessionSwitch = false,
            currentActivePositionMs = 0L,
            explicitStartFromBeginning = true,
            savedProgress = saved,
            targetMediaId = "tt1234567",
            targetSeason = null,
            targetEpisode = null
        )
        assertEquals(ResumeDecision.StartAtZero, restart)
    }

    @Test
    fun switchingVideoSourcePreservesActivePosition() {
        val decision = ResumePolicy.decide(
            isLive = false,
            isSameActiveSessionSwitch = true,
            currentActivePositionMs = 742_000L,
            explicitStartFromBeginning = false,
            savedProgress = null,
            targetMediaId = "tt1234567",
            targetSeason = null,
            targetEpisode = null
        )
        assertEquals(ResumeDecision.PreservePositionForSourceSwitch(742_000L), decision)
    }

    @Test
    fun liveTvSessionNeverShowsTorrentStateOrAcceptsStaleCallbacks() {
        val guard = PlaybackSessionGuard()
        val torrentSession = guard.startSession(PlaybackContentType.TORRENT)
        val liveSession = guard.startSession(PlaybackContentType.LIVE_TV)

        assertFalse(guard.isCurrent(torrentSession))
        assertTrue(guard.isCurrent(liveSession))

        val sanitized = guard.sanitizeState(
            PlaybackContentType.LIVE_TV,
            PlaybackLifecycleState.PREPARING_TORRENT
        )
        assertEquals(PlaybackLifecycleState.PREPARING_LIVE_TV, sanitized)

        val liveMsg = PlaybackStatusMessages.messageFor(
            PlaybackContentType.LIVE_TV,
            PlaybackLifecycleState.PREPARING_LIVE_TV
        )
        assertNotNull(liveMsg)
        assertFalse(liveMsg!!.contains("torrent", ignoreCase = true))

        val liveStream = StreamSource(
            id = "live_1",
            providerId = "iptv",
            providerName = "Tamil Live",
            title = "Sun TV",
            url = "https://example.com/live/suntv.m3u8",
            isLive = true,
            isDirectPlayable = true,
            format = StreamFormat.HLS
        )
        assertEquals(PlaybackContentType.LIVE_TV, PlaybackClassifier.classifyContentType(liveStream, MediaType.LIVE))
    }

    @Test
    fun progressSavingExcludesLiveTvAndPreparationStates() {
        assertFalse(ResumePolicy.shouldSaveProgress(true, PlaybackLifecycleState.PLAYING, 60_000L, 120_000L, false))
        assertFalse(ResumePolicy.shouldSaveProgress(false, PlaybackLifecycleState.PREPARING_TORRENT, 60_000L, 120_000L, false))
        assertFalse(ResumePolicy.shouldSaveProgress(false, PlaybackLifecycleState.BUFFERING, 60_000L, 120_000L, false))
        assertFalse(ResumePolicy.shouldSaveProgress(false, PlaybackLifecycleState.ERROR, 60_000L, 120_000L, true))
        assertFalse(ResumePolicy.shouldSaveProgress(false, PlaybackLifecycleState.PLAYING, 1_000L, 120_000L, false))
        assertTrue(ResumePolicy.shouldSaveProgress(false, PlaybackLifecycleState.PLAYING, 30_000L, 120_000L, false))
        assertTrue(ResumePolicy.shouldSaveProgress(false, PlaybackLifecycleState.PAUSED, 30_000L, 120_000L, false))
    }

    @Test
    fun completionThresholdDefaultsTo95Percent() {
        assertFalse(SyncHelpers.isCompleted(94_000L, 100_000L))
        assertTrue(SyncHelpers.isCompleted(95_000L, 100_000L))
        assertTrue(SyncHelpers.isCompleted(86_000L, 100_000L, thresholdPercent = 85.0))
    }

    @Test
    fun historyKeysAndAudioSyncKeysAreIsolatedPerEpisodeAndSource() {
        val ep1Key = HistoryKeyBuilder.progressCompositeKey("default", "tt1", 1, 1)
        val ep2Key = HistoryKeyBuilder.progressCompositeKey("default", "tt1", 1, 2)
        assertNotEquals(ep1Key, ep2Key)

        val syncA = HistoryKeyBuilder.audioSyncCompositeKey("default", "tt1", 1, 1, "v1", "a1")
        val syncB = HistoryKeyBuilder.audioSyncCompositeKey("default", "tt1", 1, 1, "v1", "a2")
        val syncC = HistoryKeyBuilder.audioSyncCompositeKey("default", "tt1", 1, 2, "v1", "a1")
        assertNotEquals(syncA, syncB)
        assertNotEquals(syncA, syncC)
    }

    @Test
    fun externalAudioMatcherDetectsTamilMetadataCodecsAndCutMismatch() {
        assertTrue(ExternalAudioMatcher.isTamilMetadata("Movie 2025 1080p Tamil EAC3 5.1"))
        assertTrue(ExternalAudioMatcher.isTamilMetadata("தமிழ் ஆடியோ"))
        assertTrue(ExternalAudioMatcher.isTamilMetadata("audio_ta"))
        assertTrue(ExternalAudioMatcher.isTamilMetadata("track [tam]"))
        assertFalse(ExternalAudioMatcher.isTamilMetadata("English 5.1 AC3"))

        assertEquals("EAC3 (DD+)", ExternalAudioMatcher.detectAudioCodec("Dolby Digital Plus 5.1"))
        assertEquals("AC3 (DD)", ExternalAudioMatcher.detectAudioCodec("AC3 5.1"))
        assertEquals("FLAC", ExternalAudioMatcher.detectAudioCodec("FLAC 2.0"))
        assertEquals("Opus", ExternalAudioMatcher.detectAudioCodec("Opus 5.1"))
        assertEquals("DTS", ExternalAudioMatcher.detectAudioCodec("DTS-HD MA"))
        assertEquals("5.1", ExternalAudioMatcher.detectChannels("Tamil EAC3 5.1"))

        val okCompat = ExternalAudioMatcher.checkTimelineCompatibility(7_200_000L, 7_202_000L)
        assertTrue(okCompat.compatible)
        assertNull(okCompat.warningMessage)

        val mismatch = ExternalAudioMatcher.checkTimelineCompatibility(7_200_000L, 7_245_000L)
        assertFalse(mismatch.compatible)
        assertNotNull(mismatch.warningMessage)
    }

    @Test
    fun gestureMathHandlesSidesBrightnessVolumeAndSeekClamping() {
        assertEquals(VerticalGestureSide.LEFT_BRIGHTNESS, GestureMath.classifySide(100f, 1000f))
        assertEquals(VerticalGestureSide.RIGHT_VOLUME, GestureMath.classifySide(900f, 1000f))

        // Dragging UP (negative dy) increases brightness
        val brighter = GestureMath.applyVerticalDelta(0.5f, -200f, 1000f, minValue = GestureMath.MIN_BRIGHTNESS, maxValue = 1f)
        assertTrue(brighter > 0.5f)
        // Dragging DOWN (positive dy) decreases volume clamped at 0
        val quieter = GestureMath.applyVerticalDelta(0.1f, 800f, 1000f, minValue = 0f, maxValue = 1f)
        assertEquals(0f, quieter, 0.001f)

        assertEquals(15, GestureMath.volumeToIndex(1.0f, 15))
        assertEquals(0, GestureMath.volumeToIndex(-0.5f, 15))
        assertEquals(50, GestureMath.brightnessToPercent(0.5f))
    }

    @Test
    fun aspectRatioMathSupportsAllSevenModesWithoutUnwantedStretch() {
        assertFalse(AspectRatioLayoutMath.isStretched(AspectRatioMode.FIT))
        assertFalse(AspectRatioLayoutMath.isStretched(AspectRatioMode.ZOOM))
        assertFalse(AspectRatioLayoutMath.isStretched(AspectRatioMode.ORIGINAL))
        assertFalse(AspectRatioLayoutMath.isStretched(AspectRatioMode.RATIO_16_9))
        assertFalse(AspectRatioLayoutMath.isStretched(AspectRatioMode.RATIO_4_3))
        assertTrue(AspectRatioLayoutMath.isStretched(AspectRatioMode.STRETCH))
        assertTrue(AspectRatioLayoutMath.isStretched(AspectRatioMode.FILL))

        assertEquals(16f / 9f, AspectRatioLayoutMath.containerAspectRatio(AspectRatioMode.RATIO_16_9, 2.39f))
        assertEquals(4f / 3f, AspectRatioLayoutMath.containerAspectRatio(AspectRatioMode.RATIO_4_3, 2.39f))
        assertEquals(2.39f, AspectRatioLayoutMath.containerAspectRatio(AspectRatioMode.ORIGINAL, 2.39f))
        assertNull(AspectRatioLayoutMath.containerAspectRatio(AspectRatioMode.FIT, 2.39f))
    }

    @Test
    fun loggerRedactsTokensAndSensitiveQueryParams() {
        val formatted = NoirLogger.formatRedacted(
            "Fetching Bearer superSecretToken123",
            "https://example.com/stream.m3u8?token=abc123&api_key=xyz999"
        )
        assertFalse(formatted.contains("superSecretToken123"))
        assertFalse(formatted.contains("abc123"))
        assertFalse(formatted.contains("xyz999"))
        assertTrue(formatted.contains("[REDACTED]"))
    }
}
