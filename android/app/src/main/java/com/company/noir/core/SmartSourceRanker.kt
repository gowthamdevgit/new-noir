package com.company.noir.core

import com.company.noir.data.model.AudioVerificationState
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource

data class SmartRankPreferences(
    val preferredLanguage: String = "Tamil",
    val prioritizeTamil: Boolean = true,
    val preferDirectPlayable: Boolean = true,
    val preferredHeight: Int = 1080
)

object SmartSourceRanker {

    fun scoreStream(
        stream: StreamSource,
        prefs: SmartRankPreferences = SmartRankPreferences()
    ): StreamSource {
        // Never score announcements, auth prompts, config errors, donations, or external links.
        if (!stream.isPlayableOrTorrent) {
            return stream.copy(smartScore = 0.0, scoreReasons = emptyList(), isBestMatch = false)
        }

        var score = 0.0
        val reasons = mutableListOf<String>()

        if (prefs.prioritizeTamil) {
            when {
                stream.audioState == AudioVerificationState.VERIFIED -> {
                    score += 40.0
                    reasons.add("Verified Tamil")
                }
                stream.hasTamilAudio -> {
                    score += 28.0
                    reasons.add("Tamil audio")
                }
                stream.audioState == AudioVerificationState.UNVERIFIED -> {
                    score += 8.0
                }
            }
            val isMultiAudio = stream.languages.size > 1 ||
                stream.title.contains("multi", ignoreCase = true) ||
                stream.title.contains("dual", ignoreCase = true)
            if (stream.hasTamilAudio && isMultiAudio) {
                score += 6.0
                reasons.add("Multi-audio Tamil")
            }
        }

        if (stream.isDirectPlayable && prefs.preferDirectPlayable) {
            score += 26.0
            reasons.add("Direct playable")
        }

        if (stream.isCached) {
            score += 20.0
            reasons.add("Cached")
        }

        when (stream.format) {
            StreamFormat.HLS, StreamFormat.DASH -> score += 10.0
            StreamFormat.MP4 -> score += 8.0
            StreamFormat.MKV -> score += 6.0
            else -> Unit
        }

        score += when {
            stream.resolutionHeight >= 2160 -> 18.0
            stream.resolutionHeight >= 1440 -> 17.0
            stream.resolutionHeight >= 1080 -> 16.0
            stream.resolutionHeight >= 720 -> 10.0
            stream.resolutionHeight >= 480 -> 4.0
            else -> 0.0
        }

        if (!stream.hdrTag.isNullOrBlank()) {
            score += 5.0
            reasons.add(stream.hdrTag)
        }

        stream.seeders?.let { seeders ->
            score += (seeders.coerceAtMost(200) * 0.08)
            if (seeders >= 20) reasons.add("$seeders seeders")
        }

        stream.latencyMs?.let { latency ->
            if (latency in 1..400) {
                score += 6.0
                reasons.add("Fast (${latency}ms)")
            } else if (latency > 2500) {
                score -= 5.0
            }
        }

        val healthState = stream.healthReport?.state
        when {
            healthState == StreamHealthState.UNAVAILABLE ||
                healthState == StreamHealthState.UNSUPPORTED ||
                stream.healthStatus == "dead" ||
                stream.healthStatus == "html" ||
                stream.healthStatus == "invalid_content" -> {
                score -= 80.0
                reasons.add("Unreachable")
            }
            healthState == StreamHealthState.EXCELLENT ||
                healthState == StreamHealthState.READY_TO_BUFFER -> {
                score += 14.0
                reasons.add("Ready")
            }
            healthState == StreamHealthState.AVAILABLE ||
                healthState == StreamHealthState.PEERS_CONNECTED ||
                healthState == StreamHealthState.METADATA_VERIFIED ||
                stream.healthStatus == "ok" -> {
                score += 8.0
                reasons.add("Verified live")
            }
            healthState == StreamHealthState.P2P_AVAILABLE ||
                healthState == StreamHealthState.BUFFERING -> {
                score += 4.0
                reasons.add("P2P ready")
            }
            healthState == StreamHealthState.SLOW -> {
                score += 2.0
                reasons.add("Slow response")
            }
            healthState == StreamHealthState.UNSTABLE ||
                healthState == StreamHealthState.STALLED -> {
                score -= 6.0
                reasons.add("Unstable")
            }
        }

        if (stream.isTorrent && !stream.isCached) {
            score -= 10.0
        }

        return stream.copy(
            smartScore = score.coerceIn(0.0, 100.0),
            scoreReasons = reasons,
            isBestMatch = false
        )
    }

    fun rankStreams(
        streams: List<StreamSource>,
        sortMode: StreamSortMode = StreamSortMode.SMART,
        prefs: SmartRankPreferences = SmartRankPreferences()
    ): List<StreamSource> {
        // Strictly validate eligibility BEFORE scoring, ranking, or Best Match calculation.
        val eligible = streams.filter { it.isPlayableOrTorrent && (!it.url.isNullOrBlank() || UrlValidator.isValidInfoHash(it.infoHash)) }
        if (eligible.isEmpty()) return emptyList()

        val scored = eligible.map { scoreStream(it, prefs) }
        val sorted = when (sortMode) {
            StreamSortMode.SMART -> scored.sortedByDescending { it.smartScore }
            StreamSortMode.QUALITY -> scored.sortedWith(
                compareByDescending<StreamSource> { it.resolutionHeight }
                    .thenByDescending { if (it.hdrTag != null) 1 else 0 }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.TAMIL_FIRST -> scored.sortedWith(
                compareByDescending<StreamSource> { if (it.hasTamilAudio) 1 else 0 }
                    .thenByDescending { it.tamilConfidence }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.FASTEST -> scored.sortedWith(
                compareByDescending<StreamSource> { if (it.isDirectPlayable) 1 else 0 }
                    .thenBy { it.latencyMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.smartScore }
            )
            StreamSortMode.SMALLEST -> scored.sortedWith(
                compareBy<StreamSource> { it.sizeBytes ?: Long.MAX_VALUE }
                    .thenByDescending { it.smartScore }
            )
        }

        // Only award Best Match to a single healthy playable/torrent stream with a genuine score.
        val bestCandidateId = sorted.firstOrNull {
            it.healthReport?.state != StreamHealthState.UNAVAILABLE &&
                it.healthReport?.state != StreamHealthState.UNSUPPORTED &&
                it.healthStatus != "dead" &&
                it.healthStatus != "html" &&
                it.healthStatus != "invalid_content" &&
                it.smartScore >= 10.0
        }?.id

        return sorted.map { it.copy(isBestMatch = bestCandidateId != null && it.id == bestCandidateId) }
    }
}
