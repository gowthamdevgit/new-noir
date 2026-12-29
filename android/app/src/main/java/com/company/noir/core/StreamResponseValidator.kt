package com.company.noir.core

import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ProviderNotice
import com.company.noir.data.model.StreamEntryCategory
import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.util.Locale

data class RawStreamPayload(
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val externalUrl: String? = null,
    val ytId: String? = null,
    val name: String = "",
    val title: String = "",
    val description: String = "",
    val filename: String? = null,
    val videoSize: Long? = null,
    val videoHash: String? = null,
    val bingeGroup: String? = null,
    val notWebReady: Boolean? = null,
    val mimeType: String? = null,
    val declaredType: String? = null,
    val error: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val sources: List<String> = emptyList()
)

data class StreamValidationOutcome(
    val category: StreamEntryCategory,
    val isPlayableListEligible: Boolean,
    val normalizedUrl: String? = null,
    val normalizedInfoHash: String? = null,
    val format: StreamFormat = StreamFormat.UNKNOWN,
    val reasons: List<String> = emptyList()
)

data class ParsedProviderResponse(
    val streams: List<StreamSource> = emptyList(),
    val notices: List<ProviderNotice> = emptyList(),
    val rawStreamCount: Int = 0,
    val rejectedCount: Int = 0,
    val providerStatusOverride: String? = null,
    val statusMessage: String? = null
)

data class ContentProbeAssessment(
    val isPlayableMedia: Boolean,
    val status: String, // ok, html, auth_required, rate_limited, invalid_content, dead
    val reason: String
)

object StreamResponseValidator {

    private val json = Json { ignoreUnknownKeys = true }

    private val NON_MEDIA_HOSTS = setOf(
        "discord.gg",
        "discord.com",
        "discordapp.com",
        "dsc.gg",
        "invite.gg",
        "patreon.com",
        "ko-fi.com",
        "buymeacoffee.com",
        "gofundme.com",
        "opencollective.com",
        "paypal.com",
        "paypal.me",
        "stripe.com",
        "checkout.stripe.com",
        "github.com",
        "gist.github.com",
        "gitlab.com",
        "reddit.com",
        "old.reddit.com",
        "twitter.com",
        "x.com",
        "instagram.com",
        "facebook.com",
        "t.me",
        "telegram.me",
        "linktr.ee",
        "bit.ly",
        "tinyurl.com",
        "youtube.com",
        "www.youtube.com",
        "youtu.be",
        "m.youtube.com",
        "stremio.com",
        "www.stremio.com",
        "web.stremio.com"
    )

    private val MEDIA_EXTENSIONS = setOf(
        ".m3u8", ".mpd", ".mp4", ".mkv", ".webm", ".avi", ".mov",
        ".m4v", ".ts", ".m2ts", ".flv", ".wmv", ".mpg", ".mpeg", ".ogv"
    )

    private val NON_MEDIA_EXTENSIONS = setOf(
        ".html", ".htm", ".php", ".aspx", ".asp", ".jsp", ".json", ".xml",
        ".txt", ".md", ".csv", ".css", ".js", ".mjs", ".map",
        ".png", ".jpg", ".jpeg", ".gif", ".svg", ".webp", ".ico",
        ".pdf", ".zip", ".rar", ".7z", ".exe", ".apk", ".cs3"
    )

    private val MEDIA_PATH_HINTS = listOf(
        "/stream/", "/video/", "/play/", "/playback/", "/resolve/",
        "/hls/", "/dash/", "/media/", "/dl/", "/download/", "/file/",
        "/cdn/", "/watch/", "/proxy/", "/m3u8", "/playlist"
    )

    private val NON_MEDIA_PATH_REGEX = Regex(
        """/(configure|config|manifest\.json|login|signin|sign-in|signup|sign-up|auth|oauth|discord|invite|donate|donation|support|subscribe|subscription|pricing|billing|upgrade|premium|reinstall|install|settings|dashboard|account|profile|docs|wiki|faq|status|error|blocked|rate-?limit|verify|captcha)(?:/|$|\?|\.)""",
        RegexOption.IGNORE_CASE
    )

    private val PLACEHOLDER_VIDEO_REGEX = Regex(
        """(no[_-]?streams?|not[_-]?found|stream[_-]?unavailable|unavailable|placeholder|announcement|please[_-]?reinstall|reinstall|join[_-]?discord|discord[_-]?invite|donate|donation|promo[_-]?video|rate[_-]?limit|quota[_-]?exceeded|auth[_-]?required|login[_-]?required|configure[_-]?addon|invalid[_-]?token|expired[_-]?token|subscription[_-]?required|rickroll|dqw4w9wgxcq|error\.mp4|error\.m3u8|warning\.mp4|info\.mp4|notice\.mp4|offline\.mp4|blocked\.mp4|maintenance\.mp4)""",
        RegexOption.IGNORE_CASE
    )

