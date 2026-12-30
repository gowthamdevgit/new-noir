package com.company.noir.core

import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.OttContentTypeFilter
import com.company.noir.data.model.OttFilterState
import com.company.noir.data.model.OttMonetizationType
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.OttSortBy
import com.company.noir.data.model.OttYearPreset
import com.company.noir.data.model.TmdbGenreInfo
import com.company.noir.data.remote.ApiClients
import com.company.noir.data.remote.TmdbClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate
import java.util.Locale

enum class OttNavigationTab(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    TV_SHOWS("TV Shows"),
    TAMIL("Tamil"),
    ANIME("Anime"),
    REGIONAL("Regional")
}

data class OttDiscoverSpec(
    val isTv: Boolean? = null, // null = both movies & tv
    val providerId: Int? = null,
    val sortByMovie: String = "popularity.desc",
    val sortByTv: String = "popularity.desc",
    val originalLanguage: String? = null,
    val genreIdsMovie: Set<Int> = emptySet(),
    val genreIdsTv: Set<Int> = emptySet(),
    val minRating: Float? = null,
    val minVotes: Int? = null,
    val releaseDateLte: String? = null,
    val releaseDateGte: String? = null,
    val digitalReleaseOnly: Boolean = false,
    val monetizations: Set<OttMonetizationType> = setOf(OttMonetizationType.FLATRATE)
)

data class OttCategorySection(
    val id: String,
    val title: String,
    val items: List<MediaItem>,
    val isImdbSection: Boolean = false,
    val isVerifiedImdb: Boolean = false,
    val discoverSpec: OttDiscoverSpec? = null,
    val categoryTabs: Set<OttNavigationTab> = setOf(OttNavigationTab.ALL)
)

object OttCatalogHelper {

    private val withAdsRegex = Regex(
        """\s*(?:free|standard|basic|ad[-\s]?supported|ad[-\s]?free)?\s*(?:with\s+ads|ads)\b""",
        RegexOption.IGNORE_CASE
    )
    private val whitespaceRegex = Regex("""\s+""")
    private val punctRegex = Regex("""[^\p{L}\p{N}+\s]""")

