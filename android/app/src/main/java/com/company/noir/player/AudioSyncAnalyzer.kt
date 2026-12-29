package com.company.noir.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.company.noir.core.NoirLogger
import com.company.noir.core.detectDurationMismatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

enum class AutoSyncConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

data class SyncCorrelationResult(
    val detectedOffsetMs: Long,
    val peakCorrelation: Float,
    val confidenceScore: Float,
    val confidenceLevel: AutoSyncConfidenceLevel,
    val isEditionMismatch: Boolean,
    val suspectedSpeedRatio: Float = 1.0f,
    val detailMessage: String
)

/**
 * Genuine audio-feature synchronization engine comparing shared background audio / sound
 * effect onset envelopes between Source 1 (original track) and Source 2 (dubbed / external track).
 *
 * Dubbed dialogue differs in pitch and words, whereas background music swells, percussion,
 * explosions, and room ambience align across language tracks. Computing normalized onset-flux
 * cross-correlation at multiple timestamp anchors identifies constant studio-logo offsets,
 * detects progressive PAL/NTSC drift, and avoids blindly syncing incompatible movie editions.
 */
object AudioSyncAnalyzer {

    private const val HOP_MS = 20
    private const val WINDOW_DURATION_US = 20_000_000L // 20s per anchor window

    suspend fun analyzeSynchronization(
        context: Context,
        primaryVideoUrl: String,
        primaryVideoHeaders: Map<String, String>,
        externalAudioPathOrUri: String,
        externalAudioHeaders: Map<String, String>,
        primaryDurationMs: Long,
        audioDurationMs: Long,
        anchorPositionMs: Long
    ): SyncCorrelationResult = withContext(Dispatchers.IO) {
        NoirLogger.i(NoirLogger.TAG_AUDIO_SYNC, "Analysing waveform/onset sync around ${anchorPositionMs}ms")

        val (durationMismatch, durationDiffMs) = detectDurationMismatch(
            videoDurationMs = primaryDurationMs,
            audioDurationMs = audioDurationMs,
            thresholdMs = 45_000L
        )
        if (durationMismatch) {
            NoirLogger.w(NoirLogger.TAG_AUDIO_SYNC, "Large duration difference detected: diff=${durationDiffMs}ms")
        }

        val anchor1Ms = when {
            primaryDurationMs in 1..150_000L -> (primaryDurationMs / 3L).coerceAtLeast(10_000L)
            anchorPositionMs > 45_000L -> anchorPositionMs
            else -> 65_000L
        }
        val anchor2Ms = if (primaryDurationMs > 260_000L) {
            (anchor1Ms + 120_000L).coerceAtMost(primaryDurationMs - 30_000L)
        } else {
            null
        }

        val refEnv1 = extractAudioOnsetEnvelope(
            context = context,
            pathOrUrl = primaryVideoUrl,
            headers = primaryVideoHeaders,
            startUs = anchor1Ms * 1_000L,
            windowUs = WINDOW_DURATION_US
        )
        val extEnv1 = extractAudioOnsetEnvelope(
            context = context,
            pathOrUrl = externalAudioPathOrUri,
            headers = externalAudioHeaders,
            startUs = (anchor1Ms - 5_000L).coerceAtLeast(0L) * 1_000L,
            windowUs = WINDOW_DURATION_US + 10_000_000L
        )

        if (refEnv1 == null || extEnv1 == null || refEnv1.size < 150 || extEnv1.size < 150) {
            return@withContext SyncCorrelationResult(
                detectedOffsetMs = 0L,
                peakCorrelation = 0f,
                confidenceScore = 0f,
                confidenceLevel = AutoSyncConfidenceLevel.LOW,
                isEditionMismatch = durationMismatch,
                detailMessage = if (durationMismatch) {
                    "Different movie edition or cut (${durationDiffMs / 1000}s difference). Manual sync recommended."
                } else {
                    "Could not extract comparable waveform sample from both streams. Use Manual Sync."
                }
            )
        }

        val extBaseOffsetMs = ((anchor1Ms - 5_000L).coerceAtLeast(0L) - anchor1Ms)
        val res1 = correlateEnvelopes(
            refEnvelope = refEnv1,
            targetEnvelope = extEnv1,
            hopMs = HOP_MS,
            targetStartRelativeToRefMs = extBaseOffsetMs,
            maxSearchOffsetMs = 5_000L
        )

        if (anchor2Ms != null && res1.confidenceScore >= 0.30f) {
            val refEnv2 = extractAudioOnsetEnvelope(
                context = context,
                pathOrUrl = primaryVideoUrl,
                headers = primaryVideoHeaders,
                startUs = anchor2Ms * 1_000L,
                windowUs = WINDOW_DURATION_US
            )
            val extEnv2 = extractAudioOnsetEnvelope(
                context = context,
                pathOrUrl = externalAudioPathOrUri,
                headers = externalAudioHeaders,
                startUs = (anchor2Ms - 5_000L).coerceAtLeast(0L) * 1_000L,
                windowUs = WINDOW_DURATION_US + 10_000_000L
            )
            if (refEnv2 != null && extEnv2 != null && refEnv2.size >= 150 && extEnv2.size >= 150) {
                val base2 = ((anchor2Ms - 5_000L).coerceAtLeast(0L) - anchor2Ms)
                val res2 = correlateEnvelopes(refEnv2, extEnv2, HOP_MS, base2, maxSearchOffsetMs = 5_000L)
                return@withContext combineTwoAnchorResults(
                    res1 = res1,
                    anchor1Ms = anchor1Ms,
                    res2 = res2,
                    anchor2Ms = anchor2Ms,
                    durationMismatch = durationMismatch
                )
            }
        }

        if (durationMismatch && res1.confidenceLevel != AutoSyncConfidenceLevel.HIGH) {
            return@withContext res1.copy(
                isEditionMismatch = true,
                detailMessage = "Low confidence with ${abs(durationDiffMs) / 1000}s duration mismatch. Likely a different cut."
            )
        }

        res1
    }

