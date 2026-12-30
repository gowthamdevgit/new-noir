package com.company.noir.player

import android.content.Context
import android.media.MediaCodecList
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.FilteringMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.company.noir.core.DetectedAudioTrackInfo
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.core.NoirLogger
import com.company.noir.data.model.BufferProfile
import com.company.noir.data.model.SubtitleTrackInfo
import java.util.Locale

data class EmbeddedAudioTrackRef(
    val info: DetectedAudioTrackInfo,
    val groupIndex: Int,
    val trackIndex: Int,
    val mediaTrackGroup: androidx.media3.common.TrackGroup,
    val isSelected: Boolean,
    val isSupported: Boolean = true
)

/**
 * Builds Media3 ExoPlayer instances, single-clock MergedMediaSources, and audio-only MediaSources.
 *
 * Fixes silent external audio bugs:
 * 1. Configures explicit media AudioAttributes & handleAudioFocus=true on the main player.
 * 2. Disables audio offload when delay/merge processing is active so [AudioDelayProcessor]
 *    always receives PCM audio samples instead of being bypassed.
 * 3. Uses MergingMediaSource(adjustPeriodTimeOffsets=false, clipDurations=false, ...) without
 *    Wrapping in ClippingMediaSource so period offset mismatches and "Children enabled at
 *    different positions" never silence Source 2. Negative offsets and multi-period / progressive
 *    sources use the coordinated secondary audio player [ExternalAudioPlayerCoordinator].
 * 4. Clears stale C.TRACK_TYPE_AUDIO overrides from Source 1 when switching to Source 2 and
 *    keeps the external audio renderer enabled.
 */
@OptIn(UnstableApi::class)
object NoirMediaSourceFactory {

