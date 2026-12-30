package com.company.noir.core

import android.util.Log
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class ExtensionHealthStatus(val label: String) {
    WORKING("Working"),
    ONLINE("Online"),
    CONFIG_REQUIRED("Config Required"),
    AUTH_REQUIRED("Auth Required"),
    ACCESS_DENIED("Access Denied"),
    RATE_LIMITED("Rate Limited"),
    OFFLINE("Offline"),
    INVALID_MANIFEST("Invalid Manifest"),
    SERVER_ERROR("Server Error"),
    NO_RESULTS("No Results"),
    CHECKING("Checking"),
    NOT_TESTED("Not Tested"),
    DISABLED("Disabled");

    val needsAttention: Boolean
        get() = this in setOf(CONFIG_REQUIRED, AUTH_REQUIRED, ACCESS_DENIED, RATE_LIMITED, NO_RESULTS)

    val isBrokenOrOffline: Boolean
        get() = this in setOf(OFFLINE, INVALID_MANIFEST, SERVER_ERROR)
}

data class ExtensionHealthResult(
    val extensionId: String,
    val status: ExtensionHealthStatus,
    val manifestValid: Boolean = false,
    val functionalTestStatus: String = "Not run",
    val authenticationStatus: String = "Not required",
    val latencyMs: Long = 0L,
    val httpStatusCode: Int? = null,
    val retryAfterSeconds: Long? = null,
    val validStreamCount: Int = 0,
    val supportedResources: List<String> = emptyList(),
    val sanitizedHostname: String = "",
    val diagnosticMessage: String = "",
    val recommendedAction: String = "",
    val checkedAtEpochMs: Long = System.currentTimeMillis(),
    val lastSuccessAtEpochMs: Long? = null,
    val consecutiveFailures: Int = 0
)

/**
 * Multi-stage health checker for Stremio, Nuvio, and M3U/IPTV extensions.
 *
 * Stage 1: URL & network reachability (DNS / SSL / timeout / latency).
 * Stage 2: Manifest JSON validation (id, name, version, string/object resources, behaviorHints).
 * Stage 3: Lightweight functional test (stream / catalog / subtitle / M3U playlist).
 *
 * Never logs API keys, tokens, cookies, or full signed manifest paths.
 */
object ExtensionHealthChecker {

    private val json = Json { ignoreUnknownKeys = true }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val authKeywords = listOf(
        "auth", "unauthorized", "api key", "apikey", "token", "login",
        "sign in", "subscription", "expired", "reinstall", "configure your addon",
        "discord", "donation", "credentials", "invalid key"
    )

    fun sanitizeHost(rawUrl: String): String {
        return runCatching {
            val uri = URI(rawUrl.trim())
            uri.host?.lowercase(Locale.US) ?: "unknown"
        }.getOrDefault("invalid-url")
    }

    suspend fun checkExtension(
        ext: ExtensionItem,
        previous: ExtensionHealthResult? = null
    ): ExtensionHealthResult = withContext(Dispatchers.IO) {
        val host = sanitizeHost(ext.manifestUrl)

        if (!ext.enabled) {
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = ExtensionHealthStatus.DISABLED,
                sanitizedHostname = host,
                diagnosticMessage = "Extension is disabled by user.",
                recommendedAction = "Enable to include in stream discovery.",
                lastSuccessAtEpochMs = previous?.lastSuccessAtEpochMs
            )
        }

        val startMs = System.currentTimeMillis()
        Log.i("NOIR_EXTENSION_CHECK", "Checking ext=${ext.id} host=$host kind=${ext.kind}")

        // Stage 1 & 2: M3U / IPTV playlist validation
        if (ext.kind == ExtensionKind.M3U) {
            return@withContext checkM3uExtension(ext, host, startMs, previous)
        }

        // Normalize Stremio / Nuvio manifest URL
        val manifestUrl = ext.manifestUrl.trim()
        val parsedUri = runCatching { URI(manifestUrl) }.getOrNull()
        if (parsedUri == null || parsedUri.scheme !in setOf("http", "https") || parsedUri.host.isNullOrBlank()) {
            return@withContext failResult(
                ext, host, startMs, previous,
                status = ExtensionHealthStatus.INVALID_MANIFEST,
                message = "Invalid manifest URL format.",
                action = "Verify the URL starts with https:// or http://."
            )
        }

