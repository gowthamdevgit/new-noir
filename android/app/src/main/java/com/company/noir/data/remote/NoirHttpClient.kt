package com.company.noir.data.remote

import com.company.noir.core.StreamResponseValidator
import com.company.noir.core.UrlValidator
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

data class HttpResponseData(
    val statusCode: Int,
    val contentType: String?,
    val body: String,
    val finalUrl: String
)

class NoirHttpClient(
    val okHttp: OkHttpClient = defaultClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun getResponse(
        url: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): HttpResponseData = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid) {
            throw IOException(validation.reason ?: "Blocked URL")
        }
        val request = Request.Builder()
            .url(validation.normalizedUrl!!)
            .header("User-Agent", "NOIR-Android/1.0")
            .header("Accept", "application/json, */*;q=0.8")
            .apply {
                headers.forEach { (k, v) -> header(k, v) }
            }
            .get()
            .build()

        okHttp.newCall(request).execute().use { response ->
            HttpResponseData(
                statusCode = response.code,
                contentType = response.header("Content-Type"),
                body = response.body?.string().orEmpty(),
                finalUrl = response.request.url.toString()
            )
        }
    }

    suspend fun getString(
        url: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): String {
        val res = getResponse(url, headers = headers, allowLan = allowLan)
        if (res.statusCode !in 200..299) {
            throw IOException("HTTP ${res.statusCode}")
        }
        return res.body
    }

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid) {
            throw IOException(validation.reason ?: "Blocked URL")
        }
        val request = Request.Builder()
            .url(validation.normalizedUrl!!)
            .header("User-Agent", "NOIR-Android/1.0")
            .header("Content-Type", "application/json")
            .apply {
                headers.forEach { (k, v) -> header(k, v) }
            }
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            response.body?.string().orEmpty()
        }
    }

    suspend fun probeStreamHealth(
        url: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): Pair<String, Long> {
        val dummy = StreamSource(
            id = "probe",
            providerId = "probe",
            providerName = "probe",
            title = "probe",
            url = url,
            isDirectPlayable = true,
            headers = headers
        )
        val report = probeStreamDetailed(dummy, allowLan)
        val legacyStatus = when (report.state) {
            StreamHealthState.EXCELLENT,
            StreamHealthState.AVAILABLE,
            StreamHealthState.P2P_AVAILABLE,
            StreamHealthState.METADATA_VERIFIED,
            StreamHealthState.PEERS_CONNECTED,
            StreamHealthState.READY_TO_BUFFER,
            StreamHealthState.BUFFERING,
            StreamHealthState.SLOW -> "ok"
            StreamHealthState.UNSTABLE,
            StreamHealthState.STALLED,
            StreamHealthState.UNKNOWN -> "dead"
            StreamHealthState.UNSUPPORTED -> "invalid_content"
            StreamHealthState.UNAVAILABLE -> when {
                report.statusCode == 401 || report.statusCode == 403 -> "auth_required"
                report.statusCode == 429 -> "rate_limited"
                report.detail?.contains("HTML", true) == true -> "html"
                report.detail?.contains("not", true) == true || report.detail?.contains("Unsupported", true) == true -> "invalid_content"
                else -> "dead"
            }
            StreamHealthState.CHECKING -> "dead"
        }
        return legacyStatus to (report.latencyMs ?: 0L)
    }

    suspend fun probeStreamDetailed(
        stream: StreamSource,
        allowLan: Boolean = false
    ): StreamHealthReport = withContext(Dispatchers.IO) {
        val rawUrl = stream.url?.trim().orEmpty()
        val validation = UrlValidator.validateHttpUrl(rawUrl, allowLan = allowLan)
        if (!validation.isValid) {
            return@withContext StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                detail = validation.reason ?: "Invalid URL",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }
        val targetUrl = validation.normalizedUrl!!
        val start = System.currentTimeMillis()

        val isLikelyHls = stream.format == StreamFormat.HLS ||
            targetUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        val isLikelyDash = stream.format == StreamFormat.DASH ||
            targetUrl.substringBefore('?').endsWith(".mpd", ignoreCase = true)

        try {
            if (isLikelyHls) {
                return@withContext probeHlsStream(targetUrl, stream.headers, allowLan, start)
            }
            if (isLikelyDash) {
                return@withContext probeDashStream(targetUrl, stream.headers, allowLan, start)
            }

            // 1. Try lightweight HEAD first where reliable
            val headOutcome = executeWithSafeRedirects(
                url = targetUrl,
                headers = stream.headers,
                method = "HEAD",
                rangeHeader = null,
                allowLan = allowLan
            ) { resp, finalUrl ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val code = resp.code
                val ct = resp.header("Content-Type")?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()
                val contentLength = resp.header("Content-Length")?.toLongOrNull()

                when {
                    code in listOf(401, 403, 404, 410, 429) -> {
                        // Some CDNs reject HEAD with 403/405 while allowing Range GET
                        if (code == 403) {
                            null
                        } else {
                            StreamHealthReport(
                                state = StreamHealthState.UNAVAILABLE,
                                latencyMs = elapsed,
                                statusCode = code,
                                detail = httpErrorDetail(code),
                                checkedAtEpochMs = System.currentTimeMillis()
                            )
                        }
                    }
                    code in listOf(400, 405, 501) -> null // fallback to bounded Range GET
                    code in 200..299 || code == 206 -> {
                        if (ct.contains("mpegurl")) {
                            null // handle as HLS manifest
                        } else if (ct.contains("dash+xml")) {
                            null // handle as DASH manifest
                        } else if (ct.contains("text/html") || ct.startsWith("image/") || ct == "application/json") {
                            StreamHealthReport(
                                state = StreamHealthState.UNAVAILABLE,
                                latencyMs = elapsed,
                                statusCode = code,
                                detail = "Returned non-media response ($ct)",
                                checkedAtEpochMs = System.currentTimeMillis()
                            )
                        } else if (contentLength == 0L) {
                            StreamHealthReport(
                                state = StreamHealthState.UNAVAILABLE,
                                latencyMs = elapsed,
                                statusCode = code,
                                detail = "Empty 0-byte media file",
                                checkedAtEpochMs = System.currentTimeMillis()
                            )
                        } else if (ct.startsWith("video/") || ct.startsWith("audio/")) {
                            StreamHealthReport(
                                state = classifyLatencyState(elapsed),
                                latencyMs = elapsed,
                                statusCode = code,
                                detail = "Verified via HEAD ($ct)",
                                checkedAtEpochMs = System.currentTimeMillis()
                            )
                        } else {
                            // Ambiguous Content-Type (empty, octet-stream, text/plain) -> verify bytes with Range GET
                            null
                        }
                    }
                    else -> null
                }
            }
            if (headOutcome != null) return@withContext headOutcome

            // 2. Fallback to bounded GET Range (first 2048 bytes only)
            executeWithSafeRedirects(
                url = targetUrl,
                headers = stream.headers,
                method = "GET",
                rangeHeader = "bytes=0-2047",
                allowLan = allowLan
            ) { resp, finalUrl ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val code = resp.code
                val ct = resp.header("Content-Type")
                val ctNorm = ct?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()

                if (ctNorm.contains("mpegurl")) {
                    val bodyText = readBoundedBytes(resp, 64 * 1024).toString(Charsets.UTF_8)
                    return@executeWithSafeRedirects evaluateHlsBody(bodyText, finalUrl, stream.headers, allowLan, start)
                }
                if (ctNorm.contains("dash+xml")) {
                    val bodyText = readBoundedBytes(resp, 64 * 1024).toString(Charsets.UTF_8)
                    return@executeWithSafeRedirects evaluateDashBody(bodyText, finalUrl, stream.headers, allowLan, start)
                }

                val bytes = readBoundedBytes(resp, 2048)
                val snippet = if (bytes.isNotEmpty()) String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8) else ""

                if (snippet.trimStart().startsWith("#EXTM3U")) {
                    val fullPlaylist = if (bytes.size < 2048) snippet else String(bytes, Charsets.UTF_8)
                    return@executeWithSafeRedirects evaluateHlsBody(fullPlaylist, finalUrl, stream.headers, allowLan, start)
                }

                val assessment = StreamResponseValidator.assessProbeResponse(
                    httpStatus = code,
                    contentType = ct,
                    bodySnippet = snippet,
                    url = finalUrl
                )
                if (!assessment.isPlayableMedia) {
                    return@executeWithSafeRedirects StreamHealthReport(
                        state = StreamHealthState.UNAVAILABLE,
                        latencyMs = elapsed,
                        statusCode = code,
                        detail = assessment.reason,
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                }
                if (bytes.isEmpty()) {
                    return@executeWithSafeRedirects StreamHealthReport(
                        state = StreamHealthState.UNAVAILABLE,
                        latencyMs = elapsed,
                        statusCode = code,
                        detail = "Empty media response body",
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                }
                if (ctNorm == "application/octet-stream" || ctNorm.isEmpty()) {
                    val looksTextError = snippet.trimStart().startsWith("{") ||
                        snippet.trimStart().startsWith("<")
                    if (looksTextError) {
                        return@executeWithSafeRedirects StreamHealthReport(
                            state = StreamHealthState.UNAVAILABLE,
                            latencyMs = elapsed,
                            statusCode = code,
                            detail = "Returned markup/JSON instead of media bytes",
                            checkedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                }

                StreamHealthReport(
                    state = classifyLatencyState(elapsed),
                    latencyMs = elapsed,
                    statusCode = code,
                    detail = if (code == 206) "Range media verified (${elapsed}ms)" else "Media header verified (${elapsed}ms)",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
        } catch (_: SocketTimeoutException) {
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            StreamHealthReport(
                state = StreamHealthState.UNSTABLE,
                latencyMs = elapsed,
                detail = "Connection timed out",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        } catch (e: IOException) {
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = elapsed,
                detail = e.message?.take(80) ?: "Unreachable host",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                detail = "Probe failed",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }
    }

    private fun probeHlsStream(
        url: String,
        headers: Map<String, String>,
        allowLan: Boolean,
        startMs: Long
    ): StreamHealthReport {
        return executeWithSafeRedirects(url, headers, "GET", null, allowLan) { resp, finalUrl ->
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (resp.code !in 200..299 && resp.code != 206) {
                return@executeWithSafeRedirects StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    latencyMs = elapsed,
                    statusCode = resp.code,
                    detail = httpErrorDetail(resp.code),
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            val body = readBoundedBytes(resp, 64 * 1024).toString(Charsets.UTF_8)
            evaluateHlsBody(body, finalUrl, headers, allowLan, startMs)
        }
    }

    private fun evaluateHlsBody(
        playlistBody: String,
        playlistUrl: String,
        headers: Map<String, String>,
        allowLan: Boolean,
        startMs: Long
    ): StreamHealthReport {
        val inspection = StreamResponseValidator.assessHlsManifest(playlistBody, playlistUrl)
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (!inspection.isValid) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = elapsed,
                detail = inspection.reason,
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }

        val childOrSegUrl = inspection.sampleChildOrSegmentUrl
        if (childOrSegUrl.isNullOrBlank()) {
            return StreamHealthReport(
                state = classifyLatencyState(elapsed),
                latencyMs = elapsed,
                detail = inspection.reason,
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }

        // If master playlist, fetch child media playlist (bounded) then sample segment
        val segmentUrl = if (inspection.isMasterPlaylist) {
            runCatching {
                executeWithSafeRedirects(childOrSegUrl, headers, "GET", null, allowLan) { childResp, childFinal ->
                    if (childResp.code !in 200..299) null
                    else {
                        val childText = readBoundedBytes(childResp, 64 * 1024).toString(Charsets.UTF_8)
                        StreamResponseValidator.assessHlsManifest(childText, childFinal)
                            .takeIf { it.isValid }?.sampleChildOrSegmentUrl
                    }
                }
            }.getOrNull()
        } else {
            childOrSegUrl
        }

        if (segmentUrl.isNullOrBlank()) {
            val totalElapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return StreamHealthReport(
                state = StreamHealthState.UNSTABLE,
                latencyMs = totalElapsed,
                detail = "HLS master valid, variant playlist unavailable",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }

        val segOk = runCatching {
            executeWithSafeRedirects(segmentUrl, headers, "GET", "bytes=0-1023", allowLan) { segResp, segFinal ->
                val segBytes = readBoundedBytes(segResp, 1024)
                val segSnippet = if (segBytes.isNotEmpty()) String(segBytes, 0, minOf(segBytes.size, 256), Charsets.UTF_8) else ""
                val assess = StreamResponseValidator.assessProbeResponse(
                    httpStatus = segResp.code,
                    contentType = segResp.header("Content-Type"),
                    bodySnippet = segSnippet,
                    url = segFinal
                )
                assess.isPlayableMedia && segBytes.isNotEmpty()
            }
        }.getOrDefault(false)

        val totalElapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return if (segOk) {
            StreamHealthReport(
                state = classifyLatencyState(totalElapsed),
                latencyMs = totalElapsed,
                statusCode = 200,
                detail = "HLS manifest & sample segment verified",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        } else {
            StreamHealthReport(
                state = StreamHealthState.UNSTABLE,
                latencyMs = totalElapsed,
                detail = "HLS manifest valid, sample segment check failed",
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }
    }

    private fun probeDashStream(
        url: String,
        headers: Map<String, String>,
        allowLan: Boolean,
        startMs: Long
    ): StreamHealthReport {
        return executeWithSafeRedirects(url, headers, "GET", null, allowLan) { resp, finalUrl ->
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (resp.code !in 200..299 && resp.code != 206) {
                return@executeWithSafeRedirects StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    latencyMs = elapsed,
                    statusCode = resp.code,
                    detail = httpErrorDetail(resp.code),
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
            val body = readBoundedBytes(resp, 64 * 1024).toString(Charsets.UTF_8)
            evaluateDashBody(body, finalUrl, headers, allowLan, startMs)
        }
    }

    private fun evaluateDashBody(
        mpdBody: String,
        mpdUrl: String,
        headers: Map<String, String>,
        allowLan: Boolean,
        startMs: Long
    ): StreamHealthReport {
        val inspection = StreamResponseValidator.assessDashManifest(mpdBody, mpdUrl)
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (!inspection.isValid) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = elapsed,
                detail = inspection.reason,
                checkedAtEpochMs = System.currentTimeMillis()
            )
        }
        val initUrl = inspection.sampleChildOrSegmentUrl
        if (!initUrl.isNullOrBlank()) {
            val initOk = runCatching {
                executeWithSafeRedirects(initUrl, headers, "GET", "bytes=0-1023", allowLan) { segResp, segFinal ->
                    val segBytes = readBoundedBytes(segResp, 1024)
                    val snippet = if (segBytes.isNotEmpty()) String(segBytes, 0, minOf(segBytes.size, 256), Charsets.UTF_8) else ""
                    StreamResponseValidator.assessProbeResponse(
                        httpStatus = segResp.code,
                        contentType = segResp.header("Content-Type"),
                        bodySnippet = snippet,
                        url = segFinal
                    ).isPlayableMedia
                }
            }.getOrDefault(false)
            val totalElapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return if (initOk) {
                StreamHealthReport(
                    state = classifyLatencyState(totalElapsed),
                    latencyMs = totalElapsed,
                    statusCode = 200,
                    detail = "DASH MPD & initialization verified",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            } else {
                StreamHealthReport(
                    state = StreamHealthState.UNSTABLE,
                    latencyMs = totalElapsed,
                    detail = "DASH MPD valid, initialization probe failed",
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
        }
        return StreamHealthReport(
            state = classifyLatencyState(elapsed),
            latencyMs = elapsed,
            statusCode = 200,
            detail = "DASH MPD manifest verified",
            checkedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun <T> executeWithSafeRedirects(
        url: String,
        headers: Map<String, String>,
        method: String,
        rangeHeader: String?,
        allowLan: Boolean,
        block: (Response, String) -> T
    ): T {
        var currentUrl = url
        val maxRedirects = 5
        for (hop in 0..maxRedirects) {
            val validation = UrlValidator.validateHttpUrl(currentUrl, allowLan = allowLan)
            if (!validation.isValid) {
                throw IOException(validation.reason ?: "Blocked redirect target")
            }
            val builder = Request.Builder()
                .url(validation.normalizedUrl!!)
                .header("User-Agent", "NOIR-Android/1.0")
                .apply {
                    if (rangeHeader != null) header("Range", rangeHeader)
                    headers.forEach { (k, v) -> header(k, v) }
                }
            if (method == "HEAD") {
                builder.head()
            } else {
                builder.get()
            }
            val resp = probeOkHttp.newCall(builder.build()).execute()
            if (resp.code in listOf(301, 302, 303, 307, 308)) {
                val location = resp.header("Location")
                resp.close()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
                continue
            }
            return resp.use { block(it, currentUrl) }
        }
        throw IOException("Too many redirects")
    }

    private fun readBoundedBytes(response: Response, maxBytes: Int): ByteArray {
        val stream = response.body?.byteStream() ?: return ByteArray(0)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(minOf(4096, maxBytes))
        var total = 0
        while (total < maxBytes) {
            val read = runCatching { stream.read(buf, 0, minOf(buf.size, maxBytes - total)) }.getOrDefault(-1)
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun classifyLatencyState(elapsedMs: Long): StreamHealthState = when {
        elapsedMs < 700L -> StreamHealthState.EXCELLENT
        elapsedMs < 2000L -> StreamHealthState.AVAILABLE
        else -> StreamHealthState.SLOW
    }

    private fun httpErrorDetail(code: Int): String = when (code) {
        401, 403 -> "Authentication required (HTTP $code)"
        404, 410 -> "Expired or missing stream (HTTP $code)"
        429 -> "Rate limit reached (HTTP 429)"
        else -> "HTTP $code"
    }

    val probeOkHttp: OkHttpClient by lazy {
        okHttp.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
