package com.company.noir.data.remote

import com.company.noir.core.StreamResponseValidator
import com.company.noir.core.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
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
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid) return@withContext ("dead" to 0L)
        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url(validation.normalizedUrl!!)
                .header("User-Agent", "NOIR-Android/1.0")
                .header("Range", "bytes=0-1023")
                .apply {
                    headers.forEach { (k, v) -> header(k, v) }
                }
                .get()
                .build()
            okHttp.newCall(request).execute().use { response ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val ct = response.header("Content-Type")
                val snippetBytes = ByteArray(512)
                val readCount = runCatching {
                    response.body?.byteStream()?.read(snippetBytes) ?: 0
                }.getOrDefault(0)
                val snippet = if (readCount > 0) String(snippetBytes, 0, readCount, Charsets.UTF_8) else ""
                val assessment = StreamResponseValidator.assessProbeResponse(
                    httpStatus = response.code,
                    contentType = ct,
                    bodySnippet = snippet,
                    url = response.request.url.toString()
                )
                assessment.status to elapsed
            }
        } catch (_: Exception) {
            "dead" to (System.currentTimeMillis() - start)
        }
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
