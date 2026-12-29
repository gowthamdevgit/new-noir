package com.company.noir.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ClippingMediaSource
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

data class EmbeddedAudioTrackRef(
    val info: DetectedAudioTrackInfo,
    val groupIndex: Int,
    val trackIndex: Int,
    val mediaTrackGroup: androidx.media3.common.TrackGroup,
    val isSelected: Boolean
)

/**
 * Builds a single-clock Media3 ExoPlayer and merged audio/video MediaSources.
 *
 * When external audio is active:
 * - Primary source is filtered to VIDEO + TEXT only (original English/embedded audio excluded).
 * - External audio source is filtered to AUDIO only (secondary video never decoded or rendered).
 * - Both are combined with [MergingMediaSource] so a single ExoPlayer clock drives playback,
 *   buffering, seeking, speed changes, and HDR video rendering.
 * - Positive audio delays (ms > 0) run through [AudioDelayProcessor] inside [DefaultAudioSink].
 * - Negative audio delays (ms < 0) trim the external audio start via [ClippingMediaSource] so
 *   audio plays earlier than video on the same clock.
 */
@OptIn(UnstableApi::class)
object NoirMediaSourceFactory {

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

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
    }

    fun buildMediaSource(
        context: Context,
        videoUrl: String,
        videoHeaders: Map<String, String>,
        externalAudioUrl: String?,
        externalAudioHeaders: Map<String, String>,
        audioOffsetMs: Long,
        subtitle: SubtitleTrackInfo?
    ): MediaSource {
        val videoDataSourceFactory = createDataSourceFactory(context, videoHeaders)
        val videoSourceFactory = DefaultMediaSourceFactory(videoDataSourceFactory)

        val videoItemBuilder = ExoMediaItem.Builder().setUri(Uri.parse(videoUrl))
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

        val primarySource = videoSourceFactory.createMediaSource(videoItemBuilder.build())

        if (externalAudioUrl.isNullOrBlank()) {
            NoirLogger.i(NoirLogger.TAG_VIDEO_SOURCE, "Building single-source MediaSource", videoUrl)
            return primarySource
        }

        NoirLogger.i(
            NoirLogger.TAG_AUDIO_SOURCE,
            "Building merged MediaSource (offset=${audioOffsetMs}ms)",
            externalAudioUrl
        )

        val audioDataSourceFactory = createDataSourceFactory(context, externalAudioHeaders)
        val audioSourceFactory = DefaultMediaSourceFactory(audioDataSourceFactory)
        val rawAudioSource = audioSourceFactory.createMediaSource(
            ExoMediaItem.fromUri(Uri.parse(externalAudioUrl))
        )

        // Exclude video/text from external audio so Source 2 video is never decoded or rendered.
        val audioOnlyBase: MediaSource = FilteringMediaSource(rawAudioSource, C.TRACK_TYPE_AUDIO)

        // Negative audio offset = audio starts earlier than video -> clip leading samples.
        val offsetAudioSource: MediaSource = if (audioOffsetMs < 0L) {
            val startUs = (-audioOffsetMs).coerceAtMost(5_000L) * 1_000L
            ClippingMediaSource(audioOnlyBase, startUs, C.TIME_END_OF_SOURCE)
        } else {
            audioOnlyBase
        }

        // Exclude original embedded audio from Source 1 so both languages never play together.
        val videoAndTextOnly: MediaSource = FilteringMediaSource(
            primarySource,
            setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_TEXT)
        )

        return MergingMediaSource(true, videoAndTextOnly, offsetAudioSource)
    }

    private fun createDataSourceFactory(
        context: Context,
        headers: Map<String, String>
    ): DefaultDataSource.Factory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent("NoirAndroid/1.0")
        if (headers.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(headers)
        }
        return DefaultDataSource.Factory(context, httpFactory)
    }

    fun inspectEmbeddedAudioTracks(tracks: Tracks): List<EmbeddedAudioTrackRef> {
        val results = mutableListOf<EmbeddedAudioTrackRef>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            val trackGroup = group.mediaTrackGroup
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format: Format = group.getTrackFormat(i)
                val isTa = ExternalAudioMatcher.isTamilMetadata(format.language, format.label)
                val langName = if (isTa) "Tamil" else ExternalAudioMatcher.languageDisplayName(format.language ?: format.label)
                val codec = ExternalAudioMatcher.normalizeMimeCodecLabel(format.sampleMimeType)
                val channels = when (format.channelCount) {
                    1 -> "1.0"
                    2 -> "2.0"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> if (format.channelCount > 0) "${format.channelCount}ch" else null
                }
                val bitrateKbps = if (format.bitrate > 0) format.bitrate / 1000 else null
                val label = listOfNotNull(
                    format.label?.takeIf { it.isNotBlank() } ?: langName,
                    codec,
                    channels,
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
                            isEmbedded = true
                        ),
                        groupIndex = groupIdx,
                        trackIndex = i,
                        mediaTrackGroup = trackGroup,
                        isSelected = group.isTrackSelected(i)
                    )
                )
            }
        }
        return results.sortedByDescending { it.info.isTamil }
    }

    fun selectAudioTrack(player: ExoPlayer, ref: EmbeddedAudioTrackRef) {
        val params = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .addOverride(TrackSelectionOverride(ref.mediaTrackGroup, listOf(ref.trackIndex)))
            .build()
        player.trackSelectionParameters = params
        NoirLogger.i(NoirLogger.TAG_AUDIO_SOURCE, "Selected embedded audio track: ${ref.info.label}")
    }

    fun selectPreferredEmbeddedLanguage(player: ExoPlayer, preferredLang: String) {
        val code = if (preferredLang.equals("Tamil", true)) "ta" else preferredLang.take(2).lowercase()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguages(code, "ta", "tam", "en")
            .build()
    }
}
