package com.company.noir.core

import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.random.Random

data class TorrentScrapeResult(
    val seeders: Int,
    val leechers: Int,
    val completed: Int
)

data class TorrentFileInspection(
    val isValidBencode: Boolean,
    val fileNames: List<String> = emptyList(),
    val matchingFilePresent: Boolean = true,
    val reason: String? = null
)

object BencodeInspector {
    private class Cursor(val data: ByteArray, var pos: Int = 0)

    fun parseTorrentInfo(bytes: ByteArray, requestedFileIdx: Int?, requestedFileName: String?): TorrentFileInspection {
        if (bytes.isEmpty() || bytes[0].toInt().toChar() != 'd') {
            return TorrentFileInspection(isValidBencode = false, reason = "Not a valid bencoded torrent file")
        }
        val root = runCatching { readValue(Cursor(bytes)) as? Map<*, *> }.getOrNull()
            ?: return TorrentFileInspection(isValidBencode = false, reason = "Malformed torrent metadata")
        val info = root["info"] as? Map<*, *>
            ?: return TorrentFileInspection(isValidBencode = false, reason = "Missing info dictionary")

        val multiFiles = info["files"] as? List<*>
        val names = if (multiFiles != null) {
            multiFiles.mapNotNull { entry ->
                val dict = entry as? Map<*, *> ?: return@mapNotNull null
                val pathParts = (dict["path"] as? List<*>)?.mapNotNull { part ->
                    (part as? ByteArray)?.toString(StandardCharsets.UTF_8)
                }.orEmpty()
                pathParts.joinToString("/").takeIf { it.isNotBlank() }
            }
        } else {
            val singleName = (info["name"] as? ByteArray)?.toString(StandardCharsets.UTF_8)
            listOfNotNull(singleName?.takeIf { it.isNotBlank() })
        }

        if (names.isEmpty()) {
            return TorrentFileInspection(isValidBencode = false, reason = "Torrent contains no files")
        }

        val matchesIdx = requestedFileIdx == null || requestedFileIdx in names.indices
        val matchesName = requestedFileName.isNullOrBlank() ||
            names.any { it.contains(requestedFileName, ignoreCase = true) || requestedFileName.contains(it.substringAfterLast('/'), ignoreCase = true) }

        return TorrentFileInspection(
            isValidBencode = true,
            fileNames = names,
            matchingFilePresent = matchesIdx && matchesName,
            reason = when {
                !matchesIdx -> "Requested fileIdx $requestedFileIdx missing in torrent (${names.size} files)"
                !matchesName -> "Requested media file not found in torrent"
                else -> "Verified torrent file metadata (${names.size} file${if (names.size == 1) "" else "s"})"
            }
        )
    }

    fun parseHttpScrapeResponse(bytes: ByteArray, infoHash20: ByteArray): TorrentScrapeResult? {
        if (bytes.isEmpty() || bytes[0].toInt().toChar() != 'd') return null
        val root = runCatching { readValue(Cursor(bytes)) as? Map<*, *> }.getOrNull() ?: return null
        val files = root["files"] as? Map<*, *> ?: return null
        val entry = files.entries.firstOrNull { (k, _) ->
            k is ByteArray && k.contentEquals(infoHash20)
        }?.value as? Map<*, *> ?: files.values.firstOrNull() as? Map<*, *> ?: return null

        val complete = (entry["complete"] as? Long)?.toInt() ?: 0
        val incomplete = (entry["incomplete"] as? Long)?.toInt() ?: 0
        val downloaded = (entry["downloaded"] as? Long)?.toInt() ?: 0
        return TorrentScrapeResult(seeders = complete, leechers = incomplete, completed = downloaded)
    }