        val manifestResp = executeGet(manifestUrl)
        val manifestLatency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        if (manifestResp.exception != null) {
            return@withContext classifyNetworkFailure(ext, host, manifestLatency, previous, manifestResp.exception)
        }

        val mCode = manifestResp.code
        val mBody = manifestResp.body.orEmpty()
        Log.d("NOIR_MANIFEST", "ext=${ext.id} host=$host http=$mCode latency=${manifestLatency}ms len=${mBody.length}")

        if (mCode !in 200..299) {
            return@withContext classifyHttpError(
                ext, host, manifestLatency, previous,
                code = mCode,
                body = mBody,
                retryAfter = manifestResp.retryAfterSeconds,
                stage = "Manifest"
            )
        }

        val rootObj = runCatching { json.parseToJsonElement(mBody).jsonObject }.getOrNull()
            ?: return@withContext failResult(
                ext, host, manifestLatency, previous,
                status = ExtensionHealthStatus.INVALID_MANIFEST,
                httpCode = mCode,
                message = "Manifest response is not valid JSON.",
                action = "Ensure this URL points directly to a manifest.json endpoint."
            )

        val manifestId = rootObj["id"]?.jsonPrimitive?.content.orEmpty()
        val manifestName = rootObj["name"]?.jsonPrimitive?.content.orEmpty()
        val scrapersArr = rootObj["scrapers"] as? JsonArray
        val providersArr = rootObj["providers"] as? JsonArray

        // Format 1: Nuvio JS Provider Repository (uses scrapers[], no root-level id required)
        if (scrapersArr != null || ext.kind == ExtensionKind.NUVIO && providersArr == null && manifestId.isBlank()) {
            if (manifestName.isBlank() && scrapersArr == null) {
                return@withContext failResult(
                    ext, host, manifestLatency, previous,
                    status = ExtensionHealthStatus.INVALID_MANIFEST,
                    httpCode = mCode,
                    message = "Nuvio manifest missing name or scrapers array.",
                    action = "Verify this URL points to a valid Nuvio manifest.json."
                )
            }
            val list = scrapersArr.orEmpty()
            val validEntries = list.mapNotNull { it as? JsonObject }.filter {
                !it["filename"]?.jsonPrimitive?.content.isNullOrBlank() ||
                    !it["url"]?.jsonPrimitive?.content.isNullOrBlank()
            }
            val enabledCount = validEntries.count {
                it["enabled"]?.jsonPrimitive?.booleanOrNull != false
            }
            val languages = validEntries.flatMap { obj ->
                (obj["contentLanguage"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
            }.distinct()
            val baseDir = manifestUrl.substringBefore('?').substringBeforeLast('/')
            val sampleResolved = validEntries.firstOrNull()?.get("filename")?.jsonPrimitive?.content?.let { fn ->
                if (fn.startsWith("http://", true) || fn.startsWith("https://", true)) fn
                else "$baseDir/${fn.trimStart('/')}"
            }
            Log.i(
                "NOIR_MANIFEST",
                "Parsed Nuvio repo ext=${ext.id} host=$host name='$manifestName' scrapers=${validEntries.size} enabled=$enabledCount langs=${languages.size} sample=${sampleResolved != null}"
            )
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = if (validEntries.isNotEmpty()) ExtensionHealthStatus.WORKING else ExtensionHealthStatus.NO_RESULTS,
                manifestValid = true,
                functionalTestStatus = "Nuvio repo: ${validEntries.size} provider(s) ($enabledCount enabled)",
                authenticationStatus = "Not required",
                latencyMs = manifestLatency,
                httpStatusCode = mCode,
                validStreamCount = validEntries.size,
                supportedResources = listOf("nuvio-js", "scrapers"),
                sanitizedHostname = host,
                diagnosticMessage = if (validEntries.isNotEmpty()) {
                    "Valid Nuvio repository '${manifestName.ifBlank { ext.name }}' with ${validEntries.size} providers ($enabledCount enabled)."
                } else {
                    "Valid Nuvio manifest, but no scrapers were listed."
                },
                recommendedAction = "Ready to use.",
                lastSuccessAtEpochMs = System.currentTimeMillis()
            )
        }

        // Format 2: CB Provider Repository (uses providers[], no root-level id required)
        if (providersArr != null) {
            val validEntries = providersArr.mapNotNull { it as? JsonObject }.filter {
                !it["filename"]?.jsonPrimitive?.content.isNullOrBlank() ||
                    !it["url"]?.jsonPrimitive?.content.isNullOrBlank() ||
                    !it["name"]?.jsonPrimitive?.content.isNullOrBlank()
            }
            val enabledCount = validEntries.count {
                it["enabled"]?.jsonPrimitive?.booleanOrNull != false
            }
            Log.i("NOIR_MANIFEST", "Parsed CB provider repo ext=${ext.id} host=$host name='$manifestName' providers=${validEntries.size} enabled=$enabledCount")
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = if (validEntries.isNotEmpty()) ExtensionHealthStatus.WORKING else ExtensionHealthStatus.NO_RESULTS,
                manifestValid = true,
                functionalTestStatus = "CB repo: ${validEntries.size} provider(s) ($enabledCount enabled)",
                authenticationStatus = "Not required",
                latencyMs = manifestLatency,
                httpStatusCode = mCode,
                validStreamCount = validEntries.size,
                supportedResources = listOf("providers"),
                sanitizedHostname = host,
                diagnosticMessage = if (validEntries.isNotEmpty()) {
                    "Valid provider repository '${manifestName.ifBlank { ext.name }}' with ${validEntries.size} providers ($enabledCount enabled)."
                } else {
                    "Valid provider manifest, but no providers were listed."
                },
                recommendedAction = "Ready to use.",
                lastSuccessAtEpochMs = System.currentTimeMillis()
            )
        }