    private val AUTH_MESSAGE_REGEX = Regex(
        """\b(sign[\s_-]?in|log[\s_-]?in|login\s+required|auth(?:entication)?\s+(?:required|failed|needed)|unauthorized|api[\s_-]?key\s+(?:required|missing|invalid|expired)|token\s+(?:required|missing|invalid|expired)|invalid\s+(?:credentials|key|token)|subscription\s+required|premium\s+(?:only|required)|paywall|upgrade\s+your\s+plan|account\s+required|free\s+users?\s+(?:now|must|need|please)|debrid\s+(?:account|key|token|auth|expired|required)|real[\s_-]?debrid\s+(?:expired|invalid|required)|alldebrid\s+(?:expired|invalid|required)|torbox\s+(?:expired|invalid|required)|sign\s+in\s+with\s+discord|connect\s+(?:your\s+)?discord|link\s+(?:your\s+)?account|patreon\s+tier|members?\s+only)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CONFIG_MESSAGE_REGEX = Regex(
        """\b(configure\s+(?:your\s+|this\s+|the\s+)?add-?on|addon\s+not\s+configured|not\s+configured|reconfigure|please\s+configure|config(?:uration)?\s+(?:required|needed|missing)|missing\s+configuration|invalid\s+configuration|rate[\s_-]?limit(?:ed|\s+exceeded)?|too\s+many\s+requests|quota\s+exceeded|invalid\s+(?:id|imdb|manifest|url)|unsupported\s+(?:type|id|content|media)|bad\s+request|setup\s+required|manifest\s+(?:error|invalid|outdated)|no\s+debrid\s+configured|select\s+a\s+provider|enable\s+at\s+least\s+one)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PROMO_MESSAGE_REGEX = Regex(
        """\b(donate|donation(?:s)?\s+(?:needed|welcome|required)?|support\s+us|buy\s+me\s+a\s+coffee|ko-?fi|patreon|paypal|sponsor(?:ed|ship)?|join\s+(?:our|the)?\s*discord|discord\s+server|discord\.gg|telegram\s+(?:group|channel)|follow\s+us\s+on|subscribe\s+to\s+our|tip\s+jar|keep\s+this\s+addon\s+alive|help\s+pay\s+for\s+servers|server\s+costs|fundraiser|ad[\s_-]?supported|promotional\s+advertisement|advertisement)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ANNOUNCEMENT_MESSAGE_REGEX = Regex(
        """\b(please\s+reinstall|reinstall\s+(?:the\s+|this\s+)?add-?on|update\s+(?:the\s+|this\s+)?add-?on|new\s+version\s+available|addon\s+(?:has\s+moved|deprecated|discontinued|shutting\s+down|retired|offline|maintenance)|scheduled\s+maintenance|temporarily\s+unavailable|service\s+unavailable|important\s+(?:notice|announcement|update)|announcement|external\s+website|deprecated|moved\s+to\s+a\s+new|migrated\s+to|old\s+version|outdated\s+addon|version\s+no\s+longer\s+supported)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NEGATIVE_CACHED_REGEX = Regex(
        """\b(not\s+cached|uncached|no\s+cached|un-cached|download\s+required|not\s+available\s+in\s+cache)\b""",
        RegexOption.IGNORE_CASE
    )

    private val POSITIVE_CACHED_REGEX = Regex(
        """(\[RD\+\]|\[TB\+\]|\[AD\+\]|\[PM\+\]|\[DL\+\]|\[ED\+\]|\[OC\+\]|⚡|\bcached\b)""",
        RegexOption.IGNORE_CASE
    )

    private val HTML_SNIPPET_REGEX = Regex(
        """^\s*(<!doctype\s+html|<html|<head|<body|<script|<\?xml)""",
        RegexOption.IGNORE_CASE
    )

    private val JSON_ERROR_SNIPPET_REGEX = Regex(
        """^\s*\{\s*"(error|err|message|detail|status|streams)"\s*:""",
        RegexOption.IGNORE_CASE
    )

    fun parseHttpStreamResponse(
        body: String,
        contentType: String?,
        httpStatus: Int?,
        extension: ExtensionItem
    ): ParsedProviderResponse {
        val normalizedCt = contentType?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()
        val trimmed = body.trim()

        // HTTP status-based classification first (works even with empty/HTML bodies)
        when (httpStatus) {
            401, 403 -> {
                val msg = extractBriefMessage(trimmed, normalizedCt)
                    ?: "Authentication required (HTTP $httpStatus)"
                return ParsedProviderResponse(
                    notices = listOf(
                        ProviderNotice(
                            providerId = extension.id,
                            providerName = extension.name,
                            category = StreamEntryCategory.AUTH_REQUIRED,
                            title = msg,
                            detail = "Provider returned HTTP $httpStatus",
                            reason = "http_$httpStatus"
                        )
                    ),
                    providerStatusOverride = "auth_required",
                    statusMessage = msg
                )
            }
            429 -> {
                val msg = extractBriefMessage(trimmed, normalizedCt)
                    ?: "Rate limit exceeded (HTTP 429)"
                return ParsedProviderResponse(
                    notices = listOf(
                        ProviderNotice(
                            providerId = extension.id,
                            providerName = extension.name,
                            category = StreamEntryCategory.CONFIGURATION_ERROR,
                            title = msg,
                            detail = "Provider returned HTTP 429 Too Many Requests",
                            reason = "http_429"
                        )
                    ),
                    providerStatusOverride = "rate_limited",
                    statusMessage = msg
                )
            }
            404, 410 -> {
                return ParsedProviderResponse(
                    providerStatusOverride = "empty",
                    statusMessage = "Not found on provider (HTTP $httpStatus)"
                )
            }
        }

        if (httpStatus != null && httpStatus !in 200..299) {
            val msg = extractBriefMessage(trimmed, normalizedCt) ?: "HTTP $httpStatus"
            return ParsedProviderResponse(
                providerStatusOverride = "error",
                statusMessage = msg
            )
        }

        // Reject HTML pages returned instead of Stremio JSON
        if (normalizedCt.contains("text/html") || HTML_SNIPPET_REGEX.containsMatchIn(trimmed)) {
            val inferredCategory = classifyNoticeText(trimmed, null) ?: StreamEntryCategory.CONFIGURATION_ERROR
            val override = when (inferredCategory) {
                StreamEntryCategory.AUTH_REQUIRED -> "auth_required"
                StreamEntryCategory.CONFIGURATION_ERROR -> "needs_config"
                else -> "error"
            }
            val msg = "Provider returned an HTML webpage instead of stream JSON"
            return ParsedProviderResponse(
                notices = listOf(
                    ProviderNotice(
                        providerId = extension.id,
                        providerName = extension.name,
                        category = inferredCategory,
                        title = msg,
                        detail = extractHtmlTitle(trimmed).orEmpty(),
                        reason = "html_response"
                    )
                ),
                providerStatusOverride = override,
                statusMessage = msg
            )
        }

        if (trimmed.isEmpty()) {
            return ParsedProviderResponse(
                providerStatusOverride = "empty",
                statusMessage = "Empty response from provider"
            )
        }

        val root = try {
            json.parseToJsonElement(trimmed) as? JsonObject
        } catch (_: Exception) {
            return ParsedProviderResponse(
                providerStatusOverride = "error",
                statusMessage = "Invalid JSON response"
            )
        } ?: return ParsedProviderResponse(
            providerStatusOverride = "error",
            statusMessage = "Unexpected response format"
        )

        val notices = mutableListOf<ProviderNotice>()

        // Top-level structured error/message fields
        val topError = root.str("error") ?: root.str("err") ?: root.str("message")
        val streamsArr = root["streams"] as? JsonArray
        if (streamsArr == null) {
            if (!topError.isNullOrBlank()) {
                val category = classifyNoticeText(topError, null) ?: StreamEntryCategory.CONFIGURATION_ERROR
                notices.add(
                    ProviderNotice(
                        providerId = extension.id,
                        providerName = extension.name,
                        category = category,
                        title = topError.take(180),
                        reason = "top_level_error"
                    )
                )
                val statusOverride = when {
                    category == StreamEntryCategory.AUTH_REQUIRED -> "auth_required"
                    topError.contains("rate", true) && topError.contains("limit", true) -> "rate_limited"
                    category == StreamEntryCategory.CONFIGURATION_ERROR -> "needs_config"
                    else -> "error"
                }
                return ParsedProviderResponse(
                    notices = notices,
                    providerStatusOverride = statusOverride,
                    statusMessage = topError.take(120)
                )
            }
            return ParsedProviderResponse(
                providerStatusOverride = "empty",
                statusMessage = "Response missing 'streams' array"
            )
        }

        val validStreams = mutableListOf<StreamSource>()
        var rejectedCount = 0

        streamsArr.forEachIndexed { idx, elem ->
            val obj = elem as? JsonObject ?: run {
                rejectedCount++
                return@forEachIndexed
            }
            val payload = toRawPayload(obj)
            val outcome = classifyAndValidate(payload)
            if (!outcome.isPlayableListEligible) {
                rejectedCount++
                val title = payload.name.ifBlank { payload.title }.ifBlank { payload.description }
                    .replace(Regex("\\s+"), " ").trim().take(180)
                    .ifBlank { outcome.category.name.replace('_', ' ') }
                val detail = payload.title.takeIf { it.isNotBlank() && it != title }
                    ?.replace(Regex("\\s+"), " ")?.trim()?.take(220)
                    ?: payload.description.replace(Regex("\\s+"), " ").trim().take(220)
                notices.add(
                    ProviderNotice(
                        providerId = extension.id,
                        providerName = extension.name,
                        category = outcome.category,
                        title = title,
                        detail = detail,
                        externalUrl = payload.externalUrl ?: payload.url?.takeIf {
                            it.startsWith("http://", true) || it.startsWith("https://", true)
                        },
                        reason = outcome.reasons.joinToString("; ")
                    )
                )
                return@forEachIndexed
            }

            // Valid playable media or torrent source — extract real metadata ONLY now.
            val stream = buildValidatedStream(payload, outcome, extension, idx)
            if (stream != null) {
                validStreams.add(stream)
            } else {
                rejectedCount++
            }
        }

        val override = when {
            validStreams.isNotEmpty() -> "ok"
            notices.any { it.category == StreamEntryCategory.AUTH_REQUIRED } -> "auth_required"
            notices.any { it.title.contains("rate limit", true) || it.detail.contains("rate limit", true) } -> "rate_limited"
            notices.any { it.category == StreamEntryCategory.CONFIGURATION_ERROR } -> "needs_config"
            notices.isNotEmpty() -> "empty"
            else -> "empty"
        }

        val msg = when {
            validStreams.isNotEmpty() && rejectedCount > 0 ->
                "${validStreams.size} valid · $rejectedCount filtered"
            validStreams.isNotEmpty() -> null
            notices.isNotEmpty() -> notices.first().title.take(100)
            else -> "No streams returned"
        }

        return ParsedProviderResponse(
            streams = validStreams,
            notices = notices,
            rawStreamCount = streamsArr.size,
            rejectedCount = rejectedCount,
            providerStatusOverride = override,
            statusMessage = msg
        )
    }

    fun toRawPayload(obj: JsonObject): RawStreamPayload {
        val hints = obj["behaviorHints"] as? JsonObject
        val proxyReq = (hints?.get("proxyHeaders") as? JsonObject)
            ?.get("request") as? JsonObject
        val headers = proxyReq?.entries
            ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }
            ?.toMap().orEmpty()
        val sources = (obj["sources"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
        return RawStreamPayload(
            url = obj.str("url")?.trim()?.takeIf { it.isNotEmpty() },
            infoHash = obj.str("infoHash")?.trim()?.takeIf { it.isNotEmpty() },
            fileIdx = obj["fileIdx"]?.let { (it as? JsonPrimitive)?.intOrNull },
            externalUrl = obj.str("externalUrl")?.trim()?.takeIf { it.isNotEmpty() },
            ytId = obj.str("ytId")?.trim()?.takeIf { it.isNotEmpty() },
            name = obj.str("name").orEmpty(),
            title = obj.str("title").orEmpty(),
            description = obj.str("description").orEmpty(),
            filename = hints?.str("filename")?.trim()?.takeIf { it.isNotEmpty() },
            videoSize = hints?.get("videoSize")?.let { (it as? JsonPrimitive)?.longOrNull },
            videoHash = hints?.str("videoHash")?.trim()?.takeIf { it.isNotEmpty() },
            bingeGroup = hints?.str("bingeGroup")?.trim()?.takeIf { it.isNotEmpty() },
            notWebReady = hints?.get("notWebReady")?.let { (it as? JsonPrimitive)?.booleanOrNull },
            mimeType = obj.str("mimeType")?.trim()?.lowercase(Locale.US)
                ?: hints?.str("mimeType")?.trim()?.lowercase(Locale.US),
            declaredType = obj.str("type")?.trim()?.lowercase(Locale.US),
            error = obj.str("error")?.trim()?.takeIf { it.isNotEmpty() },
            headers = headers,
            sources = sources
        )
    }

    fun classifyAndValidate(payload: RawStreamPayload): StreamValidationOutcome {
        val reasons = mutableListOf<String>()
        val combinedText = listOf(payload.name, payload.title, payload.description, payload.error.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" ")

        // 1. Explicit error field or non-media declared type
        if (!payload.error.isNullOrBlank()) {
            val cat = classifyNoticeText(payload.error, payload.externalUrl ?: payload.url)
                ?: StreamEntryCategory.CONFIGURATION_ERROR
            return StreamValidationOutcome(
                category = cat,
                isPlayableListEligible = false,
                reasons = listOf("Structured error field present")
            )
        }

        if (payload.declaredType in setOf("error", "notice", "announcement", "warning", "info", "message", "auth", "promo")) {
            val cat = classifyNoticeText(combinedText, payload.externalUrl ?: payload.url)
                ?: StreamEntryCategory.PROVIDER_ANNOUNCEMENT
            return StreamValidationOutcome(
                category = cat,
                isPlayableListEligible = false,
                reasons = listOf("Non-media declared type: ${payload.declaredType}")
            )
        }

        // 2. Check structured mimeType rejection
        if (!payload.mimeType.isNullOrBlank()) {
            if (payload.mimeType.startsWith("text/") ||
                payload.mimeType == "application/json" ||
                payload.mimeType.startsWith("image/")
            ) {
                return StreamValidationOutcome(
                    category = StreamEntryCategory.CONFIGURATION_ERROR,
                    isPlayableListEligible = false,
                    reasons = listOf("Non-media MIME type: ${payload.mimeType}")
                )
            }
        }

        // 3. Validate torrent sources (infoHash field)
        if (payload.infoHash != null) {
            if (UrlValidator.isValidInfoHash(payload.infoHash)) {
                val noticeCheck = classifyNoticeText(combinedText, null)
                if (noticeCheck != null && isHardNoticeOverride(combinedText, payload.filename)) {
                    return StreamValidationOutcome(
                        category = noticeCheck,
                        isPlayableListEligible = false,
                        reasons = listOf("Torrent entry carries provider notice instead of media")
                    )
                }
                return StreamValidationOutcome(
                    category = StreamEntryCategory.TORRENT_SOURCE,
                    isPlayableListEligible = true,
                    normalizedInfoHash = payload.infoHash.lowercase(Locale.US),
                    format = StreamFormat.MAGNET,
                    reasons = listOf("Valid infoHash")
                )
            } else {
                val noticeCat = classifyNoticeText(combinedText, payload.externalUrl)
                    ?: StreamEntryCategory.CONFIGURATION_ERROR
                return StreamValidationOutcome(
                    category = noticeCat,
                    isPlayableListEligible = false,
                    reasons = listOf("Invalid or placeholder infoHash")
                )
            }
        }

        // 4. Validate direct URL field
        if (payload.url != null) {
            val rawUrl = payload.url

            // Magnet URL inside `url` field
            if (rawUrl.startsWith("magnet:", ignoreCase = true)) {
                val hash = UrlValidator.extractMagnetInfoHash(rawUrl)
                return if (hash != null) {
                    StreamValidationOutcome(
                        category = StreamEntryCategory.TORRENT_SOURCE,
                        isPlayableListEligible = true,
                        normalizedUrl = rawUrl,
                        normalizedInfoHash = hash.lowercase(Locale.US),
                        format = StreamFormat.MAGNET,
                        reasons = listOf("Valid magnet URI")
                    )
                } else {
                    StreamValidationOutcome(
                        category = classifyNoticeText(combinedText, null) ?: StreamEntryCategory.CONFIGURATION_ERROR,
                        isPlayableListEligible = false,
                        reasons = listOf("Malformed magnet URI without valid btih hash")
                    )
                }
            }

            // `.torrent` HTTP URL
            if (rawUrl.substringBefore('?').substringBefore('#').endsWith(".torrent", ignoreCase = true)) {
                val check = UrlValidator.validateHttpUrl(rawUrl, allowLan = true)
                return if (check.isValid) {
                    StreamValidationOutcome(
                        category = StreamEntryCategory.TORRENT_SOURCE,
                        isPlayableListEligible = true,
                        normalizedUrl = check.normalizedUrl,
                        format = StreamFormat.MAGNET,
                        reasons = listOf("Valid .torrent URL")
                    )
                } else {
                    StreamValidationOutcome(
                        category = StreamEntryCategory.CONFIGURATION_ERROR,
                        isPlayableListEligible = false,
                        reasons = listOf(check.reason ?: "Invalid .torrent URL")
                    )
                }
            }

            // Validate HTTP(S) URL syntax & host
            val urlCheck = UrlValidator.validateHttpUrl(rawUrl, allowLan = true)
            if (!urlCheck.isValid) {
                return StreamValidationOutcome(
                    category = classifyNoticeText(combinedText, rawUrl) ?: StreamEntryCategory.CONFIGURATION_ERROR,
                    isPlayableListEligible = false,
                    reasons = listOf(urlCheck.reason ?: "Invalid stream URL")
                )
            }

            val parsedUri = runCatching { URI(rawUrl) }.getOrNull()
            val host = parsedUri?.host?.lowercase(Locale.US)?.removePrefix("www.").orEmpty()
            val path = parsedUri?.path.orEmpty()
            val pathLower = path.lowercase(Locale.US)
            val queryLower = parsedUri?.query.orEmpty().lowercase(Locale.US)

            // Reject known Discord / donation / social / web hosts
            if (isNonMediaHost(host)) {
                val cat = classifyHostCategory(host)
                return StreamValidationOutcome(
                    category = cat,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("Non-media host: $host")
                )
            }

            // Reject HTML / config / webpage extensions
            val extMatch = NON_MEDIA_EXTENSIONS.firstOrNull { pathLower.endsWith(it) }
            if (extMatch != null) {
                val cat = classifyNoticeText(combinedText, rawUrl)
                    ?: if (extMatch in setOf(".json", ".xml", ".cs3")) {
                        StreamEntryCategory.CONFIGURATION_ERROR
                    } else {
                        StreamEntryCategory.EXTERNAL_LINK
                    }
                return StreamValidationOutcome(
                    category = cat,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("Non-media file extension: $extMatch")
                )
            }

            // Reject config / auth / donation / Discord paths
            if (NON_MEDIA_PATH_REGEX.containsMatchIn(pathLower)) {
                val cat = classifyNoticeText("$pathLower $combinedText", rawUrl)
                    ?: StreamEntryCategory.CONFIGURATION_ERROR
                return StreamValidationOutcome(
                    category = cat,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("Non-media URL path: $path")
                )
            }

            // Reject promotional / error / announcement placeholder videos
            if (PLACEHOLDER_VIDEO_REGEX.containsMatchIn(rawUrl)) {
                val cat = classifyNoticeText("$rawUrl $combinedText", rawUrl)
                    ?: StreamEntryCategory.PROVIDER_ANNOUNCEMENT
                return StreamValidationOutcome(
                    category = cat,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("Placeholder/announcement video URL detected")
                )
            }

            // Check positive media signals vs bare webpage URLs
            val format = detectMediaFormat(rawUrl, pathLower, queryLower, payload.mimeType, payload.filename)
            val hasMediaExt = MEDIA_EXTENSIONS.any { pathLower.endsWith(it) || queryLower.contains(it) }
            val hasMediaMime = payload.mimeType?.let {
                it.startsWith("video/") || it.startsWith("audio/") ||
                    it.contains("mpegurl") || it.contains("dash+xml") ||
                    it == "application/octet-stream"
            } == true
            val hasMediaHints = (payload.videoSize != null && payload.videoSize > 1_000_000L) ||
                !payload.videoHash.isNullOrBlank() ||
                payload.filename?.let { fn -> MEDIA_EXTENSIONS.any { fn.lowercase(Locale.US).endsWith(it) } } == true
            val hasMediaPath = MEDIA_PATH_HINTS.any { pathLower.contains(it) || queryLower.contains(it) }
            val isBareRoot = (path.isBlank() || path == "/") && queryLower.isBlank()

            // Even if URL looks playable, reject clear auth/config/donation/reinstall notice entries
            // that have NO real video metadata hints (videoSize/videoHash/filename) and look like placeholders.
            val textNotice = classifyNoticeText(combinedText, rawUrl)
            if (textNotice != null && !hasMediaHints) {
                return StreamValidationOutcome(
                    category = textNotice,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("Entry message classified as ${textNotice.name}")
                )
            }

            if (isBareRoot && !hasMediaMime && !hasMediaHints) {
                val cat = textNotice ?: StreamEntryCategory.EXTERNAL_LINK
                return StreamValidationOutcome(
                    category = cat,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("Bare root website URL without media path")
                )
            }

            if (!hasMediaExt && !hasMediaMime && !hasMediaHints && !hasMediaPath && textNotice != null) {
                return StreamValidationOutcome(
                    category = textNotice,
                    isPlayableListEligible = false,
                    normalizedUrl = rawUrl,
                    reasons = listOf("URL lacks media structure and carries notice text")
                )
            }

            reasons.add(
                when {
                    hasMediaExt -> "Valid media extension"
                    hasMediaMime -> "Valid media MIME type"
                    hasMediaHints -> "Valid resolver media metadata"
                    hasMediaPath -> "Valid streaming endpoint path"
                    else -> "Valid HTTP(S) resolver URL"
                }
            )
            return StreamValidationOutcome(
                category = StreamEntryCategory.PLAYABLE_MEDIA,
                isPlayableListEligible = true,
                normalizedUrl = urlCheck.normalizedUrl,
                format = format,
                reasons = reasons
            )
        }

        // 5. External URL-only entries are NEVER playable video streams
        if (payload.externalUrl != null) {
            val host = runCatching { URI(payload.externalUrl).host?.lowercase(Locale.US)?.removePrefix("www.") }.getOrNull().orEmpty()
            val cat = classifyNoticeText(combinedText, payload.externalUrl)
                ?: if (isNonMediaHost(host)) classifyHostCategory(host) else StreamEntryCategory.EXTERNAL_LINK
            return StreamValidationOutcome(
                category = cat,
                isPlayableListEligible = false,
                normalizedUrl = payload.externalUrl,
                reasons = listOf("External website link (no direct stream URL or valid infoHash)")
            )
        }

        // 6. YouTube-only IDs are external links, not directly playable in ExoPlayer
        if (payload.ytId != null) {
            return StreamValidationOutcome(
                category = StreamEntryCategory.EXTERNAL_LINK,
                isPlayableListEligible = false,
                reasons = listOf("YouTube ID requires external player")
            )
        }

        // 7. No URL, no infoHash, no externalUrl — text-only notice or empty entry
        val cat = classifyNoticeText(combinedText, null) ?: StreamEntryCategory.PROVIDER_ANNOUNCEMENT
        return StreamValidationOutcome(
            category = cat,
            isPlayableListEligible = false,
            reasons = listOf("Missing playable media URL or valid infoHash")
        )
    }

    fun assessProbeResponse(
        httpStatus: Int,
        contentType: String?,
        bodySnippet: String,
        url: String
    ): ContentProbeAssessment {
        val ct = contentType?.lowercase(Locale.US)?.substringBefore(';')?.trim().orEmpty()
        val snippet = bodySnippet.trim()

        when (httpStatus) {
            401, 403 -> return ContentProbeAssessment(false, "auth_required", "Authentication required (HTTP $httpStatus)")
            429 -> return ContentProbeAssessment(false, "rate_limited", "Rate limit exceeded (HTTP 429)")
            in 400..599 -> return ContentProbeAssessment(false, "dead", "HTTP $httpStatus")
        }

        if (ct.contains("text/html") || HTML_SNIPPET_REGEX.containsMatchIn(snippet)) {
            return ContentProbeAssessment(false, "html", "Returned HTML page instead of playable media")
        }
        if (ct == "application/json" || JSON_ERROR_SNIPPET_REGEX.containsMatchIn(snippet)) {
            return ContentProbeAssessment(false, "invalid_content", "Returned JSON instead of playable media")
        }
        if (ct.startsWith("image/")) {
            return ContentProbeAssessment(false, "invalid_content", "Returned image instead of playable media")
        }
        if (ct.startsWith("text/plain") && !snippet.startsWith("#EXTM3U")) {
            return ContentProbeAssessment(false, "invalid_content", "Returned plain text instead of playable media")
        }

        val isKnownMediaCt = ct.startsWith("video/") ||
            ct.startsWith("audio/") ||
            ct.contains("mpegurl") ||
            ct.contains("dash+xml") ||
            ct == "application/octet-stream" ||
            ct.isEmpty()

        if (!isKnownMediaCt) {
            return ContentProbeAssessment(false, "invalid_content", "Unsupported Content-Type: $ct")
        }

        if (httpStatus in 200..299 || httpStatus == 206) {
            val host = runCatching { URI(url).host?.lowercase(Locale.US)?.removePrefix("www.") }.getOrNull().orEmpty()
            if (isNonMediaHost(host)) {
                return ContentProbeAssessment(false, "invalid_content", "Blocked non-media host: $host")
            }
            return ContentProbeAssessment(true, "ok", "Verified playable response")
        }

        return ContentProbeAssessment(false, "dead", "Unexpected HTTP $httpStatus")
    }

    data class ManifestInspection(
        val isValid: Boolean,
        val isMasterPlaylist: Boolean = false,
        val sampleChildOrSegmentUrl: String? = null,
        val reason: String
    )

    fun assessHlsManifest(manifestText: String, baseUrl: String): ManifestInspection {
        val trimmed = manifestText.trim()
        if (trimmed.isEmpty() || HTML_SNIPPET_REGEX.containsMatchIn(trimmed)) {
            return ManifestInspection(isValid = false, reason = "Returned HTML or empty response instead of HLS playlist")
        }
        if (!trimmed.startsWith("#EXTM3U")) {
            return ManifestInspection(isValid = false, reason = "Missing #EXTM3U header")
        }
        val lines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        var isMaster = false
        var expectUri = false
        var firstUri: String? = null
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                isMaster = true
                expectUri = true
                continue
            }
            if (line.startsWith("#EXTINF")) {
                expectUri = true
                continue
            }
            if (line.startsWith("#EXT-X-MAP:")) {
                val uriMatch = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                if (!uriMatch.isNullOrBlank() && firstUri == null) {
                    firstUri = resolveRelativeUrl(baseUrl, uriMatch)
                }
                continue
            }
            if (expectUri && !line.startsWith("#")) {
                firstUri = resolveRelativeUrl(baseUrl, line)
                break
            }
        }
        if (firstUri == null && !lines.any { it.startsWith("#EXTINF") || it.startsWith("#EXT-X-STREAM-INF") }) {
            return ManifestInspection(isValid = false, reason = "HLS playlist contains no media segments or variants")
        }
        return ManifestInspection(
            isValid = true,
            isMasterPlaylist = isMaster,
            sampleChildOrSegmentUrl = firstUri,
            reason = if (isMaster) "Valid HLS master playlist" else "Valid HLS media playlist"
        )
    }

    fun assessDashManifest(manifestText: String, baseUrl: String): ManifestInspection {
        val trimmed = manifestText.trim()
        if (trimmed.isEmpty() || HTML_SNIPPET_REGEX.containsMatchIn(trimmed)) {
            return ManifestInspection(isValid = false, reason = "Returned HTML or empty response instead of DASH MPD")
        }
        if (!trimmed.contains("<MPD", ignoreCase = true)) {
            return ManifestInspection(isValid = false, reason = "Missing <MPD> root element")
        }
        val hasStructure = trimmed.contains("<Period", ignoreCase = true) ||
            trimmed.contains("<AdaptationSet", ignoreCase = true) ||
            trimmed.contains("<Representation", ignoreCase = true)
        if (!hasStructure) {
            return ManifestInspection(isValid = false, reason = "DASH MPD lacks Period/Representation nodes")
        }
        val baseUrlNode = Regex("""<BaseURL[^>]*>([^<]+)</BaseURL>""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val initAttr = Regex("""initialization="([^"$]+)"""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val sample = (baseUrlNode ?: initAttr)?.let { resolveRelativeUrl(baseUrl, it) }
        return ManifestInspection(
            isValid = true,
            sampleChildOrSegmentUrl = sample,
            reason = "Valid DASH MPD manifest"
        )
    }

    private fun resolveRelativeUrl(baseUrl: String, candidate: String): String? {
        return runCatching {
            val resolved = URI(baseUrl).resolve(candidate).toString()
            resolved.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        }.getOrNull()
    }

    fun classifyNoticeText(text: String, url: String?): StreamEntryCategory? {
        val sample = listOf(text, url.orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
        if (sample.isBlank()) return null
        return when {
            AUTH_MESSAGE_REGEX.containsMatchIn(sample) -> StreamEntryCategory.AUTH_REQUIRED
            CONFIG_MESSAGE_REGEX.containsMatchIn(sample) -> StreamEntryCategory.CONFIGURATION_ERROR
            PROMO_MESSAGE_REGEX.containsMatchIn(sample) -> StreamEntryCategory.PROMOTIONAL_CONTENT
            ANNOUNCEMENT_MESSAGE_REGEX.containsMatchIn(sample) -> StreamEntryCategory.PROVIDER_ANNOUNCEMENT
            else -> null
        }
    }

    private fun isHardNoticeOverride(text: String, filename: String?): Boolean {
        if (!filename.isNullOrBlank() && MEDIA_EXTENSIONS.any { filename.lowercase(Locale.US).endsWith(it) }) {
            return false
        }
        return ANNOUNCEMENT_MESSAGE_REGEX.containsMatchIn(text) ||
            PROMO_MESSAGE_REGEX.containsMatchIn(text) ||
            AUTH_MESSAGE_REGEX.containsMatchIn(text) ||
            CONFIG_MESSAGE_REGEX.containsMatchIn(text)
    }

    private fun isNonMediaHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.US).removePrefix("www.")
        if (host.isBlank()) return true
        return NON_MEDIA_HOSTS.any { blocked -> host == blocked || host.endsWith(".$blocked") }
    }

    private fun classifyHostCategory(rawHost: String): StreamEntryCategory {
        val host = rawHost.lowercase(Locale.US).removePrefix("www.")
        return when {
            host.contains("discord") || host == "dsc.gg" || host == "invite.gg" ||
                host.contains("patreon") || host.contains("ko-fi") ||
                host.contains("buymeacoffee") || host.contains("paypal") ||
                host.contains("gofundme") || host.contains("opencollective") ||
                host.contains("stripe") || host == "t.me" || host == "telegram.me" ->
                StreamEntryCategory.PROMOTIONAL_CONTENT
            else -> StreamEntryCategory.EXTERNAL_LINK
        }
    }

    private fun detectMediaFormat(
        rawUrl: String,
        pathLower: String,
        queryLower: String,
        mimeType: String?,
        filename: String?
    ): StreamFormat {
        val fnLower = filename?.lowercase(Locale.US).orEmpty()
        return when {
            mimeType?.contains("mpegurl") == true || pathLower.endsWith(".m3u8") || queryLower.contains(".m3u8") -> StreamFormat.HLS
            mimeType?.contains("dash+xml") == true || pathLower.endsWith(".mpd") || queryLower.contains(".mpd") -> StreamFormat.DASH
            mimeType == "video/mp4" || pathLower.endsWith(".mp4") || fnLower.endsWith(".mp4") -> StreamFormat.MP4
            mimeType == "video/x-matroska" || pathLower.endsWith(".mkv") || fnLower.endsWith(".mkv") -> StreamFormat.MKV
            UrlValidator.isMagnetOrTorrent(rawUrl) -> StreamFormat.MAGNET
            else -> StreamFormat.DIRECT
        }
    }

    private fun buildValidatedStream(
        payload: RawStreamPayload,
        outcome: StreamValidationOutcome,
        extension: ExtensionItem,
        index: Int
    ): StreamSource? {
        val isTorrent = outcome.category == StreamEntryCategory.TORRENT_SOURCE
        val isDirectPlayable = outcome.category == StreamEntryCategory.PLAYABLE_MEDIA && !outcome.normalizedUrl.isNullOrBlank()
        if (!isTorrent && !isDirectPlayable) return null

        val rawName = payload.name.trim()
        val rawTitle = payload.title.ifBlank { payload.description }.trim()
        val filePart = payload.filename.orEmpty()
        val metadataText = listOf(rawName, rawTitle, filePart).filter { it.isNotBlank() }.joinToString(" ")

        // Only detect metadata from validated stream fields (never fabricate defaults!)
        val height = Ranking.parseResolutionHeight(metadataText)
        val sizeBytes = payload.videoSize?.takeIf { it > 0L } ?: Ranking.parseSizeBytes(metadataText)
        val seeders = if (isTorrent) Ranking.parseSeeders(metadataText) else null
        val detection = TamilLanguageDetector.detect(rawName, "$rawTitle $filePart")

        val isCached = isTorrent &&
            !NEGATIVE_CACHED_REGEX.containsMatchIn(metadataText) &&
            POSITIVE_CACHED_REGEX.containsMatchIn(metadataText)

        val displayTitle = rawTitle
            .ifBlank { payload.filename.orEmpty() }
            .ifBlank { rawName }
            .ifBlank { extension.name }

        val keySource = outcome.normalizedUrl ?: outcome.normalizedInfoHash ?: "$index"

        return StreamSource(
            id = "${extension.id}_s_${index}_${keySource.hashCode()}",
            providerId = extension.id,
            providerName = rawName.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: extension.name,
            title = displayTitle,
            description = rawName,
            url = outcome.normalizedUrl,
            infoHash = outcome.normalizedInfoHash,
            fileIdx = payload.fileIdx,
            fileName = payload.filename,
            format = outcome.format,
            entryCategory = outcome.category,
            resolution = when {
                height >= 2160 -> "4K"
                height >= 1440 -> "1440p"
                height >= 1080 -> "1080p"
                height >= 720 -> "720p"
                height >= 480 -> "480p"
                height >= 360 -> "360p"
                else -> null
            },
            resolutionHeight = height,
            codec = Ranking.parseCodec(metadataText),
            hdrTag = Ranking.parseHdrTag(metadataText),
            audioCodec = Ranking.parseAudioCodec(metadataText),
            audioChannels = Ranking.parseAudioChannels(metadataText),
            languages = Ranking.parseAudioLanguages(metadataText),
            hasTamilAudio = detection.hasTamil,
            tamilConfidence = detection.confidence,
            audioState = detection.state,
            sizeBytes = sizeBytes,
            sizeLabel = sizeBytes?.let { TimeFormatters.formatBytes(it).takeIf { s -> s.isNotBlank() } },
            seeders = seeders,
            isCached = isCached,
            isDirectPlayable = isDirectPlayable,
            isExternalOnly = false,
            isTorrent = isTorrent,
            headers = payload.headers,
            trackerUrls = payload.sources,
            validationReasons = outcome.reasons
        )
    }

    private fun extractBriefMessage(body: String, contentType: String): String? {
        if (body.isBlank()) return null
        if (contentType.contains("json") || body.startsWith("{")) {
            val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            val msg = obj?.str("error") ?: obj?.str("message") ?: obj?.str("detail")
            if (!msg.isNullOrBlank()) return msg.take(140)
        }
        if (contentType.contains("html") || HTML_SNIPPET_REGEX.containsMatchIn(body)) {
            return extractHtmlTitle(body)?.take(140)
        }
        return body.replace(Regex("\\s+"), " ").trim().take(120).takeIf { it.isNotBlank() }
    }

    private fun extractHtmlTitle(html: String): String? {
        return Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
