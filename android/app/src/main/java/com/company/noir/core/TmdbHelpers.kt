package com.company.noir.core

import java.security.MessageDigest
import java.util.Locale

enum class TmdbImageSize(val pathSegment: String) {
    W185("w185"),
    W342("w342"),
    W500("w500"),
    W1280("w1280"),
    ORIGINAL("original")
}

object TmdbImageUrls {
    private const val BASE_IMAGE_URL = "https://image.tmdb.org/t/p"

    fun build(path: String?, size: TmdbImageSize): String? {
        val raw = path?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("null", ignoreCase = true) || raw.equals("undefined", ignoreCase = true)) {
            return null
        }
        if (raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) {
            return raw
        }
        val clean = raw.trimStart('/')
        if (clean.isEmpty()) return null
        return "$BASE_IMAGE_URL/${size.pathSegment}/$clean"
    }
}

enum class TmdbAuthMethod(val displayLabel: String) {
    V3_API_KEY("TMDB v3 API Key"),
    BEARER_READ_ACCESS_TOKEN("TMDB Read Access Token")
}

data class TmdbCredential(
    val token: String,
    val authMethod: TmdbAuthMethod,
    val fingerprint: String
)

object TmdbCredentialHelper {
    private val V3_HEX_KEY_REGEX = Regex("^[a-fA-F0-9]{32}$")

    fun parse(rawInput: String?): TmdbCredential? {
        val trimmed = rawInput?.trim().orEmpty()
            .replace(Regex("""^Bearer\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (trimmed.isEmpty()) return null

        val isJwt = trimmed.startsWith("eyJ") && trimmed.count { it == '.' } >= 2
        val method = when {
            isJwt -> TmdbAuthMethod.BEARER_READ_ACCESS_TOKEN
            V3_HEX_KEY_REGEX.matches(trimmed) -> TmdbAuthMethod.V3_API_KEY
            trimmed.length > 48 && trimmed.contains('.') -> TmdbAuthMethod.BEARER_READ_ACCESS_TOKEN
            else -> TmdbAuthMethod.V3_API_KEY
        }
        return TmdbCredential(
            token = trimmed,
            authMethod = method,
            fingerprint = sha256Short("${method.name}:$trimmed")
        )
    }

    private fun sha256Short(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }.take(24)
    }
}
