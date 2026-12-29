package com.company.noir.core

import com.company.noir.data.model.StreamSource
import java.util.Locale
import kotlin.math.abs

data class DetectedAudioTrackInfo(
    val id: String,
    val label: String,
    val languageCode: String?,
    val languageName: String,
    val codec: String?,
    val channels: String?,
    val bitrateKbps: Int? = null,
    val isTamil: Boolean = false,
    val isEmbedded: Boolean = false,
    val isExternalStream: Boolean = false,
    val isLocalFile: Boolean = false,
    val sourceStreamId: String? = null
)

data class TimelineCompatibility(
    val compatible: Boolean,
    val warningMessage: String? = null,
    val durationDiffMs: Long = 0L
)

/**
 * Inspects stream metadata and Media3 track metadata for Tamil audio and supported codecs,
 * plus evaluates timeline compatibility before merging external audio.
 */
object ExternalAudioMatcher {

    private val TAMIL_PATTERNS = listOf(
        Regex("""\btamil\b""", RegexOption.IGNORE_CASE),
        Regex("""தமிழ்"""),
        Regex("""(?<![a-z])ta(?![a-z])""", RegexOption.IGNORE_CASE),
        Regex("""(?<![a-z])tam(?![a-z])""", RegexOption.IGNORE_CASE),
        Regex("""\btam\+""", RegexOption.IGNORE_CASE)
    )

    private val CODEC_PATTERNS = listOf(
        Regex("""\b(e-?ac-?3|ddp|dd\+|dolby\s*digital\s*plus)\b""", RegexOption.IGNORE_CASE) to "EAC3 (DD+)",
        Regex("""\b(ac-?3|dolby\s*digital|\bdd\b)\b""", RegexOption.IGNORE_CASE) to "AC3 (DD)",
        Regex("""\b(truehd|atmos)\b""", RegexOption.IGNORE_CASE) to "TrueHD / Atmos",
        Regex("""\b(dts-?hd|dts:x|\bdts\b)\b""", RegexOption.IGNORE_CASE) to "DTS",
        Regex("""\bflac\b""", RegexOption.IGNORE_CASE) to "FLAC",
        Regex("""\bopus\b""", RegexOption.IGNORE_CASE) to "Opus",
        Regex("""\baac\b""", RegexOption.IGNORE_CASE) to "AAC",
        Regex("""\bmp3\b""", RegexOption.IGNORE_CASE) to "MP3"
    )

    private val CHANNEL_PATTERN = Regex("""\b(7\.1|5\.1|2\.1|2\.0|1\.0|mono|stereo)\b""", RegexOption.IGNORE_CASE)

    fun isTamilMetadata(vararg fields: String?): Boolean {
        val combined = fields.filterNotNull().joinToString(" ")
        if (combined.isBlank()) return false
        return TAMIL_PATTERNS.any { it.containsMatchIn(combined) }
    }

    fun detectAudioCodec(vararg fields: String?): String? {
        val combined = fields.filterNotNull().joinToString(" ")
        if (combined.isBlank()) return null
        return CODEC_PATTERNS.firstOrNull { (regex, _) -> regex.containsMatchIn(combined) }?.second
    }

    fun detectChannels(vararg fields: String?): String? {
        val combined = fields.filterNotNull().joinToString(" ")
        if (combined.isBlank()) return null
        return CHANNEL_PATTERN.find(combined)?.value?.uppercase(Locale.US)
    }

    fun normalizeMimeCodecLabel(mimeType: String?): String? {
        if (mimeType.isNullOrBlank()) return null
        return when (mimeType.lowercase(Locale.US)) {
            "audio/mp4a-latm", "audio/aac" -> "AAC"
            "audio/ac3" -> "AC3 (Dolby Digital)"
            "audio/eac3", "audio/eac3-joc" -> "EAC3 (Dolby Digital Plus)"
            "audio/flac" -> "FLAC"
            "audio/opus" -> "Opus"
            "audio/mpeg", "audio/mp3" -> "MP3"
            "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
            "audio/true-hd" -> "TrueHD"
            "audio/vorbis" -> "Vorbis"
            else -> mimeType.substringAfter('/').uppercase(Locale.US)
        }
    }