        // Format 3: Standard Stremio Addon Manifest (requires id + name)
        if (manifestId.isBlank() || manifestName.isBlank()) {
            return@withContext failResult(
                ext, host, manifestLatency, previous,
                status = ExtensionHealthStatus.INVALID_MANIFEST,
                httpCode = mCode,
                message = "Manifest missing required id or name field.",
                action = "Verify this is a compatible Stremio addon manifest."
            )
        }

        val resources = parseDeclaredResources(rootObj["resources"])
        val types = rootObj["types"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.content } ?: ext.types
        val behaviorHints = rootObj["behaviorHints"]?.jsonObject
        val configRequired = behaviorHints?.get("configurationRequired")?.jsonPrimitive?.booleanOrNull == true
        val configurable = behaviorHints?.get("configurable")?.jsonPrimitive?.booleanOrNull == true

        if (configRequired) {
            Log.w("NOIR_PROVIDER_AUTH", "ext=${ext.id} host=$host requires configuration via manifest behaviorHints")
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = ExtensionHealthStatus.CONFIG_REQUIRED,
                manifestValid = true,
                functionalTestStatus = "Skipped (config required)",
                authenticationStatus = "Configuration required",
                latencyMs = manifestLatency,
                httpStatusCode = mCode,
                supportedResources = resources,
                sanitizedHostname = host,
                diagnosticMessage = "This extension requires setup before it can return streams.",
                recommendedAction = "Open the addon's configuration page and update its manifest URL.",
                lastSuccessAtEpochMs = previous?.lastSuccessAtEpochMs,
                consecutiveFailures = (previous?.consecutiveFailures ?: 0) + 1
            )
        }

        // Stage 3: Lightweight functional request
        val baseUrl = manifestUrl.substringBefore("?").removeSuffix("/manifest.json").trimEnd('/')
        val query = manifestUrl.substringAfter("?", "")
        val querySuffix = if (query.isNotBlank()) "?$query" else ""

        val functionalUrl = when {
            "stream" in resources -> {
                val testType = if ("movie" in types) "movie" else types.firstOrNull() ?: "movie"
                val testId = if (testType == "series") "tt0903747:1:1" else "tt0111161"
                "$baseUrl/stream/$testType/$testId.json$querySuffix"
            }
            "catalog" in resources -> {
                val firstCat = rootObj["catalogs"]?.jsonArray?.firstOrNull()?.jsonObject
                val catType = firstCat?.get("type")?.jsonPrimitive?.content ?: "movie"
                val catId = firstCat?.get("id")?.jsonPrimitive?.content ?: "top"
                "$baseUrl/catalog/$catType/$catId.json$querySuffix"
            }
            "subtitles" in resources -> {
                "$baseUrl/subtitles/movie/tt0111161.json$querySuffix"
            }
            "meta" in resources -> {
                "$baseUrl/meta/movie/tt0111161.json$querySuffix"
            }
            else -> null
        }

        if (functionalUrl == null) {
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = ExtensionHealthStatus.ONLINE,
                manifestValid = true,
                functionalTestStatus = "No testable resource declared",
                authenticationStatus = if (configurable) "Configurable" else "OK",
                latencyMs = manifestLatency,
                httpStatusCode = mCode,
                supportedResources = resources,
                sanitizedHostname = host,
                diagnosticMessage = "Manifest is valid and online.",
                recommendedAction = "No further action required.",
                lastSuccessAtEpochMs = System.currentTimeMillis()
            )
        }

        val funcStart = System.currentTimeMillis()
        val funcResp = executeGet(functionalUrl)
        val totalLatency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        if (funcResp.exception != null) {
            Log.w("NOIR_STREAM_TEST", "ext=${ext.id} host=$host functional check network error: ${funcResp.exception.javaClass.simpleName}")
            return@withContext classifyNetworkFailure(
                ext, host, totalLatency, previous, funcResp.exception,
                manifestValid = true,
                resources = resources
            )
        }

        val fCode = funcResp.code
        val fBody = funcResp.body.orEmpty()
        Log.i("NOIR_STREAM_TEST", "ext=${ext.id} host=$host http=$fCode latency=${System.currentTimeMillis() - funcStart}ms")

        if (fCode !in 200..299) {
            return@withContext classifyHttpError(
                ext, host, totalLatency, previous,
                code = fCode,
                body = fBody,
                retryAfter = funcResp.retryAfterSeconds,
                stage = "Functional test",
                manifestValid = true,
                resources = resources
            )
        }

        if (fCode == 204 || fBody.isBlank()) {
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = ExtensionHealthStatus.NO_RESULTS,
                manifestValid = true,
                functionalTestStatus = "Empty response (HTTP $fCode)",
                authenticationStatus = "OK",
                latencyMs = totalLatency,
                httpStatusCode = fCode,
                supportedResources = resources,
                sanitizedHostname = host,
                diagnosticMessage = "Provider responded but returned no items for the test title.",
                recommendedAction = "May still work for other titles.",
                lastSuccessAtEpochMs = System.currentTimeMillis()
            )
        }

        val funcJson = runCatching { json.parseToJsonElement(fBody).jsonObject }.getOrNull()
        val streamsArr = funcJson?.get("streams") as? JsonArray
        val metasArr = funcJson?.get("metas") as? JsonArray
        val subsArr = funcJson?.get("subtitles") as? JsonArray

        if (streamsArr != null) {
            val validCount = streamsArr.count { el ->
                val obj = el as? JsonObject ?: return@count false
                val hasUrl = !obj["url"]?.jsonPrimitive?.content.isNullOrBlank()
                val hasHash = !obj["infoHash"]?.jsonPrimitive?.content.isNullOrBlank()
                val hasYt = !obj["ytId"]?.jsonPrimitive?.content.isNullOrBlank()
                hasUrl || hasHash || hasYt
            }
            val lowerBody = fBody.lowercase(Locale.US)
            val looksAuthNotice = validCount == 0 && authKeywords.any { lowerBody.contains(it) }
            val status = when {
                validCount > 0 -> ExtensionHealthStatus.WORKING
                looksAuthNotice -> ExtensionHealthStatus.AUTH_REQUIRED
                else -> ExtensionHealthStatus.NO_RESULTS
            }
            val now = System.currentTimeMillis()
            return@withContext ExtensionHealthResult(
                extensionId = ext.id,
                status = status,
                manifestValid = true,
                functionalTestStatus = if (validCount > 0) "$validCount valid stream(s)" else if (looksAuthNotice) "Auth/config notice returned" else "0 streams for test title",
                authenticationStatus = if (looksAuthNotice) "Attention required" else "OK",
                latencyMs = totalLatency,
                httpStatusCode = fCode,
                validStreamCount = validCount,
                supportedResources = resources,
                sanitizedHostname = host,
                diagnosticMessage = when (status) {
                    ExtensionHealthStatus.WORKING -> "Verified working with $validCount playable source(s)."
                    ExtensionHealthStatus.AUTH_REQUIRED -> "Provider returned an auth/configuration notice instead of playable streams."
                    else -> "Responded cleanly, no streams for sample title."
                },
                recommendedAction = when (status) {
                    ExtensionHealthStatus.WORKING -> "Ready for streaming."
                    ExtensionHealthStatus.AUTH_REQUIRED -> "Check your API key/token or reconfigure this addon."
                    else -> "No action needed — provider is online."
                },
                lastSuccessAtEpochMs = if (status == ExtensionHealthStatus.WORKING || status == ExtensionHealthStatus.NO_RESULTS) now else previous?.lastSuccessAtEpochMs,
                consecutiveFailures = if (status == ExtensionHealthStatus.AUTH_REQUIRED) (previous?.consecutiveFailures ?: 0) + 1 else 0
            )
        }

        val itemCount = metasArr?.size ?: subsArr?.size ?: if (funcJson?.containsKey("meta") == true) 1 else 0
        val status = if (itemCount > 0) ExtensionHealthStatus.WORKING else ExtensionHealthStatus.NO_RESULTS
        return@withContext ExtensionHealthResult(
            extensionId = ext.id,
            status = status,
            manifestValid = true,
            functionalTestStatus = if (itemCount > 0) "$itemCount item(s) returned" else "No items for sample query",
            authenticationStatus = "OK",
            latencyMs = totalLatency,
            httpStatusCode = fCode,
            validStreamCount = itemCount,
            supportedResources = resources,
            sanitizedHostname = host,
            diagnosticMessage = if (itemCount > 0) "Addon is working properly." else "Addon responded but returned no items for the sample query.",
            recommendedAction = "No action required.",
            lastSuccessAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun checkM3uExtension(
        ext: ExtensionItem,
        host: String,
        startMs: Long,
        previous: ExtensionHealthResult?
    ): ExtensionHealthResult {
        val resp = executeGet(ext.manifestUrl.trim())
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (resp.exception != null) {
            return classifyNetworkFailure(ext, host, latency, previous, resp.exception)
        }
        if (resp.code !in 200..299) {
            return classifyHttpError(ext, host, latency, previous, resp.code, resp.body.orEmpty(), resp.retryAfterSeconds, "Playlist")
        }
        val body = resp.body.orEmpty()
        val isM3u = body.contains("#EXTM3U", ignoreCase = true) || body.contains("#EXTINF", ignoreCase = true)
        return ExtensionHealthResult(
            extensionId = ext.id,
            status = if (isM3u) ExtensionHealthStatus.WORKING else ExtensionHealthStatus.INVALID_MANIFEST,
            manifestValid = isM3u,
            functionalTestStatus = if (isM3u) "Valid IPTV playlist" else "Not a valid M3U playlist",
            authenticationStatus = "OK",
            latencyMs = latency,
            httpStatusCode = resp.code,
            supportedResources = listOf("iptv"),
            sanitizedHostname = host,
            diagnosticMessage = if (isM3u) "IPTV playlist is reachable and valid." else "Response did not contain M3U markers.",
            recommendedAction = if (isM3u) "Ready for Live TV." else "Check playlist URL.",
            lastSuccessAtEpochMs = if (isM3u) System.currentTimeMillis() else previous?.lastSuccessAtEpochMs
        )
    }

    private fun parseDeclaredResources(el: JsonElement?): List<String> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.content
                is JsonObject -> item["name"]?.jsonPrimitive?.content
                else -> null
            }
        }.distinct()
    }

    private fun classifyNetworkFailure(
        ext: ExtensionItem,
        host: String,
        latencyMs: Long,
        previous: ExtensionHealthResult?,
        err: Throwable,
        manifestValid: Boolean = false,
        resources: List<String> = emptyList()
    ): ExtensionHealthResult {
        val (msg, action) = when (err) {
            is UnknownHostException -> "DNS lookup failed — hostname could not be resolved." to "Check internet/DNS or verify addon domain."
            is SSLException -> "SSL/TLS certificate error while connecting." to "The server certificate may be expired or blocked by ISP."
            is SocketTimeoutException -> "Connection timed out." to "Server is slow or unreachable right now. Retry later."
            else -> "Network error: ${err.javaClass.simpleName}." to "Check your network connection and retry."
        }
        Log.w("NOIR_PROVIDER_NETWORK", "ext=${ext.id} host=$host error=$msg")
        return ExtensionHealthResult(
            extensionId = ext.id,
            status = ExtensionHealthStatus.OFFLINE,
            manifestValid = manifestValid,
            functionalTestStatus = "Failed",
            authenticationStatus = "Unknown",
            latencyMs = latencyMs,
            supportedResources = resources,
            sanitizedHostname = host,
            diagnosticMessage = msg,
            recommendedAction = action,
            lastSuccessAtEpochMs = previous?.lastSuccessAtEpochMs,
            consecutiveFailures = (previous?.consecutiveFailures ?: 0) + 1
        )
    }

    private fun classifyHttpError(
        ext: ExtensionItem,
        host: String,
        latencyMs: Long,
        previous: ExtensionHealthResult?,
        code: Int,
        body: String,
        retryAfter: Long?,
        stage: String,
        manifestValid: Boolean = false,
        resources: List<String> = emptyList()
    ): ExtensionHealthResult {
        val lower = body.lowercase(Locale.US)
        val mentionsAuth = authKeywords.any { lower.contains(it) }
        val status = when (code) {
            401 -> ExtensionHealthStatus.AUTH_REQUIRED
            403 -> if (mentionsAuth) ExtensionHealthStatus.AUTH_REQUIRED else ExtensionHealthStatus.ACCESS_DENIED
            429 -> ExtensionHealthStatus.RATE_LIMITED
            400 -> ExtensionHealthStatus.CONFIG_REQUIRED
            404 -> ExtensionHealthStatus.OFFLINE
            408, 504 -> ExtensionHealthStatus.OFFLINE
            in 500..599 -> ExtensionHealthStatus.SERVER_ERROR
            else -> ExtensionHealthStatus.OFFLINE
        }
        val (diag, action) = when (status) {
            ExtensionHealthStatus.AUTH_REQUIRED -> "HTTP $code — authentication credentials missing or rejected." to "Configure your account/API key on the addon's official page."
            ExtensionHealthStatus.ACCESS_DENIED -> "HTTP 403 — access refused by server (may be geo-block or Cloudflare)." to "Try again later or verify provider availability."
            ExtensionHealthStatus.RATE_LIMITED -> "HTTP 429 — provider is rate limiting requests." to if (retryAfter != null) "Wait ${retryAfter}s before retrying." else "Wait a moment and retry."
            ExtensionHealthStatus.CONFIG_REQUIRED -> "HTTP 400 — invalid addon configuration or parameters." to "Update the manifest URL with valid options."
            ExtensionHealthStatus.SERVER_ERROR -> "HTTP $code — provider server error ($stage)." to "Provider is having an outage. Retry later."
            else -> "HTTP $code during $stage." to "Verify the addon URL is still active."
        }
        Log.w("NOIR_PROVIDER_STATUS", "ext=${ext.id} host=$host http=$code status=$status stage=$stage")
        return ExtensionHealthResult(
            extensionId = ext.id,
            status = status,
            manifestValid = manifestValid,
            functionalTestStatus = "HTTP $code",
            authenticationStatus = if (status == ExtensionHealthStatus.AUTH_REQUIRED) "Required / rejected" else "OK",
            latencyMs = latencyMs,
            httpStatusCode = code,
            retryAfterSeconds = retryAfter,
            supportedResources = resources,
            sanitizedHostname = host,
            diagnosticMessage = diag,
            recommendedAction = action,
            lastSuccessAtEpochMs = previous?.lastSuccessAtEpochMs,
            consecutiveFailures = (previous?.consecutiveFailures ?: 0) + 1
        )
    }

    private fun failResult(
        ext: ExtensionItem,
        host: String,
        latencyMs: Long,
        previous: ExtensionHealthResult?,
        status: ExtensionHealthStatus,
        httpCode: Int? = null,
        message: String,
        action: String
    ) = ExtensionHealthResult(
        extensionId = ext.id,
        status = status,
        manifestValid = false,
        functionalTestStatus = "Failed",
        authenticationStatus = "Unknown",
        latencyMs = latencyMs,
        httpStatusCode = httpCode,
        sanitizedHostname = host,
        diagnosticMessage = message,
        recommendedAction = action,
        lastSuccessAtEpochMs = previous?.lastSuccessAtEpochMs,
        consecutiveFailures = (previous?.consecutiveFailures ?: 0) + 1
    )

    private data class HttpOutcome(
        val code: Int = 0,
        val body: String? = null,
        val retryAfterSeconds: Long? = null,
        val exception: Throwable? = null
    )

    private fun executeGet(url: String): HttpOutcome {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "NOIR-Android/1.0")
                .header("Accept", "application/json, text/plain, */*")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val retryAfter = resp.header("Retry-After")?.trim()?.toLongOrNull()
                val text = resp.body?.string()?.take(200_000)
                HttpOutcome(code = resp.code, body = text, retryAfterSeconds = retryAfter)
            }
        } catch (e: IOException) {
            HttpOutcome(exception = e)
        } catch (e: Throwable) {
            HttpOutcome(exception = e)
        }
    }
}