    fun isAdSupportedVariantName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return lower.contains("with ads") || lower.contains("ad-supported") || lower.contains("ad supported")
    }

    private fun isIndependentChannelVariant(lowerName: String): Boolean {
        return lowerName.contains("amazon channel") ||
            lowerName.contains("apple tv channel") ||
            lowerName.contains("roku channel") ||
            lowerName.contains("youtube channel") ||
            lowerName.contains("add-on") ||
            lowerName.contains("addon")
    }

    private fun normalizeBaseName(raw: String): String {
        return whitespaceRegex.replace(
            punctRegex.replace(withAdsRegex.replace(raw, ""), " "),
            " "
        ).trim().lowercase(Locale.US)
    }

    private fun canonicalProviderKey(provider: OttProviderInfo): String {
        val lower = provider.providerName.trim().lowercase(Locale.US)
        if (isIndependentChannelVariant(lower)) {
            return "channel:${normalizeBaseName(lower)}:${provider.providerId}"
        }
        val norm = normalizeBaseName(lower)
        return when {
            norm == "netflix" || norm.startsWith("netflix ") ->
                "brand:netflix"
            (norm == "amazon video" || norm == "prime video" || norm == "amazon prime video" ||
                norm == "amazon prime" || norm.contains("amazon prime") || norm.contains("prime video")) &&
                !norm.contains("mx player") && !norm.contains("minitv") && !norm.contains("channel") ->
                "brand:amazon_prime_video"
            norm == "apple tv" || norm == "apple tv+" || norm == "apple tv plus" ->
                "brand:apple_tv_plus"
            norm == "jiohotstar" || norm == "jio hotstar" || norm == "hotstar" || norm == "disney+ hotstar" || norm == "disney hotstar" ->
                "brand:jiohotstar"
            norm == "sonyliv" || norm == "sony liv" ->
                "brand:sonyliv"
            norm == "zee5" || norm == "zee 5" ->
                "brand:zee5"
            norm == "sunnxt" || norm == "sun nxt" ->
                "brand:sun_nxt"
            norm == "aha" || norm == "aha video" || norm == "aha tamil" || norm == "aha telugu" ->
                "brand:aha"
            norm == "crunchyroll" || norm == "crunchyroll premium" ->
                "brand:crunchyroll"
            norm == "mx player" || norm == "amazon mx player" ->
                "brand:mx_player"
            else -> "base:${norm.ifBlank { provider.providerId.toString() }}"
        }
    }

    private fun canonicalDisplayName(groupKey: String, best: OttProviderInfo): String {
        return when (groupKey) {
            "brand:netflix" -> "Netflix"
            "brand:amazon_prime_video" -> "Amazon Prime Video"
            "brand:apple_tv_plus" -> "Apple TV+"
            "brand:jiohotstar" -> "JioHotstar"
            "brand:sonyliv" -> "Sony LIV"
            "brand:zee5" -> "ZEE5"
            "brand:sun_nxt" -> "Sun NXT"
            "brand:aha" -> "Aha"
            "brand:crunchyroll" -> "Crunchyroll"
            "brand:mx_player" -> "MX Player"
            else -> if (isAdSupportedVariantName(best.providerName)) {
                withAdsRegex.replace(best.providerName, "").trim().ifBlank { best.providerName }
            } else {
                best.providerName.trim()
            }
        }
    }

    fun dedupeAndCleanProviders(providers: List<OttProviderInfo>): List<OttProviderInfo> {
        if (providers.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MutableList<OttProviderInfo>>()
        providers.forEach { provider ->
            if (provider.providerName.isBlank()) return@forEach
            grouped.getOrPut(canonicalProviderKey(provider)) { mutableListOf() }.add(provider)
        }

        return grouped.entries.map { (groupKey, group) ->
            val best = group.sortedWith(
                compareBy<OttProviderInfo> { isAdSupportedVariantName(it.providerName) }
                    .thenBy { it.logoUrl.isNullOrBlank() }
                    .thenBy { !it.providerName.equals(canonicalDisplayName(groupKey, it), ignoreCase = true) }
                    .thenBy { it.providerName.equals("Amazon Video", ignoreCase = true) }
                    .thenBy { it.displayPriority }
                    .thenBy { it.providerId }
            ).first()

            val allIds = group.flatMap { it.allProviderIds }.distinct()
            best.copy(
                providerName = canonicalDisplayName(groupKey, best),
                logoUrl = best.logoUrl ?: group.firstNotNullOfOrNull { it.logoUrl },
                displayPriority = group.minOf { it.displayPriority },
                supportsMovies = group.any { it.supportsMovies },
                supportsTv = group.any { it.supportsTv },
                supportedMonetizations = group.flatMap { it.supportedMonetizations }.distinct(),
                groupedProviderIds = allIds
            )
        }.sortedWith(
            compareBy<OttProviderInfo> { it.displayPriority }
                .thenBy { it.providerName.lowercase(Locale.US) }
        )
    }

    fun prioritizeProviders(
        providers: List<OttProviderInfo>,
        favoriteIds: List<Int>
    ): List<OttProviderInfo> {
        val favSet = favoriteIds.toSet()
        return dedupeAndCleanProviders(providers).sortedWith(
            compareByDescending<OttProviderInfo> { it.providerId in favSet }
                .thenBy { favoriteIds.indexOf(it.providerId).let { idx -> if (idx >= 0) idx else Int.MAX_VALUE } }
                .thenBy { majorIndiaRank(it.providerName) }
                .thenBy { it.displayPriority }
        )
    }

    fun findProviderByKeywords(providers: List<OttProviderInfo>, vararg keywords: String): OttProviderInfo? {
        return providers.firstOrNull { p ->
            val lower = p.providerName.lowercase(Locale.US)
            keywords.any { kw -> lower.contains(kw.lowercase(Locale.US)) }
        }
    }

    fun dedupeConsecutiveSections(
        candidate: List<MediaItem>,
        previousIds: Set<String>,
        minDesired: Int = 4
    ): List<MediaItem> {
        if (candidate.isEmpty() || previousIds.isEmpty()) return candidate
        val filtered = candidate.filterNot { it.id in previousIds }
        return if (filtered.size >= minDesired) filtered else candidate
    }

    private fun majorIndiaRank(name: String): Int {
        val lower = name.lowercase(Locale.US)
        return when {
            lower == "netflix" -> 0
            lower.contains("amazon prime") || lower == "prime video" -> 1
            lower.contains("jiohotstar") || lower.contains("hotstar") -> 2
            lower.contains("sonyliv") || lower.contains("sony liv") -> 3
            lower.contains("zee5") -> 4
            lower.contains("apple tv") -> 5
            lower.contains("sun nxt") -> 6
            lower == "aha" || lower.startsWith("aha ") -> 7
            lower.contains("mx player") -> 8
            lower.contains("crunchyroll") -> 9
            lower.contains("lionsgate") -> 10
            lower.contains("discovery") -> 11
            lower.contains("mubi") -> 12
            else -> 50
        }
    }
}

