package com.company.noir.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class MkaTrackDescriptor(
    val mimeType: String,
    val sampleRate: Int,
    val channelCount: Int,
    val bitrateBps: Int = 0,
    val languageCode: String? = null,
    val bitsPerSample: Int = 16,
    val codecPrivate: ByteArray = ByteArray(0),
    val durationMsHint: Long = 0L
) {
    companion object {
        fun fromFormat(format: Format, durationUsHint: Long = 0L): MkaTrackDescriptor {
            val priv = when {
                format.initializationData.isEmpty() -> ByteArray(0)
                format.sampleMimeType == MimeTypes.AUDIO_VORBIS && format.initializationData.size >= 3 -> {
                    buildVorbisXiphCodecPrivate(
                        format.initializationData[0],
                        format.initializationData[1],
                        format.initializationData[2]
                    )
                }
                else -> format.initializationData.first()
            }
            val bits = when (format.pcmEncoding) {
                C.ENCODING_PCM_8BIT -> 8
                C.ENCODING_PCM_24BIT -> 24
                C.ENCODING_PCM_32BIT -> 32
                else -> 16
            }
            return MkaTrackDescriptor(
                mimeType = format.sampleMimeType ?: MimeTypes.AUDIO_AAC,
                sampleRate = format.sampleRate.takeIf { it > 0 } ?: 48_000,
                channelCount = format.channelCount.takeIf { it > 0 } ?: 2,
                bitrateBps = format.bitrate.takeIf { it > 0 } ?: 0,
                languageCode = format.language,
                bitsPerSample = bits,
                codecPrivate = priv,
                durationMsHint = (durationUsHint / 1_000L).coerceAtLeast(0L)
            )
        }

        private fun buildVorbisXiphCodecPrivate(
            header0: ByteArray,
            header1: ByteArray,
            header2: ByteArray
        ): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(2) // 3 packets -> 2 sizes encoded
            writeXiphLaceSize(out, header0.size)
            writeXiphLaceSize(out, header1.size)
            out.write(header0)
            out.write(header1)
            out.write(header2)
            return out.toByteArray()
        }

        private fun writeXiphLaceSize(out: ByteArrayOutputStream, size: Int) {
            var remaining = size
            while (remaining >= 255) {
                out.write(255)
                remaining -= 255
            }
            out.write(remaining)
        }
    }
}

/**
 * Pure-Kotlin Matroska Audio (`.mka`) EBML stream-copy muxer.
 *
 * Preserves original encoded audio frames (EAC3, AC3, AAC, Opus, FLAC, MP3, Vorbis, DTS, PCM)
 * with exact millisecond timestamps (`TimecodeScale = 1_000_000` ns) without re-encoding or
 * keeping secondary video tracks. Writes unknown-size Cluster streaming initially and patches
 * final Duration, Segment size, and Seek Cues cleanly on [finish].
 */
