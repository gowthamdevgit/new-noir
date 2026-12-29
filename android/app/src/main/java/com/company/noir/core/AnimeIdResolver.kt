package com.company.noir.core

import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import java.util.Locale

data class ParsedEpisodeRef(
    val baseId: String,
    val season: Int,
    val episode: Int
)

data class ProviderTargetResolution(
    val compatible: Boolean,
    val stremioType: String,
    val requestId: String? = null,
    val incompatibilityReason: String? = null,
    val resolvedIdKind: String? = null
)

object AnimeIdResolver {

    /**
     * Parses episode IDs like:
     * - "tt1234567:1:3" -> base="tt1234567", S1E3
     * - "anilist:16498:5" -> base="anilist:16498", S1E5
     * - "mal:16498:5" -> base="mal:16498", S1E5
     * - "kitsu:7442:5" -> base="kitsu:7442", S1E5
     */
    fun parseEpisodeRef(episodeId: String?, fallbackSeason: Int? = null, fallbackEpisode: Int? = null): ParsedEpisodeRef? {
        if (episodeId.isNullOrBlank()) return null
        val clean = episodeId.trim()

        // IMDb format: tt1234567:season:episode
        Regex("""^(tt\d+):(\d+):(\d+)$""").matchEntire(clean)?.let { m ->
            return ParsedEpisodeRef(
                baseId = m.groupValues[1],
                season = m.groupValues[2].toIntOrNull() ?: 1,
                episode = m.groupValues[3].toIntOrNull() ?: 1
            )
        }

        // Prefixed anime format: anilist:123:ep or kitsu:123:ep or mal:123:ep
        Regex("""^(anilist|mal|kitsu|tvdb|tmdb):(\d+):(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(clean)?.let { m ->
            return ParsedEpisodeRef(
                baseId = "${m.groupValues[1].lowercase(Locale.US)}:${m.groupValues[2]}",
                season = fallbackSeason ?: 1,
                episode = m.groupValues[3].toIntOrNull() ?: 1
            )
        }

        // Prefixed format with season & episode: kitsu:123:1:5
        Regex("""^(anilist|mal|kitsu|tvdb|tmdb):(\d+):(\d+):(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(clean)?.let { m ->
            return ParsedEpisodeRef(
                baseId = "${m.groupValues[1].lowercase(Locale.US)}:${m.groupValues[2]}",
                season = m.groupValues[3].toIntOrNull() ?: 1,
                episode = m.groupValues[4].toIntOrNull() ?: 1
            )
        }

        return ParsedEpisodeRef(
            baseId = clean,
            season = fallbackSeason ?: 1,
            episode = fallbackEpisode ?: 1
        )
    }

    fun isAnimeMovie(media: MediaItem): Boolean {
        if (media.type != MediaType.ANIME) return false
        val fmt = media.animeFormat?.uppercase(Locale.US)
        return fmt == "MOVIE" || (media.totalEpisodes == 1 && media.episodes.size <= 1)
    }

    /**
     * Synthesizes selectable Episode 1..N items for AniList anime when metadata didn't include a `videos` array.
     */
    fun buildAnimeEpisodes(
        media: MediaItem,
        airedCount: Int? = null
    ): List<EpisodeItem> {
        if (media.episodes.isNotEmpty()) return media.episodes
        if (media.type != MediaType.ANIME || isAnimeMovie(media)) return emptyList()
        val count = (airedCount ?: media.totalEpisodes ?: 0).coerceIn(0, 1500)
        if (count <= 0) return emptyList()
        val baseId = when {
            media.kitsuId != null -> "kitsu:${media.kitsuId}"
            media.anilistId != null -> "anilist:${media.anilistId}"
            media.malId != null -> "mal:${media.malId}"
            !media.imdbId.isNullOrBlank() -> media.imdbId
            else -> media.id
        }
        val season = media.seasonNumber ?: 1
        return (1..count).map { epNum ->
            val epId = if (baseId.startsWith("tt")) "$baseId:$season:$epNum" else "$baseId:$epNum"
            EpisodeItem(
                id = epId,
                season = season,
                episode = epNum,
                title = "Episode $epNum",
                thumbnailUrl = media.backdropUrl ?: media.posterUrl
            )
        }
    }

    fun normalizeTitle(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun collectCandidateTitles(media: MediaItem): List<String> {
        return (listOf(media.title) + media.alternativeTitles)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinctBy { normalizeTitle(it) }
    }

    fun bestTitleMatch(media: MediaItem, candidates: List<MediaItem>): MediaItem? {
        val targetTitles = collectCandidateTitles(media).map { normalizeTitle(it) }.toSet()
        if (targetTitles.isEmpty() || candidates.isEmpty()) return null

        val scored = candidates.mapNotNull { candidate ->
            val candTitle = normalizeTitle(candidate.title)
            val candAlts = candidate.alternativeTitles.map { normalizeTitle(it) }
            val allCandTitles = listOf(candTitle) + candAlts
            var score = 0
            when {
                allCandTitles.any { it in targetTitles } -> score += 100
                allCandTitles.any { ct -> targetTitles.any { tt -> ct.startsWith(tt) || tt.startsWith(ct) } } -> score += 60
                allCandTitles.any { ct -> targetTitles.any { tt -> ct.contains(tt) || tt.contains(ct) } } -> score += 30
                else -> return@mapNotNull null
            }
            if (media.year != null && candidate.year != null) {
                val diff = kotlin.math.abs(media.year - candidate.year)
                when {
                    diff == 0 -> score += 35
                    diff == 1 -> score += 15
                    diff >= 3 -> score -= 40
                }
            }
            if (isAnimeMovie(media) && candidate.type == MediaType.MOVIE) score += 20
            if (!isAnimeMovie(media) && candidate.type == MediaType.SERIES) score += 20
            if (!candidate.imdbId.isNullOrBlank()) score += 10
            candidate to score
        }

        return scored.maxByOrNull { it.second }?.takeIf { it.second >= 80 }?.first
    }

    /**
     * Resolves the exact Stremio `type` and `id` for a specific provider, respecting `types` and `idPrefixes`.
     */
    fun resolveTargetForProvider(
        provider: ExtensionItem,
        media: MediaItem,
        episodeId: String? = null,
        seasonOverride: Int? = null,
        episodeOverride: Int? = null
    ): ProviderTargetResolution {
        val isAnime = media.type == MediaType.ANIME
        val animeMovie = isAnimeMovie(media)
        val parsedRef = parseEpisodeRef(episodeId, seasonOverride ?: media.seasonNumber, episodeOverride ?: media.episodeNumber)
        val season = seasonOverride ?: parsedRef?.season ?: media.seasonNumber ?: 1
        val episode = episodeOverride ?: parsedRef?.episode ?: media.episodeNumber ?: 1

        val desiredTypes = when {
            media.type == MediaType.LIVE -> listOf("tv", "channel")
            animeMovie -> listOf("movie", "anime")
            isAnime -> listOf("anime", "series")
            media.type == MediaType.SERIES -> listOf("series")
            else -> listOf("movie")
        }

        val providerTypes = provider.types.map { it.lowercase(Locale.US) }
        val matchedType = if (providerTypes.isEmpty()) {
            desiredTypes.first()
        } else {
            desiredTypes.firstOrNull { it in providerTypes }
        }

        if (matchedType == null) {
            return ProviderTargetResolution(
                compatible = false,
                stremioType = desiredTypes.first(),
                incompatibilityReason = "Supports ${provider.types.joinToString("/")} only (needs ${desiredTypes.joinToString(" or ")})"
            )
        }

        // Build candidate IDs in preference order for this provider
        val candidates = buildList {
            if (isAnime && !animeMovie) {
                if (!media.imdbId.isNullOrBlank()) add(Triple("${media.imdbId}:$season:$episode", "tt", "imdb"))
                if (media.kitsuId != null) add(Triple("kitsu:${media.kitsuId}:$episode", "kitsu:", "kitsu"))
                if (media.anilistId != null) add(Triple("anilist:${media.anilistId}:$episode", "anilist:", "anilist"))
                if (media.malId != null) add(Triple("mal:${media.malId}:$episode", "mal:", "mal"))
                if (parsedRef != null && parsedRef.baseId.startsWith("tt")) {
                    add(Triple("${parsedRef.baseId}:${parsedRef.season}:${parsedRef.episode}", "tt", "imdb"))
                }
            } else if (media.type == MediaType.SERIES) {
                if (!episodeId.isNullOrBlank()) {
                    val pfx = idPrefixOf(episodeId)
                    add(Triple(episodeId, pfx, pfx.trimEnd(':')))
                }
                if (!media.imdbId.isNullOrBlank()) add(Triple("${media.imdbId}:$season:$episode", "tt", "imdb"))
                if (media.tmdbId != null) add(Triple("tmdb:${media.tmdbId}:$season:$episode", "tmdb:", "tmdb"))
            } else {
                if (!media.imdbId.isNullOrBlank()) add(Triple(media.imdbId, "tt", "imdb"))
                if (media.kitsuId != null) add(Triple("kitsu:${media.kitsuId}", "kitsu:", "kitsu"))
                if (media.anilistId != null) add(Triple("anilist:${media.anilistId}", "anilist:", "anilist"))
                if (media.malId != null) add(Triple("mal:${media.malId}", "mal:", "mal"))
                if (media.tmdbId != null) add(Triple("tmdb:${media.tmdbId}", "tmdb:", "tmdb"))
                if (!episodeId.isNullOrBlank()) {
                    val pfx = idPrefixOf(episodeId)
                    add(Triple(episodeId, pfx, pfx.trimEnd(':')))
                }
            }
            if (isEmpty()) {
                val pfx = idPrefixOf(media.id)
                add(Triple(media.id, pfx, pfx.trimEnd(':')))
            }
        }.distinctBy { it.first }

        val prefixes = provider.idPrefixes.map { it.lowercase(Locale.US) }
        val chosen = if (prefixes.isEmpty()) {
            // Default Stremio addons without declared idPrefixes usually expect IMDb `tt` or Kitsu IDs
            candidates.firstOrNull { it.second == "tt" }
                ?: candidates.firstOrNull { it.second == "kitsu:" }
                ?: candidates.firstOrNull()
        } else {
            candidates.firstOrNull { (_, pfx, _) ->
                prefixes.any { declared -> pfx.startsWith(declared) || declared == pfx }
            }
        }

        if (chosen == null) {
            val availIds = candidates.map { it.third }.distinct().joinToString(", ")
            return ProviderTargetResolution(
                compatible = false,
                stremioType = matchedType,
                incompatibilityReason = "Requires ID prefix ${provider.idPrefixes.joinToString("/")} (available: $availIds)"
            )
        }

        return ProviderTargetResolution(
            compatible = true,
            stremioType = matchedType,
            requestId = chosen.first,
            resolvedIdKind = chosen.third
        )
    }

    fun formatAnimeMappingSummary(media: MediaItem, season: Int?, episode: Int?): String? {
        if (media.type != MediaType.ANIME && media.anilistId == null && media.malId == null && media.kitsuId == null) {
            return null
        }
        val parts = buildList {
            media.anilistId?.let { add("AniList:$it") }
            media.malId?.let { add("MAL:$it") }
            media.kitsuId?.let { add("Kitsu:$it") }
            media.imdbId?.let { add("IMDb:$it") }
            if (!isAnimeMovie(media)) {
                val s = season ?: media.seasonNumber ?: 1
                val e = episode ?: media.episodeNumber ?: 1
                add("S${s}E${e}")
            }
            if (media.alternativeTitles.isNotEmpty()) {
                add("${media.alternativeTitles.size} alt titles")
            }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun idPrefixOf(id: String): String {
        val lower = id.lowercase(Locale.US)
        return when {
            lower.startsWith("tt") -> "tt"
            lower.contains(':') -> "${lower.substringBefore(':')}:"
            else -> lower.takeWhile { it.isLetter() }
        }
    }
}
