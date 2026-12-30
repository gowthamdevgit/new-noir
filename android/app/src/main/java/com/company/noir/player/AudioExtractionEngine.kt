package com.company.noir.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import com.company.noir.core.DetectedAudioTrackInfo
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.NoirLogger
import com.company.noir.data.model.SmartAudioMergeMode
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.util.Locale

enum class AudioPrepPhase {
    IDLE,
    CONNECTING,
    DETECTING_TRACKS,
    EXTRACTING,
    TRANSCODING_COMPAT,
    PREPARING_BUFFER,
    ANALYSING_SYNC,
    APPLYING_TIMESTAMP_CORRECTION,
    READY,
    FAILED,
    CANCELLED
}

data class ExternalAudioPrepState(
    val phase: AudioPrepPhase = AudioPrepPhase.IDLE,
    val stepMessage: String = "",
    val mode: SmartAudioMergeMode = SmartAudioMergeMode.AUTOMATIC,
    val resolvedEffectiveMode: SmartAudioMergeMode = SmartAudioMergeMode.AUTOMATIC,
    val targetLanguage: String = "Tamil",
    val discoveredTracks: List<DetectedAudioTrackInfo> = emptyList(),
    val selectedTrack: DetectedAudioTrackInfo? = null,
    val audioCodec: String? = null,
    val audioBitrateKbps: Int? = null,
    val audioChannels: String? = null,
    val downloadedBytes: Long = 0L,
    val totalBytesKnown: Long? = null,
    val estimatedContainerDownloadBytes: Long? = null,
    val interleaveBandwidthWarning: String? = null,
    val cachedDurationMs: Long = 0L,
    val sourceDurationMs: Long = 0L,
    val networkBytesPerSec: Long = 0L,
    val progressFraction: Float = 0f,
    val detectedOffsetMs: Long? = null,
    val syncConfidence: Float? = null,
    val syncDetail: String? = null,
    val isReadyToPlay: Boolean = false,
    val isCompleteOnDisk: Boolean = false,
    val isConversionApplied: Boolean = false,
    val playableUri: String? = null,
    val playableHeaders: Map<String, String> = emptyMap(),
    val cacheId: String? = null,
    val windowBaseOffsetMs: Long = 0L,
    val isProgressiveLiveStream: Boolean = false,
    val progressiveDataSourceFactory: DataSource.Factory? = null,
    val errorMessage: String? = null,
    val suggestedFallbacks: List<String> = emptyList(),
    val jobId: String = "",
    val samplesProcessed: Long = 0L,
    val writtenBytes: Long = 0L,
    val retryCount: Int = 0,
    val lastProgressEpochMs: Long = 0L,
    val isLanguageConfirmed: Boolean = false,
    val isOutputGrowing: Boolean = false,
    val activityLog: List<String> = emptyList()
)

data class InspectedAudioContainer(
    val tracks: List<DiscoveredTrackInternal>,
    val totalBytes: Long?,
    val durationUs: Long,
    val isSeekable: Boolean,
    val isHlsOrDash: Boolean,
    val isPureAudioContainer: Boolean,
    val errorMessage: String? = null
)

data class DiscoveredTrackInternal(
    val trackId: Int,
    val format: Format,
    val info: DetectedAudioTrackInfo
)

@UnstableApi
class ProgressiveMkaHandle(
    val file: File,
    val muxer: MkaStreamMuxer
) {
    @Volatile
    var isCompleted: Boolean = false

    @Volatile
    var isFailed: Boolean = false

    @Volatile
    var failureReason: String? = null
}

/**
 * Custom Media3 [DataSource] reading safely from an actively growing Matroska `.mka` file.
 * Reads up to [MkaStreamMuxer.safeReadableBytes] (which advances at finalized Cluster boundaries)
 * so ExoPlayer never sees partial EBML headers, never loops cached audio samples, and cleanly
 * awaits upstream extraction if playback reaches the write frontier.
 */
