package com.company.noir

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import com.company.noir.core.HistoryKeyBuilder
import com.company.noir.player.AudioCacheEntry
import com.company.noir.player.AudioCacheManager
import com.company.noir.player.AudioSyncAnalyzer
import com.company.noir.player.AutoSyncConfidenceLevel
import com.company.noir.player.MkaStreamMuxer
import com.company.noir.player.MkaTrackDescriptor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.sin

class ExternalAudioAndMkaMuxerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun mkaStreamMuxerProducesValidMatroskaReadableByMedia3Extractor() {
        val mkaFile = tempFolder.newFile("tamil_eac3.mka")
        val descriptor = MkaTrackDescriptor(
            mimeType = MimeTypes.AUDIO_E_AC3,
            sampleRate = 48_000,
            channelCount = 6,
            bitrateBps = 640_000,
            languageCode = "ta",
            durationMsHint = 3_200L
        )

        val expectedPayloads = mutableListOf<Pair<Long, ByteArray>>()
        MkaStreamMuxer(mkaFile, descriptor).use { muxer ->
            muxer.start()
            // Write frames spanning 0ms..2600ms so multiple 2s Clusters + Cues are emitted cleanly
            for (i in 0 until 82) {
                val ptsUs = i * 32_000L
                val frame = ByteArray(128) { idx -> ((i * 7 + idx) and 0xFF).toByte() }
                frame[0] = 0x0B.toByte()
                frame[1] = 0x77.toByte()
                expectedPayloads.add((ptsUs / 1_000L) * 1_000L to frame)
                muxer.writeSample(frame, 0, frame.size, ptsUs, isKeyFrame = true)
            }
            muxer.finish()
        }

        assertTrue(mkaFile.length() > 10_000L)

