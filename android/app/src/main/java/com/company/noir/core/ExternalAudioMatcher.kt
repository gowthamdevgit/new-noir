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
    val isSupported: Boolean = true,
    val shortFormatBadge: String? = null,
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

    fun buildCompactFormatBadge(mimeType: String?, codecs: String?, channelCount: Int): String? {
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        val codecStr = codecs?.lowercase(Locale.US).orEmpty()
        val shortCodec = when {
            mime == "audio/eac3-joc" || codecStr.contains("ec+3") || codecStr.contains("joc") -> "Dolby Atmos"
            mime == "audio/eac3" || codecStr.startsWith("ec-3") -> "EAC3"
            mime == "audio/ac3" || codecStr.startsWith("ac-3") -> "Dolby"
            mime == "audio/mp4a-latm" || mime == "audio/aac" || codecStr.startsWith("mp4a") -> "AAC"
            mime == "audio/opus" || codecStr.contains("opus") -> "Opus"
            mime == "audio/flac" || codecStr.contains("flac") -> "FLAC"
            mime.startsWith("audio/vnd.dts") || codecStr.startsWith("dts") -> "DTS"
            mime == "audio/true-hd" || codecStr.contains("mlpa") -> "TrueHD"
            mime == "audio/mpeg" || mime == "audio/mp3" -> "MP3"
            mime == "audio/vorbis" -> "Vorbis"
            mime.isNotBlank() -> mime.substringAfter('/').uppercase(Locale.US)
            else -> null
        }
        val channels = when (channelCount) {
            1 -> "1.0"
            2 -> "2.0"
            6 -> "5.1"
            8 -> "7.1"
            else -> if (channelCount > 0) "${channelCount}ch" else null
        }
        return listOfNotNull(shortCodec, channels).joinToString(" ").takeIf { it.isNotBlank() }
    }

    fun languageDisplayName(codeOrLabel: String?): String {
        val clean = codeOrLabel?.trim().orEmpty()
        if (clean.isEmpty()) return "Unknown"
        if (isTamilMetadata(clean)) return "Tamil"
        val normalized = clean.lowercase(Locale.US)
        val primarySubtag = normalized.substringBefore('-').substringBefore('_')
        val mapped = mapLanguageToken(normalized) ?: mapLanguageToken(primarySubtag)
        if (mapped != null) return mapped

        if (clean.length in 2..3 && clean.all { it.isLetter() }) {
            val localeName = runCatching {
                Locale.forLanguageTag(primarySubtag).getDisplayLanguage(Locale.ENGLISH)
            }.getOrNull().orEmpty()
            if (localeName.isNotBlank() && !localeName.equals(primarySubtag, ignoreCase = true) && !localeName.equals("und", true)) {
                return localeName.replaceFirstChar { it.uppercase(Locale.US) }
            }
            return "Unknown"
        }

        return clean.replaceFirstChar { it.uppercase(Locale.US) }
    }

    private fun mapLanguageToken(token: String): String? {
        return when (token) {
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
            "de", "deu", "ger", "german" -> "German"
            "it", "ita", "italian" -> "Italian"
            "pt", "por", "portuguese" -> "Portuguese"
            "zh", "zho", "chi", "chinese" -> "Chinese"
            "ar", "ara", "arabic" -> "Arabic"
            "ru", "rus", "russian" -> "Russian"
            "und", "unk", "unknown", "mul" -> "Unknown"
            else -> null
        }
    }

    fun preferredLanguageCodes(languageName: String): List<String> {
        return when (languageName.trim().lowercase(Locale.US)) {
            "tamil", "ta", "tam" -> listOf("ta", "tam", "ta-in", "tamil")
            "telugu", "te", "tel" -> listOf("te", "tel", "te-in", "telugu")
            "malayalam", "ml", "mal" -> listOf("ml", "mal", "ml-in", "malayalam")
            "hindi", "hi", "hin" -> listOf("hi", "hin", "hi-in", "hindi")
            "kannada", "kn", "kan" -> listOf("kn", "kan", "kn-in", "kannada")
            "english", "en", "eng" -> listOf("en", "eng", "en-us", "en-gb", "english")
            "japanese", "ja", "jpn" -> listOf("ja", "jpn", "ja-jp", "japanese")
            "korean", "ko", "kor" -> listOf("ko", "kor", "ko-kr", "korean")
            "spanish", "es", "spa" -> listOf("es", "spa", "spanish")
            "french", "fr", "fra", "fre" -> listOf("fr", "fra", "fre", "french")
            else -> listOf(languageName.trim().lowercase(Locale.US).take(2), languageName.trim().lowercase(Locale.US))
                .filter { it.isNotBlank() }
                .distinct()
        }
    }

    fun matchesPreferredLanguage(info: DetectedAudioTrackInfo, preferredLanguage: String): Boolean {
        val target = languageDisplayName(preferredLanguage)
        if (target == "Unknown") return false
        if (info.languageName.equals(target, ignoreCase = true)) return true
        val codes = preferredLanguageCodes(target).toSet()
        val rawCode = info.languageCode?.lowercase(Locale.US)?.substringBefore('-')?.substringBefore('_')
        if (rawCode != null && rawCode in codes) return true
        return info.label.contains(target, ignoreCase = true)
    }

    fun canUseAsExternalAudioStream(stream: StreamSource, currentVideoId: String?): Boolean {
        if (!stream.isPlayableOrTorrent) return false
        if (stream.isLive) return false
        if (stream.id == currentVideoId) return false
        val hasDirectUrl = !stream.url.isNullOrBlank()
        val hasTorrentInfo = stream.isTorrent || !stream.infoHash.isNullOrBlank() ||
            stream.url?.startsWith("magnet:", ignoreCase = true) == true
        return hasDirectUrl || hasTorrentInfo
    }

    fun inspectCandidateAudioStreams(
        streams: List<StreamSource>,
        currentVideoId: String?
    ): List<Pair<StreamSource, DetectedAudioTrackInfo>> {
        val candidates = streams.filter { canUseAsExternalAudioStream(it, currentVideoId) }
        android.util.Log.i(
            "NOIR_SOURCE_DISCOVERY",
            "Discovered ${candidates.size}/${streams.size} alternative external audio candidates (currentVideo=$currentVideoId)"
        )
        return candidates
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
                    stream.providerName,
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
                    .thenByDescending { it.first.isDirectPlayable }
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