class MkaStreamMuxer(
    private val outputFile: File,
    private val descriptor: MkaTrackDescriptor
) : Closeable {

    private data class CuePointRecord(
        val timeMs: Long,
        val clusterRelOffset: Long
    )

    private var raf: RandomAccessFile? = null
    private var segmentPayloadStartOffset: Long = 0L
    private var segmentSizeFieldOffset: Long = 0L
    private var durationFloatValueOffset: Long = 0L

    private var openClusterHeaderOffset: Long = -1L
    private var openClusterSizeOffset: Long = -1L
    private var openClusterTimestampMs: Long = -1L
    private var firstSamplePtsMs: Long = -1L
    private var lastSamplePtsMs: Long = 0L
    private var packetCount: Long = 0L
    private var finalized: Boolean = false

    @Volatile
    var safeReadableBytes: Long = 0L
        private set

    private val cues = mutableListOf<CuePointRecord>()
    private val resolvedCodecPrivate: ByteArray by lazy { resolveInitialCodecPrivate() }
    private var adtsConfigPatchedFromFrame: Boolean = false

    val sampleCount: Long
        get() = packetCount

    val writtenDurationMs: Long
        get() = if (firstSamplePtsMs >= 0L) (lastSamplePtsMs - firstSamplePtsMs).coerceAtLeast(0L) else 0L

    fun start() {
        outputFile.parentFile?.mkdirs()
        val file = RandomAccessFile(outputFile, "rw").apply { setLength(0L) }
        raf = file

        // 1. EBML Header
        val ebmlHeader = buildEbmlHeaderBytes()
        writeElement(file, ID_EBML_HEADER, ebmlHeader)

        // 2. Segment (8-byte unknown size placeholder patched on finish)
        writeId(file, ID_SEGMENT)
        segmentSizeFieldOffset = file.filePointer
        file.write(UNKNOWN_SIZE_8)
        segmentPayloadStartOffset = file.filePointer

        // 3. Segment Info (TimestampScale=1ms, MuxingApp, Duration float64 slot)
        val infoBytes = buildInfoBytes(descriptor.durationMsHint.toDouble().coerceAtLeast(0.0))
        writeElement(file, ID_INFO, infoBytes)

        // Track duration value offset inside Segment Info (always last 8 bytes of Info)
        durationFloatValueOffset = file.filePointer - 8L

        // 4. Tracks (Single Audio Track)
        val tracksBytes = buildTracksBytes(descriptor, resolvedCodecPrivate)
        writeElement(file, ID_TRACKS, tracksBytes)
        safeReadableBytes = file.filePointer
    }

    @Synchronized
    fun writeSample(
        data: ByteArray,
        offset: Int,
        length: Int,
        presentationTimeUs: Long,
        isKeyFrame: Boolean = true
    ) {
        val file = raf ?: error("MkaStreamMuxer not started")
        if (length <= 0 || finalized) return

        var payloadOffset = offset
        var payloadLength = length

        // Strip 7-byte ADTS sync header if feeding ADTS AAC packets into A_AAC Matroska track.
        if (isAacMime(descriptor.mimeType)) {
            if (isAdtsFrame(data, offset, length)) {
                if (!adtsConfigPatchedFromFrame && resolvedCodecPrivate.isEmpty() && descriptor.codecPrivate.isEmpty()) {
                    // Best-effort ADTS header parse occurs before start if available; ADTS strip prevents decode errors.
                    adtsConfigPatchedFromFrame = true
                }
                val headerSize = if ((data[offset + 1].toInt() and 0x01) == 0) 9 else 7
                if (length > headerSize) {
                    payloadOffset += headerSize
                    payloadLength -= headerSize
                }
            }
        }

        val ptsMs = (presentationTimeUs / 1_000L).coerceAtLeast(0L)
        if (firstSamplePtsMs < 0L) firstSamplePtsMs = ptsMs
        if (ptsMs > lastSamplePtsMs) lastSamplePtsMs = ptsMs

        val needNewCluster = openClusterHeaderOffset < 0L ||
            (ptsMs - openClusterTimestampMs) > MAX_CLUSTER_DURATION_MS ||
            (ptsMs - openClusterTimestampMs) < -30_000L

        if (needNewCluster) {
            closeCurrentCluster(file)
            openNewCluster(file, ptsMs)
        }

        val relTs = (ptsMs - openClusterTimestampMs).coerceIn(-32_768L, 32_767L).toInt()
        val blockSize = 4 + payloadLength
        writeId(file, ID_SIMPLE_BLOCK)
        writeVintSize(file, blockSize)
        file.writeByte(0x81) // Track #1 VINT (0x80 | 1)
        file.writeByte((relTs ushr 8) and 0xFF)
        file.writeByte(relTs and 0xFF)
        file.writeByte(if (isKeyFrame) 0x80 else 0x00)
        file.write(data, payloadOffset, payloadLength)
        packetCount++
    }

    @Synchronized
    fun flushToDisk() {
        raf?.fd?.sync()
    }

    @Synchronized
    fun finish() {
        val file = raf ?: return
        if (finalized) return
        finalized = true

        closeCurrentCluster(file)

        // Append Cues for instant Matroska seeking across 2-hour movies
        if (cues.isNotEmpty()) {
            val cuesBytes = buildCuesBytes(cues)
            writeElement(file, ID_CUES, cuesBytes)
        }

        val totalEndPos = file.filePointer
        val segmentPayloadSize = (totalEndPos - segmentPayloadStartOffset).coerceAtLeast(0L)
        val totalDurationMs = maxOf(
            descriptor.durationMsHint,
            if (lastSamplePtsMs > 0L) lastSamplePtsMs else 0L
        )

        // Patch exact 8-byte VINT segment size & Duration Float64
        file.seek(segmentSizeFieldOffset)
        file.write(encodeFixed8ByteSize(segmentPayloadSize))

        file.seek(durationFloatValueOffset)
        val durBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(totalDurationMs.toDouble()).array()
        file.write(durBuf)

        file.seek(totalEndPos)
        file.fd.sync()
        safeReadableBytes = totalEndPos
    }

    override fun close() {
        runCatching { finish() }
        runCatching { raf?.close() }
        raf = null
    }

    private fun openNewCluster(file: RandomAccessFile, clusterPtsMs: Long) {
        openClusterHeaderOffset = file.filePointer
        val relSegmentOffset = (openClusterHeaderOffset - segmentPayloadStartOffset).coerceAtLeast(0L)
        cues.add(CuePointRecord(clusterPtsMs, relSegmentOffset))

        writeId(file, ID_CLUSTER)
        openClusterSizeOffset = file.filePointer
        file.write(UNKNOWN_SIZE_8)
        openClusterTimestampMs = clusterPtsMs

        writeUintElement(file, ID_TIMESTAMP, clusterPtsMs)
    }

    private fun closeCurrentCluster(file: RandomAccessFile) {
        if (openClusterHeaderOffset < 0L || openClusterSizeOffset < 0L) return
        val endPos = file.filePointer
        val clusterPayloadSize = (endPos - (openClusterSizeOffset + 8L)).coerceAtLeast(0L)
        file.seek(openClusterSizeOffset)
        file.write(encodeFixed8ByteSize(clusterPayloadSize))
        file.seek(endPos)
        safeReadableBytes = endPos
        openClusterHeaderOffset = -1L
        openClusterSizeOffset = -1L
    }

    private fun resolveInitialCodecPrivate(): ByteArray {
        if (descriptor.codecPrivate.isNotEmpty()) return descriptor.codecPrivate
        if (isAacMime(descriptor.mimeType)) {
            return buildAacAudioSpecificConfig(descriptor.sampleRate, descriptor.channelCount)
        }
        return ByteArray(0)
    }

    private fun buildEbmlHeaderBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        writeUintElement(out, 0x4286, 1L) // EBMLVersion
        writeUintElement(out, 0x42F7, 1L) // EBMLReadVersion
        writeUintElement(out, 0x42F2, 4L) // EBMLMaxIDLength
        writeUintElement(out, 0x42F3, 8L) // EBMLMaxSizeLength
        writeStringElement(out, 0x4282, "matroska")
        writeUintElement(out, 0x4287, 4L) // DocTypeVersion
        writeUintElement(out, 0x4285, 2L) // DocTypeReadVersion
        return out.toByteArray()
    }

    private fun buildInfoBytes(initialDurationMs: Double): ByteArray {
        val out = ByteArrayOutputStream()
        writeUintElement(out, 0x2AD7B1, 1_000_000L) // TimestampScale = 1ms
        writeStringElement(out, 0x4D80, "NOIR-AudioExtract")
        writeStringElement(out, 0x5741, "NOIR-MkaMuxer")
        writeId(out, 0x4489) // Duration (Float64)
        writeVintSize(out, 8)
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(initialDurationMs).array())
        return out.toByteArray()
    }

    private fun buildTracksBytes(desc: MkaTrackDescriptor, codecPriv: ByteArray): ByteArray {
        val audioSettings = ByteArrayOutputStream().apply {
            writeFloat64Element(this, 0xB5, desc.sampleRate.toDouble()) // SamplingFrequency
            writeUintElement(this, 0x9F, desc.channelCount.toLong())    // Channels
            if (desc.bitsPerSample > 0) {
                writeUintElement(this, 0x6264, desc.bitsPerSample.toLong()) // BitDepth
            }
        }.toByteArray()

        val codecId = mapMimeToMatroskaCodecId(desc.mimeType)
        val langIso6392 = normalizeIso6392(desc.languageCode)

        val trackEntry = ByteArrayOutputStream().apply {
            writeUintElement(this, 0xD7, 1L) // TrackNumber
            writeUintElement(this, 0x73C5, 1L) // TrackUID
            writeUintElement(this, 0x83, 2L) // TrackType = AUDIO (2)
            writeUintElement(this, 0xB9, 1L) // FlagEnabled
            writeUintElement(this, 0x88, 1L) // FlagDefault
            writeStringElement(this, 0x22B59C, langIso6392)
            writeStringElement(this, 0x86, codecId)
            if (codecPriv.isNotEmpty()) {
                writeElement(this, 0x63A2, codecPriv) // CodecPrivate
            }
            writeElement(this, 0xE1, audioSettings) // Audio
        }.toByteArray()

        val tracks = ByteArrayOutputStream()
        writeElement(tracks, ID_TRACK_ENTRY, trackEntry)
        return tracks.toByteArray()
    }

    private fun buildCuesBytes(points: List<CuePointRecord>): ByteArray {
        val out = ByteArrayOutputStream()
        points.forEach { pt ->
            val trackPos = ByteArrayOutputStream().apply {
                writeUintElement(this, 0xF7, 1L) // CueTrack
                writeUintElement(this, 0xF1, pt.clusterRelOffset) // CueClusterPosition
            }.toByteArray()
            val cuePoint = ByteArrayOutputStream().apply {
                writeUintElement(this, 0xB3, pt.timeMs) // CueTime
                writeElement(this, 0xB7, trackPos) // CueTrackPositions
            }.toByteArray()
            writeElement(out, 0xBB, cuePoint)
        }
        return out.toByteArray()
    }

    companion object {
        private const val ID_EBML_HEADER = 0x1A45DFA3
        private const val ID_SEGMENT = 0x18538067
        private const val ID_INFO = 0x1549A966
        private const val ID_TRACKS = 0x1654AE6B
        private const val ID_TRACK_ENTRY = 0xAE
        private const val ID_CLUSTER = 0x1F43B675
        private const val ID_TIMESTAMP = 0xE7
        private const val ID_SIMPLE_BLOCK = 0xA3
        private const val ID_CUES = 0x1C53BB6B
        private const val MAX_CLUSTER_DURATION_MS = 2_000L

        private val UNKNOWN_SIZE_8 = byteArrayOf(
            0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()
        )

        private fun isAacMime(mimeType: String?): Boolean {
            val lower = mimeType?.lowercase(Locale.US) ?: return false
            return lower == MimeTypes.AUDIO_AAC || lower == "audio/aac" || lower.contains("mp4a")
        }

        fun mapMimeToMatroskaCodecId(mimeType: String?): String {
            val lower = mimeType?.lowercase(Locale.US)
            return when {
                isAacMime(lower) -> "A_AAC"
                lower == MimeTypes.AUDIO_AC3 -> "A_AC3"
                lower == MimeTypes.AUDIO_E_AC3 || lower == MimeTypes.AUDIO_E_AC3_JOC -> "A_EAC3"
                lower == MimeTypes.AUDIO_OPUS -> "A_OPUS"
                lower == MimeTypes.AUDIO_VORBIS -> "A_VORBIS"
                lower == MimeTypes.AUDIO_FLAC -> "A_FLAC"
                lower == MimeTypes.AUDIO_MPEG || lower == MimeTypes.AUDIO_MPEG_L1 || lower == MimeTypes.AUDIO_MPEG_L2 -> "A_MPEG/L3"
                lower == MimeTypes.AUDIO_DTS || lower == MimeTypes.AUDIO_DTS_HD || lower == MimeTypes.AUDIO_DTS_EXPRESS -> "A_DTS"
                lower == MimeTypes.AUDIO_TRUEHD -> "A_TRUEHD"
                lower == MimeTypes.AUDIO_RAW -> "A_PCM/INT/LIT"
                else -> "A_AAC"
            }
        }

        fun normalizeIso6392(rawLang: String?): String {
            val clean = rawLang?.trim()?.lowercase(Locale.US)?.substringBefore('-')?.substringBefore('_') ?: return "und"
            return when (clean) {
                "ta", "tam", "tamil" -> "tam"
                "te", "tel", "telugu" -> "tel"
                "ml", "mal", "malayalam" -> "mal"
                "hi", "hin", "hindi" -> "hin"
                "kn", "kan", "kannada" -> "kan"
                "en", "eng", "english" -> "eng"
                "ja", "jpn", "japanese" -> "jpn"
                "ko", "kor", "korean" -> "kor"
                else -> if (clean.length == 3) clean else "und"
            }
        }

        fun buildAacAudioSpecificConfig(sampleRate: Int, channelCount: Int): ByteArray {
            val freqTable = intArrayOf(
                96000, 88200, 64000, 48000, 44100, 32000, 24000,
                22050, 16000, 12000, 11025, 8000, 7350
            )
            val freqIdx = freqTable.indexOfFirst { it == sampleRate }.takeIf { it >= 0 } ?: 3 // default 48kHz
            val audioObjectType = 2 // AAC-LC
            val chCfg = channelCount.coerceIn(1, 7)
            val byte0 = ((audioObjectType shl 3) or (freqIdx ushr 1)) and 0xFF
            val byte1 = (((freqIdx and 0x01) shl 7) or (chCfg shl 3)) and 0xFF
            return byteArrayOf(byte0.toByte(), byte1.toByte())
        }

        private fun isAdtsFrame(data: ByteArray, offset: Int, length: Int): Boolean {
            if (length < 7) return false
            val b0 = data[offset].toInt() and 0xFF
            val b1 = data[offset + 1].toInt() and 0xF0
            return b0 == 0xFF && b1 == 0xF0
        }

        private fun encodeFixed8ByteSize(size: Long): ByteArray {
            val out = ByteArray(8)
            val masked = size and 0x00FF_FFFF_FFFF_FFFFL
            for (i in 7 downTo 1) {
                out[i] = ((masked ushr ((7 - i) * 8)) and 0xFF).toByte()
            }
            out[0] = (0x01L or ((masked ushr 56) and 0x00L)).toByte()
            return out
        }

        private fun writeId(out: ByteArrayOutputStream, id: Int) {
            when {
                id ushr 24 != 0 -> {
                    out.write((id ushr 24) and 0xFF)
                    out.write((id ushr 16) and 0xFF)
                    out.write((id ushr 8) and 0xFF)
                    out.write(id and 0xFF)
                }
                id ushr 16 != 0 -> {
                    out.write((id ushr 16) and 0xFF)
                    out.write((id ushr 8) and 0xFF)
                    out.write(id and 0xFF)
                }
                id ushr 8 != 0 -> {
                    out.write((id ushr 8) and 0xFF)
                    out.write(id and 0xFF)
                }
                else -> out.write(id and 0xFF)
            }
        }

        private fun writeId(file: RandomAccessFile, id: Int) {
            val tmp = ByteArrayOutputStream(4)
            writeId(tmp, id)
            file.write(tmp.toByteArray())
        }

        private fun writeVintSize(out: ByteArrayOutputStream, size: Int) {
            when {
                size < 126 -> out.write(0x80 or size)
                size < 16_382 -> {
                    val v = 0x4000 or size
                    out.write((v ushr 8) and 0xFF)
                    out.write(v and 0xFF)
                }
                size < 2_097_150 -> {
                    val v = 0x200000 or size
                    out.write((v ushr 16) and 0xFF)
                    out.write((v ushr 8) and 0xFF)
                    out.write(v and 0xFF)
                }
                else -> {
                    out.write(encodeFixed8ByteSize(size.toLong()))
                }
            }
        }

        private fun writeVintSize(file: RandomAccessFile, size: Int) {
            val tmp = ByteArrayOutputStream(8)
            writeVintSize(tmp, size)
            file.write(tmp.toByteArray())
        }

        private fun writeElement(out: ByteArrayOutputStream, id: Int, payload: ByteArray) {
            writeId(out, id)
            writeVintSize(out, payload.size)
            out.write(payload)
        }

        private fun writeElement(file: RandomAccessFile, id: Int, payload: ByteArray) {
            writeId(file, id)
            writeVintSize(file, payload.size)
            file.write(payload)
        }

        private fun writeUintElement(out: ByteArrayOutputStream, id: Int, value: Long) {
            val bytes = encodeMinimalUint(value)
            writeElement(out, id, bytes)
        }

        private fun writeUintElement(file: RandomAccessFile, id: Int, value: Long) {
            writeElement(file, id, encodeMinimalUint(value))
        }

        private fun encodeMinimalUint(value: Long): ByteArray {
            if (value == 0L) return byteArrayOf(0)
            var v = value
            val tmp = ByteArrayOutputStream(8)
            val list = ArrayList<Int>(8)
            while (v > 0L) {
                list.add((v and 0xFFL).toInt())
                v = v ushr 8
            }
            for (i in list.lastIndex downTo 0) tmp.write(list[i])
            return tmp.toByteArray()
        }

        private fun writeStringElement(out: ByteArrayOutputStream, id: Int, text: String) {
            writeElement(out, id, text.toByteArray(StandardCharsets.US_ASCII))
        }

        private fun writeFloat64Element(out: ByteArrayOutputStream, id: Int, value: Double) {
            val bytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value).array()
            writeElement(out, id, bytes)
        }
    }
}