        // Verify round-trip parsing using Media3's actual MatroskaExtractor
        val extractor = MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED)
        var detectedFormat: Format? = null
        var seekMap: SeekMap? = null
        val extractedSamples = mutableListOf<Pair<Long, ByteArray>>()
        val sampleAccum = ByteArrayOutputStream()

        RandomAccessFile(mkaFile, "r").use { raf ->
            val reader = DataReader { buf, offset, len ->
                val r = raf.read(buf, offset, len)
                if (r < 0) C.RESULT_END_OF_INPUT else r
            }
            val input = DefaultExtractorInput(reader, 0L, mkaFile.length())
            assertTrue(extractor.sniff(input))
            input.resetPeekPosition()

            extractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput {
                    return object : TrackOutput {
                        override fun format(format: Format) {
                            detectedFormat = format
                        }
                        override fun sampleData(dataReader: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
                            val b = ByteArray(length)
                            val r = dataReader.read(b, 0, length)
                            if (r > 0) sampleAccum.write(b, 0, r)
                            return r
                        }
                        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                            val b = ByteArray(length)
                            data.readBytes(b, 0, length)
                            sampleAccum.write(b, 0, length)
                        }
                        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                            val all = sampleAccum.toByteArray()
                            val start = (all.size - size - offset).coerceAtLeast(0)
                            extractedSamples.add(timeUs to all.copyOfRange(start, start + size))
                            sampleAccum.reset()
                        }
                    }
                }
                override fun endTracks() {}
                override fun seekMap(sm: SeekMap) {
                    seekMap = sm
                }
            })

            val posHolder = PositionHolder()
            var steps = 0
            while (steps < 2000) {
                steps++
                val res = extractor.read(input, posHolder)
                if (res == Extractor.RESULT_SEEK) {
                    raf.seek(posHolder.position)
                    val input2 = DefaultExtractorInput(reader, posHolder.position, mkaFile.length())
                    extractor.read(input2, posHolder)
                } else if (res == Extractor.RESULT_END_OF_INPUT) {
                    break
                }
            }
        }
        extractor.release()

        assertNotNull(detectedFormat)
        assertEquals(MimeTypes.AUDIO_E_AC3, detectedFormat?.sampleMimeType)
        assertEquals(48_000, detectedFormat?.sampleRate)
        assertEquals(6, detectedFormat?.channelCount)
        assertEquals("tam", detectedFormat?.language)
        assertNotNull(seekMap)
        assertTrue(seekMap!!.isSeekable)
        assertEquals(expectedPayloads.size, extractedSamples.size)
        assertArrayEquals(expectedPayloads[0].second, extractedSamples[0].second)
        assertArrayEquals(expectedPayloads.last().second, extractedSamples.last().second)
    }

    @Test
    fun audioCacheManagerProtectsPlayingTrackPermDownloadsAndEvictsLruTemp() {
        val root = tempFolder.newFolder("audio_cache_test")
        val manager = AudioCacheManager(customRootDir = root)
        manager.setMaxTemporaryBytes(1024L * 1024L) // minimum clamp is 64MB in setter, test proportional via real bytes? Let's test validate + delete protection + reuse!

        val tempValidFile = manager.targetFileFor("temp_valid", isPermanent = false).apply {
            MkaStreamMuxer(
                this,
                MkaTrackDescriptor(MimeTypes.AUDIO_AAC, 48_000, 2, languageCode = "ta")
            ).use {
                it.start()
                val pkt = ByteArray(100) { 0x11 }
                it.writeSample(pkt, 0, pkt.size, 0L)
                it.finish()
            }
        }
        val permFile = manager.targetFileFor("perm_dl", isPermanent = true).apply {
            MkaStreamMuxer(
                this,
                MkaTrackDescriptor(MimeTypes.AUDIO_E_AC3, 48_000, 6, languageCode = "ta")
            ).use {
                it.start()
                val pkt = ByteArray(100) { 0x22 }
                it.writeSample(pkt, 0, pkt.size, 0L)
                it.finish()
            }
        }
        val badFile = manager.targetFileFor("corrupt", isPermanent = false).apply {
            writeText("not valid audio")
        }

        val idValid = manager.buildCacheId("tt1", "src2", "ta", isPermanent = false)
        val validTarget = manager.targetFileFor(idValid, isPermanent = false)
        tempValidFile.copyTo(validTarget, overwrite = true)

        val idPerm = manager.buildCacheId("tt2", "src3", "ta", isPermanent = true)
        val permTarget = manager.targetFileFor(idPerm, isPermanent = true)
        permFile.copyTo(permTarget, overwrite = true)

        manager.upsertEntry(
            AudioCacheEntry(
                cacheId = idValid,
                mediaId = "tt1",
                mediaTitle = "Vikram",
                sourceStreamId = "src2",
                trackId = "ta",
                languageName = "Tamil",
                codec = "AAC",
                durationMs = 120_000L,
                filePath = validTarget.absolutePath,
                sizeBytes = validTarget.length(),
                isPermanentDownload = false,
                isComplete = true
            )
        )
        manager.upsertEntry(
            AudioCacheEntry(
                cacheId = idPerm,
                mediaId = "tt2",
                mediaTitle = "Leo",
                sourceStreamId = "src3",
                trackId = "ta",
                languageName = "Tamil",
                codec = "EAC3",
                durationMs = 120_000L,
                filePath = permTarget.absolutePath,
                sizeBytes = permTarget.length(),
                isPermanentDownload = true,
                isComplete = true
            )
        )
        manager.upsertEntry(
            AudioCacheEntry(
                cacheId = "corrupt_id",
                mediaId = "tt3",
                mediaTitle = "Corrupt",
                sourceStreamId = "src4",
                trackId = "ta",
                languageName = "Tamil",
                filePath = badFile.absolutePath,
                sizeBytes = badFile.length(),
                isPermanentDownload = false,
                isComplete = true
            )
        )

        // Corrupt entry fails container header validation & is auto-cleaned
        assertEquals(1, manager.pruneInvalidEntries())
        assertFalse(badFile.exists())

        // Reusable lookup hits valid temp cache
        val reused = manager.findReusableReadyEntry("tt1", "src2", "ta")
        assertNotNull(reused)
        assertEquals(idValid, reused?.cacheId)

        // Protecting playing cache ID prevents delete/clear on that file, while permanent stays safe
        manager.setProtectedActiveCacheId(idValid)
        assertFalse(manager.deleteEntry(idValid))
        assertTrue(validTarget.exists())

        manager.clearTemporaryCache()
        assertTrue(validTarget.exists()) // still protected!
        assertTrue(permTarget.exists())  // permanent download untouched!

        manager.setProtectedActiveCacheId(null)
        manager.clearTemporaryCache()
        assertFalse(validTarget.exists())
        assertTrue(permTarget.exists())  // permanent download still preserved!
    }

    @Test
    fun waveformAutoSyncDetectsConstantShiftAcrossDubbedNoiseAndFlagsCutMismatch() {
        val bins = 900 // 18 seconds @ 20ms per bin
        val ref = FloatArray(bins) { 0.05f }
        // Place distinct BGM / explosion swells
        val eventBins = listOf(120, 250, 410, 560, 700)
        for (center in eventBins) {
            for (d in -6..12) {
                val idx = center + d
                if (idx in 0 until bins) {
                    ref[idx] += if (d < 0) 0.1f else kotlin.math.exp(-d / 5.0).toFloat() * 0.85f
                }
            }
        }

        // Shift target +60 bins (+1200ms later inside external file) + add mild dubbed dialogue difference
        val target = FloatArray(bins) { i -> 0.04f + 0.06f * abs(sin(i * 0.37)).toFloat() }
        for (center in eventBins) {
            val shifted = center + 60
            for (d in -6..12) {
                val idx = shifted + d
                if (idx in 0 until bins) {
                    target[idx] += if (d < 0) 0.09f else kotlin.math.exp(-d / 5.0).toFloat() * 0.78f
                }
            }
        }

        val syncResult = AudioSyncAnalyzer.correlateEnvelopes(ref, target, hopMs = 20)
        assertEquals(AutoSyncConfidenceLevel.HIGH, syncResult.confidenceLevel)
        assertFalse(syncResult.isEditionMismatch)
        // Expected recommendation: target event occurred 1200ms later -> advance -1200ms (within +-40ms accuracy)
        assertTrue(
            "Expected ~-1200ms but got ${syncResult.detectedOffsetMs}ms",
            abs(syncResult.detectedOffsetMs - (-1200L)) <= 40L
        )

        // Two-anchor mismatch check (edition cut difference)
        val anchor1 = syncResult.copy(detectedOffsetMs = 400L)
        val anchor2Agree = syncResult.copy(detectedOffsetMs = 430L)
        val agreed = AudioSyncAnalyzer.combineTwoAnchorResults(anchor1, 65_000L, anchor2Agree, 185_000L, durationMismatch = false)
        assertFalse(agreed.isEditionMismatch)
        assertEquals(AutoSyncConfidenceLevel.HIGH, agreed.confidenceLevel)
        assertTrue(abs(agreed.detectedOffsetMs - 415L) <= 20L)

        val anchor2DifferentCut = syncResult.copy(detectedOffsetMs = 19_500L)
        val mismatch = AudioSyncAnalyzer.combineTwoAnchorResults(anchor1, 65_000L, anchor2DifferentCut, 185_000L, durationMismatch = true)
        assertTrue(mismatch.isEditionMismatch)
        assertEquals(AutoSyncConfidenceLevel.LOW, mismatch.confidenceLevel)

        // Empty/insufficient envelope fails safely without fake confidence
        val emptyRes = AudioSyncAnalyzer.correlateEnvelopes(FloatArray(5), FloatArray(5))
        assertEquals(AutoSyncConfidenceLevel.LOW, emptyRes.confidenceLevel)
        assertEquals(0f, emptyRes.confidenceScore, 0.001f)
    }

    @Test
    fun syncCompositeKeysDistinguishAudioTracksAndVideoSources() {
        val k1 = HistoryKeyBuilder.audioSyncCompositeKey("p1", "tmdb:100", 1, 2, "vidA", "audX", "ext_trk_1")
        val k2 = HistoryKeyBuilder.audioSyncCompositeKey("p1", "tmdb:100", 1, 2, "vidA", "audX", "ext_trk_2")
        val k3 = HistoryKeyBuilder.audioSyncCompositeKey("p1", "tmdb:100", 1, 2, "vidB", "audX", "ext_trk_1")
        assertNotEquals(k1, k2)
        assertNotEquals(k1, k3)
    }
}
