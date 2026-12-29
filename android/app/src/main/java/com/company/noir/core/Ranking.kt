package com.company.noir.core

import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.StreamSource
import java.util.Locale

object Ranking {

    private val RES_2160 = Regex("""\b(2160p|4k|uhd)\b""", RegexOption.IGNORE_CASE)
    private val RES_1440 = Regex("""\b(1440p|2k|qhd)\b""", RegexOption.IGNORE_CASE)
    private val RES_1080 = Regex("""\b(1080p|1080i|fhd)\b""", RegexOption.IGNORE_CASE)
    private val RES_720 = Regex("""\b(720p|hdrip|hd-rip|web-dl|webrip)\b""", RegexOption.IGNORE_CASE)
    private val RES_720_TOKEN = Regex("""(?:^|[\s\[\(\-_.|/])hd(?:$|[\s\]\)\-_.|/])""", RegexOption.IGNORE_CASE)
    private val RES_480 = Regex("""\b(480p|dvdrip)\b""", RegexOption.IGNORE_CASE)
    private val RES_480_TOKEN = Regex("""(?:^|[\s\[\(\-_.|/])sd(?:$|[\s\]\)\-_.|/])""", RegexOption.IGNORE_CASE)
    private val RES_360 = Regex("""\b360p\b""", RegexOption.IGNORE_CASE)

    private val HDR_DV = Regex("""\b(dolby[\s._-]?vision|dv|dovi)\b""", RegexOption.IGNORE_CASE)
    private val HDR_10_PLUS = Regex("""\bhdr10\+""", RegexOption.IGNORE_CASE)
    private val HDR_10 = Regex("""\b(hdr10|hdr)\b""", RegexOption.IGNORE_CASE)

    private val CODEC_AV1 = Regex("""\bav1\b""", RegexOption.IGNORE_CASE)
    private val CODEC_HEVC = Regex("""\b(hevc|x265|h\.?265)\b""", RegexOption.IGNORE_CASE)
    private val CODEC_AVC = Regex("""\b(x264|h\.?264|avc)\b""", RegexOption.IGNORE_CASE)