    /**
     * Evaluates normalized Pearson correlation of onset/energy envelopes across candidate offsets.
     * Pure JVM-safe math (tested directly without Android framework dependency).
     *
     * Positive `offsetMs` means the external audio track needs to be shifted forward/later relative
     * to video by `+offsetMs`, i.e., sample `t` in reference corresponds to `t + (-offsetMs)` in target
     * when `audioDelayMs` delays external audio output; explicitly here `detectedOffsetMs` follows
     * Noir playback convention (`targetAudioPos = videoPos + offsetMs`, matching [computeMappedAudioPositionMs]).
     */
    fun correlateEnvelopes(
        refEnvelope: FloatArray,
        targetEnvelope: FloatArray,
        hopMs: Int = HOP_MS,
        targetStartRelativeToRefMs: Long = 0L,
        maxSearchOffsetMs: Long = 5_000L
    ): SyncCorrelationResult {
        if (refEnvelope.size < 40 || targetEnvelope.size < 40) {
            return SyncCorrelationResult(
                detectedOffsetMs = 0L,
                peakCorrelation = 0f,
                confidenceScore = 0f,
                confidenceLevel = AutoSyncConfidenceLevel.LOW,
                isEditionMismatch = false,
                detailMessage = "Insufficient audio envelope length for correlation."
            )
        }

        val refOnset = computeNormalizedOnsetFlux(refEnvelope)
        val targetOnset = computeNormalizedOnsetFlux(targetEnvelope)

        val minShiftBins = ((-maxSearchOffsetMs - targetStartRelativeToRefMs) / hopMs).toInt()
        val maxShiftBins = ((maxSearchOffsetMs - targetStartRelativeToRefMs) / hopMs).toInt()

        var bestShift = 0
        var bestCorr = -1f
        var secondBestCorr = -1f

        val correlations = HashMap<Int, Float>((maxShiftBins - minShiftBins).coerceAtLeast(1) + 4)

        for (shift in minShiftBins..maxShiftBins) {
            // Overlap ref[i] with target[i + shift]
            val startI = maxOf(0, -shift)
            val endI = minOf(refOnset.size, targetOnset.size - shift)
            val overlap = endI - startI
            if (overlap < minOf(refOnset.size / 2, 100)) continue

            var sumR = 0.0
            var sumT = 0.0
            var i = startI
            while (i < endI) {
                sumR += refOnset[i]
                sumT += targetOnset[i + shift]
                i++
            }
            val meanR = sumR / overlap
            val meanT = sumT / overlap

            var num = 0.0
            var denR = 0.0
            var denT = 0.0
            i = startI
            while (i < endI) {
                val dr = refOnset[i] - meanR
                val dt = targetOnset[i + shift] - meanT
                num += dr * dt
                denR += dr * dr
                denT += dt * dt
                i++
            }
            val denom = sqrt(denR * denT)
            val r = if (denom > 1e-6) (num / denom).toFloat() else 0f
            correlations[shift] = r
            if (r > bestCorr) {
                bestCorr = r
                bestShift = shift
            }
        }

        // Runner-up peak at least >120ms away from bestShift to measure distinctiveness
        val isolationBins = (120 / hopMs).coerceAtLeast(3)
        for ((shift, r) in correlations) {
            if (abs(shift - bestShift) > isolationBins && r > secondBestCorr) {
                secondBestCorr = r
            }
        }

        // Sub-bin parabolic interpolation for ~5-10ms accuracy
        val leftR = correlations[bestShift - 1] ?: bestCorr
        val rightR = correlations[bestShift + 1] ?: bestCorr
        val denomPara = (leftR - 2f * bestCorr + rightR)
        val subBin = if (abs(denomPara) > 1e-5f) {
            (0.5f * (leftR - rightR) / denomPara).coerceIn(-0.5f, 0.5f)
        } else 0f

        val rawShiftMs = ((bestShift + subBin) * hopMs + targetStartRelativeToRefMs).roundToLong()
        // If target[t + shift] == ref[t] (e.g. target has extra +1s intro logo), audio must advance (-1000ms)
        // to stay aligned on delay timeline where +ms = Audio Later (PCM delay) and -ms = Audio Earlier.
        val recommendedDelayMs = -rawShiftMs
        val distinctMargin = (bestCorr - secondBestCorr.coerceAtLeast(0f)).coerceIn(0f, 1f)
        val confidence = ((bestCorr * 0.7f) + (distinctMargin * 0.8f)).coerceIn(0f, 1f)

        val level = when {
            bestCorr >= 0.42f && distinctMargin >= 0.10f -> AutoSyncConfidenceLevel.HIGH
            bestCorr >= 0.25f && distinctMargin >= 0.05f -> AutoSyncConfidenceLevel.MEDIUM
            else -> AutoSyncConfidenceLevel.LOW
        }

        val detail = when (level) {
            AutoSyncConfidenceLevel.HIGH ->
                "High confidence (${(confidence * 100).toInt()}%) · Matched background audio (${if (recommendedDelayMs > 0) "+" else ""}${recommendedDelayMs}ms)"
            AutoSyncConfidenceLevel.MEDIUM ->
                "Moderate confidence (${(confidence * 100).toInt()}%) · Detected ${if (recommendedDelayMs > 0) "+" else ""}${recommendedDelayMs}ms (verify by ear)"
            AutoSyncConfidenceLevel.LOW ->
                "Low background match confidence (${(confidence * 100).toInt()}%). Use Manual Sync or try another source."
        }

        return SyncCorrelationResult(
            detectedOffsetMs = recommendedDelayMs,
            peakCorrelation = bestCorr.coerceAtLeast(0f),
            confidenceScore = confidence,
            confidenceLevel = level,
            isEditionMismatch = false,
            detailMessage = detail
        )
    }

