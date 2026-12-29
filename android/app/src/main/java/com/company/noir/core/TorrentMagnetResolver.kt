package com.company.noir.core

import com.company.noir.data.model.StreamSource
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class TorrentErrorCode(val title: String) {
    ENGINE_UNAVAILABLE("Torrent engine unavailable"),
    NATIVE_LIBRARY_FAILED("Native library failed to load"),
    INVALID_MAGNET("Invalid magnet link"),
    INVALID_INFO_HASH("Invalid torrent infoHash"),
    METADATA_TIMEOUT("Metadata retrieval timed out"),
    NO_CONNECTED_PEERS("No connected peers"),
    VIDEO_FILE_UNAVAILABLE("Selected video file unavailable"),
    INSUFFICIENT_STORAGE("Insufficient storage"),
    LOCAL_SERVER_UNAVAILABLE("Local streaming server unavailable"),
    CONTAINER_UNSUPPORTED("Media container unsupported"),
    VIDEO_DECODER_FAILED("Video decoder failed"),
    AUDIO_DECODER_FAILED("Audio decoder failed"),
    NETWORK_INTERRUPTED("Network connection interrupted"),
    DATA_UNAVAILABLE_AT_POSITION("Torrent data unavailable at requested position"),
    UNSUPPORTED_FORMAT("Unsupported torrent format")
}

data class TorrentFileDescriptor(
    val index: Int,
    val path: String,
    val sizeBytes: Long
) {
    val fileName: String
        get() = path.substringAfterLast('/').substringAfterLast('\\')

    val extension: String
        get() = fileName.substringAfterLast('.', "").lowercase(Locale.US)
}

data class TorrentFileSelectionResult(
    val selectedFile: TorrentFileDescriptor? = null,
    val errorCode: TorrentErrorCode? = null,
    val errorMessage: String? = null
)

data class ResolvedTorrentRequest(
    val isValid: Boolean,
    val normalizedInfoHash: String? = null,
    val magnetUri: String? = null,
    val torrentFileUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val trackers: List<String> = emptyList(),
    val requestedFileIdx: Int? = null,
    val requestedFileName: String? = null,
    val displayName: String? = null,
    val targetSeason: Int? = null,
    val targetEpisode: Int? = null,
    val reportedSeeders: Int? = null,
    val isPrivateHint: Boolean = false,
    val errorCode: TorrentErrorCode? = null,
    val errorMessage: String? = null
) {
    val cacheKey: String
        get() = normalizedInfoHash?.lowercase(Locale.US)
            ?: torrentFileUrl?.hashCode()?.toString()
            ?: "invalid"
}

object TorrentMagnetResolver {