    fun languageDisplayName(codeOrLabel: String?): String {
        val clean = codeOrLabel?.trim().orEmpty()
        if (clean.isEmpty()) return "Unknown"
        if (isTamilMetadata(clean)) return "Tamil"
        return when (clean.lowercase(Locale.US)) {
            "en", "eng", "english" -> "English"
            "ta", "tam", "tamil" -> "Tamil"
            "te", "tel", "telugu" -> "Telugu"
            "ml", "mal", "malayalam" -> "Malayalam"
            "hi", "hin", "hindi" -> "Hindi"
            "kn", "kan", "kannada" -> "Kannada"
            "ja", "jpn", "japanese" -> "Japanese"
            "ko", "kor", "korean" -> "Korean"
            "es", "spa", "spanish" -> "Spanish"
            "fr", "fra", "fre", "french" -> "French"
            "und" -> "Undetermined"
            else -> clean.replaceFirstChar { it.uppercase(Locale.US) }
        }
    }

    fun canUseAsExternalAudioStream(stream: StreamSource, currentVideoId: String?): Boolean {
        if (!stream.isPlayableOrTorrent) return false
        if (stream.isLive) return false
        if (stream.url.isNullOrBlank()) return false
        if (stream.url.startsWith("magnet:", ignoreCase = true)) return false
        if (stream.id == currentVideoId) return false
        return true
    }

    fun inspectCandidateAudioStreams(
        streams: List<StreamSource>,
        currentVideoId: String?
    ): List<Pair<StreamSource, DetectedAudioTrackInfo>> {
        return streams
            .filter { canUseAsExternalAudioStream(it, currentVideoId) }
            .map { stream ->
                val isTa = stream.hasTamilAudio ||
                    isTamilMetadata(stream.title, stream.description, stream.fileName, stream.languages.joinToString(" "))
                val codec = stream.audioCodec ?: detectAudioCodec(stream.title, stream.description, stream.fileName)
                val channels = stream.audioChannels ?: detectChannels(stream.title, stream.description, stream.fileName)
                val primaryLang = when {
                    isTa -> "Tamil"
                    stream.languages.isNotEmpty() -> languageDisplayName(stream.languages.first())
                    else -> "Audio"
                }
                val res = stream.resolution?.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                val label = listOfNotNull(
                    "${stream.providerName}",
                    "$res$primaryLang",
                    codec,
                    channels
                ).joinToString(" · ")
                stream to DetectedAudioTrackInfo(
                    id = "ext_${stream.id}",
                    label = label,
                    languageCode = if (isTa) "ta" else stream.languages.firstOrNull(),
                    languageName = primaryLang,
                    codec = codec,
                    channels = channels,
                    isTamil = isTa,
                    isExternalStream = true,
                    sourceStreamId = stream.id
                )
            }
            .sortedWith(
                compareByDescending<Pair<StreamSource, DetectedAudioTrackInfo>> { it.second.isTamil }
                    .thenByDescending { it.first.isCached }
                    .thenByDescending { it.first.smartScore }
            )
    }

    fun checkTimelineCompatibility(
        videoDurationMs: Long,
        audioDurationMs: Long,
        toleranceMs: Long = 5_000L
    ): TimelineCompatibility {
        if (videoDurationMs <= 0L || audioDurationMs <= 0L) {
            return TimelineCompatibility(
                compatible = true,
                warningMessage = null,
                durationDiffMs = 0L
            )
        }
        val diff = audioDurationMs - videoDurationMs
        val absDiff = abs(diff)
        return when {
            absDiff <= toleranceMs -> TimelineCompatibility(compatible = true, durationDiffMs = diff)
            absDiff <= 60_000L -> TimelineCompatibility(
                compatible = false,
                warningMessage = "Timeline differs by ${absDiff / 1000}s. Different release cuts may need manual Audio Sync.",
                durationDiffMs = diff
            )
            else -> TimelineCompatibility(
                compatible = false,
                warningMessage = "Major cut mismatch (${absDiff / 1000}s difference). Audio may not align without manual adjustment.",
                durationDiffMs = diff
            )
        }
    }

    fun buildAudioSourceLabel(stream: StreamSource): String {
        val isTa = stream.hasTamilAudio ||
            isTamilMetadata(stream.title, stream.description, stream.fileName, stream.languages.joinToString(" "))
        val lang = if (isTa) "Tamil" else stream.languages.firstOrNull()?.let { languageDisplayName(it) } ?: "External Audio"
        val codec = stream.audioCodec ?: detectAudioCodec(stream.title, stream.description, stream.fileName)
        return listOfNotNull(stream.providerName, lang, codec).joinToString(" · ")
    }
}