    private val AUDIO_ATMOS = Regex("""\batmos\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_TRUEHD = Regex("""\btruehd\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_DTS = Regex("""\b(dts-hd|dts)\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_DDP = Regex("""\b(ddp|eac3|e-ac-3|dd\+)\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_DD = Regex("""\b(ac3|dd5\.?1|dd2\.?0)\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_AAC = Regex("""\baac\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_OPUS = Regex("""\bopus\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_CHANNELS = Regex("""\b(7\.1|5\.1|2\.1|2\.0|1\.0)\b""", RegexOption.IGNORE_CASE)
    private val KNOWN_LANGUAGE_PATTERNS = listOf(
        "Tamil" to Regex("""\b(tamil|tam|தமிழ்)\b""", RegexOption.IGNORE_CASE),
        "Telugu" to Regex("""\b(telugu|tel)\b""", RegexOption.IGNORE_CASE),
        "Malayalam" to Regex("""\b(malayalam|mal)\b""", RegexOption.IGNORE_CASE),
        "Hindi" to Regex("""\b(hindi|hin)\b""", RegexOption.IGNORE_CASE),
        "Kannada" to Regex("""\b(kannada|kan)\b""", RegexOption.IGNORE_CASE),
        "English" to Regex("""\b(english|eng)\b""", RegexOption.IGNORE_CASE),
        "Japanese" to Regex("""\b(japanese|jpn)\b""", RegexOption.IGNORE_CASE),
        "Korean" to Regex("""\b(korean|kor)\b""", RegexOption.IGNORE_CASE),
        "Spanish" to Regex("""\b(spanish|spa)\b""", RegexOption.IGNORE_CASE),
        "French" to Regex("""\b(french|fra|fre)\b""", RegexOption.IGNORE_CASE)
    )

    fun parseResolutionHeight(text: String): Int {
        if (text.isBlank()) return 0
        return when {
            RES_2160.containsMatchIn(text) -> 2160
            RES_1440.containsMatchIn(text) -> 1440
            RES_1080.containsMatchIn(text) -> 1080
            RES_720.containsMatchIn(text) -> 720
            RES_480.containsMatchIn(text) -> 480
            RES_360.containsMatchIn(text) -> 360
            // Explicit isolated HD/SD tokens only (never matches "discord", "hdhub", etc.)
            RES_720_TOKEN.containsMatchIn(text) -> 720
            RES_480_TOKEN.containsMatchIn(text) -> 480
            else -> 0
        }
    }

    fun parseHdrTag(text: String): String? {
        if (text.isBlank()) return null
        return when {
            HDR_DV.containsMatchIn(text) -> "Dolby Vision"
            HDR_10_PLUS.containsMatchIn(text) -> "HDR10+"
            HDR_10.containsMatchIn(text) -> "HDR"
            else -> null
        }
    }

    fun parseCodec(text: String): String? {
        if (text.isBlank()) return null
        return when {
            CODEC_AV1.containsMatchIn(text) -> "AV1"
            CODEC_HEVC.containsMatchIn(text) -> "HEVC"
            CODEC_AVC.containsMatchIn(text) -> "H.264"
            else -> null
        }
    }

    fun parseAudioCodec(text: String): String? {
        if (text.isBlank()) return null
        return when {
            AUDIO_ATMOS.containsMatchIn(text) -> "Atmos"
            AUDIO_TRUEHD.containsMatchIn(text) -> "TrueHD"
            AUDIO_DTS.containsMatchIn(text) -> "DTS"
            AUDIO_DDP.containsMatchIn(text) -> "DD+"
            AUDIO_DD.containsMatchIn(text) -> "DD"
            AUDIO_AAC.containsMatchIn(text) -> "AAC"
            AUDIO_OPUS.containsMatchIn(text) -> "Opus"
            else -> null
        }
    }

    fun parseAudioChannels(text: String): String? {
        if (text.isBlank()) return null
        return AUDIO_CHANNELS.find(text)?.value
    }

    fun parseAudioLanguages(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return KNOWN_LANGUAGE_PATTERNS.mapNotNull { (name, regex) ->
            if (regex.containsMatchIn(text)) name else null
        }.distinct()
    }

    fun parseSizeBytes(text: String): Long? {
        val match = Regex("""\b(\d+(?:\.\d+)?)\s*(GB|GiB|MB|MiB)\b""", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        if (value <= 0.0 || value > 500.0) return null
        val unit = match.groupValues[2].lowercase(Locale.US)
        return if (unit.startsWith("g")) {
            (value * 1024 * 1024 * 1024).toLong()
        } else {
            (value * 1024 * 1024).toLong()
        }
    }

    fun parseSeeders(text: String): Int? {
        val match = Regex("""(?:👤\s*|seed(?:ers)?\s*[:=]\s*)(\d+)""", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it >= 0 }
    }

    fun rankMediaByQuery(items: List<MediaItem>, query: String): List<MediaItem> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return items
        return items.sortedByDescending { item ->
            val title = item.title.lowercase(Locale.US)
            var score = item.popularity * 0.01
            when {
                title == q -> score += 100.0
                title.startsWith(q) -> score += 70.0
                title.contains(q) -> score += 40.0
            }
            if (item.isTamilNative) score += 8.0
            item.primaryRating?.let { score += it }
            score
        }
    }

    fun dedupeStreams(streams: List<StreamSource>): List<StreamSource> {
        val seen = LinkedHashSet<String>()
        return streams.filter { stream ->
            val key = when {
                !stream.url.isNullOrBlank() -> "url:${stream.url.trim()}"
                !stream.infoHash.isNullOrBlank() -> "hash:${stream.infoHash.lowercase(Locale.US)}:${stream.fileIdx ?: 0}"
                else -> "id:${stream.id}"
            }
            seen.add(key)
        }
    }
}
