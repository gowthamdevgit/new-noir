package com.company.noir.data.remote.firebase

import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.WatchProgress
import java.security.MessageDigest
import java.util.Locale

data class FirestoreUsageEstimate(
    val dailyReads: Int,
    val dailyWrites: Int,
    val freeTierReadPct: Double,
    val freeTierWritePct: Double
)

object SyncHelpers {

    const val DEFAULT_FIRESTORE_DATABASE_ID = "default"
    const val STANDARD_FIRESTORE_DATABASE_ID = "(default)"

    private val validFirestoreIdRegex = Regex("""^[a-zA-Z0-9_\-]+$""")
    private val hexColorRegex = Regex("""^#[0-9a-fA-F]{6}$""")
    private val emailRegex = Regex("""^[A-Za-z0-9+_.\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$""")

    /**
     * Enforces firestore.rules `isValidId(id)`: `^[a-zA-Z0-9_\-]+$` (1..128 chars).
     * Converts colons, slashes, dots, whitespace, and punctuation cleanly to underscores.
     */
    fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^a-zA-Z0-9_\-]+"""), "_")
            .replace(Regex("""_+"""), "_")
            .trim('_')
            .take(120)
        if (cleaned.isNotBlank() && validFirestoreIdRegex.matches(cleaned)) {
            return cleaned
        }
        val hash = raw.hashCode().toUInt().toString(16)
        return "doc_$hash"
    }

    fun isValidFirestoreId(id: String?): Boolean {
        return !id.isNullOrBlank() && id.length <= 128 && validFirestoreIdRegex.matches(id)
    }

    fun toBlueprintMediaType(type: MediaType): String {
        return when (type) {
            MediaType.MOVIE -> "movie"
            MediaType.SERIES -> "series"
            MediaType.ANIME -> "anime"
            MediaType.LIVE -> "tv"
            MediaType.DOCUMENTARY -> "movie"
        }
    }

    fun fromBlueprintMediaType(raw: String?): MediaType {
        return when (raw?.trim()?.lowercase(Locale.US)) {
            "series" -> MediaType.SERIES
            "anime" -> MediaType.ANIME
            "tv", "channel", "live" -> MediaType.LIVE
            "documentary" -> MediaType.DOCUMENTARY
            else -> MediaType.MOVIE
        }
    }

    fun toBlueprintAddonType(kind: ExtensionKind): String {
        return when (kind) {
            ExtensionKind.STREMIO -> "STREMIO"
            ExtensionKind.NUVIO -> "NUVIO_REPO"
            ExtensionKind.M3U -> "M3U"
            ExtensionKind.CLOUDSTREAM_UNSUPPORTED -> "CUSTOM"
        }
    }

    fun fromBlueprintAddonType(raw: String?): ExtensionKind {
        return when (raw?.trim()?.uppercase(Locale.US)) {
            "NUVIO_REPO", "NUVIO" -> ExtensionKind.NUVIO
            "M3U" -> ExtensionKind.M3U
            else -> ExtensionKind.STREMIO
        }
    }

    fun toBlueprintAspectRatio(mode: AspectRatioMode): String {
        return when (mode) {
            AspectRatioMode.FILL -> "Fill"
            AspectRatioMode.ZOOM -> "Zoom"
            else -> "Fit"
        }
    }

    fun fromBlueprintAspectRatio(raw: String?): AspectRatioMode {
        return when (raw?.trim()) {
            "Fill" -> AspectRatioMode.FILL
            "Zoom" -> AspectRatioMode.ZOOM
            else -> AspectRatioMode.FIT
        }
    }

    fun sanitizeHttpUrlOrNull(raw: String?, maxLen: Int = 600): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 8 || trimmed.length > maxLen) return null
        val lower = trimmed.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        return trimmed
    }

    fun sanitizeHexColorOrDefault(raw: String?, fallback: String = "#FF334B"): String {
        val trimmed = raw?.trim().orEmpty()
        return if (hexColorRegex.matches(trimmed)) trimmed else fallback
    }

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.length in 3..254 && emailRegex.matches(trimmed)
    }

    fun validateLoginInput(email: String, password: String): String? {
        if (!isValidEmail(email)) return "Please enter a valid email address."
        if (password.length < 6) return "Password must be at least 6 characters."
        return null
    }

    fun validateRegisterInput(
        name: String,
        email: String,
        password: String,
        confirmPassword: String
    ): String? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return "Please enter your display name."
        if (cleanName.length > 80) return "Display name must be 80 characters or fewer."
        if (!isValidEmail(email)) return "Please enter a valid email address."
        if (password.length < 6) return "Password must be at least 6 characters."
        if (password != confirmPassword) return "Passwords do not match."
        return null
    }

    fun passwordStrengthScore(password: String): Int {
        if (password.length < 6) return 0
        var score = 1
        if (password.length >= 8) score++
        if (password.any { it.isDigit() } && password.any { it.isLetter() }) score++
        if (password.any { !it.isLetterOrDigit() } && password.any { it.isUpperCase() }) score++
        return score.coerceIn(0, 4)
    }

    fun passwordStrengthLabel(score: Int): String {
        return when (score) {
            0 -> "Too short"
            1 -> "Weak"
            2 -> "Fair"
            3 -> "Good"
            else -> "Strong"
        }
    }

    fun computeProgressPercentage(positionMs: Long, durationMs: Long): Double {
        if (durationMs <= 0L || positionMs <= 0L) return 0.0
        return ((positionMs.toDouble() / durationMs.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    }

    fun isCompleted(positionMs: Long, durationMs: Long, thresholdPercent: Double = 95.0): Boolean {
        val safeThreshold = thresholdPercent.coerceIn(50.0, 99.0)
        return computeProgressPercentage(positionMs, durationMs) >= safeThreshold
    }

    /**
     * Last-write-wins conflict resolution with slight preference for greater progress
     * when timestamps are within 15 seconds of each other.
     */
    fun resolvePlaybackConflict(local: WatchProgress, remote: WatchProgress): WatchProgress {
        val timeDiff = remote.lastWatchedEpochMs - local.lastWatchedEpochMs
        return when {
            timeDiff > 15_000L -> remote
            timeDiff < -15_000L -> local
            remote.positionMs >= local.positionMs -> remote
            else -> local
        }
    }

    fun normalizeManifestUrl(raw: String): String {
        return raw.trim()
            .lowercase(Locale.US)
            .removeSuffix("/")
            .substringBefore("#")
    }

    fun dedupeByManifestUrl(items: List<ExtensionItem>): List<ExtensionItem> {
        val seen = LinkedHashSet<String>()
        return items.filter { seen.add(normalizeManifestUrl(it.manifestUrl)) }
    }

    /**
     * Strips any stream URLs, auth headers, or tokens before writing audioMappings or backups to Firestore.
     */
    fun stripSensitiveStreamFields(map: Map<String, Any?>): Map<String, Any?> {
        val forbidden = setOf(
            "url", "streamurl", "directurl", "externalurl", "infohash", "magnet",
            "signedurl", "headers", "proxyheaders", "token", "accesstoken",
            "apikey", "password", "authorization", "cookie", "secret"
        )
        return map.filterKeys { it.lowercase(Locale.US) !in forbidden }
    }

    fun <T> chunkItems(items: List<T>, chunkSize: Int = 50): List<List<T>> {
        val safeSize = chunkSize.coerceIn(1, 50)
        return items.chunked(safeSize)
    }

    fun hashProfilePin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.trim().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hasMigratableGuestData(
        watchlistCount: Int,
        favoritesCount: Int,
        historyCount: Int,
        progressCount: Int,
        customExtensionsCount: Int
    ): Boolean {
        return (watchlistCount + favoritesCount + historyCount + progressCount + customExtensionsCount) > 0
    }

    fun estimateDailyFirestoreUsage(
        hoursWatchedPerDay: Double = 2.0,
        devices: Int = 2,
        titlesBrowsedPerDay: Int = 10
    ): FirestoreUsageEstimate {
        // 60s cloud throttle = 60 writes/hr during playback + occasional metadata updates
        val writes = ((hoursWatchedPerDay * 60.0) + titlesBrowsedPerDay * 2 + 10).toInt()
        val reads = ((devices * 35) + titlesBrowsedPerDay * 3 + 20)
        return FirestoreUsageEstimate(
            dailyReads = reads,
            dailyWrites = writes,
            freeTierReadPct = ((reads / 50_000.0) * 100.0).coerceAtMost(100.0),
            freeTierWritePct = ((writes / 20_000.0) * 100.0).coerceAtMost(100.0)
        )
    }
}