class OttCatalogService(
    private val tmdb: TmdbClient,
    private val api: ApiClients
) {

    suspend fun loadProviderSections(
        provider: OttProviderInfo,
        tmdbKey: String,
        mdblistKey: String,
        verifiedTamilDubbedCatalog: List<MediaItem> = emptyList(),
        watchRegion: String = "IN"
    ): Triple<List<OttCategorySection>, List<TmdbGenreInfo>, List<TmdbGenreInfo>> = coroutineScope {
        val (movieGenres, tvGenres) = tmdb.fetchGenres(tmdbKey)
        val today = LocalDate.now().toString()
        val sixMonthsAgo = LocalDate.now().minusMonths(6).toString()
        val tomorrow = LocalDate.now().plusDays(1).toString()
        val sixMonthsAhead = LocalDate.now().plusMonths(6).toString()

        fun mGenre(vararg names: String): Set<Int> = movieGenres
            .filter { g -> names.any { g.name.contains(it, ignoreCase = true) } }
            .map { it.id }.toSet()

        fun tGenre(vararg names: String): Set<Int> = tvGenres
            .filter { g -> names.any { g.name.contains(it, ignoreCase = true) } }
            .map { it.id }.toSet()

        val animationMovieIds = mGenre("Animation")
        val animationTvIds = tGenre("Animation")

        val sem = Semaphore(4)
        val mon = setOf(OttMonetizationType.FLATRATE, OttMonetizationType.FREE, OttMonetizationType.ADS)

        suspend fun runMovie(
            sort: String = "popularity.desc",
            lang: String? = null,
            genres: Set<Int> = emptySet(),
            minRating: Float? = null,
            minVotes: Int? = null,
            lte: String? = null,
            gte: String? = null,
            digitalOnly: Boolean = false
        ): List<MediaItem> {
            if (!provider.supportsMovies) return emptyList()
            return sem.withPermit {
                tmdb.discoverMedia(
                    rawKey = tmdbKey,
                    isTv = false,
                    providerId = provider.providerId,
                    providerIds = provider.allProviderIds,
                    attachProvider = provider,
                    watchRegion = watchRegion,
                    monetizations = mon,
                    sortBy = sort,
                    originalLanguage = lang,
                    genreIds = genres,
                    minRating = minRating,
                    minVotes = minVotes,
                    releaseDateLte = lte,
                    releaseDateGte = gte,
                    digitalReleaseOnly = digitalOnly,
                    page = 1
                )
            }
        }

        suspend fun runTv(
            sort: String = "popularity.desc",
            lang: String? = null,
            genres: Set<Int> = emptySet(),
            minRating: Float? = null,
            minVotes: Int? = null,
            lte: String? = null,
            gte: String? = null
        ): List<MediaItem> {
            if (!provider.supportsTv) return emptyList()
            return sem.withPermit {
                tmdb.discoverMedia(
                    rawKey = tmdbKey,
                    isTv = true,
                    providerId = provider.providerId,
                    providerIds = provider.allProviderIds,
                    attachProvider = provider,
                    watchRegion = watchRegion,
                    monetizations = mon,
                    sortBy = sort,
                    originalLanguage = lang,
                    genreIds = genres,
                    minRating = minRating,
                    minVotes = minVotes,
                    releaseDateLte = lte,
                    releaseDateGte = gte,
                    page = 1
                )
            }
        }

        val popularMoviesDef = async { runMovie(sort = "popularity.desc") }
        val popularTvDef = async { runTv(sort = "popularity.desc") }
        val latestMoviesDef = async { runMovie(sort = "primary_release_date.desc", lte = today, minVotes = 5) }
        val recentMoviesDef = async { runMovie(sort = "primary_release_date.desc", gte = sixMonthsAgo, lte = today, minVotes = 3) }
        val latestTvDef = async { runTv(sort = "first_air_date.desc", lte = today, minVotes = 3) }
        val topRatedMoviesRawDef = async { runMovie(sort = "vote_average.desc", minVotes = 300) }
        val topRatedTvRawDef = async { runTv(sort = "vote_average.desc", minVotes = 200) }
        val tamilMoviesDef = async { runMovie(sort = "popularity.desc", lang = "ta") }
        val tamilSeriesDef = async { runTv(sort = "popularity.desc", lang = "ta") }
        val malayalamMoviesDef = async { runMovie(sort = "popularity.desc", lang = "ml") }
        val teluguMoviesDef = async { runMovie(sort = "popularity.desc", lang = "te") }
        val hindiMoviesDef = async { runMovie(sort = "popularity.desc", lang = "hi") }
        val englishMoviesDef = async { runMovie(sort = "popularity.desc", lang = "en") }
        val koreanDramasDef = async { runTv(sort = "popularity.desc", lang = "ko") }
        val animeTvDef = async { runTv(sort = "popularity.desc", lang = "ja", genres = animationTvIds) }
        val animeMoviesDef = async { runMovie(sort = "popularity.desc", lang = "ja", genres = animationMovieIds) }
        val actionMoviesDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Action", "Adventure")) }
        val actionTvDef = async { runTv(sort = "popularity.desc", genres = tGenre("Action")) }
        val crimeMoviesDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Crime", "Thriller")) }
        val crimeTvDef = async { runTv(sort = "popularity.desc", genres = tGenre("Crime", "Mystery")) }
        val horrorDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Horror")) }
        val sciFiMoviesDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Science Fiction")) }
        val sciFiTvDef = async { runTv(sort = "popularity.desc", genres = tGenre("Sci-Fi")) }
        val romanceDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Romance")) }
        val comedyMoviesDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Comedy")) }
        val comedyTvDef = async { runTv(sort = "popularity.desc", genres = tGenre("Comedy")) }
        val familyDef = async { runMovie(sort = "popularity.desc", genres = mGenre("Family")) }
        val kidsTvDef = async { runTv(sort = "popularity.desc", genres = tGenre("Kids", "Family")) }
        val hiddenGemsDef = async { runMovie(sort = "vote_average.desc", minRating = 7.4f, minVotes = 80) }
        val upcomingDef = async { runMovie(sort = "popularity.desc", gte = tomorrow, lte = sixMonthsAhead) }

        val popularMovies = popularMoviesDef.await()
        val popularTv = popularTvDef.await()

        val featuredMixed = (popularMovies.take(8) + popularTv.take(8))
            .sortedByDescending { it.popularity }
            .distinctBy { it.id }

        val trendingMixed = (popularMovies.drop(2).take(8) + popularTv.drop(2).take(8))
            .distinctBy { it.id }
            .ifEmpty { featuredMixed }

        val latestMixed = (latestMoviesDef.await().take(10) + latestTvDef.await().take(10))
            .sortedByDescending { it.releaseDate.orEmpty() }
            .distinctBy { it.id }

        val topMoviesImdbRes = tmdb.enrichItemsWithImdbRatings(
            items = topRatedMoviesRawDef.await(),
            rawKey = tmdbKey,
            mdblistApiKey = mdblistKey,
            apiClients = api,
            minImdbVotes = 500
        )
        val topTvImdbRes = tmdb.enrichItemsWithImdbRatings(
            items = topRatedTvRawDef.await(),
            rawKey = tmdbKey,
            mdblistApiKey = mdblistKey,
            apiClients = api,
            minImdbVotes = 300
        )

        // Verify any Tamil Dubbed Movies genuinely on this platform (strictly from verified dubbed catalog)
        val verifiedDubbedOnPlatform = if (verifiedTamilDubbedCatalog.isNotEmpty() && provider.supportsMovies) {
            verifiedTamilDubbedCatalog.take(10).map { dubItem ->
                async {
                    sem.withPermit {
                        val tid = dubItem.tmdbId ?: return@withPermit null
                        val providers = tmdb.fetchItemWatchProvidersPublic(tid, isTv = false, rawKey = tmdbKey, watchRegion = watchRegion)
                        if (providers.any { it.providerId == provider.providerId }) {
                            dubItem.copy(isTamilDubbed = true, ottProviders = providers)
                        } else null
                    }
                }
            }.awaitAll().filterNotNull()
        } else emptyList()

        val popularInIndia = (tamilMoviesDef.await().take(4) + hindiMoviesDef.await().take(6) +
            teluguMoviesDef.await().take(4) + malayalamMoviesDef.await().take(4))
            .sortedByDescending { it.popularity }
            .distinctBy { it.id }

        val animeCombined = (animeTvDef.await() + animeMoviesDef.await())
            .distinctBy { it.id }
            .sortedByDescending { it.popularity }

        val featuredIds = featuredMixed.take(5).map { it.id }.toSet()
        val hiddenGems = hiddenGemsDef.await().filterNot { it.id in featuredIds }

        val sections = buildList {
            fun addIfNotEmpty(
                id: String,
                title: String,
                items: List<MediaItem>,
                isImdbSection: Boolean = false,
                isVerifiedImdb: Boolean = false,
                spec: OttDiscoverSpec? = null,
                tabs: Set<OttNavigationTab> = setOf(OttNavigationTab.ALL)
            ) {
                val distinct = items.distinctBy { it.id }
                if (distinct.isNotEmpty()) {
                    add(
                        OttCategorySection(
                            id = id,
                            title = title,
                            items = distinct,
                            isImdbSection = isImdbSection,
                            isVerifiedImdb = isVerifiedImdb,
                            discoverSpec = spec,
                            categoryTabs = tabs
                        )
                    )
                }
            }

            addIfNotEmpty(
                "featured",
                "Featured on ${provider.providerName}",
                featuredMixed,
                spec = OttDiscoverSpec(providerId = provider.providerId, sortByMovie = "popularity.desc", sortByTv = "popularity.desc", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "trending",
                "Trending on ${provider.providerName}",
                trendingMixed,
                spec = OttDiscoverSpec(providerId = provider.providerId, sortByMovie = "popularity.desc", sortByTv = "popularity.desc", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL)
            )
            addIfNotEmpty(
                "latest_releases",
                "Latest Releases",
                latestMixed,
                spec = OttDiscoverSpec(providerId = provider.providerId, sortByMovie = "primary_release_date.desc", sortByTv = "first_air_date.desc", releaseDateLte = today, minVotes = 5, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "recent_movies",
                "Recently Released Movies",
                recentMoviesDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, sortByMovie = "primary_release_date.desc", releaseDateGte = sixMonthsAgo, releaseDateLte = today, minVotes = 3, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
            addIfNotEmpty(
                "latest_series",
                "Latest Web Series",
                latestTvDef.await(),
                spec = OttDiscoverSpec(isTv = true, providerId = provider.providerId, sortByTv = "first_air_date.desc", releaseDateLte = today, minVotes = 3, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "top_imdb_movies",
                if (topMoviesImdbRes.hasVerifiedImdbRatings) "Top IMDb Rated Movies" else "Top Rated Movies on TMDB",
                topMoviesImdbRes.items,
                isImdbSection = true,
                isVerifiedImdb = topMoviesImdbRes.hasVerifiedImdbRatings,
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, sortByMovie = "vote_average.desc", minVotes = 300, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
            addIfNotEmpty(
                "top_imdb_series",
                if (topTvImdbRes.hasVerifiedImdbRatings) "Top IMDb Rated Series" else "Top Rated Series on TMDB",
                topTvImdbRes.items,
                isImdbSection = true,
                isVerifiedImdb = topTvImdbRes.hasVerifiedImdbRatings,
                spec = OttDiscoverSpec(isTv = true, providerId = provider.providerId, sortByTv = "vote_average.desc", minVotes = 200, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "popular_india",
                "Popular in India",
                popularInIndia,
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "tamil_movies",
                "Tamil Movies",
                tamilMoviesDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, originalLanguage = "ta", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TAMIL, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "tamil_series",
                "Tamil Web Series",
                tamilSeriesDef.await(),
                spec = OttDiscoverSpec(isTv = true, providerId = provider.providerId, originalLanguage = "ta", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.TV_SHOWS, OttNavigationTab.TAMIL, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "tamil_dubbed",
                "Tamil Dubbed Movies",
                verifiedDubbedOnPlatform,
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TAMIL)
            )
            addIfNotEmpty(
                "malayalam_movies",
                "Malayalam Movies",
                malayalamMoviesDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, originalLanguage = "ml", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "telugu_movies",
                "Telugu Movies",
                teluguMoviesDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, originalLanguage = "te", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "hindi_movies",
                "Hindi Movies",
                hindiMoviesDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, originalLanguage = "hi", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "english_movies",
                "English Movies",
                englishMoviesDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, originalLanguage = "en", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
            addIfNotEmpty(
                "korean_dramas",
                "Korean Dramas",
                koreanDramasDef.await(),
                spec = OttDiscoverSpec(isTv = true, providerId = provider.providerId, originalLanguage = "ko", monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.TV_SHOWS, OttNavigationTab.REGIONAL)
            )
            addIfNotEmpty(
                "anime",
                "Anime",
                animeCombined,
                spec = OttDiscoverSpec(providerId = provider.providerId, originalLanguage = "ja", genreIdsMovie = animationMovieIds, genreIdsTv = animationTvIds, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.ANIME)
            )
            addIfNotEmpty(
                "action_adventure",
                "Action and Adventure",
                (actionMoviesDef.await() + actionTvDef.await()).sortedByDescending { it.popularity },
                spec = OttDiscoverSpec(providerId = provider.providerId, genreIdsMovie = mGenre("Action", "Adventure"), genreIdsTv = tGenre("Action"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "crime_thriller",
                "Crime and Thriller",
                (crimeMoviesDef.await() + crimeTvDef.await()).sortedByDescending { it.popularity },
                spec = OttDiscoverSpec(providerId = provider.providerId, genreIdsMovie = mGenre("Crime", "Thriller"), genreIdsTv = tGenre("Crime", "Mystery"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "horror",
                "Horror",
                horrorDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, genreIdsMovie = mGenre("Horror"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
            addIfNotEmpty(
                "scifi",
                "Science Fiction",
                (sciFiMoviesDef.await() + sciFiTvDef.await()).sortedByDescending { it.popularity },
                spec = OttDiscoverSpec(providerId = provider.providerId, genreIdsMovie = mGenre("Science Fiction"), genreIdsTv = tGenre("Sci-Fi"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "romance",
                "Romance",
                romanceDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, genreIdsMovie = mGenre("Romance"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
            addIfNotEmpty(
                "comedy",
                "Comedy",
                (comedyMoviesDef.await() + comedyTvDef.await()).sortedByDescending { it.popularity },
                spec = OttDiscoverSpec(providerId = provider.providerId, genreIdsMovie = mGenre("Comedy"), genreIdsTv = tGenre("Comedy"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "family_kids",
                "Family and Kids",
                (familyDef.await() + kidsTvDef.await()).sortedByDescending { it.popularity },
                spec = OttDiscoverSpec(providerId = provider.providerId, genreIdsMovie = mGenre("Family"), genreIdsTv = tGenre("Kids", "Family"), monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES, OttNavigationTab.TV_SHOWS)
            )
            addIfNotEmpty(
                "hidden_gems",
                "Hidden Gems",
                hiddenGems,
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, sortByMovie = "vote_average.desc", minRating = 7.4f, minVotes = 80, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
            addIfNotEmpty(
                "upcoming",
                "Upcoming Releases",
                upcomingDef.await(),
                spec = OttDiscoverSpec(isTv = false, providerId = provider.providerId, sortByMovie = "popularity.desc", releaseDateGte = tomorrow, releaseDateLte = sixMonthsAhead, monetizations = mon),
                tabs = setOf(OttNavigationTab.ALL, OttNavigationTab.MOVIES)
            )
        }

        Triple(sections, movieGenres, tvGenres)
    }

    suspend fun discoverFilteredPage(
        provider: OttProviderInfo,
        filter: OttFilterState,
        movieGenres: List<TmdbGenreInfo>,
        tvGenres: List<TmdbGenreInfo>,
        tmdbKey: String,
        mdblistKey: String,
        page: Int = 1,
        watchRegion: String = "IN"
    ): List<MediaItem> = coroutineScope {
        val currentYear = LocalDate.now().year
        val today = LocalDate.now().toString()
        val (dateGte, dateLte) = when (filter.yearPreset) {
            OttYearPreset.ANY -> null to (if (filter.sortBy == OttSortBy.LATEST_RELEASED) today else null)
            OttYearPreset.CURRENT_YEAR -> "$currentYear-01-01" to today
            OttYearPreset.PREVIOUS_YEAR -> "${currentYear - 1}-01-01" to "${currentYear - 1}-12-31"
            OttYearPreset.LAST_5_YEARS -> "${currentYear - 4}-01-01" to today
            OttYearPreset.CUSTOM -> {
                val from = filter.customYearFrom?.let { "$it-01-01" }
                val to = filter.customYearTo?.let { "$it-12-31" }
                from to to
            }
        }

        val includeMovies = provider.supportsMovies &&
            (filter.contentType == OttContentTypeFilter.ALL ||
                filter.contentType == OttContentTypeFilter.MOVIES ||
                filter.contentType == OttContentTypeFilter.ANIME)
        val includeTv = provider.supportsTv &&
            (filter.contentType == OttContentTypeFilter.ALL ||
                filter.contentType == OttContentTypeFilter.SERIES ||
                filter.contentType == OttContentTypeFilter.ANIME)

        val effectiveLangs = if (filter.contentType == OttContentTypeFilter.ANIME) {
            setOf("ja")
        } else if (filter.languages.isEmpty()) {
            setOf<String?>(null)
        } else {
            filter.languages
        }

        val selectedGenreNames = (movieGenres + tvGenres)
            .filter { it.id in filter.genreIds }
            .map { it.name.lowercase(Locale.US) }
            .toSet()

        val mappedMovieGenres = movieGenres.filter { it.id in filter.genreIds || it.name.lowercase(Locale.US) in selectedGenreNames }.map { it.id }.toSet()
        val mappedTvGenres = tvGenres.filter { it.id in filter.genreIds || it.name.lowercase(Locale.US) in selectedGenreNames }.map { it.id }.toSet()

        val animeMovieGenre = if (filter.contentType == OttContentTypeFilter.ANIME) {
            movieGenres.firstOrNull { it.name.equals("Animation", true) }?.id?.let { setOf(it) } ?: emptySet()
        } else emptySet()
        val animeTvGenre = if (filter.contentType == OttContentTypeFilter.ANIME) {
            tvGenres.firstOrNull { it.name.equals("Animation", true) }?.id?.let { setOf(it) } ?: emptySet()
        } else emptySet()

        val minVotes = when (filter.sortBy) {
            OttSortBy.HIGHEST_IMDB, OttSortBy.HIGHEST_TMDB -> 150
            OttSortBy.LATEST_RELEASED -> 3
            else -> null
        }

        val tasks = effectiveLangs.take(3).flatMap { lang ->
            listOfNotNull(
                if (includeMovies) async {
                    tmdb.discoverMedia(
                        rawKey = tmdbKey,
                        isTv = false,
                        providerId = provider.providerId,
                        attachProvider = provider,
                        watchRegion = watchRegion,
                        monetizations = filter.monetizations.ifEmpty { setOf(OttMonetizationType.FLATRATE) },
                        sortBy = filter.sortBy.movieSortParam,
                        originalLanguage = lang,
                        genreIds = mappedMovieGenres + animeMovieGenre,
                        minRating = filter.minRating,
                        minVotes = minVotes,
                        releaseDateLte = dateLte,
                        releaseDateGte = dateGte,
                        page = page
                    )
                } else null,
                if (includeTv) async {
                    tmdb.discoverMedia(
                        rawKey = tmdbKey,
                        isTv = true,
                        providerId = provider.providerId,
                        attachProvider = provider,
                        watchRegion = watchRegion,
                        monetizations = filter.monetizations.ifEmpty { setOf(OttMonetizationType.FLATRATE) },
                        sortBy = filter.sortBy.tvSortParam,
                        originalLanguage = lang,
                        genreIds = mappedTvGenres + animeTvGenre,
                        minRating = filter.minRating,
                        minVotes = minVotes,
                        releaseDateLte = dateLte,
                        releaseDateGte = dateGte,
                        page = page
                    )
                } else null
            )
        }

        var combined = tasks.awaitAll().flatten().distinctBy { it.id }

        if (filter.sortBy == OttSortBy.HIGHEST_IMDB && combined.isNotEmpty()) {
            val res = tmdb.enrichItemsWithImdbRatings(combined, tmdbKey, mdblistKey, api, minImdbVotes = 200)
            combined = if (res.hasVerifiedImdbRatings) {
                res.items.filter { item ->
                    val min = filter.minRating ?: return@filter true
                    (item.ratings.imdb ?: 0.0) >= min.toDouble()
                }
            } else {
                res.items
            }
        }

        when (filter.sortBy) {
            OttSortBy.LATEST_RELEASED -> combined.sortedByDescending { it.releaseDate.orEmpty() }
            OttSortBy.MOST_POPULAR -> combined.sortedByDescending { it.popularity }
            OttSortBy.HIGHEST_IMDB -> combined.sortedByDescending { it.ratings.imdb ?: it.ratings.tmdb ?: 0.0 }
            OttSortBy.HIGHEST_TMDB -> combined.sortedByDescending { it.ratings.tmdb ?: 0.0 }
            OttSortBy.MOST_VOTED -> combined.sortedByDescending { it.ratings.imdbVotes ?: it.ratings.tmdbVotes ?: 0 }
            OttSortBy.ALPHABETICAL -> combined.sortedBy { it.title.lowercase(Locale.US) }
        }
    }

    suspend fun loadDiscoverSpecPage(
        spec: OttDiscoverSpec,
        provider: OttProviderInfo?,
        tmdbKey: String,
        page: Int,
        watchRegion: String = "IN"
    ): List<MediaItem> = coroutineScope {
        val mDef = if (spec.isTv == null || spec.isTv == false) {
            async {
                tmdb.discoverMedia(
                    rawKey = tmdbKey,
                    isTv = false,
                    providerId = spec.providerId,
                    providerIds = provider?.allProviderIds.orEmpty(),
                    attachProvider = provider,
                    watchRegion = watchRegion,
                    monetizations = spec.monetizations,
                    sortBy = spec.sortByMovie,
                    originalLanguage = spec.originalLanguage,
                    genreIds = spec.genreIdsMovie,
                    minRating = spec.minRating,
                    minVotes = spec.minVotes,
                    releaseDateLte = spec.releaseDateLte,
                    releaseDateGte = spec.releaseDateGte,
                    digitalReleaseOnly = spec.digitalReleaseOnly,
                    page = page
                )
            }
        } else null

        val tDef = if (spec.isTv == null || spec.isTv == true) {
            async {
                tmdb.discoverMedia(
                    rawKey = tmdbKey,
                    isTv = true,
                    providerId = spec.providerId,
                    providerIds = provider?.allProviderIds.orEmpty(),
                    attachProvider = provider,
                    watchRegion = watchRegion,
                    monetizations = spec.monetizations,
                    sortBy = spec.sortByTv,
                    originalLanguage = spec.originalLanguage,
                    genreIds = spec.genreIdsTv,
                    minRating = spec.minRating,
                    minVotes = spec.minVotes,
                    releaseDateLte = spec.releaseDateLte,
                    releaseDateGte = spec.releaseDateGte,
                    page = page
                )
            }
        } else null

        (mDef?.await().orEmpty() + tDef?.await().orEmpty())
            .distinctBy { it.id }
            .sortedByDescending { it.popularity }
    }
}