    val PUBLIC_FALLBACK_TRACKERS = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://exodus.desync.com:6969/announce",
        "https://tracker.tamersunion.org:443/announce"
    )

    private val PLAYABLE_VIDEO_EXTENSIONS = setOf(
        "mkv", "mp4", "webm", "m4v", "mov", "avi", "ts", "m2ts", "mpg", "mpeg", "3gp", "flv"
    )

    private val UNSUPPORTED_CONTAINER_EXTENSIONS = setOf(
        "rar", "zip", "7z", "tar", "gz", "iso", "exe", "apk", "dmg", "bin"
    )

    private val SAMPLE_REGEX = Regex("""(?i)\b(sample|trailer|teaser|preview|bonus|extras?)\b""")
    private val PASSKEY_TRACKER_HINT = Regex("""(?i)(passkey=|authkey=|torrent_pass=|/[a-f0-9]{24,}/announce)""")

    fun resolve(
        stream: StreamSource,
        targetSeason: Int? = null,
        targetEpisode: Int? = null,
        allowLan: Boolean = false
    ): ResolvedTorrentRequest {
        val rawUrl = stream.url?.trim()?.takeIf { it.isNotEmpty() }
        val explicitHash = stream.infoHash?.trim()?.takeIf { UrlValidator.isValidInfoHash(it) }
            ?.lowercase(Locale.US)

        val magnetHash = UrlValidator.extractMagnetInfoHash(rawUrl)?.lowercase(Locale.US)
        val isMagnet = rawUrl?.startsWith("magnet:", ignoreCase = true) == true
        val isDotTorrent = rawUrl != null && !isMagnet &&
            rawUrl.substringBefore('?').substringBefore('#').endsWith(".torrent", ignoreCase = true)

        if (isMagnet && magnetHash == null) {
            return ResolvedTorrentRequest(
                isValid = false,
                errorCode = TorrentErrorCode.INVALID_MAGNET,
                errorMessage = "Malformed magnet URI: missing or invalid btih infoHash."
            )
        }

        if (stream.infoHash != null && explicitHash == null && magnetHash == null && !isDotTorrent) {
            return ResolvedTorrentRequest(
                isValid = false,
                errorCode = TorrentErrorCode.INVALID_INFO_HASH,
                errorMessage = "Invalid or placeholder infoHash returned by provider."
            )
        }

        if (isDotTorrent) {
            val httpCheck = UrlValidator.validateHttpUrl(rawUrl!!, allowLan = allowLan)
            if (!httpCheck.isValid) {
                return ResolvedTorrentRequest(
                    isValid = false,
                    errorCode = TorrentErrorCode.INVALID_MAGNET,
                    errorMessage = httpCheck.reason ?: "Invalid .torrent URL."
                )
            }
        }

        val resolvedHash = magnetHash ?: explicitHash
        if (resolvedHash == null && !isDotTorrent) {
            return ResolvedTorrentRequest(
                isValid = false,
                errorCode = TorrentErrorCode.UNSUPPORTED_FORMAT,
                errorMessage = "Torrent source has neither a valid infoHash, magnet link, nor .torrent URL."
            )
        }

        val magnetParams = if (isMagnet && rawUrl != null) parseQueryPairsPreservingOrder(rawUrl) else emptyList()
        val existingTrackers = magnetParams
            .filter { it.first.equals("tr", ignoreCase = true) }
            .mapNotNull { decodeSafe(it.second)?.trim() }
            .filter { isSupportedTrackerScheme(it) }

        val hintTrackers = stream.trackerUrls
            .map { it.removePrefix("tracker:").trim() }
            .filter { isSupportedTrackerScheme(it) }

        val combinedTrackers = LinkedHashSet<String>()
        existingTrackers.forEach { combinedTrackers.add(it) }
        hintTrackers.forEach { combinedTrackers.add(it) }

        val isPrivateHint = stream.trackerUrls.any { PASSKEY_TRACKER_HINT.containsMatchIn(it) } ||
            existingTrackers.any { PASSKEY_TRACKER_HINT.containsMatchIn(it) } ||
            stream.title.contains("[private]", ignoreCase = true) ||
            stream.description.contains("private tracker", ignoreCase = true)

        if (!isPrivateHint && combinedTrackers.isEmpty()) {
            combinedTrackers.addAll(PUBLIC_FALLBACK_TRACKERS)
        }

        val displayName = magnetParams
            .firstOrNull { it.first.equals("dn", ignoreCase = true) }
            ?.second
            ?.let { decodeSafe(it)?.trim() }
            ?.takeIf { it.isNotBlank() }
            ?: stream.fileName?.trim()?.takeIf { it.isNotBlank() }
            ?: stream.title.lineSequence().firstOrNull()?.trim()?.take(120)

        val magnetSoIdx = magnetParams
            .firstOrNull { it.first.equals("so", ignoreCase = true) }
            ?.second?.toIntOrNull()?.takeIf { it >= 0 }
        val resolvedFileIdx = stream.fileIdx?.takeIf { it >= 0 } ?: magnetSoIdx

        val canonicalMagnet = resolvedHash?.let { hash ->
            buildMagnetUri(
                rawMagnet = if (isMagnet) rawUrl else null,
                infoHash = hash,
                displayName = displayName,
                trackers = combinedTrackers.toList(),
                fileIdx = resolvedFileIdx
            )
        }

        return ResolvedTorrentRequest(
            isValid = true,
            normalizedInfoHash = resolvedHash,
            magnetUri = canonicalMagnet,
            torrentFileUrl = if (isDotTorrent) rawUrl else null,
            headers = stream.headers,
            trackers = combinedTrackers.toList(),
            requestedFileIdx = resolvedFileIdx,
            requestedFileName = stream.fileName?.trim()?.takeIf { it.isNotBlank() },
            displayName = displayName,
            targetSeason = targetSeason,
            targetEpisode = targetEpisode,
            reportedSeeders = stream.seeders,
            isPrivateHint = isPrivateHint
        )
    }

    /**
     * Builds or enhances a magnet URI without double URL-encoding already-encoded values.
     */
    fun buildMagnetUri(
        rawMagnet: String?,
        infoHash: String,
        displayName: String?,
        trackers: List<String>,
        fileIdx: Int? = null
    ): String {
        val cleanHash = infoHash.trim()
        val existingPairs = if (!rawMagnet.isNullOrBlank()) parseQueryPairsPreservingOrder(rawMagnet) else emptyList()
        val existingXt = existingPairs.firstOrNull { it.first.equals("xt", true) }?.second
            ?.takeIf { it.startsWith("urn:btih:", ignoreCase = true) }
            ?: "urn:btih:$cleanHash"

        val outParts = mutableListOf<String>()
        outParts.add("xt=$existingXt")

        val existingDnRaw = existingPairs.firstOrNull { it.first.equals("dn", true) }?.second
        if (!existingDnRaw.isNullOrBlank()) {
            outParts.add("dn=${encodeOnce(decodeSafe(existingDnRaw) ?: existingDnRaw)}")
        } else if (!displayName.isNullOrBlank()) {
            outParts.add("dn=${encodeOnce(displayName.take(120))}")
        }

        val emittedTrackers = LinkedHashSet<String>()
        existingPairs.filter { it.first.equals("tr", true) }.forEach { (_, rawVal) ->
            val decoded = decodeSafe(rawVal)?.trim().orEmpty()
            if (decoded.isNotEmpty() && emittedTrackers.add(decoded.lowercase(Locale.US))) {
                outParts.add("tr=${encodeOnce(decoded)}")
            }
        }
        trackers.forEach { tr ->
            val cleanTr = tr.trim()
            if (cleanTr.isNotEmpty() && emittedTrackers.add(cleanTr.lowercase(Locale.US))) {
                outParts.add("tr=${encodeOnce(cleanTr)}")
            }
        }

        // Preserve any non-xt/dn/tr extra parameters (like x.pe or ws or so) once
        val extraKeys = existingPairs.filterNot { (k, _) ->
            k.equals("xt", true) || k.equals("dn", true) || k.equals("tr", true)
        }
        extraKeys.forEach { (k, v) ->
            outParts.add("$k=$v")
        }
        if (fileIdx != null && fileIdx >= 0 && extraKeys.none { it.first.equals("so", true) }) {
            outParts.add("so=$fileIdx")
        }

        return "magnet:?${outParts.joinToString("&")}"
    }

    /**
     * Selects the best video file from a multi-file torrent respecting fileIdx, season/episode,
     * filename hints, playable containers, and ignoring samples/trailers/archives.
     */
    fun selectVideoFile(
        files: List<TorrentFileDescriptor>,
        requestedFileIdx: Int? = null,
        requestedFileName: String? = null,
        targetSeason: Int? = null,
        targetEpisode: Int? = null
    ): TorrentFileSelectionResult {
        if (files.isEmpty()) {
            return TorrentFileSelectionResult(
                errorCode = TorrentErrorCode.VIDEO_FILE_UNAVAILABLE,
                errorMessage = "Torrent metadata contains no downloadable files."
            )
        }

        // Single-file torrent check
        if (files.size == 1) {
            val single = files.first()
            if (single.extension in UNSUPPORTED_CONTAINER_EXTENSIONS) {
                return TorrentFileSelectionResult(
                    errorCode = TorrentErrorCode.CONTAINER_UNSUPPORTED,
                    errorMessage = "Archive or unsupported container (${single.fileName}) cannot be streamed directly."
                )
            }
            return TorrentFileSelectionResult(selectedFile = single)
        }

        val playableFiles = files.filter { it.extension in PLAYABLE_VIDEO_EXTENSIONS }
        val pool = playableFiles.ifEmpty {
            files.filter { it.extension !in UNSUPPORTED_CONTAINER_EXTENSIONS && it.sizeBytes > 1024L * 1024L }
        }
        if (pool.isEmpty()) {
            val firstUnsupported = files.firstOrNull { it.extension in UNSUPPORTED_CONTAINER_EXTENSIONS }
            return TorrentFileSelectionResult(
                errorCode = if (firstUnsupported != null) TorrentErrorCode.CONTAINER_UNSUPPORTED else TorrentErrorCode.VIDEO_FILE_UNAVAILABLE,
                errorMessage = if (firstUnsupported != null) {
                    "Torrent contains compressed/unsupported container (${firstUnsupported.fileName})."
                } else {
                    "No playable video file found inside torrent."
                }
            )
        }

        // 1. Requested fileIdx when valid and playable (ignore invalid fileIdx pointing to sample/txt when better files exist)
        if (requestedFileIdx != null) {
            val byIdx = files.find { it.index == requestedFileIdx }
            if (byIdx != null && (byIdx in pool || byIdx.extension.isEmpty())) {
                return TorrentFileSelectionResult(selectedFile = byIdx)
            }
        }

        // 2. Episode match for series torrents
        if (targetSeason != null && targetEpisode != null && targetSeason > 0 && targetEpisode > 0) {
            val epPatterns = buildEpisodeRegexes(targetSeason, targetEpisode)
            val nonSample = pool.filterNot { SAMPLE_REGEX.containsMatchIn(it.path) }.ifEmpty { pool }
            val epMatch = nonSample.firstOrNull { f -> epPatterns.any { it.containsMatchIn(f.path) } }
            if (epMatch != null) return TorrentFileSelectionResult(selectedFile = epMatch)
        }

        // 3. Explicit filename hint
        if (!requestedFileName.isNullOrBlank()) {
            val wantedBase = requestedFileName.substringAfterLast('/').substringAfterLast('\\')
            val match = pool.firstOrNull {
                it.fileName.equals(wantedBase, ignoreCase = true)
            } ?: pool.firstOrNull {
                it.path.contains(wantedBase, ignoreCase = true) || wantedBase.contains(it.fileName, ignoreCase = true)
            }
            if (match != null) return TorrentFileSelectionResult(selectedFile = match)
        }

        // 4. Largest non-sample playable video file
        val best = pool
            .filterNot { SAMPLE_REGEX.containsMatchIn(it.path) }
            .maxByOrNull { it.sizeBytes }
            ?: pool.maxByOrNull { it.sizeBytes }
            ?: files.maxByOrNull { it.sizeBytes }

        return if (best != null) {
            TorrentFileSelectionResult(selectedFile = best)
        } else {
            TorrentFileSelectionResult(
                errorCode = TorrentErrorCode.VIDEO_FILE_UNAVAILABLE,
                errorMessage = "Could not select a playable video file."
            )
        }
    }

    private fun buildEpisodeRegexes(season: Int, episode: Int): List<Regex> {
        val s2 = season.toString().padStart(2, '0')
        val e2 = episode.toString().padStart(2, '0')
        return listOf(
            Regex("""(?i)\bS0?$season\s*[._\- ]?\s*E0?$episode\b"""),
            Regex("""(?i)\bS${s2}E${e2}\b"""),
            Regex("""(?i)\b${season}x0?$episode\b"""),
            Regex("""(?i)\b(?:ep|episode)\s*0?$episode\b""")
        )
    }

    private fun isSupportedTrackerScheme(tr: String): Boolean {
        return tr.startsWith("udp://", ignoreCase = true) ||
            tr.startsWith("http://", ignoreCase = true) ||
            tr.startsWith("https://", ignoreCase = true) ||
            tr.startsWith("ws://", ignoreCase = true) ||
            tr.startsWith("wss://", ignoreCase = true)
    }

    private fun parseQueryPairsPreservingOrder(magnetUri: String): List<Pair<String, String>> {
        val query = magnetUri.substringAfter('?', "")
        if (query.isBlank()) return emptyList()
        return query.split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null
            else part.substring(0, eq) to part.substring(eq + 1)
        }
    }

    private fun decodeSafe(value: String): String? {
        return runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrNull()
    }

    private fun encodeOnce(value: String): String {
        val decoded = decodeSafe(value) ?: value
        return URLEncoder.encode(decoded, StandardCharsets.UTF_8.name()).replace("+", "%20")
    }
}