@OptIn(UnstableApi::class)
class ProgressiveMkaDataSource(
    private val handle: ProgressiveMkaHandle
) : BaseDataSource(/* isNetwork = */ false) {

    private var raf: RandomAccessFile? = null
    private var currentPos: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val file = handle.file
        if (!file.exists()) {
            throw IOException("Progressive audio cache file missing")
        }
        val r = RandomAccessFile(file, "r")
        raf = r
        val fileLen = file.length()
        currentPos = dataSpec.position.coerceAtLeast(0L)
        if (handle.isCompleted && currentPos > fileLen) {
            currentPos = fileLen
        }
        r.seek(currentPos)
        opened = true
        transferStarted(dataSpec)
        return if (handle.isCompleted && fileLen > 0L) {
            val remaining = (fileLen - currentPos).coerceAtLeast(0L)
            remaining
        } else {
            C.LENGTH_UNSET.toLong()
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val r = raf ?: return C.RESULT_END_OF_INPUT

        val waitDeadlineMs = System.currentTimeMillis() + 8_000L
        while (true) {
            if (handle.isFailed) {
                android.util.Log.e("NOIR_AUDIO_DATASOURCE", "Progressive read failed at pos=$currentPos: ${handle.failureReason}")
                throw IOException(handle.failureReason ?: "External audio extraction interrupted")
            }
            val safeEnd = handle.muxer.safeReadableBytes
            val avail = safeEnd - currentPos
            if (avail > 0L) {
                r.seek(currentPos)
                val toRead = minOf(length.toLong(), avail).toInt()
                val read = r.read(buffer, offset, toRead)
                if (read > 0) {
                    currentPos += read
                    bytesTransferred(read)
                    return read
                }
            }
            if (handle.isCompleted && currentPos >= handle.muxer.safeReadableBytes) {
                android.util.Log.d("NOIR_AUDIO_DATASOURCE", "Progressive EOF reached cleanly at pos=$currentPos safeEnd=$safeEnd")
                return C.RESULT_END_OF_INPUT
            }
            if (System.currentTimeMillis() > waitDeadlineMs) {
                android.util.Log.w("NOIR_AUDIO_DATASOURCE", "Progressive read timed out at pos=$currentPos safeEnd=$safeEnd completed=${handle.isCompleted}")
                throw IOException("Timed out waiting for external audio buffer at byte $currentPos")
            }
            try {
                Thread.sleep(20L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Cancelled reading progressive audio buffer")
            }
        }
    }

    override fun getUri(): Uri? = Uri.fromFile(handle.file)

    override fun close() {
        runCatching { raf?.close() }
        raf = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(private val handle: ProgressiveMkaHandle) : DataSource.Factory {
        override fun createDataSource(): DataSource = ProgressiveMkaDataSource(handle)
    }
}

/**
 * Extracts, inspects, converts (when needed), and prepares external audio sources using
 * Media3 Extractors, [MkaStreamMuxer], Android MediaCodec, and [AudioCacheManager].
 */
@OptIn(UnstableApi::class)
class AudioExtractionEngine(
    private val context: Context,
    val cacheManager: AudioCacheManager,
    private val externalTorrentUrlResolver: (suspend (StreamSource) -> String?)? = null
) {
    private val _prepState = MutableStateFlow(ExternalAudioPrepState())
    val prepState: StateFlow<ExternalAudioPrepState> = _prepState.asStateFlow()

    @Volatile
    private var cancelRequested: Boolean = false

    fun resetState(
        mode: SmartAudioMergeMode = SmartAudioMergeMode.AUTOMATIC,
        targetLanguage: String = "Tamil"
    ) {
        cancelRequested = false
        _prepState.value = ExternalAudioPrepState(
            phase = AudioPrepPhase.IDLE,
            mode = mode,
            targetLanguage = targetLanguage
        )
    }

    fun cancelActiveExtraction(reason: String = "USER_CANCELLED") {
        cancelRequested = true
        _prepState.update {
            if (it.phase != AudioPrepPhase.IDLE && it.phase != AudioPrepPhase.READY) {
                val ts = java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(java.util.Date())
                it.copy(
                    phase = AudioPrepPhase.CANCELLED,
                    stepMessage = "Audio preparation cancelled ($reason).",
                    isReadyToPlay = false,
                    activityLog = (it.activityLog + "$ts  Cancelled ($reason)").takeLast(30)
                )
            } else it
        }
        android.util.Log.i("NOIR_AUDIO_CANCEL", "Cancelled active audio extraction reason=$reason job=${_prepState.value.jobId}")
    }

    private fun appendLogEvent(existing: List<String>, message: String): List<String> {
        val ts = java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(java.util.Date())
        return (existing + "$ts  $message").takeLast(30)
    }

    suspend fun inspectSourceTracks(
        stream: StreamSource
    ): InspectedAudioContainer = withContext(Dispatchers.IO) {
        val url = stream.url?.trim().orEmpty()
        if (url.isBlank()) {
            return@withContext InspectedAudioContainer(
                tracks = emptyList(),
                totalBytes = null,
                durationUs = 0L,
                isSeekable = false,
                isHlsOrDash = false,
                isPureAudioContainer = false,
                errorMessage = "External audio URL is missing."
            )
        }
        if (url.startsWith("magnet:", ignoreCase = true)) {
            return@withContext InspectedAudioContainer(
                tracks = emptyList(),
                totalBytes = null,
                durationUs = 0L,
                isSeekable = false,
                isHlsOrDash = false,
                isPureAudioContainer = false,
                errorMessage = "Magnet P2P stream must resolve to an HTTP/cached torrent stream before audio extraction."
            )
        }

        val lowerUrl = url.substringBefore('?').lowercase(Locale.US)
        val isHls = stream.format == StreamFormat.HLS || lowerUrl.endsWith(".m3u8")
        val isDash = stream.format == StreamFormat.DASH || lowerUrl.endsWith(".mpd")
        val pureAudioExts = listOf(".m4a", ".aac", ".ac3", ".eac3", ".mp3", ".opus", ".flac", ".wav", ".mka", ".ogg")
        val isPureAudioExt = pureAudioExts.any { lowerUrl.endsWith(it) }

        if (isHls || isDash) {
            val lang = if (stream.hasTamilAudio) "Tamil"
            else stream.languages.firstOrNull()?.let { ExternalAudioMatcher.languageDisplayName(it) } ?: "Audio"
            val synthTrack = DetectedAudioTrackInfo(
                id = "adaptive_0",
                label = "$lang (${if (isHls) "HLS" else "DASH"} Audio)",
                languageCode = if (stream.hasTamilAudio) "ta" else stream.languages.firstOrNull(),
                languageName = lang,
                codec = stream.audioCodec ?: if (isHls) "HLS Audio" else "DASH Audio",
                channels = stream.audioChannels,
                isTamil = stream.hasTamilAudio,
                isExternalStream = true,
                isSupported = true,
                sourceStreamId = stream.id
            )
            return@withContext InspectedAudioContainer(
                tracks = listOf(
                    DiscoveredTrackInternal(
                        trackId = 0,
                        format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).setLanguage(synthTrack.languageCode).build(),
                        info = synthTrack
                    )
                ),
                totalBytes = stream.sizeBytes,
                durationUs = 0L,
                isSeekable = true,
                isHlsOrDash = true,
                isPureAudioContainer = false
            )
        }

        val safeHeaders = stream.headers.toMutableMap().apply {
            putIfAbsent("Connection", "close")
            putIfAbsent("Accept-Encoding", "identity")
        }
        val dataSourceFactory = NoirMediaSourceFactory.createDataSourceFactory(context, safeHeaders)
        val dataSource = dataSourceFactory.createDataSource()

        try {
            val openSpec = DataSpec.Builder().setUri(Uri.parse(url)).build()
            val openedLen = dataSource.open(openSpec)
            val totalLen = if (openedLen != C.LENGTH_UNSET.toLong() && openedLen > 0L) openedLen else stream.sizeBytes

            val extractors = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .createExtractors(Uri.parse(url), emptyMap())

            var input: ExtractorInput = DefaultExtractorInput(
                dataSource,
                0L,
                totalLen ?: C.LENGTH_UNSET.toLong()
            )
            val matchedExtractor = extractors.firstOrNull { ext ->
                val ok = runCatching { ext.sniff(input) }.getOrDefault(false)
                input.resetPeekPosition()
                ok
            }

            if (matchedExtractor == null) {
                return@withContext InspectedAudioContainer(
                    tracks = emptyList(),
                    totalBytes = totalLen,
                    durationUs = 0L,
                    isSeekable = false,
                    isHlsOrDash = false,
                    isPureAudioContainer = isPureAudioExt,
                    errorMessage = "Unsupported container or non-media HTTP response."
                )
            }

            val discoveredFormats = LinkedHashMap<Int, Format>()
            var tracksEnded = false
            var discoveredSeekMap: SeekMap? = null
            var headerHasVideo = false

            matchedExtractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput {
                    if (type == C.TRACK_TYPE_VIDEO) headerHasVideo = true
                    return if (type == C.TRACK_TYPE_AUDIO) {
                        object : TrackOutput {
                            override fun format(format: Format) {
                                discoveredFormats[id] = format
                            }
                            override fun sampleData(dataReader: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
                                val skip = minOf(length, 8192)
                                val tmp = ByteArray(skip)
                                return dataReader.read(tmp, 0, skip)
                            }
                            override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                                data.skipBytes(length)
                            }
                            override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {}
                        }
                    } else {
                        DiscardingTrackOutput()
                    }
                }

                override fun endTracks() {
                    tracksEnded = true
                }

                override fun seekMap(seekMap: SeekMap) {
                    discoveredSeekMap = seekMap
                }
            })

            val posHolder = PositionHolder()
            var headerSteps = 0
            // Parse only enough to discover tracks + SeekMap (handles MP4 moov at EOF via RESULT_SEEK)
            while ((!tracksEnded || discoveredSeekMap == null || discoveredFormats.isEmpty()) && headerSteps < 1500) {
                currentCoroutineContext().ensureActive()
                if (cancelRequested) throw CancellationException("Cancelled track inspection")
                headerSteps++
                val res = matchedExtractor.read(input, posHolder)
                if (res == Extractor.RESULT_SEEK) {
                    val seekPos = posHolder.position.coerceAtLeast(0L)
                    dataSource.close()
                    val len2 = dataSource.open(DataSpec.Builder().setUri(Uri.parse(url)).setPosition(seekPos).build())
                    val total2 = totalLen ?: if (len2 != C.LENGTH_UNSET.toLong()) seekPos + len2 else C.LENGTH_UNSET.toLong()
                    input = DefaultExtractorInput(dataSource, seekPos, total2)
                } else if (res == Extractor.RESULT_END_OF_INPUT) {
                    break
                }
            }
            matchedExtractor.release()

            val mapped = discoveredFormats.entries.mapIndexed { idx, (trackId, fmt) ->
                val isTa = ExternalAudioMatcher.isTamilMetadata(fmt.language, fmt.label) ||
                    (discoveredFormats.size == 1 && stream.hasTamilAudio)
                val langName = when {
                    isTa -> "Tamil"
                    !fmt.language.isNullOrBlank() -> ExternalAudioMatcher.languageDisplayName(fmt.language)
                    !fmt.label.isNullOrBlank() -> ExternalAudioMatcher.languageDisplayName(fmt.label)
                    else -> "Track ${idx + 1}"
                }
                val supported = NoirMediaSourceFactory.isAudioMimeSupportedByDevice(fmt.sampleMimeType)
                val codec = ExternalAudioMatcher.normalizeMimeCodecLabel(fmt.sampleMimeType)
                val badge = ExternalAudioMatcher.buildCompactFormatBadge(fmt.sampleMimeType, fmt.codecs, fmt.channelCount)
                val ch = when (fmt.channelCount) {
                    1 -> "1.0"; 2 -> "2.0"; 6 -> "5.1"; 8 -> "7.1"
                    else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else null
                }
                val kbps = if (fmt.bitrate > 0) fmt.bitrate / 1000 else null
                val info = DetectedAudioTrackInfo(
                    id = "ext_trk_$trackId",
                    label = listOfNotNull(langName, badge ?: codec, kbps?.let { "${it} kbps" }).joinToString(" · "),
                    languageCode = fmt.language ?: if (isTa) "ta" else null,
                    languageName = langName,
                    codec = codec,
                    channels = ch,
                    bitrateKbps = kbps,
                    isTamil = isTa,
                    isExternalStream = true,
                    isSupported = supported,
                    shortFormatBadge = badge,
                    sourceStreamId = stream.id
                )
                DiscoveredTrackInternal(trackId, fmt, info)
            }

            NoirLogger.i(
                NoirLogger.TAG_AUDIO_EXTRACT,
                "Inspected ${mapped.size} audio track(s) dur=${(discoveredSeekMap?.durationUs ?: 0L) / 1000L}ms size=${totalLen ?: -1}",
                url
            )

            InspectedAudioContainer(
                tracks = mapped,
                totalBytes = totalLen,
                durationUs = discoveredSeekMap?.durationUs?.takeIf { it != C.TIME_UNSET } ?: 0L,
                isSeekable = discoveredSeekMap?.isSeekable ?: false,
                isHlsOrDash = false,
                isPureAudioContainer = isPureAudioExt || !headerHasVideo
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            NoirLogger.w(NoirLogger.TAG_AUDIO_EXTRACT, "Track inspection error: ${e.javaClass.simpleName}", url)
            val errMsg = when {
                e.message?.contains("401", true) == true || e.message?.contains("403", true) == true ->
                    "External audio source expired or authorization rejected."
                e.message?.contains("404", true) == true || e.message?.contains("410", true) == true ->
                    "External audio source unavailable (404/410)."
                else -> e.localizedMessage ?: "Failed to connect to external audio source."
            }
            InspectedAudioContainer(
                tracks = emptyList(),
                totalBytes = stream.sizeBytes,
                durationUs = 0L,
                isSeekable = false,
                isHlsOrDash = false,
                isPureAudioContainer = isPureAudioExt,
                errorMessage = errMsg
            )
        } finally {
            runCatching { dataSource.close() }
        }
    }

    /**
     * Prepares external audio according to [requestedMode] (Automatic, Direct Stream,
     * Progressive Extract, Download Only, Local File).
     * Calls [onInitialBufferReady] as soon as the audio is verified ready for playback!
     */
    suspend fun prepareExternalAudio(
        mediaId: String,
        mediaTitle: String,
        primaryVideoUrl: String?,
        primaryVideoHeaders: Map<String, String>,
        primaryDurationMs: Long,
        audioStream: StreamSource,
        requestedMode: SmartAudioMergeMode,
        targetLanguage: String,
        preferredTrackId: String?,
        startPositionMs: Long,
        autoSyncEnabled: Boolean,
        onInitialBufferReady: suspend (ExternalAudioPrepState) -> Unit
    ): ExternalAudioPrepState = withContext(Dispatchers.IO) {
        cancelRequested = false
        val url = audioStream.url?.trim().orEmpty()
        NoirLogger.i(
            NoirLogger.TAG_AUDIO_EXTRACT,
            "Preparing external audio mode=$requestedMode lang=$targetLanguage pos=${startPositionMs}ms",
            url
        )

        _prepState.value = ExternalAudioPrepState(
            phase = AudioPrepPhase.CONNECTING,
            stepMessage = "Connecting to source...",
            mode = requestedMode,
            targetLanguage = targetLanguage
        )

        var resolvedStream = audioStream
        var resolvedUrl = url
        if (audioStream.isTorrent && (url.isBlank() || url.startsWith("magnet:", true) || url.endsWith(".torrent", true))) {
            val torrentResolver = externalTorrentUrlResolver
            if (torrentResolver != null) {
                _prepState.update {
                    it.copy(stepMessage = "Connecting Source 2 torrent via internal P2P engine...")
                }
                val localStreamUrl = runCatching { torrentResolver(audioStream) }.getOrNull()
                if (!localStreamUrl.isNullOrBlank()) {
                    resolvedUrl = localStreamUrl
                    resolvedStream = audioStream.copy(url = localStreamUrl, isDirectPlayable = true)
                }
            }
            if (resolvedUrl.isBlank() || resolvedUrl.startsWith("magnet:", ignoreCase = true) || resolvedUrl.endsWith(".torrent", true)) {
                val fail = ExternalAudioPrepState(
                    phase = AudioPrepPhase.FAILED,
                    mode = requestedMode,
                    targetLanguage = targetLanguage,
                    stepMessage = "Torrent audio unavailable directly.",
                    errorMessage = "Source 2 P2P torrent could not stream audio cleanly (or primary torrent is already active). Choose a cached/direct source or local audio file.",
                    suggestedFallbacks = listOf("Choose Another Audio Source", "Select Local Audio", "Restore Original Audio")
                )
                _prepState.value = fail
                return@withContext fail
            }
        }

        // Phase 1: Inspect tracks & container capabilities
        _prepState.update {
            it.copy(phase = AudioPrepPhase.DETECTING_TRACKS, stepMessage = "Detecting audio tracks...")
        }
        val inspection = inspectSourceTracks(resolvedStream)
        if (inspection.errorMessage != null && inspection.tracks.isEmpty()) {
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                stepMessage = "Connection failed.",
                errorMessage = inspection.errorMessage,
                suggestedFallbacks = listOf("Retry", "Use Direct Audio Streaming", "Choose Another Audio Source", "Restore Original Audio")
            )
            _prepState.value = fail
            return@withContext fail
        }

        val discoveredInfos = inspection.tracks.map { it.info }
        val chosenInternal = selectTargetTrack(inspection.tracks, targetLanguage, preferredTrackId)
        if (chosenInternal == null && !inspection.isHlsOrDash) {
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                discoveredTracks = discoveredInfos,
                stepMessage = "Selected audio track unavailable.",
                errorMessage = "No audio tracks were found inside the external source.",
                suggestedFallbacks = listOf("Choose Another Audio Source", "Select Local Audio", "Restore Original Audio")
            )
            _prepState.value = fail
            return@withContext fail
        }

        val chosenInfo = chosenInternal?.info ?: discoveredInfos.firstOrNull()
        val chosenMime = chosenInternal?.format?.sampleMimeType
        val isSupportedByHardware = chosenInfo?.isSupported ?: true
        val trackCacheKey = chosenInfo?.id ?: targetLanguage
        val sourceDurMs = (inspection.durationUs / 1_000L).coerceAtLeast(0L)

        // Bandwidth notice when demuxing an interleaved large video+audio MP4/MKV
        val interleaveNotice = if (!inspection.isPureAudioContainer && !inspection.isHlsOrDash &&
            (inspection.totalBytes ?: 0L) > 850L * 1024L * 1024L
        ) {
            val mb = (inspection.totalBytes ?: 0L) / (1024 * 1024)
            "Container interleaves video & audio (~${mb} MB HTTP transfer across full extraction)."
        } else null

        // Check reusable complete cache first!
        val reusable = cacheManager.findReusableReadyEntry(mediaId, audioStream.id, trackCacheKey)
        if (reusable != null && requestedMode != SmartAudioMergeMode.DIRECT_STREAM) {
            cacheManager.setProtectedActiveCacheId(reusable.cacheId)
            val cachedState = _prepState.value.copy(
                phase = AudioPrepPhase.READY,
                stepMessage = "Audio ready (reused from cache).",
                resolvedEffectiveMode = SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY,
                discoveredTracks = discoveredInfos,
                selectedTrack = chosenInfo,
                audioCodec = reusable.codec ?: chosenInfo?.codec,
                audioBitrateKbps = reusable.bitrateKbps ?: chosenInfo?.bitrateKbps,
                audioChannels = reusable.channels ?: chosenInfo?.channels,
                downloadedBytes = reusable.sizeBytes,
                totalBytesKnown = reusable.sizeBytes,
                cachedDurationMs = reusable.durationMs,
                sourceDurationMs = maxOf(reusable.durationMs, sourceDurMs),
                progressFraction = 1f,
                interleaveBandwidthWarning = null,
                isReadyToPlay = true,
                isCompleteOnDisk = true,
                isConversionApplied = reusable.isConvertedFallback,
                playableUri = Uri.fromFile(File(reusable.filePath)).toString(),
                playableHeaders = emptyMap(),
                cacheId = reusable.cacheId,
                windowBaseOffsetMs = 0L
            )
            _prepState.value = cachedState
            val syncedState = maybeRunAutoSyncIfEnabled(
                autoSyncEnabled = autoSyncEnabled,
                baseState = cachedState,
                primaryVideoUrl = primaryVideoUrl,
                primaryVideoHeaders = primaryVideoHeaders,
                audioPathOrUri = reusable.filePath,
                audioHeaders = emptyMap(),
                primaryDurationMs = primaryDurationMs,
                audioDurationMs = reusable.durationMs.takeIf { it > 0L } ?: sourceDurMs,
                anchorPositionMs = startPositionMs
            )
            _prepState.value = syncedState
            onInitialBufferReady(syncedState)
            return@withContext syncedState
        }

        // Determine effective mode for AUTOMATIC
        val isHlsOrDashUrl = inspection.isHlsOrDash ||
            resolvedUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
            resolvedUrl.substringBefore('?').endsWith(".mpd", ignoreCase = true)

        // Never silently replace DOWNLOAD_AUDIO_ONLY or PROGRESSIVE_EXTRACT with DIRECT_STREAM!
        // Only AUTO picks DIRECT_STREAM automatically; explicit download/extract requests on
        // adaptive playlists fail clearly so the user chooses before switching methods.
        if (isHlsOrDashUrl &&
            (requestedMode == SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY ||
                requestedMode == SmartAudioMergeMode.PROGRESSIVE_EXTRACT)
        ) {
            android.util.Log.w(
                "NOIR_AUDIO_SESSION",
                "Refusing silent downgrade: requested=$requestedMode on HLS/DASH source (lang=$targetLanguage)"
            )
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                resolvedEffectiveMode = requestedMode,
                discoveredTracks = discoveredInfos,
                selectedTrack = chosenInfo,
                audioCodec = chosenInfo?.codec,
                audioChannels = chosenInfo?.channels,
                stepMessage = "Offline extraction unavailable for HLS/DASH.",
                errorMessage = "Adaptive HLS/DASH playlists cannot be saved as a single offline file with the current extractor. Tap 'Stream Directly' to play live $targetLanguage audio, or pick a direct MP4/MKV source to extract & save.",
                suggestedFallbacks = listOf("Stream Directly", "Choose Another Audio Source", "Select Local Audio"),
                activityLog = appendLogEvent(_prepState.value.activityLog, "Requested $requestedMode unsupported on HLS/DASH; user confirmation required")
            )
            _prepState.value = fail
            return@withContext fail
        }

        val effectiveMode = when {
            isHlsOrDashUrl -> {
                android.util.Log.i(
                    "NOIR_HLS_AUDIO",
                    "AUTO selected Media3 adaptive DIRECT_STREAM for HLS/DASH (lang=$targetLanguage)"
                )
                SmartAudioMergeMode.DIRECT_STREAM
            }
            requestedMode == SmartAudioMergeMode.AUTOMATIC -> when {
                inspection.isPureAudioContainer -> SmartAudioMergeMode.DIRECT_STREAM
                else -> SmartAudioMergeMode.PROGRESSIVE_EXTRACT
            }
            else -> requestedMode
        }

        // If device doesn't support codec natively and direct streaming would fail silently
        val needsCompatibilityTranscode = !isSupportedByHardware &&
            effectiveMode != SmartAudioMergeMode.DIRECT_STREAM &&
            canDecodeWithPlatformCodec(chosenMime)

        if (!isSupportedByHardware && !needsCompatibilityTranscode) {
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                resolvedEffectiveMode = effectiveMode,
                discoveredTracks = discoveredInfos,
                selectedTrack = chosenInfo,
                audioCodec = chosenInfo?.codec,
                audioChannels = chosenInfo?.channels,
                stepMessage = "Audio codec unsupported.",
                errorMessage = "Audio codec (${chosenInfo?.codec ?: chosenMime ?: "Unknown"}) is unsupported by this device's hardware/software decoders.",
                suggestedFallbacks = listOf("Choose Another Audio Source", "Select Local Audio", "Restore Original Audio")
            )
            _prepState.value = fail
            return@withContext fail
        }

        // Mode 1: Direct Audio Streaming (HLS / DASH audio / direct audio URL)
        if (effectiveMode == SmartAudioMergeMode.DIRECT_STREAM) {
            val directState = _prepState.value.copy(
                phase = AudioPrepPhase.READY,
                stepMessage = "Audio ready (direct stream).",
                resolvedEffectiveMode = SmartAudioMergeMode.DIRECT_STREAM,
                discoveredTracks = discoveredInfos,
                selectedTrack = chosenInfo,
                audioCodec = chosenInfo?.codec,
                audioBitrateKbps = chosenInfo?.bitrateKbps,
                audioChannels = chosenInfo?.channels,
                totalBytesKnown = inspection.totalBytes,
                sourceDurationMs = sourceDurMs,
                interleaveBandwidthWarning = null,
                isReadyToPlay = true,
                playableUri = resolvedUrl,
                playableHeaders = resolvedStream.headers,
                isProgressiveLiveStream = false
            )
            _prepState.value = directState
            onInitialBufferReady(directState)
            return@withContext directState
        }

        // Storage verification before extraction
        val estTargetAudioBytes = if (sourceDurMs > 0L) {
            val bps = (chosenInternal?.format?.bitrate?.takeIf { it > 0 } ?: 192_000) / 8L
            ((sourceDurMs / 1000L) * bps).coerceAtLeast(8L * 1024L * 1024L)
        } else 32L * 1024L * 1024L

        if (!cacheManager.hasEnoughStorage(estTargetAudioBytes)) {
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                discoveredTracks = discoveredInfos,
                selectedTrack = chosenInfo,
                stepMessage = "Insufficient storage.",
                errorMessage = "Not enough device storage to extract external audio cache.",
                suggestedFallbacks = listOf("Use Direct Audio Streaming", "Restore Original Audio")
            )
            _prepState.value = fail
            return@withContext fail
        }

        // Compatibility AAC Stereo Conversion path if hardware lacks native bitstream support
        if (needsCompatibilityTranscode && chosenInternal != null) {
            return@withContext extractAndTranscodeCompatToMka(
                mediaId = mediaId,
                mediaTitle = mediaTitle,
                audioStream = resolvedStream,
                track = chosenInternal,
                discoveredInfos = discoveredInfos,
                sourceDurMs = sourceDurMs,
                isPermanent = effectiveMode == SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY,
                startPositionMs = startPositionMs,
                primaryVideoUrl = primaryVideoUrl,
                primaryVideoHeaders = primaryVideoHeaders,
                primaryDurationMs = primaryDurationMs,
                autoSyncEnabled = autoSyncEnabled,
                onInitialBufferReady = onInitialBufferReady
            )
        }

        // Mode 2 (Progressive Extraction) or Mode 3 (Download Audio Only) — Stream Copy into `.mka`!
        val track = chosenInternal!!
        val isPermanent = effectiveMode == SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY
        val shouldWindowSeek = effectiveMode == SmartAudioMergeMode.PROGRESSIVE_EXTRACT &&
            startPositionMs > 45_000L && inspection.isSeekable
        val cacheKeySuffix = if (shouldWindowSeek) "${trackCacheKey}_w_${startPositionMs / 1000L}" else trackCacheKey
        val cacheId = cacheManager.buildCacheId(mediaId, audioStream.id, cacheKeySuffix, isPermanent)
        val outFile = cacheManager.targetFileFor(cacheId, isPermanent, "mka")
        cacheManager.setProtectedActiveCacheId(cacheId)

        return@withContext streamCopyExtractToMka(
            mediaId = mediaId,
            mediaTitle = mediaTitle,
            audioStream = resolvedStream,
            track = track,
            discoveredInfos = discoveredInfos,
            totalBytes = inspection.totalBytes,
            sourceDurMs = sourceDurMs,
            interleaveNotice = interleaveNotice,
            effectiveMode = effectiveMode,
            isPermanent = isPermanent,
            cacheId = cacheId,
            outFile = outFile,
            seekStartPositionMs = if (shouldWindowSeek) startPositionMs else 0L,
            primaryVideoUrl = primaryVideoUrl,
            primaryVideoHeaders = primaryVideoHeaders,
            primaryDurationMs = primaryDurationMs,
            autoSyncEnabled = autoSyncEnabled,
            onInitialBufferReady = onInitialBufferReady
        )
    }

    private suspend fun streamCopyExtractToMka(
        mediaId: String,
        mediaTitle: String,
        audioStream: StreamSource,
        track: DiscoveredTrackInternal,
        discoveredInfos: List<DetectedAudioTrackInfo>,
        totalBytes: Long?,
        sourceDurMs: Long,
        interleaveNotice: String?,
        effectiveMode: SmartAudioMergeMode,
        isPermanent: Boolean,
        cacheId: String,
        outFile: File,
        seekStartPositionMs: Long,
        primaryVideoUrl: String?,
        primaryVideoHeaders: Map<String, String>,
        primaryDurationMs: Long,
        autoSyncEnabled: Boolean,
        onInitialBufferReady: suspend (ExternalAudioPrepState) -> Unit
    ): ExternalAudioPrepState {
        val url = audioStream.url!!
        val safeHeaders = audioStream.headers.toMutableMap().apply {
            putIfAbsent("Connection", "close")
            putIfAbsent("Accept-Encoding", "identity")
        }
        val dataSourceFactory = NoirMediaSourceFactory.createDataSourceFactory(context, safeHeaders)
        val dataSource = dataSourceFactory.createDataSource()

        var muxer: MkaStreamMuxer? = null
        var progressiveHandle: ProgressiveMkaHandle? = null
        var notifiedPlayback = false

        _prepState.update {
            it.copy(
                phase = AudioPrepPhase.EXTRACTING,
                stepMessage = "Extracting ${track.info.languageName} audio...",
                resolvedEffectiveMode = effectiveMode,
                discoveredTracks = discoveredInfos,
                selectedTrack = track.info,
                audioCodec = track.info.codec,
                audioBitrateKbps = track.info.bitrateKbps,
                audioChannels = track.info.channels,
                totalBytesKnown = totalBytes,
                sourceDurationMs = sourceDurMs,
                interleaveBandwidthWarning = interleaveNotice,
                cacheId = cacheId
            )
        }

        try {
            val openSpec = DataSpec.Builder().setUri(Uri.parse(url)).build()
            val openedLen = dataSource.open(openSpec)
            val streamLen = totalBytes ?: if (openedLen != C.LENGTH_UNSET.toLong()) openedLen else C.LENGTH_UNSET.toLong()
            val extractors = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .createExtractors(Uri.parse(url), emptyMap())

            var input: ExtractorInput = DefaultExtractorInput(dataSource, 0L, streamLen)
            val extractor = extractors.firstOrNull { ext ->
                val ok = runCatching { ext.sniff(input) }.getOrDefault(false)
                input.resetPeekPosition()
                ok
            } ?: throw IOException("No compatible media extractor matched external source.")

            var targetSeekMap: SeekMap? = null
            var basePtsUs = -1L
            var downloadedByteCount = 0L
            val startClockMs = System.currentTimeMillis()
            val accum = ByteArrayOutputStream(16_384)
            var lastUiPublishMs = 0L

            val descriptor = MkaTrackDescriptor.fromFormat(
                format = track.format,
                durationUsHint = if (sourceDurMs > 0L) (sourceDurMs - seekStartPositionMs).coerceAtLeast(0L) * 1_000L else 0L
            )
            val activeMuxer = MkaStreamMuxer(outFile, descriptor).also {
                it.start()
                muxer = it
            }
            val handle = ProgressiveMkaHandle(outFile, activeMuxer).also {
                progressiveHandle = it
            }
            val progressiveFactory = if (effectiveMode == SmartAudioMergeMode.PROGRESSIVE_EXTRACT) {
                ProgressiveMkaDataSource.Factory(handle)
            } else null

            extractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput {
                    if (type == C.TRACK_TYPE_AUDIO && id == track.trackId) {
                        return object : TrackOutput {
                            override fun format(format: Format) {}

                            override fun sampleData(
                                dataReader: DataReader,
                                length: Int,
                                allowEndOfInput: Boolean,
                                sampleDataPart: Int
                            ): Int {
                                val buf = ByteArray(length)
                                val r = dataReader.read(buf, 0, length)
                                if (r > 0) {
                                    downloadedByteCount += r
                                    accum.write(buf, 0, r)
                                }
                                return r
                            }

                            override fun sampleData(
                                data: ParsableByteArray,
                                length: Int,
                                sampleDataPart: Int
                            ) {
                                val buf = ByteArray(length)
                                data.readBytes(buf, 0, length)
                                downloadedByteCount += length
                                accum.write(buf, 0, length)
                            }

                            override fun sampleMetadata(
                                timeUs: Long,
                                flags: Int,
                                size: Int,
                                offset: Int,
                                cryptoData: TrackOutput.CryptoData?
                            ) {
                                if (basePtsUs < 0L) {
                                    basePtsUs = timeUs
                                }
                                val normalizedUs = if (seekStartPositionMs > 0L) {
                                    (timeUs - basePtsUs).coerceAtLeast(0L)
                                } else {
                                    timeUs.coerceAtLeast(0L)
                                }
                                val bytes = accum.toByteArray()
                                val sampleStart = (bytes.size - size - offset).coerceAtLeast(0)
                                val sampleLen = minOf(size, (bytes.size - sampleStart).coerceAtLeast(0))
                                if (sampleLen > 0) {
                                    activeMuxer.writeSample(
                                        data = bytes,
                                        offset = sampleStart,
                                        length = sampleLen,
                                        presentationTimeUs = normalizedUs,
                                        isKeyFrame = true
                                    )
                                }
                                // Keep any post-sample offset tail if present, otherwise clear cleanly
                                accum.reset()
                                if (offset > 0 && (bytes.size - offset) >= 0) {
                                    accum.write(bytes, bytes.size - offset, offset)
                                }
                            }
                        }
                    }
                    return DiscardingTrackOutput()
                }

                override fun endTracks() {}

                override fun seekMap(seekMap: SeekMap) {
                    targetSeekMap = seekMap
                }
            })

            val posHolder = PositionHolder()
            var didSeekInitialWindow = false
            var reconnectRetries = 0
            val maxReconnectRetries = 3
            val readScratchPosTimeout = if (effectiveMode == SmartAudioMergeMode.PROGRESSIVE_EXTRACT) 8_000L else Long.MAX_VALUE

            while (true) {
                currentCoroutineContext().ensureActive()
                if (cancelRequested) throw CancellationException("Cancelled extraction")

                // Seek to requested mid-movie start window as soon as SeekMap becomes available
                val sm = targetSeekMap
                if (seekStartPositionMs > 0L && !didSeekInitialWindow && sm != null && sm.isSeekable) {
                    didSeekInitialWindow = true
                    val targetUs = seekStartPositionMs * 1_000L
                    val sp = sm.getSeekPoints(targetUs).first
                    extractor.seek(sp.position, sp.timeUs)
                    dataSource.close()
                    val lenSeek = dataSource.open(DataSpec.Builder().setUri(Uri.parse(url)).setPosition(sp.position).build())
                    val effLen = totalBytes ?: if (lenSeek != C.LENGTH_UNSET.toLong()) sp.position + lenSeek else C.LENGTH_UNSET.toLong()
                    input = DefaultExtractorInput(dataSource, sp.position, effLen)
                    NoirLogger.i(NoirLogger.TAG_AUDIO_EXTRACT, "Seeked external audio extractor to ${sp.timeUs / 1000L}ms pos=${sp.position}")
                }

                val res = try {
                    extractor.read(input, posHolder).also { reconnectRetries = 0 }
                } catch (e: IOException) {
                    val isRecoverableDrop = e is java.net.ProtocolException ||
                        e is java.io.EOFException ||
                        e.cause is java.net.ProtocolException ||
                        e.cause is java.io.EOFException ||
                        e.message?.contains("unexpected end of stream", ignoreCase = true) == true
                    if (isRecoverableDrop && reconnectRetries < maxReconnectRetries) {
                        reconnectRetries++
                        val resumeBytePos = input.position.coerceAtLeast(0L)
                        android.util.Log.w(
                            "NOIR_AUDIO_EXTRACT",
                            "HTTP stream dropped (${e.message}); reconnecting attempt $reconnectRetries/$maxReconnectRetries at byte=$resumeBytePos"
                        )
                        runCatching { dataSource.close() }
                        kotlinx.coroutines.delay(250L * reconnectRetries)
                        val lenRetry = dataSource.open(
                            DataSpec.Builder().setUri(Uri.parse(url)).setPosition(resumeBytePos).build()
                        )
                        val effLen = totalBytes ?: if (lenRetry != C.LENGTH_UNSET.toLong()) resumeBytePos + lenRetry else C.LENGTH_UNSET.toLong()
                        input = DefaultExtractorInput(dataSource, resumeBytePos, effLen)
                        continue
                    } else {
                        throw e
                    }
                }
                if (res == Extractor.RESULT_SEEK) {
                    val seekPos = posHolder.position.coerceAtLeast(0L)
                    dataSource.close()
                    val lenSeek = dataSource.open(DataSpec.Builder().setUri(Uri.parse(url)).setPosition(seekPos).build())
                    val effLen = totalBytes ?: if (lenSeek != C.LENGTH_UNSET.toLong()) seekPos + lenSeek else C.LENGTH_UNSET.toLong()
                    input = DefaultExtractorInput(dataSource, seekPos, effLen)
                } else if (res == Extractor.RESULT_END_OF_INPUT) {
                    break
                }

                val nowMs = System.currentTimeMillis()
                val elapsedSec = ((nowMs - startClockMs).coerceAtLeast(250L)) / 1000.0
                val netBps = (downloadedByteCount / elapsedSec).toLong()
                val cachedDur = activeMuxer.writtenDurationMs

                // Notify Progressive playback as soon as safe initial lead clusters are written & verified
                if (!notifiedPlayback &&
                    effectiveMode == SmartAudioMergeMode.PROGRESSIVE_EXTRACT &&
                    cachedDur >= readScratchPosTimeout &&
                    activeMuxer.sampleCount >= 25L &&
                    activeMuxer.safeReadableBytes > 256L
                ) {
                    notifiedPlayback = true
                    val actualWindowOffset = if (basePtsUs > 0L && seekStartPositionMs > 0L) basePtsUs / 1_000L else 0L
                    val readyProg = _prepState.value.copy(
                        phase = AudioPrepPhase.READY,
                        stepMessage = "Audio ready (buffering ahead in background).",
                        downloadedBytes = downloadedByteCount,
                        cachedDurationMs = cachedDur,
                        networkBytesPerSec = netBps,
                        progressFraction = computeProgress(cachedDur, sourceDurMs - seekStartPositionMs),
                        isReadyToPlay = true,
                        isCompleteOnDisk = false,
                        playableUri = Uri.fromFile(outFile).toString(),
                        playableHeaders = emptyMap(),
                        cacheId = cacheId,
                        windowBaseOffsetMs = actualWindowOffset,
                        isProgressiveLiveStream = true,
                        progressiveDataSourceFactory = progressiveFactory
                    )
                    _prepState.value = readyProg
                    NoirLogger.i(NoirLogger.TAG_AUDIO_EXTRACT, "Progressive pre-buffer ready samples=${activeMuxer.sampleCount} dur=${cachedDur}ms")
                    onInitialBufferReady(readyProg)
                }

                if (nowMs - lastUiPublishMs >= 350L) {
                    lastUiPublishMs = nowMs
                    val targetSpan = (sourceDurMs - seekStartPositionMs).coerceAtLeast(1L)
                    _prepState.update { cur ->
                        cur.copy(
                            downloadedBytes = downloadedByteCount,
                            cachedDurationMs = cachedDur,
                            networkBytesPerSec = netBps,
                            progressFraction = computeProgress(cachedDur, targetSpan),
                            stepMessage = if (notifiedPlayback) {
                                "Audio playing · caching ahead (${cachedDur / 1000L}s)"
                            } else {
                                "Extracting ${track.info.languageName} audio... (${cachedDur / 1000L}s)"
                            }
                        )
                    }
                }
            }

            extractor.release()
            activeMuxer.finish()
            handle.isCompleted = true

            if (activeMuxer.sampleCount == 0L || outFile.length() < 128L) {
                throw IOException("Extraction produced no valid ${track.info.languageName} audio frames.")
            }

            val actualWindowOffset = if (basePtsUs > 0L && seekStartPositionMs > 0L) basePtsUs / 1_000L else 0L
            val fullDurationMs = activeMuxer.writtenDurationMs.coerceAtLeast(sourceDurMs)
            val entry = AudioCacheEntry(
                cacheId = cacheId,
                mediaId = mediaId,
                mediaTitle = mediaTitle,
                sourceStreamId = audioStream.id,
                trackId = track.info.id,
                languageName = track.info.languageName,
                codec = track.info.codec,
                channels = track.info.channels,
                bitrateKbps = track.info.bitrateKbps,
                durationMs = fullDurationMs,
                filePath = outFile.absolutePath,
                sizeBytes = outFile.length(),
                isPermanentDownload = isPermanent,
                isComplete = !shouldTreatAsPartialWindow(seekStartPositionMs),
                isConvertedFallback = false
            )
            cacheManager.upsertEntry(entry, enforceLru = !isPermanent)

            var finalState = _prepState.value.copy(
                phase = AudioPrepPhase.READY,
                stepMessage = "Audio ready.",
                downloadedBytes = outFile.length(),
                totalBytesKnown = outFile.length(),
                cachedDurationMs = fullDurationMs,
                sourceDurationMs = maxOf(sourceDurMs, fullDurationMs),
                progressFraction = 1f,
                isReadyToPlay = true,
                isCompleteOnDisk = true,
                playableUri = Uri.fromFile(outFile).toString(),
                playableHeaders = emptyMap(),
                cacheId = cacheId,
                windowBaseOffsetMs = actualWindowOffset
            )

            // Run genuine waveform auto-sync if not already playing progressively
            if (!notifiedPlayback) {
                finalState = maybeRunAutoSyncIfEnabled(
                    autoSyncEnabled = autoSyncEnabled,
                    baseState = finalState,
                    primaryVideoUrl = primaryVideoUrl,
                    primaryVideoHeaders = primaryVideoHeaders,
                    audioPathOrUri = outFile.absolutePath,
                    audioHeaders = emptyMap(),
                    primaryDurationMs = primaryDurationMs,
                    audioDurationMs = fullDurationMs,
                    anchorPositionMs = seekStartPositionMs.takeIf { it > 0L } ?: 65_000L
                )
                _prepState.value = finalState
                onInitialBufferReady(finalState)
            } else {
                _prepState.value = finalState
            }
            NoirLogger.i(
                NoirLogger.TAG_AUDIO_EXTRACT,
                "Finished MKA extraction cache=$cacheId size=${outFile.length()}B samples=${activeMuxer.sampleCount} dur=${fullDurationMs}ms"
            )
            return finalState
        } catch (ce: CancellationException) {
            progressiveHandle?.isFailed = true
            progressiveHandle?.failureReason = "Cancelled"
            runCatching { muxer?.close() }
            if (!isPermanent && outFile.exists() && !notifiedPlayback) outFile.delete()
            throw ce
        } catch (e: Exception) {
            progressiveHandle?.isFailed = true
            progressiveHandle?.failureReason = e.localizedMessage ?: "Extraction failed"
            runCatching { muxer?.close() }
            if (!notifiedPlayback && outFile.exists()) outFile.delete()
            NoirLogger.e(NoirLogger.TAG_AUDIO_EXTRACT, "Audio extraction failed", e, url)
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                stepMessage = "Audio extraction failed.",
                errorMessage = e.localizedMessage ?: "Audio extraction failed.",
                isReadyToPlay = false,
                suggestedFallbacks = listOf("Use Direct Audio Streaming", "Download Audio Only", "Choose Another Audio Source", "Restore Original Audio")
            )
            _prepState.value = fail
            return fail
        } finally {
            runCatching { dataSource.close() }
        }
    }

    /**
     * Compatibility transcode fallback: decodes unsupported audio (e.g. multi-channel lossless/legacy
     * if software decoder exists) -> Stereo AAC inside `.mka`, updating metadata honestly to AAC 2.0.
     */
    private suspend fun extractAndTranscodeCompatToMka(
        mediaId: String,
        mediaTitle: String,
        audioStream: StreamSource,
        track: DiscoveredTrackInternal,
        discoveredInfos: List<DetectedAudioTrackInfo>,
        sourceDurMs: Long,
        isPermanent: Boolean,
        startPositionMs: Long,
        primaryVideoUrl: String?,
        primaryVideoHeaders: Map<String, String>,
        primaryDurationMs: Long,
        autoSyncEnabled: Boolean,
        onInitialBufferReady: suspend (ExternalAudioPrepState) -> Unit
    ): ExternalAudioPrepState {
        val url = audioStream.url ?: return _prepState.value
        val cacheId = cacheManager.buildCacheId(mediaId, audioStream.id, "${track.info.id}_aac_compat", isPermanent)
        val outFile = cacheManager.targetFileFor(cacheId, isPermanent, "mka")
        cacheManager.setProtectedActiveCacheId(cacheId)

        _prepState.update {
            it.copy(
                phase = AudioPrepPhase.TRANSCODING_COMPAT,
                stepMessage = "Converting unsupported ${track.info.codec ?: "audio"} to compatible AAC Stereo...",
                selectedTrack = track.info.copy(codec = "AAC (Compat)", channels = "2.0"),
                audioCodec = "AAC (Compat 2.0)",
                audioChannels = "2.0",
                isConversionApplied = true
            )
        }

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MkaStreamMuxer? = null

        return try {
            extractor.setDataSource(url, audioStream.headers)
            var matchedFmt: MediaFormat? = null
            var matchedIdx = -1
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    if (matchedIdx < 0 || fmt.getString(MediaFormat.KEY_LANGUAGE).equals(track.format.language, true)) {
                        matchedIdx = i
                        matchedFmt = fmt
                    }
                }
            }
            if (matchedIdx < 0 || matchedFmt == null) throw IOException("No compatible track for conversion")
            extractor.selectTrack(matchedIdx)

            val inMime = matchedFmt.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = matchedFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            decoder = MediaCodec.createDecoderByType(inMime).apply {
                configure(matchedFmt, null, null, 0)
                start()
            }

            val encFmt = MediaFormat.createAudioFormat(MimeTypes.AUDIO_AAC, sampleRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            encoder = MediaCodec.createEncoderByType(MimeTypes.AUDIO_AAC).apply {
                configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            val mkaDesc = MkaTrackDescriptor(
                mimeType = MimeTypes.AUDIO_AAC,
                sampleRate = sampleRate,
                channelCount = 2,
                bitrateBps = 192_000,
                languageCode = track.format.language,
                codecPrivate = MkaStreamMuxer.buildAacAudioSpecificConfig(sampleRate, 2),
                durationMsHint = sourceDurMs
            )
            muxer = MkaStreamMuxer(outFile, mkaDesc).apply { start() }

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var extDone = false
            var decDone = false
            var encDone = false
            var srcChannels = matchedFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            while (!encDone) {
                currentCoroutineContext().ensureActive()
                if (cancelRequested) throw CancellationException("Cancelled conversion")

                if (!extDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(buf, 0)
                        if (sz < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                if (!decDone) {
                    val dOutIdx = decoder.dequeueOutputBuffer(decInfo, 5_000L)
                    if (dOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val df = decoder.outputFormat
                        if (df.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = df.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    } else if (dOutIdx >= 0) {
                        val pcmBuf = decoder.getOutputBuffer(dOutIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (pcmBuf != null && decInfo.size > 0) {
                            val encInIdx = encoder.dequeueInputBuffer(10_000L)
                            if (encInIdx >= 0) {
                                val dst = encoder.getInputBuffer(encInIdx)!!
                                dst.clear()
                                val downmixed = downmixPcm16ToStereo(pcmBuf, decInfo.size, srcChannels)
                                val limit = minOf(downmixed.size, dst.remaining())
                                dst.put(downmixed, 0, limit)
                                encoder.queueInputBuffer(encInIdx, 0, limit, decInfo.presentationTimeUs, if (isEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            }
                        } else if (isEos) {
                            val encInIdx = encoder.dequeueInputBuffer(10_000L)
                            if (encInIdx >= 0) {
                                encoder.queueInputBuffer(encInIdx, 0, 0, decInfo.presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        }
                        decoder.releaseOutputBuffer(dOutIdx, false)
                        if (isEos) decDone = true
                    }
                }

                val eOutIdx = encoder.dequeueOutputBuffer(encInfo, 5_000L)
                if (eOutIdx >= 0) {
                    val eBuf = encoder.getOutputBuffer(eOutIdx)
                    if (eBuf != null && encInfo.size > 0 && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        val sample = ByteArray(encInfo.size)
                        eBuf.position(encInfo.offset)
                        eBuf.limit(encInfo.offset + encInfo.size)
                        eBuf.get(sample)
                        muxer.writeSample(sample, 0, sample.size, encInfo.presentationTimeUs, true)
                    }
                    encoder.releaseOutputBuffer(eOutIdx, false)
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) encDone = true
                }
            }

            muxer.finish()
            val entry = AudioCacheEntry(
                cacheId = cacheId,
                mediaId = mediaId,
                mediaTitle = mediaTitle,
                sourceStreamId = audioStream.id,
                trackId = track.info.id,
                languageName = track.info.languageName,
                codec = "AAC (Compat)",
                channels = "2.0",
                bitrateKbps = 192,
                durationMs = muxer.writtenDurationMs,
                filePath = outFile.absolutePath,
                sizeBytes = outFile.length(),
                isPermanentDownload = isPermanent,
                isComplete = true,
                isConvertedFallback = true
            )
            cacheManager.upsertEntry(entry, enforceLru = !isPermanent)

            val done = _prepState.value.copy(
                phase = AudioPrepPhase.READY,
                stepMessage = "Converted to compatible AAC Stereo & ready.",
                resolvedEffectiveMode = SmartAudioMergeMode.DOWNLOAD_AUDIO_ONLY,
                discoveredTracks = discoveredInfos,
                selectedTrack = track.info.copy(codec = "AAC (Compat)", channels = "2.0"),
                audioCodec = "AAC (Compat)",
                audioBitrateKbps = 192,
                audioChannels = "2.0",
                downloadedBytes = outFile.length(),
                totalBytesKnown = outFile.length(),
                cachedDurationMs = muxer.writtenDurationMs,
                progressFraction = 1f,
                isReadyToPlay = true,
                isCompleteOnDisk = true,
                isConversionApplied = true,
                playableUri = Uri.fromFile(outFile).toString(),
                cacheId = cacheId
            )
            val synced = maybeRunAutoSyncIfEnabled(
                autoSyncEnabled = autoSyncEnabled,
                baseState = done,
                primaryVideoUrl = primaryVideoUrl,
                primaryVideoHeaders = primaryVideoHeaders,
                audioPathOrUri = outFile.absolutePath,
                audioHeaders = emptyMap(),
                primaryDurationMs = primaryDurationMs,
                audioDurationMs = muxer.writtenDurationMs,
                anchorPositionMs = startPositionMs
            )
            _prepState.value = synced
            onInitialBufferReady(synced)
            synced
        } catch (ce: CancellationException) {
            runCatching { muxer?.close() }
            if (outFile.exists()) outFile.delete()
            throw ce
        } catch (e: Exception) {
            runCatching { muxer?.close() }
            if (outFile.exists()) outFile.delete()
            val fail = _prepState.value.copy(
                phase = AudioPrepPhase.FAILED,
                stepMessage = "Audio codec unsupported / conversion failed.",
                errorMessage = "Device could not decode ${track.info.codec ?: track.format.sampleMimeType}: ${e.localizedMessage}",
                suggestedFallbacks = listOf("Choose Another Audio Source", "Select Local Audio", "Restore Original Audio")
            )
            _prepState.value = fail
            fail
        } finally {
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun maybeRunAutoSyncIfEnabled(
        autoSyncEnabled: Boolean,
        baseState: ExternalAudioPrepState,
        primaryVideoUrl: String?,
        primaryVideoHeaders: Map<String, String>,
        audioPathOrUri: String,
        audioHeaders: Map<String, String>,
        primaryDurationMs: Long,
        audioDurationMs: Long,
        anchorPositionMs: Long
    ): ExternalAudioPrepState {
        if (!autoSyncEnabled || primaryVideoUrl.isNullOrBlank()) return baseState
        _prepState.update {
            it.copy(phase = AudioPrepPhase.ANALYSING_SYNC, stepMessage = "Analysing synchronization...")
        }
        val syncRes = AudioSyncAnalyzer.analyzeSynchronization(
            context = context,
            primaryVideoUrl = primaryVideoUrl,
            primaryVideoHeaders = primaryVideoHeaders,
            externalAudioPathOrUri = audioPathOrUri,
            externalAudioHeaders = audioHeaders,
            primaryDurationMs = primaryDurationMs,
            audioDurationMs = audioDurationMs,
            anchorPositionMs = anchorPositionMs
        )
        _prepState.update {
            it.copy(phase = AudioPrepPhase.APPLYING_TIMESTAMP_CORRECTION, stepMessage = "Applying timestamp correction...")
        }
        val applyAuto = !syncRes.isEditionMismatch && syncRes.confidenceLevel != AutoSyncConfidenceLevel.LOW
        return baseState.copy(
            phase = AudioPrepPhase.READY,
            stepMessage = "Audio ready.",
            detectedOffsetMs = if (applyAuto) syncRes.detectedOffsetMs else null,
            syncConfidence = syncRes.confidenceScore,
            syncDetail = syncRes.detailMessage
        )
    }

    private fun selectTargetTrack(
        tracks: List<DiscoveredTrackInternal>,
        targetLanguage: String,
        preferredTrackId: String?
    ): DiscoveredTrackInternal? {
        if (tracks.isEmpty()) return null
        if (!preferredTrackId.isNullOrBlank()) {
            tracks.firstOrNull { it.info.id == preferredTrackId }?.let { return it }
        }
        return tracks.firstOrNull { it.info.isSupported && ExternalAudioMatcher.matchesPreferredLanguage(it.info, targetLanguage) }
            ?: tracks.firstOrNull { ExternalAudioMatcher.matchesPreferredLanguage(it.info, targetLanguage) }
            ?: tracks.firstOrNull { it.info.isSupported }
            ?: tracks.firstOrNull()
    }

    private fun canDecodeWithPlatformCodec(mimeType: String?): Boolean {
        val clean = mimeType ?: return false
        return runCatching {
            val c = MediaCodec.createDecoderByType(clean)
            c.release()
            true
        }.getOrDefault(false)
    }

    private fun downmixPcm16ToStereo(pcmBuf: java.nio.ByteBuffer, sizeBytes: Int, srcChannels: Int): ByteArray {
        if (srcChannels == 2) {
            val out = ByteArray(sizeBytes)
            val dup = pcmBuf.duplicate()
            dup.limit(dup.position() + sizeBytes)
            dup.get(out)
            return out
        }
        val dup = pcmBuf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val totalShorts = sizeBytes / 2
        val frames = totalShorts / srcChannels.coerceAtLeast(1)
        val out = ByteArray(frames * 4)
        val outBuf = java.nio.ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until frames) {
            if (srcChannels == 1) {
                val m = dup.short
                outBuf.putShort(m)
                outBuf.putShort(m)
            } else {
                val fl = dup.short.toInt()
                val fr = dup.short.toInt()
                var sumL = fl
                var sumR = fr
                for (c in 2 until srcChannels) {
                    val extra = dup.short.toInt()
                    if (c == 2) {
                        // Center channel distributed evenly (-3dB approx)
                        val cMix = (extra * 707) / 1000
                        sumL += cMix
                        sumR += cMix
                    }
                }
                outBuf.putShort(sumL.coerceIn(-32768, 32767).toShort())
                outBuf.putShort(sumR.coerceIn(-32768, 32767).toShort())
            }
        }
        return out
    }

    private fun shouldTreatAsPartialWindow(seekStartPositionMs: Long): Boolean = seekStartPositionMs > 45_000L

    private fun computeProgress(currentMs: Long, totalSpanMs: Long): Float {
        if (totalSpanMs <= 0L) return 0f
        return (currentMs.toFloat() / totalSpanMs.toFloat()).coerceIn(0f, 0.99f)
    }
}