    private fun readValue(c: Cursor): Any? {
        if (c.pos >= c.data.size) return null
        return when (val ch = c.data[c.pos].toInt().toChar()) {
            'i' -> {
                c.pos++
                val end = findByte(c, 'e'.code.toByte())
                val num = String(c.data, c.pos, end - c.pos, StandardCharsets.US_ASCII).toLong()
                c.pos = end + 1
                num
            }
            'l' -> {
                c.pos++
                val list = mutableListOf<Any?>()
                while (c.pos < c.data.size && c.data[c.pos].toInt().toChar() != 'e') {
                    list.add(readValue(c))
                }
                if (c.pos < c.data.size) c.pos++
                list
            }
            'd' -> {
                c.pos++
                val map = LinkedHashMap<Any, Any?>()
                while (c.pos < c.data.size && c.data[c.pos].toInt().toChar() != 'e') {
                    val keyBytes = readValue(c) as? ByteArray ?: break
                    val keyStr = keyBytes.toString(StandardCharsets.UTF_8)
                    val valObj = readValue(c)
                    // Store both String (for named dicts like info/files) and ByteArray (for binary 20-byte hashes)
                    map[keyStr] = valObj
                    map[keyBytes] = valObj
                }
                if (c.pos < c.data.size) c.pos++
                map
            }
            in '0'..'9' -> {
                val colon = findByte(c, ':'.code.toByte())
                val len = String(c.data, c.pos, colon - c.pos, StandardCharsets.US_ASCII).toInt()
                val start = colon + 1
                val safeEnd = (start + len).coerceAtMost(c.data.size)
                val slice = c.data.copyOfRange(start, safeEnd)
                c.pos = safeEnd
                slice
            }
            else -> null
        }
    }

    private fun findByte(c: Cursor, target: Byte): Int {
        var i = c.pos
        while (i < c.data.size && c.data[i] != target) i++
        return i
    }
}

object TorrentHealthChecker {