    private val movieAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
    }

    fun createExoPlayer(
        context: Context,
        audioDelayProcessor: AudioDelayProcessor,
        bufferProfile: BufferProfile = BufferProfile.BALANCED,
        enableHardwareDecoding: Boolean = true
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(ctx)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(audioDelayProcessor))
                    .build()
            }
        }.setExtensionRendererMode(
            if (enableHardwareDecoding) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        ).setEnableDecoderFallback(true)

        val (minBuf, maxBuf, startBuf, rebufferBuf) = when (bufferProfile) {
            BufferProfile.LOW_LATENCY -> listOf(12_000, 30_000, 1_500, 2_500)
            BufferProfile.BALANCED -> listOf(20_000, 60_000, 2_500, 5_000)
            BufferProfile.LARGE_CACHE -> listOf(40_000, 120_000, 4_000, 8_000)
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuf, maxBuf, startBuf, rebufferBuf)
            .build()

        val trackSelector = DefaultTrackSelector(context)
        trackSelector.parameters = trackSelector.parameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build()
            )
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(movieAudioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build().apply {
                volume = 1.0f
            }
    }

    /**
     * Builds a dedicated lightweight Audio-Only ExoPlayer for negative sync offsets,
     * progressive growing `.mka` extraction, or multi-period external sources where
     * single-source MergingMediaSource cannot lock timelines safely.
     * Secondary video and subtitle tracks are completely disabled on this player.
     */
    fun createAudioOnlyExoPlayer(
        context: Context,
        audioDelayProcessor: AudioDelayProcessor? = null,
        enableHardwareDecoding: Boolean = true
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val builder = DefaultAudioSink.Builder(ctx)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                if (audioDelayProcessor != null) {
                    builder.setAudioProcessors(arrayOf(audioDelayProcessor))
                }
                return builder.build()
            }
        }.setExtensionRendererMode(
            if (enableHardwareDecoding) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        ).setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 60_000, 1_500, 3_000)
            .build()

        val trackSelector = DefaultTrackSelector(context)
        trackSelector.parameters = trackSelector.parameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build()
            )
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(movieAudioAttributes, /* handleAudioFocus = */ false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build().apply {
                volume = 1.0f
            }
    }

    fun buildMediaSource(
        context: Context,
        videoUrl: String,
        videoHeaders: Map<String, String>,
        externalAudioUrl: String?,
        externalAudioHeaders: Map<String, String>,
        audioOffsetMs: Long,
        subtitle: SubtitleTrackInfo?,
        customAudioDataSourceFactory: DataSource.Factory? = null,
        customVideoDataSourceFactory: DataSource.Factory? = null
    ): MediaSource {
        val primarySource = buildPrimaryMediaSource(
            context = context,
            videoUrl = videoUrl,
            videoHeaders = videoHeaders,
            subtitle = subtitle,
            customDataSourceFactory = customVideoDataSourceFactory
        )

        if (externalAudioUrl.isNullOrBlank()) {
            NoirLogger.i(NoirLogger.TAG_VIDEO_SOURCE, "Building single-source MediaSource", videoUrl)
            return primarySource
        }

        NoirLogger.i(
            NoirLogger.TAG_AUDIO_MERGE,
            "Building merged MediaSource (offset=${audioOffsetMs}ms, customFactory=${customAudioDataSourceFactory != null})",
            externalAudioUrl
        )

        val audioOnlyBase = buildAudioOnlyMediaSource(
            context = context,
            audioUrl = externalAudioUrl,
            audioHeaders = externalAudioHeaders,
            customDataSourceFactory = customAudioDataSourceFactory
        )

        // Exclude original embedded audio from Source 1 only; keep external audio intact.
        val videoAndTextOnly: MediaSource = FilteringMediaSource(
            primarySource,
            setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_TEXT)
        )

        // adjustPeriodTimeOffsets=false avoids shifting audio PTS negative when Source 1
        // contains edit-list or non-zero start timestamps.
        return MergingMediaSource(
            /* adjustPeriodTimeOffsets = */ false,
            /* clipDurations = */ false,
            videoAndTextOnly,
            audioOnlyBase
        )
    }

    fun buildPrimaryMediaSource(
        context: Context,
        videoUrl: String,
        videoHeaders: Map<String, String>,
        subtitle: SubtitleTrackInfo?,
        customDataSourceFactory: DataSource.Factory? = null
    ): MediaSource {
        val videoDataSourceFactory = customDataSourceFactory ?: createDataSourceFactory(context, videoHeaders)
        val videoSourceFactory = DefaultMediaSourceFactory(videoDataSourceFactory)

        val videoItemBuilder = ExoMediaItem.Builder().setUri(Uri.parse(videoUrl))
        inferAdaptiveMimeType(videoUrl)?.let { mime ->
            android.util.Log.i("NOIR_MEDIA_DETECT", "Primary MIME inferred=$mime")
            videoItemBuilder.setMimeType(mime)
        }
        if (subtitle != null && subtitle.url.isNotBlank()) {
            val mime = when {
                subtitle.url.contains(".vtt", true) -> MimeTypes.TEXT_VTT
                subtitle.url.contains(".ass", true) || subtitle.url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subCfg = ExoMediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(mime)
                .setLanguage(subtitle.lang)
                .setLabel(subtitle.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            videoItemBuilder.setSubtitleConfigurations(listOf(subCfg))
        }

        return videoSourceFactory.createMediaSource(videoItemBuilder.build())
    }

    fun buildAudioOnlyMediaSource(
        context: Context,
        audioUrl: String,
        audioHeaders: Map<String, String>,
        customDataSourceFactory: DataSource.Factory? = null
    ): MediaSource {
        val dataSourceFactory = customDataSourceFactory ?: createDataSourceFactory(context, audioHeaders)
        val audioSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val itemBuilder = ExoMediaItem.Builder().setUri(Uri.parse(audioUrl))
        inferAdaptiveMimeType(audioUrl)?.let { mime ->
            android.util.Log.i("NOIR_MEDIA_DETECT", "External audio MIME inferred=$mime")
            itemBuilder.setMimeType(mime)
        }
        val rawAudioSource = audioSourceFactory.createMediaSource(itemBuilder.build())
        return FilteringMediaSource(rawAudioSource, C.TRACK_TYPE_AUDIO)
    }

    /**
     * Infers adaptive streaming MIME type from path OR query parameters (handles signed URLs
     * and extensionless proxy endpoints containing format hints like `/hls` or `type=m3u8`).
     */
    fun inferAdaptiveMimeType(rawUrl: String): String? {
        val lower = rawUrl.lowercase(Locale.US)
        val pathOnly = lower.substringBefore('?')
        val query = lower.substringAfter('?', "")
        return when {
            pathOnly.endsWith(".m3u8") ||
                pathOnly.endsWith(".m3u") ||
                pathOnly.contains("/m3u8") ||
                pathOnly.contains("/hls/") ||
                query.contains("m3u8") ||
                query.contains("format=hls") ||
                query.contains("type=hls") -> MimeTypes.APPLICATION_M3U8
            pathOnly.endsWith(".mpd") ||
                pathOnly.contains("/mpd") ||
                pathOnly.contains("/dash/") ||
                query.contains("format=dash") ||
                query.contains("type=dash") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    fun createDataSourceFactory(
        context: Context,
        headers: Map<String, String>
    ): DefaultDataSource.Factory {
        val customUserAgent = headers.entries.firstOrNull { it.key.equals("user-agent", ignoreCase = true) }?.value
            ?.takeIf { it.isNotBlank() }
        val filteredHeaders = headers.filterKeys { !it.equals("user-agent", ignoreCase = true) }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setUserAgent(customUserAgent ?: "NoirAndroid/1.0")
        if (filteredHeaders.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(filteredHeaders)
        }
        return DefaultDataSource.Factory(context, httpFactory)
    }

    fun inspectEmbeddedAudioTracks(tracks: Tracks): List<EmbeddedAudioTrackRef> {
        val results = mutableListOf<EmbeddedAudioTrackRef>()
        var trackCounter = 0
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            val trackGroup = group.mediaTrackGroup
            for (i in 0 until group.length) {
                trackCounter++
                val isSupported = group.isTrackSupported(i)
                val format: Format = group.getTrackFormat(i)
                val isTa = ExternalAudioMatcher.isTamilMetadata(format.language, format.label)
                val rawLang = format.language?.takeIf { it.isNotBlank() }
                val rawLabel = format.label?.takeIf { it.isNotBlank() }
                val mappedFromLang = rawLang?.let { ExternalAudioMatcher.languageDisplayName(it) }
                    ?.takeUnless { it == "Unknown" }
                val mappedFromLabel = rawLabel?.let { ExternalAudioMatcher.languageDisplayName(it) }
                    ?.takeUnless { it == "Unknown" }
                val langName = when {
                    isTa -> "Tamil"
                    mappedFromLang != null -> mappedFromLang
                    mappedFromLabel != null -> mappedFromLabel
                    rawLabel != null -> rawLabel
                    else -> "Audio Track $trackCounter"
                }
                val codec = ExternalAudioMatcher.normalizeMimeCodecLabel(format.sampleMimeType)
                val shortBadge = ExternalAudioMatcher.buildCompactFormatBadge(
                    mimeType = format.sampleMimeType,
                    codecs = format.codecs,
                    channelCount = format.channelCount
                )
                val channels = when (format.channelCount) {
                    1 -> "1.0"
                    2 -> "2.0"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> if (format.channelCount > 0) "${format.channelCount}ch" else null
                }
                val bitrateKbps = if (format.bitrate > 0) format.bitrate / 1000 else null
                val label = listOfNotNull(
                    rawLabel ?: langName,
                    shortBadge ?: codec,
                    bitrateKbps?.let { "${it} kbps" }
                ).distinct().joinToString(" · ")

                results.add(
                    EmbeddedAudioTrackRef(
                        info = DetectedAudioTrackInfo(
                            id = "emb_${groupIdx}_$i",
                            label = label,
                            languageCode = format.language,
                            languageName = langName,
                            codec = codec,
                            channels = channels,
                            bitrateKbps = bitrateKbps,
                            isTamil = isTa,
                            isEmbedded = true,
                            isSupported = isSupported,
                            shortFormatBadge = shortBadge
                        ),
                        groupIndex = groupIdx,
                        trackIndex = i,
                        mediaTrackGroup = trackGroup,
                        isSelected = group.isTrackSelected(i),
                        isSupported = isSupported
                    )
                )
            }
        }
        return results
    }

    fun findPreferredTrack(
        tracks: List<EmbeddedAudioTrackRef>,
        preferredLang: String
    ): EmbeddedAudioTrackRef? {
        return tracks.firstOrNull { ref ->
            ref.isSupported && ExternalAudioMatcher.matchesPreferredLanguage(ref.info, preferredLang)
        }
    }

    fun selectAudioTrack(player: ExoPlayer, ref: EmbeddedAudioTrackRef) {
        if (!ref.isSupported) {
            NoirLogger.w(NoirLogger.TAG_AUDIO_RENDERER, "Ignored unsupported embedded audio track: ${ref.info.label}")
            return
        }
        val params = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build()
            )
            .addOverride(TrackSelectionOverride(ref.mediaTrackGroup, listOf(ref.trackIndex)))
            .build()
        player.trackSelectionParameters = params
        NoirLogger.i(NoirLogger.TAG_AUDIO_RENDERER, "Selected audio track: ${ref.info.label}")
    }

    /**
     * Prepares TrackSelectionParameters when external audio becomes active:
     * clears stale TrackGroup overrides left over from Source 1, guarantees audio renderer
     * stays enabled, disables offload (so PCM AudioDelayProcessor functions), and prefers
     * the requested external language cleanly.
     */
    fun prepareTrackSelectorForExternalAudio(
        player: ExoPlayer,
        targetLanguage: String
    ) {
        val codes = ExternalAudioMatcher.preferredLanguageCodes(targetLanguage)
        val combined = (codes + listOf("en", "eng")).distinct()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build()
            )
            .setPreferredAudioLanguages(*combined.toTypedArray())
            .build()
        NoirLogger.i(NoirLogger.TAG_AUDIO_MERGE, "Cleared prior overrides & prepared external audio selector lang=$targetLanguage")
    }

    /**
     * Selects a specific supported track on an external multi-audio source (e.g., picking
     * Tamil over English or picking AAC fallback over unsupported DTS/TrueHD).
     */
    fun ensurePlayableExternalTrackSelected(
        player: ExoPlayer,
        tracks: Tracks,
        targetLanguage: String
    ): EmbeddedAudioTrackRef? {
        val refs = inspectEmbeddedAudioTracks(tracks)
        if (refs.isEmpty()) return null
        val preferred = findPreferredTrack(refs, targetLanguage)
            ?: refs.firstOrNull { it.isSupported && it.isSelected }
            ?: refs.firstOrNull { it.isSupported }
        if (preferred != null && !preferred.isSelected) {
            selectAudioTrack(player, preferred)
        }
        return preferred
    }

    fun selectPreferredEmbeddedLanguage(
        player: ExoPlayer,
        preferredLang: String,
        clearManualOverrides: Boolean = true
    ) {
        val codes = ExternalAudioMatcher.preferredLanguageCodes(preferredLang)
        val combined = (codes + listOf("en", "eng")).distinct()
        val builder = player.trackSelectionParameters.buildUpon()
        if (clearManualOverrides) {
            builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        }
        player.trackSelectionParameters = builder
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build()
            )
            .setPreferredAudioLanguages(*combined.toTypedArray())
            .build()
    }

    /**
     * Mutes ONLY the primary player's audio track when running in Dual-Clock external
     * audio coordination mode. Never disables the secondary external audio player's renderer.
     */
    fun mutePrimaryAudioOnly(primaryPlayer: ExoPlayer) {
        primaryPlayer.trackSelectionParameters = primaryPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            .build()
        NoirLogger.i(NoirLogger.TAG_AUDIO_RENDERER, "Disabled primary video audio track only (external audio renderer active)")
    }

    fun restorePrimaryAudio(primaryPlayer: ExoPlayer, preferredLang: String) {
        selectPreferredEmbeddedLanguage(primaryPlayer, preferredLang, clearManualOverrides = true)
        primaryPlayer.volume = 1.0f
        NoirLogger.i(NoirLogger.TAG_AUDIO_RENDERER, "Restored primary audio track lang=$preferredLang")
    }

    fun isAudioMimeSupportedByDevice(mimeType: String?): Boolean {
        val clean = mimeType?.trim()?.lowercase(Locale.US)?.takeIf { it.startsWith("audio/") } ?: return true
        // Raw PCM and standard codecs supported across Android API 26+
        if (clean == MimeTypes.AUDIO_RAW || clean == MimeTypes.AUDIO_AAC || clean == MimeTypes.AUDIO_MPEG) {
            return true
        }
        return runCatching {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            codecs.any { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(clean, ignoreCase = true) }
            }
        }.getOrDefault(true)
    }
}