    fun combineTwoAnchorResults(
        res1: SyncCorrelationResult,
        anchor1Ms: Long,
        res2: SyncCorrelationResult,
        anchor2Ms: Long,
        durationMismatch: Boolean
    ): SyncCorrelationResult {
        val diffBetweenAnchors = res2.detectedOffsetMs - res1.detectedOffsetMs
        val spanMs = (anchor2Ms - anchor1Ms).coerceAtLeast(1L)

        // Anchors agree within 140ms -> reliable constant offset!
        if (abs(diffBetweenAnchors) <= 140L &&
            res1.confidenceScore >= 0.30f &&
            res2.confidenceScore >= 0.30f
        ) {
            val avgOffset = ((res1.detectedOffsetMs + res2.detectedOffsetMs) / 2.0).roundToLong()
            val avgConf = ((res1.confidenceScore + res2.confidenceScore) / 2f).coerceIn(0f, 1f)
            return SyncCorrelationResult(
                detectedOffsetMs = avgOffset,
                peakCorrelation = maxOf(res1.peakCorrelation, res2.peakCorrelation),
                confidenceScore = avgConf,
                confidenceLevel = if (avgConf >= 0.45f) AutoSyncConfidenceLevel.HIGH else AutoSyncConfidenceLevel.MEDIUM,
                isEditionMismatch = false,
                detailMessage = "Multi-anchor lock (${(avgConf * 100).toInt()}% confidence) · Offset ${if (avgOffset > 0) "+" else ""}${avgOffset}ms"
            )
        }

        // Steady drift compatible with PAL 25fps <-> 23.976fps speedup (~4.27% ratio)
        val driftRatio = 1.0f + (diffBetweenAnchors.toFloat() / spanMs.toFloat())
        if (abs(diffBetweenAnchors) in 141L..15_000L && driftRatio in 0.94f..1.06f &&
            res1.confidenceLevel != AutoSyncConfidenceLevel.LOW &&
            res2.confidenceLevel != AutoSyncConfidenceLevel.LOW
        ) {
            return SyncCorrelationResult(
                detectedOffsetMs = res1.detectedOffsetMs,
                peakCorrelation = maxOf(res1.peakCorrelation, res2.peakCorrelation),
                confidenceScore = (res1.confidenceScore + res2.confidenceScore) * 0.45f,
                confidenceLevel = AutoSyncConfidenceLevel.MEDIUM,
                isEditionMismatch = true,
                suspectedSpeedRatio = driftRatio,
                detailMessage = "Progressive frame-rate drift detected (~${String.format("%.3f", driftRatio)}x). Another source matching video cut is recommended."
            )
        }

        // Large disagreement across anchors -> likely a different movie edition/cut
        return SyncCorrelationResult(
            detectedOffsetMs = if (res1.confidenceScore >= res2.confidenceScore) res1.detectedOffsetMs else res2.detectedOffsetMs,
            peakCorrelation = maxOf(res1.peakCorrelation, res2.peakCorrelation),
            confidenceScore = minOf(res1.confidenceScore, 0.25f),
            confidenceLevel = AutoSyncConfidenceLevel.LOW,
            isEditionMismatch = true || durationMismatch,
            detailMessage = "Different movie edition or scene cut detected across anchors. Avoid auto-sync; select matching release or sync manually."
        )
    }