    private val FALLBACK_TRACKERS = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce"
    )

    suspend fun checkTorrentHealth(
        stream: StreamSource,
        probeClient: OkHttpClient,
        allowLan: Boolean = false
    ): StreamHealthReport = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val now = start

        val extractedHash = stream.infoHash?.takeIf { UrlValidator.isValidInfoHash(it) }
            ?: UrlValidator.extractMagnetInfoHash(stream.url)

        val isDotTorrentUrl = stream.url?.substringBefore('?')?.substringBefore('#')
            ?.endsWith(".torrent", ignoreCase = true) == true

        if (extractedHash == null && !isDotTorrentUrl) {
            return@withContext StreamHealthReport(
                state = StreamHealthState.UNSUPPORTED,
                detail = "Invalid or missing torrent infoHash / magnet format",
                checkedAtEpochMs = now
            )
        }

        // If `.torrent` HTTP URL, validate bounded bencoded metadata & selected file entry
        var torrentMetaVerified = false
        if (isDotTorrentUrl && !stream.url.isNullOrBlank()) {
            val validation = UrlValidator.validateHttpUrl(stream.url, allowLan = allowLan)
            if (!validation.isValid) {
                return@withContext StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    detail = validation.reason ?: "Blocked torrent URL",
                    checkedAtEpochMs = now
                )
            }
            val metaOutcome = withTimeoutOrNull(4_500L) {
                inspectRemoteTorrentFile(stream.url, stream.headers, probeClient, stream.fileIdx, stream.fileName)
            }
            if (metaOutcome == null) {
                // Metadata request timed out — keep P2P playable/unknown rather than marking dead!
                return@withContext StreamHealthReport(
                    state = if (extractedHash != null) StreamHealthState.P2P_AVAILABLE else StreamHealthState.UNKNOWN,
                    latencyMs = System.currentTimeMillis() - start,
                    seedersCount = stream.seeders,
                    detail = "Metadata check timed out · ready for internal engine",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            if (!metaOutcome.isValidBencode || !metaOutcome.matchingFilePresent) {
                return@withContext StreamHealthReport(
                    state = if (!metaOutcome.isValidBencode) StreamHealthState.UNSUPPORTED else StreamHealthState.UNAVAILABLE,
                    latencyMs = System.currentTimeMillis() - start,
                    detail = metaOutcome.reason ?: "Invalid torrent metadata",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            torrentMetaVerified = true
        }

        val infoHashBytes = extractedHash?.let { decodeInfoHash20(it) }
        val trackers = extractTrackerUrls(stream)
        val scrapeResults = if (infoHashBytes != null && trackers.isNotEmpty()) {
            scrapeTrackersLightweight(trackers.take(3), infoHashBytes, probeClient)
        } else {
            emptyList()
        }

        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        val maxSeeders = scrapeResults.maxOfOrNull { it.seeders } ?: stream.seeders
        val totalPeers = scrapeResults.maxOfOrNull { it.seeders + it.leechers }

        return@withContext when {
            stream.isCached && (extractedHash != null || torrentMetaVerified) -> {
                StreamHealthReport(
                    state = StreamHealthState.READY_TO_BUFFER,
                    latencyMs = elapsed,
                    seedersCount = maxSeeders,
                    peerCount = totalPeers,
                    detail = buildString {
                        append("Cached debrid torrent")
                        if (maxSeeders != null && maxSeeders > 0) append(" · $maxSeeders seeders")
                    },
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            scrapeResults.isNotEmpty() -> {
                val bestSeeders = scrapeResults.maxOf { it.seeders }
                val bestPeers = scrapeResults.maxOf { it.seeders + it.leechers }
                when {
                    bestSeeders >= 5 && torrentMetaVerified -> StreamHealthReport(
                        state = StreamHealthState.READY_TO_BUFFER,
                        latencyMs = elapsed,
                        seedersCount = bestSeeders,
                        peerCount = bestPeers,
                        detail = "Metadata verified · $bestSeeders seeders · $bestPeers peers",
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                    bestSeeders >= 2 -> StreamHealthReport(
                        state = StreamHealthState.PEERS_CONNECTED,
                        latencyMs = elapsed,
                        seedersCount = bestSeeders,
                        peerCount = bestPeers,
                        detail = "Tracker verified · $bestSeeders seeders · $bestPeers peers",
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                    bestSeeders == 1 || bestPeers > 0 -> StreamHealthReport(
                        state = StreamHealthState.P2P_AVAILABLE,
                        latencyMs = elapsed,
                        seedersCount = bestSeeders,
                        peerCount = bestPeers,
                        detail = "Low swarm ($bestSeeders seeder, $bestPeers peers)",
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                    else -> StreamHealthReport(
                        state = StreamHealthState.STALLED,
                        latencyMs = elapsed,
                        seedersCount = 0,
                        peerCount = 0,
                        detail = "Stalled (0 active peers reported by tracker)",
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                }
            }
            torrentMetaVerified -> {
                StreamHealthReport(
                    state = StreamHealthState.METADATA_VERIFIED,
                    latencyMs = elapsed,
                    seedersCount = stream.seeders,
                    detail = "Torrent metadata & target file verified",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            stream.seeders != null && stream.seeders > 0 -> {
                StreamHealthReport(
                    state = StreamHealthState.P2P_AVAILABLE,
                    latencyMs = elapsed,
                    seedersCount = stream.seeders,
                    detail = "P2P ready (${stream.seeders} reported seeders · tracker UDP unreachable)",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            else -> {
                // Valid hash/magnet whose UDP scrape timed out is still P2P_AVAILABLE for internal DHT
                StreamHealthReport(
                    state = if (extractedHash != null) StreamHealthState.P2P_AVAILABLE else StreamHealthState.UNKNOWN,
                    latencyMs = elapsed,
                    detail = "P2P DHT ready (tracker scrape timed out)",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
        }
    }

    private fun inspectRemoteTorrentFile(
        url: String,
        headers: Map<String, String>,
        client: OkHttpClient,
        fileIdx: Int?,
        fileName: String?
    ): TorrentFileInspection {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "NOIR-Android/1.0")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return TorrentFileInspection(
                        isValidBencode = false,
                        reason = "HTTP ${resp.code} fetching .torrent metadata"
                    )
                }
                val stream = resp.body?.byteStream()
                    ?: return TorrentFileInspection(isValidBencode = false, reason = "Empty torrent metadata")
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                val maxBytes = 512 * 1024
                while (total < maxBytes) {
                    val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
                BencodeInspector.parseTorrentInfo(out.toByteArray(), fileIdx, fileName)
            }
        } catch (_: Exception) {
            TorrentFileInspection(isValidBencode = false, reason = "Failed reading .torrent metadata")
        }
    }

    fun extractTrackerUrls(stream: StreamSource): List<String> {
        val fromMagnet = stream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }?.let { magnet ->
            Regex("""[?&]tr=([^&]+)""", RegexOption.IGNORE_CASE)
                .findAll(magnet)
                .mapNotNull { m ->
                    runCatching { URLDecoder.decode(m.groupValues[1], StandardCharsets.UTF_8.name()) }.getOrNull()
                }.toList()
        }.orEmpty()
        val fromSources = stream.trackerUrls
            .map { it.removePrefix("tracker:").trim() }
            .filter { it.startsWith("udp://", true) || it.startsWith("http://", true) || it.startsWith("https://", true) }
        val combined = (fromMagnet + fromSources).distinct()
        return combined.ifEmpty { FALLBACK_TRACKERS }
    }

    private suspend fun scrapeTrackersLightweight(
        trackers: List<String>,
        infoHash20: ByteArray,
        client: OkHttpClient
    ): List<TorrentScrapeResult> {
        val results = mutableListOf<TorrentScrapeResult>()
        for (tr in trackers) {
            val res = withTimeoutOrNull(2_400L) {
                when {
                    tr.startsWith("udp://", ignoreCase = true) -> scrapeUdpTracker(tr, infoHash20)
                    tr.startsWith("http://", true) || tr.startsWith("https://", true) ->
                        scrapeHttpTracker(tr, infoHash20, client)
                    else -> null
                }
            }
            if (res != null) {
                results.add(res)
                if (res.seeders >= 10) break
            }
        }
        return results
    }

    private fun scrapeHttpTracker(
        trackerUrl: String,
        infoHash20: ByteArray,
        client: OkHttpClient
    ): TorrentScrapeResult? {
        val idx = trackerUrl.lastIndexOf("/announce")
        if (idx < 0) return null
        val scrapeBase = trackerUrl.substring(0, idx) + "/scrape" + trackerUrl.substring(idx + "/announce".length)
        val encodedHash = buildString {
            infoHash20.forEach { b ->
                val unsigned = b.toInt() and 0xFF
                append('%')
                append(unsigned.toString(16).padStart(2, '0').uppercase(Locale.US))
            }
        }
        val sep = if ('?' in scrapeBase) '&' else '?'
        val url = "$scrapeBase${sep}info_hash=$encodedHash"
        if (!UrlValidator.validateHttpUrl(url, allowLan = false).isValid) return null

        return try {
            val req = Request.Builder().url(url).header("User-Agent", "NOIR-Android/1.0").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                BencodeInspector.parseHttpScrapeResponse(bytes, infoHash20)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scrapeUdpTracker(trackerUrl: String, infoHash20: ByteArray): TorrentScrapeResult? {
        val uri = runCatching { URI(trackerUrl) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val port = uri.port.takeIf { it in 1..65535 } ?: 80
        return try {
            val address = InetAddress.getByName(host)
            DatagramSocket().use { socket ->
                socket.soTimeout = 1_800
                val txId1 = Random.nextInt()
                val connectReq = ByteBuffer.allocate(16)
                    .putLong(0x41727101980L) // magic constant
                    .putInt(0) // action: connect
                    .putInt(txId1)
                    .array()
                socket.send(DatagramPacket(connectReq, connectReq.size, address, port))

                val connectBuf = ByteArray(16)
                val connectRespPkt = DatagramPacket(connectBuf, connectBuf.size)
                socket.receive(connectRespPkt)
                val connectResp = ByteBuffer.wrap(connectBuf)
                if (connectResp.int != 0 || connectResp.int != txId1) return null
                val connectionId = connectResp.long

                val txId2 = Random.nextInt()
                val scrapeReq = ByteBuffer.allocate(36)
                    .putLong(connectionId)
                    .putInt(2) // action: scrape
                    .putInt(txId2)
                    .put(infoHash20)
                    .array()
                socket.send(DatagramPacket(scrapeReq, scrapeReq.size, address, port))

                val scrapeBuf = ByteArray(20)
                val scrapeRespPkt = DatagramPacket(scrapeBuf, scrapeBuf.size)
                socket.receive(scrapeRespPkt)
                if (scrapeRespPkt.length < 20) return null
                val scrapeResp = ByteBuffer.wrap(scrapeBuf)
                if (scrapeResp.int != 2 || scrapeResp.int != txId2) return null
                val seeders = scrapeResp.int.coerceAtLeast(0)
                val completed = scrapeResp.int.coerceAtLeast(0)
                val leechers = scrapeResp.int.coerceAtLeast(0)
                TorrentScrapeResult(seeders = seeders, leechers = leechers, completed = completed)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeInfoHash20(hash: String): ByteArray? {
        val clean = hash.trim()
        if (clean.length == 40 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return ByteArray(20) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }
        if (clean.length == 32) {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
            val upper = clean.uppercase(Locale.US)
            val out = ByteArray(20)
            var buffer = 0
            var bitsLeft = 0
            var idx = 0
            for (ch in upper) {
                val v = alphabet.indexOf(ch)
                if (v < 0) return null
                buffer = (buffer shl 5) or v
                bitsLeft += 5
                if (bitsLeft >= 8) {
                    if (idx < 20) {
                        out[idx++] = ((buffer shr (bitsLeft - 8)) and 0xFF).toByte()
                    }
                    bitsLeft -= 8
                }
            }
            return if (idx == 20) out else null
        }
        return null
    }
}