    private fun computeNormalizedOnsetFlux(rms: FloatArray): FloatArray {
        val onset = FloatArray(rms.size)
        for (i in 1 until rms.size) {
            val delta = (rms[i] - rms[i - 1]).coerceAtLeast(0f)
            // Combine absolute energy & sudden onset so music swells + SFX stand out across dubs
            onset[i] = (rms[i] * 0.35f) + (delta * 0.65f)
        }
        return onset
    }

    private fun extractAudioOnsetEnvelope(
        context: Context,
        pathOrUrl: String,
        headers: Map<String, String>,
        startUs: Long,
        windowUs: Long
    ): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            if (pathOrUrl.startsWith("content://", ignoreCase = true) ||
                pathOrUrl.startsWith("file://", ignoreCase = true)
            ) {
                extractor.setDataSource(context, Uri.parse(pathOrUrl), headers)
            } else if (pathOrUrl.startsWith("http://", ignoreCase = true) ||
                pathOrUrl.startsWith("https://", ignoreCase = true)
            ) {
                extractor.setDataSource(pathOrUrl, headers)
            } else {
                extractor.setDataSource(pathOrUrl)
            }

            var audioTrackIndex = -1
            var selectedFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    selectedFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || selectedFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val mime = selectedFormat.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(selectedFormat, null, null, 0)
            codec.start()

            var channels = selectedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var sampleRate = selectedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)

            val binEnergies = ArrayList<Float>(1200)
            var currentBinSq = 0.0
            var currentBinCount = 0
            var samplesPerBin = ((sampleRate * HOP_MS) / 1000).coerceAtLeast(1)
            val endTargetUs = startUs + windowUs

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var iterations = 0

            while (!outputDone && iterations < 4000) {
                iterations++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)
                        if (buf != null) {
                            val readSize = extractor.readSampleData(buf, 0)
                            val samplePts = extractor.sampleTime
                            if (readSize < 0 || (endTargetUs > startUs && samplePts > endTargetUs)) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, readSize, samplePts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                        samplesPerBin = ((sampleRate * HOP_MS) / 1000).coerceAtLeast(1)
                    }
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        val shortCount = info.size / 2
                        val frameCount = shortCount / channels
                        for (f in 0 until frameCount) {
                            var mono = 0.0
                            for (c in 0 until channels) {
                                val s = outBuf.short.toDouble() / 32768.0
                                mono += s
                            }
                            mono /= channels.toDouble()
                            currentBinSq += mono * mono
                            currentBinCount++
                            if (currentBinCount >= samplesPerBin) {
                                binEnergies.add(sqrt(currentBinSq / currentBinCount).toFloat())
                                currentBinSq = 0.0
                                currentBinCount = 0
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            if (binEnergies.isEmpty()) null else binEnergies.toFloatArray()
        } catch (t: Throwable) {
            NoirLogger.w(NoirLogger.TAG_AUDIO_SYNC, "Envelope analysis skipped (${t.javaClass.simpleName})")
            null
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
