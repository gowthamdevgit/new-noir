package com.company.noir.data.remote

import com.company.noir.core.AnimeIdResolver
import com.company.noir.core.NoirLogger
import com.company.noir.core.OttCatalogHelper
import com.company.noir.core.TmdbAuthMethod
import com.company.noir.core.TmdbCredential
import com.company.noir.core.TmdbCredentialHelper
import com.company.noir.core.TmdbImageSize
import com.company.noir.core.TmdbImageUrls
import com.company.noir.data.model.CastMember
import com.company.noir.data.model.ContentOrigin
import com.company.noir.data.model.CrewMember
import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaRatings
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.OttMonetizationType
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.PersonDetails
import com.company.noir.data.model.TmdbConnectionState
import com.company.noir.data.model.TmdbConnectionStatus
import com.company.noir.data.model.TmdbGenreInfo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private data class TmdbCacheEntry<T>(
    val value: T,
    val cachedAtMs: Long
)

private sealed interface TmdbFetchResult {
    data class Success(val root: JsonObject) : TmdbFetchResult
    data class Failure(val state: TmdbConnectionState, val message: String) : TmdbFetchResult
}

data class TmdbResolution(
    val tmdbId: Int,
    val isTv: Boolean
)

data class ImdbEnrichmentResult(
    val items: List<MediaItem>,
    val hasVerifiedImdbRatings: Boolean
)

class TmdbClient(
    private val http: NoirHttpClient = NoirHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mediaCache = ConcurrentHashMap<String, TmdbCacheEntry<MediaItem>>()
    private val personCache = ConcurrentHashMap<String, TmdbCacheEntry<PersonDetails>>()
    private val seasonCache = ConcurrentHashMap<String, TmdbCacheEntry<List<EpisodeItem>>>()
    private val idResolutionCache = ConcurrentHashMap<String, TmdbCacheEntry<TmdbResolution>>()
    private val providersCache = ConcurrentHashMap<String, TmdbCacheEntry<List<OttProviderInfo>>>()
    private val genresCache = ConcurrentHashMap<String, TmdbCacheEntry<Pair<List<TmdbGenreInfo>, List<TmdbGenreInfo>>>>()
    private val externalImdbCache = ConcurrentHashMap<String, TmdbCacheEntry<String>>()
    private val imdbRatingCache = ConcurrentHashMap<String, TmdbCacheEntry<MediaRatings>>()
    private val itemProvidersCache = ConcurrentHashMap<String, TmdbCacheEntry<List<OttProviderInfo>>>()

    @Volatile
    private var activeCredFingerprint: String? = null

    fun invalidateCache() {
        mediaCache.clear()
        personCache.clear()
        seasonCache.clear()
        idResolutionCache.clear()
        providersCache.clear()
        genresCache.clear()
        itemProvidersCache.clear()
        NoirLogger.i(TAG_TMDB, "Invalidated TMDB metadata cache")
    }

    private fun ensureCacheMatchesCredential(cred: TmdbCredential) {
        if (activeCredFingerprint != cred.fingerprint) {
            invalidateCache()
            activeCredFingerprint = cred.fingerprint
        }
    }

    suspend fun validateCredential(rawInput: String): TmdbConnectionStatus {
        val cred = TmdbCredentialHelper.parse(rawInput)
            ?: return TmdbConnectionStatus(
                state = TmdbConnectionState.INVALID_KEY,
                message = "Invalid API key"
            )

        return when (val result = fetchJson("/3/authentication", cred)) {
            is TmdbFetchResult.Success -> {
                val ok = result.root["success"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: true
                if (ok) {
                    ensureCacheMatchesCredential(cred)
                    TmdbConnectionStatus(
                        state = TmdbConnectionState.CONNECTED,
                        message = "Connected successfully",
                        authTypeLabel = cred.authMethod.displayLabel
                    )
                } else {
                    TmdbConnectionStatus(
                        state = TmdbConnectionState.INVALID_KEY,
                        message = "Invalid API key",
                        authTypeLabel = cred.authMethod.displayLabel
                    )
                }
            }
            is TmdbFetchResult.Failure -> {
                TmdbConnectionStatus(
                    state = result.state,
                    message = result.message,
                    authTypeLabel = cred.authMethod.displayLabel
                )
            }
        }
    }

    suspend fun fetchTrending(
        rawKey: String,
        mediaType: String = "movie",
        timeWindow: String = "week"
    ): List<MediaItem> {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return emptyList()
        ensureCacheMatchesCredential(cred)
        val res = fetchJson("/3/trending/$mediaType/$timeWindow", cred) as? TmdbFetchResult.Success ?: return emptyList()
        val results = res.root["results"]?.jsonArray ?: return emptyList()
        val genresPair = fetchGenres(rawKey)
        val genreMap = (if (mediaType == "tv") genresPair.second else genresPair.first).associate { it.id to it.name }
        return results.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            parseSummaryCard(o, isTvFallback = mediaType == "tv", genreMap = genreMap)
        }
    }

    suspend fun fetchIndiaWatchProviders(
        rawKey: String,
        watchRegion: String = "IN"
    ): Pair<List<OttProviderInfo>, TmdbConnectionStatus> = coroutineScope {
        val cred = TmdbCredentialHelper.parse(rawKey)
            ?: return@coroutineScope emptyList<OttProviderInfo>() to TmdbConnectionStatus(
                TmdbConnectionState.UNCONFIGURED,
                "TMDB key not configured"
            )
        ensureCacheMatchesCredential(cred)
        val cacheKey = "${cred.fingerprint}:providers:$watchRegion"
        providersCache[cacheKey]?.let { entry ->
            if (System.currentTimeMillis() - entry.cachedAtMs <= LONG_CACHE_TTL_MS) {
                return@coroutineScope entry.value to TmdbConnectionStatus(
                    TmdbConnectionState.CONNECTED,
                    "Connected successfully",
                    cred.authMethod.displayLabel
                )
            }
        }

        val movieDef = async { fetchJson("/3/watch/providers/movie?watch_region=$watchRegion&language=en-US", cred) }
        val tvDef = async { fetchJson("/3/watch/providers/tv?watch_region=$watchRegion&language=en-US", cred) }
        val movieRes = movieDef.await()
        val tvRes = tvDef.await()

        val failure = (movieRes as? TmdbFetchResult.Failure) ?: (tvRes as? TmdbFetchResult.Failure)
        val movieRoot = (movieRes as? TmdbFetchResult.Success)?.root
        val tvRoot = (tvRes as? TmdbFetchResult.Success)?.root
        if (movieRoot == null && tvRoot == null) {
            return@coroutineScope emptyList<OttProviderInfo>() to TmdbConnectionStatus(
                failure?.state ?: TmdbConnectionState.FAILED,
                failure?.message ?: "Request failed",
                cred.authMethod.displayLabel
            )
        }

        val merged = mergeWatchProviderResults(movieRoot, tvRoot, watchRegion)
        if (merged.isNotEmpty()) {
            providersCache[cacheKey] = TmdbCacheEntry(merged, System.currentTimeMillis())
        }
        merged to TmdbConnectionStatus(
            TmdbConnectionState.CONNECTED,
            "Connected successfully",
            cred.authMethod.displayLabel
        )
    }

    internal fun mergeWatchProviderResults(
        movieRoot: JsonObject?,
        tvRoot: JsonObject?,
        watchRegion: String = "IN"
    ): List<OttProviderInfo> {
        val byId = LinkedHashMap<Int, OttProviderInfo>()

        fun ingest(root: JsonObject?, isTv: Boolean) {
            val arr = root?.get("results") as? JsonArray ?: return
            arr.forEach { elem ->
                val o = elem as? JsonObject ?: return@forEach
                val id = o.int("provider_id") ?: return@forEach
                val name = o.str("provider_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
                val logo = TmdbImageUrls.build(o.str("logo_path"), TmdbImageSize.W185)
                val regionalPriority = (o["display_priorities"] as? JsonObject)?.int(watchRegion)
                    ?: o.int("display_priority")
                    ?: 999
                val existing = byId[id]
                byId[id] = if (existing == null) {
                    OttProviderInfo(
                        providerId = id,
                        providerName = name,
                        logoUrl = logo,
                        displayPriority = regionalPriority,
                        supportsMovies = !isTv,
                        supportsTv = isTv,
                        accentHex = inferProviderAccentHex(name)
                    )
                } else {
                    existing.copy(
                        logoUrl = existing.logoUrl ?: logo,
                        displayPriority = minOf(existing.displayPriority, regionalPriority),
                        supportsMovies = existing.supportsMovies || !isTv,
                        supportsTv = existing.supportsTv || isTv
                    )
                }
            }
        }

        ingest(movieRoot, isTv = false)
        ingest(tvRoot, isTv = true)

        return OttCatalogHelper.dedupeAndCleanProviders(byId.values.toList())
    }

    suspend fun fetchGenres(rawKey: String): Pair<List<TmdbGenreInfo>, List<TmdbGenreInfo>> = coroutineScope {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return@coroutineScope emptyList<TmdbGenreInfo>() to emptyList()
        ensureCacheMatchesCredential(cred)
        val cacheKey = "${cred.fingerprint}:genres"
        genresCache[cacheKey]?.let { entry ->
            if (System.currentTimeMillis() - entry.cachedAtMs <= LONG_CACHE_TTL_MS) {
                return@coroutineScope entry.value
            }
        }
        val movieDef = async { fetchJson("/3/genre/movie/list?language=en-US", cred) }
        val tvDef = async { fetchJson("/3/genre/tv/list?language=en-US", cred) }
        val movieGenres = parseGenreArray((movieDef.await() as? TmdbFetchResult.Success)?.root?.get("genres") as? JsonArray)
        val tvGenres = parseGenreArray((tvDef.await() as? TmdbFetchResult.Success)?.root?.get("genres") as? JsonArray)
        val pair = movieGenres to tvGenres
        if (movieGenres.isNotEmpty() || tvGenres.isNotEmpty()) {
            genresCache[cacheKey] = TmdbCacheEntry(pair, System.currentTimeMillis())
        }
        pair
    }

    private fun parseGenreArray(arr: JsonArray?): List<TmdbGenreInfo> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o.int("id") ?: return@mapNotNull null
            val name = o.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TmdbGenreInfo(id, name)
        }
    }

    suspend fun discoverMedia(
        rawKey: String,
        isTv: Boolean,
        providerId: Int? = null,
        providerIds: List<Int> = emptyList(),
        attachProvider: OttProviderInfo? = null,
        watchRegion: String = "IN",
        monetizations: Set<OttMonetizationType> = setOf(OttMonetizationType.FLATRATE),
        sortBy: String = "popularity.desc",
        originalLanguage: String? = null,
        genreIds: Set<Int> = emptySet(),
        minRating: Float? = null,
        minVotes: Int? = null,
        releaseDateLte: String? = null,
        releaseDateGte: String? = null,
        digitalReleaseOnly: Boolean = false,
        page: Int = 1
    ): List<MediaItem> {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return emptyList()
        ensureCacheMatchesCredential(cred)
        val endpoint = if (isTv) "/3/discover/tv" else "/3/discover/movie"
        val dateField = if (isTv) "first_air_date" else "primary_release_date"

        val effectiveProviderIds = (providerIds + listOfNotNull(providerId)).distinct()
        val params = buildList {
            add("watch_region=${encode(watchRegion)}")
            add("sort_by=${encode(sortBy)}")
            add("include_adult=false")
            add("page=${page.coerceAtLeast(1)}")
            if (effectiveProviderIds.isNotEmpty()) {
                val idQuery = effectiveProviderIds.joinToString("|")
                add("with_watch_providers=${encode(idQuery)}")
                val monStr = monetizations.joinToString("|") { it.tmdbValue }
                if (monStr.isNotBlank()) add("with_watch_monetization_types=${encode(monStr)}")
            } else if (monetizations.isNotEmpty() && digitalReleaseOnly) {
                add("with_watch_monetization_types=${encode(monetizations.joinToString("|") { it.tmdbValue })}")
            }
            if (!originalLanguage.isNullOrBlank()) {
                add("with_original_language=${encode(originalLanguage)}")
            }
            if (genreIds.isNotEmpty()) {
                add("with_genres=${encode(genreIds.joinToString(","))}")
            }
            if (minRating != null) {
                add("vote_average.gte=$minRating")
            }
            if (minVotes != null && minVotes > 0) {
                add("vote_count.gte=$minVotes")
            }
            if (!releaseDateLte.isNullOrBlank()) {
                add("$dateField.lte=${encode(releaseDateLte)}")
            }
            if (!releaseDateGte.isNullOrBlank()) {
                add("$dateField.gte=${encode(releaseDateGte)}")
            }
            if (digitalReleaseOnly && !isTv) {
                add("with_release_type=4")
            }
        }

        val res = fetchJson("$endpoint?${params.joinToString("&")}", cred) as? TmdbFetchResult.Success
            ?: return emptyList()
        val arr = res.root["results"] as? JsonArray ?: return emptyList()
        val genresPair = fetchGenres(rawKey)
        val genreMap = (if (isTv) genresPair.second else genresPair.first).associate { it.id to it.name }

        return arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            parseSummaryCard(
                o = o,
                isTvFallback = isTv,
                genreMap = genreMap,
                attachedProviders = listOfNotNull(attachProvider)
            )
        }
    }

    suspend fun fetchUpcomingMovies(rawKey: String, watchRegion: String = "IN"): List<MediaItem> {
        val tomorrow = LocalDate.now().plusDays(1).toString()
        val maxFuture = LocalDate.now().plusMonths(8).toString()
        return discoverMedia(
            rawKey = rawKey,
            isTv = false,
            watchRegion = watchRegion,
            sortBy = "popularity.desc",
            releaseDateGte = tomorrow,
            releaseDateLte = maxFuture,
            page = 1
        )
    }

    suspend fun fetchExternalImdbId(tmdbId: Int, isTv: Boolean, rawKey: String): String? {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return null
        val cacheKey = "${if (isTv) "tv" else "movie"}:$tmdbId"
        externalImdbCache[cacheKey]?.let { entry ->
            if (System.currentTimeMillis() - entry.cachedAtMs <= LONG_CACHE_TTL_MS) {
                return entry.value
            }
        }
        val path = if (isTv) "/3/tv/$tmdbId/external_ids" else "/3/movie/$tmdbId/external_ids"
        val res = fetchJson(path, cred) as? TmdbFetchResult.Success ?: return null
        val imdbId = res.root.str("imdb_id")?.takeIf { it.startsWith("tt", ignoreCase = true) }
        if (imdbId != null) {
            externalImdbCache[cacheKey] = TmdbCacheEntry(imdbId, System.currentTimeMillis())
        }
        return imdbId
    }

    suspend fun enrichItemsWithImdbRatings(
        items: List<MediaItem>,
        rawKey: String,
        mdblistApiKey: String,
        apiClients: ApiClients,
        minImdbVotes: Int = 500
    ): ImdbEnrichmentResult = coroutineScope {
        if (items.isEmpty()) return@coroutineScope ImdbEnrichmentResult(emptyList(), false)
        val sem = Semaphore(4)
        val enriched = items.take(18).map { item ->
            async {
                sem.withPermit {
                    val isTv = item.type == MediaType.SERIES ||
                        (item.type == MediaType.ANIME && !AnimeIdResolver.isAnimeMovie(item))
                    val imdbId = item.imdbId?.takeIf { it.startsWith("tt", true) }
                        ?: item.tmdbId?.let { fetchExternalImdbId(it, isTv, rawKey) }
                        ?: return@withPermit item

                    val cachedRating = imdbRatingCache[imdbId]?.takeIf {
                        System.currentTimeMillis() - it.cachedAtMs <= LONG_CACHE_TTL_MS
                    }?.value

                    val resolvedRatings = cachedRating ?: run {
                        val mdb = if (mdblistApiKey.isNotBlank()) {
                            runCatching { apiClients.fetchMdbListRatings(mdblistApiKey, imdbId) }.getOrNull()
                        } else null

                        val imdbScore = mdb?.imdb ?: runCatching {
                            apiClients.fetchCinemetaImdbRating(imdbId, isTv)
                        }.getOrNull()

                        if (imdbScore != null && imdbScore > 0.0) {
                            val r = MediaRatings(
                                imdb = imdbScore,
                                imdbVotes = mdb?.imdbVotes,
                                tmdb = item.ratings.tmdb,
                                tmdbVotes = item.ratings.tmdbVotes,
                                rottenTomatoes = mdb?.rottenTomatoes ?: item.ratings.rottenTomatoes,
                                metacritic = mdb?.metacritic ?: item.ratings.metacritic,
                                anilist = item.ratings.anilist
                            )
                            imdbRatingCache[imdbId] = TmdbCacheEntry(r, System.currentTimeMillis())
                            r
                        } else null
                    }

                    if (resolvedRatings?.imdb != null) {
                        item.copy(
                            imdbId = imdbId,
                            ratings = item.ratings.copy(
                                imdb = resolvedRatings.imdb,
                                imdbVotes = resolvedRatings.imdbVotes ?: item.ratings.imdbVotes,
                                rottenTomatoes = resolvedRatings.rottenTomatoes ?: item.ratings.rottenTomatoes,
                                metacritic = resolvedRatings.metacritic ?: item.ratings.metacritic
                            )
                        )
                    } else {
                        item.copy(imdbId = imdbId)
                    }
                }
            }
        }.awaitAll()

        val withRealImdb = enriched.filter { item ->
            val score = item.ratings.imdb ?: return@filter false
            val votes = item.ratings.imdbVotes
            score > 0.0 && (votes == null || votes >= minImdbVotes)
        }
        return@coroutineScope if (withRealImdb.size >= 3) {
            val sorted = withRealImdb.sortedWith(
                compareByDescending<MediaItem> { it.ratings.imdb ?: 0.0 }
                    .thenByDescending { it.ratings.imdbVotes ?: it.ratings.tmdbVotes ?: 0 }
            )
            ImdbEnrichmentResult(sorted, hasVerifiedImdbRatings = true)
        } else {
            ImdbEnrichmentResult(enriched, hasVerifiedImdbRatings = false)
        }
    }

    suspend fun fetchItemWatchProvidersPublic(
        tmdbId: Int,
        isTv: Boolean,
        rawKey: String,
        watchRegion: String = "IN"
    ): List<OttProviderInfo> {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return emptyList()
        return fetchItemWatchProviders(tmdbId, isTv, cred, watchRegion)
    }

    suspend fun fetchItemTitleLogo(
        tmdbId: Int,
        isTv: Boolean,
        rawKey: String
    ): String? {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return null
        val path = if (isTv) "/3/tv/$tmdbId/images" else "/3/movie/$tmdbId/images"
        val res = fetchJson("$path?include_image_language=en,ta,null", cred) as? TmdbFetchResult.Success
            ?: return null
        return pickBestLogo(res.root["logos"] as? JsonArray, originalLang = null)
    }

    suspend fun searchProviderMedia(
        provider: OttProviderInfo,
        query: String,
        rawKey: String,
        watchRegion: String = "IN"
    ): List<MediaItem> = coroutineScope {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return@coroutineScope emptyList()
        val clean = query.trim()
        if (clean.isEmpty()) return@coroutineScope emptyList()

        val movieDef = async {
            if (provider.supportsMovies) {
                fetchJson("/3/search/movie?query=${encode(clean)}&include_adult=false", cred)
            } else null
        }
        val tvDef = async {
            if (provider.supportsTv) {
                fetchJson("/3/search/tv?query=${encode(clean)}&include_adult=false", cred)
            } else null
        }

        val genresPair = fetchGenres(rawKey)
        val movieGenreMap = genresPair.first.associate { it.id to it.name }
        val tvGenreMap = genresPair.second.associate { it.id to it.name }

        val movieCandidates = ((movieDef.await() as? TmdbFetchResult.Success)?.root?.get("results") as? JsonArray)
            .orEmpty()
            .take(10)
            .mapNotNull { (it as? JsonObject)?.let { o -> parseSummaryCard(o, isTvFallback = false, genreMap = movieGenreMap) } }

        val tvCandidates = ((tvDef.await() as? TmdbFetchResult.Success)?.root?.get("results") as? JsonArray)
            .orEmpty()
            .take(10)
            .mapNotNull { (it as? JsonObject)?.let { o -> parseSummaryCard(o, isTvFallback = true, genreMap = tvGenreMap) } }

        val sem = Semaphore(4)
        (movieCandidates + tvCandidates).map { candidate ->
            async {
                sem.withPermit {
                    val tid = candidate.tmdbId ?: return@withPermit null
                    val isTv = candidate.type == MediaType.SERIES
                    val providers = fetchItemWatchProviders(tid, isTv, cred, watchRegion)
                    if (providers.any { it.providerId == provider.providerId }) {
                        candidate.copy(ottProviders = providers)
                    } else null
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun fetchItemWatchProviders(
        tmdbId: Int,
        isTv: Boolean,
        cred: TmdbCredential,
        watchRegion: String = "IN"
    ): List<OttProviderInfo> {
        val cacheKey = "${cred.fingerprint}:wp:${if (isTv) "tv" else "movie"}:$tmdbId:$watchRegion"
        itemProvidersCache[cacheKey]?.let { entry ->
            if (System.currentTimeMillis() - entry.cachedAtMs <= LONG_CACHE_TTL_MS) {
                return entry.value
            }
        }
        val path = if (isTv) "/3/tv/$tmdbId/watch/providers" else "/3/movie/$tmdbId/watch/providers"
        val res = fetchJson(path, cred) as? TmdbFetchResult.Success ?: return emptyList()
        val regionObj = (res.root["results"] as? JsonObject)?.get(watchRegion) as? JsonObject ?: return emptyList()

        val byId = LinkedHashMap<Int, OttProviderInfo>()
        OttMonetizationType.entries.forEach { mon ->
            val arr = regionObj[mon.tmdbValue] as? JsonArray ?: return@forEach
            arr.forEach { elem ->
                val o = elem as? JsonObject ?: return@forEach
                val pid = o.int("provider_id") ?: return@forEach
                val pname = o.str("provider_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
                val logo = TmdbImageUrls.build(o.str("logo_path"), TmdbImageSize.W185)
                val prio = o.int("display_priority") ?: 999
                val existing = byId[pid]
                byId[pid] = if (existing == null) {
                    OttProviderInfo(
                        providerId = pid,
                        providerName = pname,
                        logoUrl = logo,
                        displayPriority = prio,
                        supportsMovies = !isTv,
                        supportsTv = isTv,
                        accentHex = inferProviderAccentHex(pname),
                        supportedMonetizations = listOf(mon)
                    )
                } else {
                    existing.copy(
                        supportedMonetizations = (existing.supportedMonetizations + mon).distinct()
                    )
                }
            }
        }

        val sorted = OttCatalogHelper.dedupeAndCleanProviders(byId.values.toList())
        if (sorted.isNotEmpty()) {
            itemProvidersCache[cacheKey] = TmdbCacheEntry(sorted, System.currentTimeMillis())
        }
        return sorted
    }

    suspend fun enrichMedia(item: MediaItem, rawKey: String): Pair<MediaItem?, TmdbConnectionStatus> {
        val cred = TmdbCredentialHelper.parse(rawKey)
            ?: return null to TmdbConnectionStatus(TmdbConnectionState.UNCONFIGURED, "TMDB key not configured")
        ensureCacheMatchesCredential(cred)

        val cacheKey = "${cred.fingerprint}:${item.id}:${item.tmdbId ?: 0}:${item.imdbId.orEmpty()}"
        mediaCache[cacheKey]?.let { entry ->
            if (System.currentTimeMillis() - entry.cachedAtMs <= CACHE_TTL_MS) {
                return entry.value to TmdbConnectionStatus(
                    TmdbConnectionState.CONNECTED,
                    "Connected successfully",
                    cred.authMethod.displayLabel
                )
            }
        }

        val (resolved, resStatus) = resolveTmdbTarget(item, cred)
        if (resolved == null) {
            return null to resStatus
        }

        val enriched = if (resolved.isTv) {
            fetchTvDetailsBundle(item, resolved.tmdbId, cred)
        } else {
            fetchMovieDetailsBundle(item, resolved.tmdbId, cred)
        }

        val (mergedItem, status) = enriched
        if (mergedItem != null && status.state == TmdbConnectionState.CONNECTED) {
            mediaCache[cacheKey] = TmdbCacheEntry(mergedItem, System.currentTimeMillis())
        }
        return mergedItem to status
    }

    suspend fun fetchSeasonEpisodes(
        seriesTmdbId: Int,
        seasonNumber: Int,
        rawKey: String
    ): List<EpisodeItem> {
        val cred = TmdbCredentialHelper.parse(rawKey) ?: return emptyList()
        ensureCacheMatchesCredential(cred)
        val cacheKey = "${cred.fingerprint}:tv:$seriesTmdbId:s$seasonNumber"
        seasonCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs <= CACHE_TTL_MS) {
                return cached.value
            }
        }
        val res = fetchJson("/3/tv/$seriesTmdbId/season/$seasonNumber", cred) as? TmdbFetchResult.Success
            ?: return emptyList()
        val episodes = parseSeasonEpisodes(res.root, seriesTmdbId, seasonNumber)
        if (episodes.isNotEmpty()) {
            seasonCache[cacheKey] = TmdbCacheEntry(episodes, System.currentTimeMillis())
        }
        return episodes
    }

    suspend fun fetchPersonDetails(personId: Int, rawKey: String): Pair<PersonDetails?, TmdbConnectionStatus> {
        val cred = TmdbCredentialHelper.parse(rawKey)
            ?: return null to TmdbConnectionStatus(TmdbConnectionState.UNCONFIGURED, "TMDB key not configured")
        ensureCacheMatchesCredential(cred)

        val cacheKey = "${cred.fingerprint}:person:$personId"
        personCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs <= CACHE_TTL_MS) {
                return cached.value to TmdbConnectionStatus(
                    TmdbConnectionState.CONNECTED,
                    "Connected successfully",
                    cred.authMethod.displayLabel
                )
            }
        }

        val result = fetchJson("/3/person/$personId?append_to_response=combined_credits", cred)
        return when (result) {
            is TmdbFetchResult.Failure -> null to TmdbConnectionStatus(result.state, result.message, cred.authMethod.displayLabel)
            is TmdbFetchResult.Success -> {
                val root = result.root
                val name = root.str("name") ?: return null to TmdbConnectionStatus(TmdbConnectionState.FAILED, "Missing person name")
                val creditsObj = root["combined_credits"] as? JsonObject
                val castCredits = (creditsObj?.get("cast") as? JsonArray).orEmpty()
                val crewCredits = (creditsObj?.get("crew") as? JsonArray).orEmpty()
                val combined = (castCredits + crewCredits)
                    .mapNotNull { elem ->
                        val o = elem as? JsonObject ?: return@mapNotNull null
                        val mt = o.str("media_type")
                        if (mt != "movie" && mt != "tv") return@mapNotNull null
                        parseSummaryCard(o, isTvFallback = mt == "tv")
                    }
                    .distinctBy { it.tmdbId ?: it.id.hashCode() }
                    .sortedByDescending { it.popularity }
                    .take(24)

                val person = PersonDetails(
                    tmdbPersonId = personId,
                    name = name,
                    biography = root.str("biography").orEmpty().trim(),
                    birthday = root.str("birthday")?.takeIf { it.isNotBlank() },
                    deathday = root.str("deathday")?.takeIf { it.isNotBlank() },
                    placeOfBirth = root.str("place_of_birth")?.takeIf { it.isNotBlank() },
                    profileUrl = TmdbImageUrls.build(root.str("profile_path"), TmdbImageSize.W342),
                    knownForDepartment = root.str("known_for_department")?.takeIf { it.isNotBlank() },
                    knownForCredits = combined
                )
                personCache[cacheKey] = TmdbCacheEntry(person, System.currentTimeMillis())
                person to TmdbConnectionStatus(TmdbConnectionState.CONNECTED, "Connected successfully", cred.authMethod.displayLabel)
            }
        }
    }

    private suspend fun resolveTmdbTarget(
        item: MediaItem,
        cred: TmdbCredential
    ): Pair<TmdbResolution?, TmdbConnectionStatus> {
        val defaultIsTv = item.type == MediaType.SERIES ||
            (item.type == MediaType.ANIME && !AnimeIdResolver.isAnimeMovie(item))

        // 1. Direct TMDB ID (also accept "tmdb:12345" style id, NEVER AniList/MAL/IMDb numeric strings)
        val explicitTmdbId = item.tmdbId ?: item.id.takeIf { it.startsWith("tmdb:", ignoreCase = true) }
            ?.substringAfter(':')?.substringBefore(':')?.toIntOrNull()
        if (explicitTmdbId != null && explicitTmdbId > 0) {
            return TmdbResolution(explicitTmdbId, defaultIsTv) to TmdbConnectionStatus(
                TmdbConnectionState.CONNECTED,
                "Connected successfully",
                cred.authMethod.displayLabel
            )
        }

        val resolutionKey = "${cred.fingerprint}:${item.id}:${item.imdbId.orEmpty()}:${item.title}:${item.year ?: 0}"
        idResolutionCache[resolutionKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs <= CACHE_TTL_MS) {
                return cached.value to TmdbConnectionStatus(TmdbConnectionState.CONNECTED, "Connected successfully", cred.authMethod.displayLabel)
            }
        }

        // 2. IMDb ID conversion via /3/find/{external_id}?external_source=imdb_id
        val imdbId = item.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: item.id.takeIf { it.startsWith("tt", ignoreCase = true) }?.substringBefore(':')
        if (!imdbId.isNullOrBlank()) {
            val findRes = fetchJson("/3/find/${encode(imdbId)}?external_source=imdb_id", cred)
            when (findRes) {
                is TmdbFetchResult.Failure -> {
                    if (findRes.state == TmdbConnectionState.INVALID_KEY ||
                        findRes.state == TmdbConnectionState.NETWORK_UNAVAILABLE ||
                        findRes.state == TmdbConnectionState.RATE_LIMITED
                    ) {
                        return null to TmdbConnectionStatus(findRes.state, findRes.message, cred.authMethod.displayLabel)
                    }
                }
                is TmdbFetchResult.Success -> {
                    val movieResults = (findRes.root["movie_results"] as? JsonArray).orEmpty()
                    val tvResults = (findRes.root["tv_results"] as? JsonArray).orEmpty()
                    val preferredObj = if (defaultIsTv) {
                        tvResults.firstOrNull() as? JsonObject ?: movieResults.firstOrNull() as? JsonObject
                    } else {
                        movieResults.firstOrNull() as? JsonObject ?: tvResults.firstOrNull() as? JsonObject
                    }
                    val foundId = preferredObj?.int("id")
                    if (foundId != null && foundId > 0) {
                        val foundIsTv = if (preferredObj in tvResults) true else if (preferredObj in movieResults) false else defaultIsTv
                        val resolved = TmdbResolution(foundId, foundIsTv)
                        idResolutionCache[resolutionKey] = TmdbCacheEntry(resolved, System.currentTimeMillis())
                        return resolved to TmdbConnectionStatus(TmdbConnectionState.CONNECTED, "Connected successfully", cred.authMethod.displayLabel)
                    }
                }
            }
        }

        // 3. Title + release year search with strict confidence check (especially for Anime / AniList / MAL)
        val candidateTitles = AnimeIdResolver.collectCandidateTitles(item).take(3)
        if (candidateTitles.isEmpty()) {
            return null to TmdbConnectionStatus(TmdbConnectionState.FAILED, "No title available for TMDB matching")
        }

        val searchEndpoint = if (defaultIsTv) "tv" else "movie"
        val scoredCandidates = mutableListOf<Pair<TmdbResolution, Int>>()

        for (titleQuery in candidateTitles) {
            val yearParam = item.year?.let {
                if (defaultIsTv) "&first_air_date_year=$it" else "&year=$it"
            }.orEmpty()
            val primarySearch = fetchJson("/3/search/$searchEndpoint?query=${encode(titleQuery)}$yearParam", cred)
            when (primarySearch) {
                is TmdbFetchResult.Failure -> {
                    if (primarySearch.state == TmdbConnectionState.INVALID_KEY ||
                        primarySearch.state == TmdbConnectionState.NETWORK_UNAVAILABLE ||
                        primarySearch.state == TmdbConnectionState.RATE_LIMITED
                    ) {
                        return null to TmdbConnectionStatus(primarySearch.state, primarySearch.message, cred.authMethod.displayLabel)
                    }
                }
                is TmdbFetchResult.Success -> {
                    val arr = (primarySearch.root["results"] as? JsonArray).orEmpty()
                    arr.forEach { elem ->
                        val o = elem as? JsonObject ?: return@forEach
                        val score = scoreSearchCandidate(item, o, isTv = defaultIsTv)
                        val cid = o.int("id")
                        if (cid != null && score >= 75) {
                            scoredCandidates.add(TmdbResolution(cid, defaultIsTv) to score)
                        }
                    }
                }
            }
            // Retry without year filter in case AniList seasonYear differs by 1 year from TMDB first_air_date
            if (scoredCandidates.isEmpty() && yearParam.isNotEmpty()) {
                val relaxed = fetchJson("/3/search/$searchEndpoint?query=${encode(titleQuery)}", cred) as? TmdbFetchResult.Success
                (relaxed?.root?.get("results") as? JsonArray).orEmpty().forEach { elem ->
                    val o = elem as? JsonObject ?: return@forEach
                    val score = scoreSearchCandidate(item, o, isTv = defaultIsTv)
                    val cid = o.int("id")
                    if (cid != null && score >= 75) {
                        scoredCandidates.add(TmdbResolution(cid, defaultIsTv) to score)
                    }
                }
            }
            if (scoredCandidates.isNotEmpty()) break
        }

        val best = scoredCandidates.maxByOrNull { it.second }?.first
        return if (best != null) {
            idResolutionCache[resolutionKey] = TmdbCacheEntry(best, System.currentTimeMillis())
            best to TmdbConnectionStatus(TmdbConnectionState.CONNECTED, "Connected successfully", cred.authMethod.displayLabel)
        } else {
            null to TmdbConnectionStatus(TmdbConnectionState.FAILED, "No confident TMDB match found")
        }
    }

    private suspend fun fetchMovieDetailsBundle(
        baseItem: MediaItem,
        movieId: Int,
        cred: TmdbCredential
    ): Pair<MediaItem?, TmdbConnectionStatus> = coroutineScope {
        val detailsDef = async { fetchJson("/3/movie/$movieId", cred) }
        val creditsDef = async { fetchJson("/3/movie/$movieId/credits", cred) }
        val imagesDef = async { fetchJson("/3/movie/$movieId/images?include_image_language=en,ta,hi,ml,te,null", cred) }
        val videosDef = async { fetchJson("/3/movie/$movieId/videos", cred) }
        val recsDef = async { fetchJson("/3/movie/$movieId/recommendations", cred) }
        val similarDef = async { fetchJson("/3/movie/$movieId/similar", cred) }
        val watchProvDef = async { fetchItemWatchProviders(movieId, isTv = false, cred = cred) }

        val detailsRes = detailsDef.await()
        if (detailsRes is TmdbFetchResult.Failure) {
            return@coroutineScope null to TmdbConnectionStatus(detailsRes.state, detailsRes.message, cred.authMethod.displayLabel)
        }
        val details = (detailsRes as TmdbFetchResult.Success).root
        val credits = (creditsDef.await() as? TmdbFetchResult.Success)?.root
        val images = (imagesDef.await() as? TmdbFetchResult.Success)?.root
        val videos = (videosDef.await() as? TmdbFetchResult.Success)?.root
        val recs = (recsDef.await() as? TmdbFetchResult.Success)?.root
        val similar = (similarDef.await() as? TmdbFetchResult.Success)?.root

        val cast = parseCastList(credits?.get("cast") as? JsonArray, isAggregate = false)
        val crew = parseCrewList(credits?.get("crew") as? JsonArray, isAggregate = false)
        val director = crew.firstOrNull { it.job.equals("Director", true) }?.name ?: baseItem.director
        val writers = crew.filter { it.job.lowercase(Locale.US) in WRITER_JOBS }.map { it.name }.distinct()
        val producers = crew.filter { it.job.lowercase(Locale.US) in PRODUCER_JOBS }.map { it.name }.distinct()

        val (bestPoster, galleryPosters) = pickImages(
            primaryPath = details.str("poster_path"),
            imagesArr = images?.get("posters") as? JsonArray,
            size = TmdbImageSize.W500,
            originalLang = details.str("original_language")
        )
        val (bestBackdrop, galleryBackdrops) = pickImages(
            primaryPath = details.str("backdrop_path"),
            imagesArr = images?.get("backdrops") as? JsonArray,
            size = TmdbImageSize.W1280,
            originalLang = details.str("original_language")
        )
        val logoUrl = pickBestLogo(images?.get("logos") as? JsonArray, details.str("original_language"))

        val genres = (details["genres"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }.orEmpty()
        val origLang = details.str("original_language") ?: baseItem.originalLanguage
        val tmdbVote = details.double("vote_average")?.takeIf { it > 0.0 }
        val imdbId = details.str("imdb_id")?.takeIf { it.startsWith("tt") } ?: baseItem.imdbId
        val releaseDate = details.str("release_date") ?: baseItem.releaseDate
        val year = releaseDate?.take(4)?.toIntOrNull() ?: baseItem.year
        val runtime = details.int("runtime")?.takeIf { it > 0 } ?: baseItem.runtimeMinutes
        val trailerUrl = extractTrailerUrl(videos?.get("results") as? JsonArray) ?: baseItem.trailerUrl

        val merged = baseItem.copy(
            tmdbId = movieId,
            imdbId = imdbId,
            title = baseItem.title.ifBlank { details.str("title") ?: details.str("original_title").orEmpty() },
            year = year,
            releaseDate = releaseDate,
            posterUrl = bestPoster ?: baseItem.posterUrl,
            backdropUrl = bestBackdrop ?: baseItem.backdropUrl,
            logoUrl = logoUrl ?: baseItem.logoUrl,
            overview = details.str("overview")?.takeIf { it.isNotBlank() } ?: baseItem.overview,
            genres = if (genres.isNotEmpty()) genres else baseItem.genres,
            runtimeMinutes = runtime,
            ratings = baseItem.ratings.copy(tmdb = tmdbVote ?: baseItem.ratings.tmdb),
            cast = if (cast.isNotEmpty()) cast else baseItem.cast,
            director = director,
            writers = writers.ifEmpty { baseItem.writers },
            producers = producers.ifEmpty { baseItem.producers },
            crew = crew.ifEmpty { baseItem.crew },
            recommendations = parseRecommendations(recs?.get("results") as? JsonArray, isTvFallback = false),
            similarTitles = parseRecommendations(similar?.get("results") as? JsonArray, isTvFallback = false),
            galleryBackdrops = galleryBackdrops,
            galleryPosters = galleryPosters,
            ottProviders = watchProvDef.await().ifEmpty { baseItem.ottProviders },
            originalLanguage = origLang,
            isTamilNative = baseItem.isTamilNative || origLang == "ta",
            status = details.str("status") ?: baseItem.status,
            trailerUrl = trailerUrl,
            tmdbEnriched = true
        )
        merged to TmdbConnectionStatus(TmdbConnectionState.CONNECTED, "Connected successfully", cred.authMethod.displayLabel)
    }

    private suspend fun fetchTvDetailsBundle(
        baseItem: MediaItem,
        seriesId: Int,
        cred: TmdbCredential
    ): Pair<MediaItem?, TmdbConnectionStatus> = coroutineScope {
        val detailsDef = async { fetchJson("/3/tv/$seriesId?append_to_response=external_ids", cred) }
        val aggCreditsDef = async { fetchJson("/3/tv/$seriesId/aggregate_credits", cred) }
        val imagesDef = async { fetchJson("/3/tv/$seriesId/images?include_image_language=en,ta,hi,ml,te,null", cred) }
        val videosDef = async { fetchJson("/3/tv/$seriesId/videos", cred) }
        val recsDef = async { fetchJson("/3/tv/$seriesId/recommendations", cred) }
        val watchProvDef = async { fetchItemWatchProviders(seriesId, isTv = true, cred = cred) }

        val detailsRes = detailsDef.await()
        if (detailsRes is TmdbFetchResult.Failure) {
            return@coroutineScope null to TmdbConnectionStatus(detailsRes.state, detailsRes.message, cred.authMethod.displayLabel)
        }
        val details = (detailsRes as TmdbFetchResult.Success).root
        val aggCredits = (aggCreditsDef.await() as? TmdbFetchResult.Success)?.root
        val images = (imagesDef.await() as? TmdbFetchResult.Success)?.root
        val videos = (videosDef.await() as? TmdbFetchResult.Success)?.root
        val recs = (recsDef.await() as? TmdbFetchResult.Success)?.root

        var cast = parseCastList(aggCredits?.get("cast") as? JsonArray, isAggregate = true)
        var crew = parseCrewList(aggCredits?.get("crew") as? JsonArray, isAggregate = true)
        if (cast.isEmpty()) {
            val stdCredits = (fetchJson("/3/tv/$seriesId/credits", cred) as? TmdbFetchResult.Success)?.root
            cast = parseCastList(stdCredits?.get("cast") as? JsonArray, isAggregate = false)
            if (crew.isEmpty()) {
                crew = parseCrewList(stdCredits?.get("crew") as? JsonArray, isAggregate = false)
            }
        }

        val creators = (details["created_by"] as? JsonArray)?.mapNotNull { elem ->
            (elem as? JsonObject)?.str("name")?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val director = crew.firstOrNull { it.job.equals("Director", true) || it.job.equals("Series Director", true) }?.name
            ?: creators.firstOrNull()
            ?: baseItem.director
        val writers = crew.filter { it.job.lowercase(Locale.US) in WRITER_JOBS }.map { it.name }.distinct()
        val producers = crew.filter { it.job.lowercase(Locale.US) in PRODUCER_JOBS }.map { it.name }.distinct()

        val (bestPoster, galleryPosters) = pickImages(
            primaryPath = details.str("poster_path"),
            imagesArr = images?.get("posters") as? JsonArray,
            size = TmdbImageSize.W500,
            originalLang = details.str("original_language")
        )
        val (bestBackdrop, galleryBackdrops) = pickImages(
            primaryPath = details.str("backdrop_path"),
            imagesArr = images?.get("backdrops") as? JsonArray,
            size = TmdbImageSize.W1280,
            originalLang = details.str("original_language")
        )
        val logoUrl = pickBestLogo(images?.get("logos") as? JsonArray, details.str("original_language"))

        // Fetch initial non-special seasons (up to 4) via /3/tv/{series_id}/season/{season_number}
        val seasonNums = (details["seasons"] as? JsonArray)?.mapNotNull { elem ->
            (elem as? JsonObject)?.int("season_number")?.takeIf { it > 0 }
        }.orEmpty().distinct().sorted().take(4)

        val tmdbEpisodes = if (seasonNums.isNotEmpty()) {
            seasonNums.map { sNum ->
                async {
                    val sRes = fetchJson("/3/tv/$seriesId/season/$sNum", cred) as? TmdbFetchResult.Success
                    val eps = sRes?.let { parseSeasonEpisodes(it.root, seriesId, sNum) }.orEmpty()
                    if (eps.isNotEmpty()) {
                        seasonCache["${cred.fingerprint}:tv:$seriesId:s$sNum"] = TmdbCacheEntry(eps, System.currentTimeMillis())
                    }
                    eps
                }
            }.awaitAll().flatten()
        } else {
            emptyList()
        }

        val mergedEpisodes = when {
            baseItem.episodes.isEmpty() -> tmdbEpisodes
            tmdbEpisodes.isEmpty() -> baseItem.episodes
            else -> {
                val tmdbByKey = tmdbEpisodes.associateBy { it.season to it.episode }
                val updated = baseItem.episodes.map { existing ->
                    val match = tmdbByKey[existing.season to existing.episode]
                    if (match != null) {
                        existing.copy(
                            title = if (existing.title.startsWith("Episode ") && match.title.isNotBlank()) match.title else existing.title,
                            overview = existing.overview.ifBlank { match.overview },
                            thumbnailUrl = match.thumbnailUrl ?: existing.thumbnailUrl,
                            released = existing.released ?: match.released,
                            runtimeMinutes = existing.runtimeMinutes ?: match.runtimeMinutes
                        )
                    } else existing
                }
                val existingKeys = baseItem.episodes.map { it.season to it.episode }.toSet()
                updated + tmdbEpisodes.filterNot { (it.season to it.episode) in existingKeys }
            }
        }

        val externalIds = details["external_ids"] as? JsonObject
        val imdbId = externalIds?.str("imdb_id")?.takeIf { it.startsWith("tt") } ?: baseItem.imdbId
        val tvdbId = externalIds?.int("tvdb_id") ?: baseItem.tvdbId
        val genres = (details["genres"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }.orEmpty()
        val origLang = details.str("original_language") ?: baseItem.originalLanguage
        val tmdbVote = details.double("vote_average")?.takeIf { it > 0.0 }
        val firstAir = details.str("first_air_date") ?: baseItem.releaseDate
        val year = firstAir?.take(4)?.toIntOrNull() ?: baseItem.year
        val runtime = (details["episode_run_time"] as? JsonArray)?.firstOrNull()
            ?.let { (it as? JsonPrimitive)?.intOrNull } ?: baseItem.runtimeMinutes
        val trailerUrl = extractTrailerUrl(videos?.get("results") as? JsonArray) ?: baseItem.trailerUrl

        val merged = baseItem.copy(
            tmdbId = seriesId,
            imdbId = imdbId,
            tvdbId = tvdbId,
            title = baseItem.title.ifBlank { details.str("name") ?: details.str("original_name").orEmpty() },
            year = year,
            releaseDate = firstAir,
            posterUrl = bestPoster ?: baseItem.posterUrl,
            backdropUrl = bestBackdrop ?: baseItem.backdropUrl,
            logoUrl = logoUrl ?: baseItem.logoUrl,
            overview = details.str("overview")?.takeIf { it.isNotBlank() } ?: baseItem.overview,
            genres = if (genres.isNotEmpty()) genres else baseItem.genres,
            runtimeMinutes = runtime,
            ratings = baseItem.ratings.copy(tmdb = tmdbVote ?: baseItem.ratings.tmdb),
            cast = if (cast.isNotEmpty()) cast else baseItem.cast,
            director = director,
            writers = writers.ifEmpty { baseItem.writers },
            producers = producers.ifEmpty { baseItem.producers },
            creators = creators.ifEmpty { baseItem.creators },
            crew = crew.ifEmpty { baseItem.crew },
            episodes = mergedEpisodes,
            totalSeasons = details.int("number_of_seasons") ?: baseItem.totalSeasons,
            totalEpisodes = details.int("number_of_episodes") ?: baseItem.totalEpisodes,
            recommendations = parseRecommendations(recs?.get("results") as? JsonArray, isTvFallback = true),
            galleryBackdrops = galleryBackdrops,
            galleryPosters = galleryPosters,
            ottProviders = watchProvDef.await().ifEmpty { baseItem.ottProviders },
            originalLanguage = origLang,
            isTamilNative = baseItem.isTamilNative || origLang == "ta",
            status = details.str("status") ?: baseItem.status,
            trailerUrl = trailerUrl,
            tmdbEnriched = true
        )
        merged to TmdbConnectionStatus(TmdbConnectionState.CONNECTED, "Connected successfully", cred.authMethod.displayLabel)
    }

    private fun parseSeasonEpisodes(root: JsonObject, seriesId: Int, seasonNumber: Int): List<EpisodeItem> {
        val arr = root["episodes"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val epNum = o.int("episode_number") ?: return@mapNotNull null
            val sNum = o.int("season_number") ?: seasonNumber
            EpisodeItem(
                id = "tmdb:$seriesId:$sNum:$epNum",
                season = sNum,
                episode = epNum,
                title = o.str("name")?.takeIf { it.isNotBlank() } ?: "Episode $epNum",
                overview = o.str("overview").orEmpty(),
                thumbnailUrl = TmdbImageUrls.build(o.str("still_path"), TmdbImageSize.W500),
                released = o.str("air_date"),
                runtimeMinutes = o.int("runtime")?.takeIf { it > 0 }
            )
        }
    }

    private fun parseCastList(arr: JsonArray?, isAggregate: Boolean): List<CastMember> {
        if (arr == null) return emptyList()
        return arr.mapIndexedNotNull { idx, elem ->
            val o = elem as? JsonObject ?: return@mapIndexedNotNull null
            val personId = o.int("id")
            val name = o.str("name") ?: o.str("original_name") ?: return@mapIndexedNotNull null
            val character = if (isAggregate) {
                val roles = o["roles"] as? JsonArray
                roles?.mapNotNull { (it as? JsonObject)?.str("character")?.takeIf { c -> c.isNotBlank() } }
                    ?.take(2)?.joinToString(" / ")
                    ?: o.str("character").orEmpty()
            } else {
                o.str("character").orEmpty()
            }
            val episodeCount = if (isAggregate) o.int("total_episode_count") else null
            CastMember(
                id = personId?.let { "tmdb_person_$it" } ?: "cast_$idx",
                name = name,
                character = character,
                profileUrl = TmdbImageUrls.build(o.str("profile_path"), TmdbImageSize.W185),
                tmdbPersonId = personId,
                knownForDepartment = o.str("known_for_department"),
                episodeCount = episodeCount
            )
        }.take(40)
    }

    private fun parseCrewList(arr: JsonArray?, isAggregate: Boolean): List<CrewMember> {
        if (arr == null) return emptyList()
        return arr.mapIndexedNotNull { idx, elem ->
            val o = elem as? JsonObject ?: return@mapIndexedNotNull null
            val personId = o.int("id")
            val name = o.str("name") ?: o.str("original_name") ?: return@mapIndexedNotNull null
            val job = if (isAggregate) {
                val jobs = o["jobs"] as? JsonArray
                jobs?.mapNotNull { (it as? JsonObject)?.str("job")?.takeIf { j -> j.isNotBlank() } }
                    ?.firstOrNull()
                    ?: o.str("job")
                    ?: o.str("department").orEmpty()
            } else {
                o.str("job") ?: o.str("department").orEmpty()
            }
            if (job.isBlank()) return@mapIndexedNotNull null
            CrewMember(
                id = personId?.let { "tmdb_crew_${it}_$idx" } ?: "crew_$idx",
                name = name,
                job = job,
                department = o.str("department").orEmpty(),
                profileUrl = TmdbImageUrls.build(o.str("profile_path"), TmdbImageSize.W185),
                tmdbPersonId = personId
            )
        }
    }

    private fun pickImages(
        primaryPath: String?,
        imagesArr: JsonArray?,
        size: TmdbImageSize,
        originalLang: String?
    ): Pair<String?, List<String>> {
        val rankedPaths = (imagesArr.orEmpty()).mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val path = o.str("file_path") ?: return@mapNotNull null
            val iso = o.str("iso_639_1")
            val voteAvg = o.double("vote_average") ?: 0.0
            val langWeight = when (iso) {
                "en" -> 30.0
                originalLang -> 25.0
                null -> 20.0
                "ta" -> 22.0
                else -> 5.0
            }
            path to (langWeight + voteAvg)
        }.sortedByDescending { it.second }.map { it.first }

        val allPaths = (listOfNotNull(primaryPath) + rankedPaths).distinct()
        val urls = allPaths.mapNotNull { TmdbImageUrls.build(it, size) }
        val primary = TmdbImageUrls.build(primaryPath, size) ?: urls.firstOrNull()
        return primary to urls.take(12)
    }

    private fun pickBestLogo(logosArr: JsonArray?, originalLang: String?): String? {
        if (logosArr == null) return null
        val bestPath = logosArr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val path = o.str("file_path") ?: return@mapNotNull null
            if (path.endsWith(".svg", ignoreCase = true)) return@mapNotNull null
            val iso = o.str("iso_639_1")
            val vote = o.double("vote_average") ?: 0.0
            val langScore = when (iso) {
                "en" -> 30.0
                originalLang -> 25.0
                "ta" -> 22.0
                null -> 15.0
                else -> 5.0
            }
            path to (langScore + vote)
        }.maxByOrNull { it.second }?.first
        return TmdbImageUrls.build(bestPath, TmdbImageSize.W500)
    }

    private fun extractTrailerUrl(videosArr: JsonArray?): String? {
        if (videosArr == null) return null
        val bestKey = videosArr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            if (!o.str("site").equals("YouTube", ignoreCase = true)) return@mapNotNull null
            val key = o.str("key")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val type = o.str("type").orEmpty()
            val official = o["official"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: false
            val score = (if (type.equals("Trailer", true)) 20 else if (type.equals("Teaser", true)) 10 else 1) +
                (if (official) 5 else 0)
            key to score
        }.maxByOrNull { it.second }?.first ?: return null
        return "https://www.youtube.com/watch?v=$bestKey"
    }

    private fun parseRecommendations(arr: JsonArray?, isTvFallback: Boolean): List<MediaItem> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            parseSummaryCard(o, isTvFallback = isTvFallback)
        }.take(16)
    }

    private fun parseSummaryCard(
        o: JsonObject,
        isTvFallback: Boolean,
        genreMap: Map<Int, String> = emptyMap(),
        attachedProviders: List<OttProviderInfo> = emptyList()
    ): MediaItem? {
        val id = o.int("id") ?: return null
        val title = o.str("title") ?: o.str("name") ?: o.str("original_title") ?: o.str("original_name")
            ?: return null
        val mediaTypeRaw = o.str("media_type")
        val isTv = when (mediaTypeRaw) {
            "tv" -> true
            "movie" -> false
            else -> isTvFallback || (o.str("name") != null && o.str("title") == null)
        }
        val dateStr = o.str("release_date") ?: o.str("first_air_date")
        val year = dateStr?.take(4)?.toIntOrNull()
        val origLang = o.str("original_language")
        val genres = (o["genre_ids"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull?.let { gid -> genreMap[gid] } }
            .orEmpty()
        return MediaItem(
            id = "tmdb:$id",
            tmdbId = id,
            title = title,
            type = if (isTv) MediaType.SERIES else MediaType.MOVIE,
            year = year,
            releaseDate = dateStr,
            posterUrl = TmdbImageUrls.build(o.str("poster_path"), TmdbImageSize.W342),
            backdropUrl = TmdbImageUrls.build(o.str("backdrop_path"), TmdbImageSize.W1280),
            overview = o.str("overview").orEmpty(),
            genres = genres,
            ratings = MediaRatings(
                tmdb = o.double("vote_average")?.takeIf { it > 0.0 },
                tmdbVotes = o.int("vote_count")
            ),
            originalLanguage = origLang,
            isTamilNative = origLang == "ta",
            origin = ContentOrigin("tmdb", "TMDB", false),
            ottProviders = attachedProviders,
            popularity = o.double("popularity") ?: 0.0
        )
    }

    private fun inferProviderAccentHex(name: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.contains("netflix") -> "#E50914"
            lower.contains("prime") || lower.contains("amazon") -> "#00A8E1"
            lower.contains("hotstar") -> "#1F80E0"
            lower.contains("sony") -> "#6366F1"
            lower.contains("zee5") -> "#A855F7"
            lower.contains("apple") -> "#E4E4E7"
            lower.contains("sun") -> "#F59E0B"
            lower.contains("aha") -> "#FF5A1F"
            lower.contains("crunchyroll") -> "#F47521"
            lower.contains("lionsgate") -> "#38BDF8"
            lower.contains("mubi") -> "#3B82F6"
            lower.contains("discovery") -> "#0EA5E9"
            lower.contains("mx") -> "#2563EB"
            else -> "#FF334B"
        }
    }

    internal fun scoreSearchCandidate(target: MediaItem, candidate: JsonObject, isTv: Boolean): Int {
        val targetTitles = AnimeIdResolver.collectCandidateTitles(target)
            .map { AnimeIdResolver.normalizeTitle(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (targetTitles.isEmpty()) return 0

        val candNames = listOfNotNull(
            candidate.str("title"),
            candidate.str("name"),
            candidate.str("original_title"),
            candidate.str("original_name")
        ).map { AnimeIdResolver.normalizeTitle(it) }.filter { it.isNotEmpty() }

        var score = 0
        when {
            candNames.any { it in targetTitles } -> score += 100
            candNames.any { cn -> targetTitles.any { tn -> cn.startsWith(tn) || tn.startsWith(cn) } } -> score += 65
            candNames.any { cn -> targetTitles.any { tn -> cn.contains(tn) || tn.contains(cn) } } -> score += 35
            else -> return 0
        }

        val candDate = candidate.str(if (isTv) "first_air_date" else "release_date")
        val candYear = candDate?.take(4)?.toIntOrNull()
        if (target.year != null && candYear != null) {
            val diff = abs(target.year - candYear)
            when {
                diff == 0 -> score += 35
                diff == 1 -> score += 15
                diff >= 3 -> score -= 45
            }
        }
        val origLang = candidate.str("original_language")
        if (target.type == MediaType.ANIME && origLang == "ja") {
            score += 15
        }
        return score
    }

    private suspend fun fetchJson(pathAndQuery: String, cred: TmdbCredential): TmdbFetchResult {
        val baseUrl = "$BASE_API_URL$pathAndQuery"
        val (url, headers) = when (cred.authMethod) {
            TmdbAuthMethod.V3_API_KEY -> {
                val sep = if ('?' in baseUrl) '&' else '?'
                "$baseUrl${sep}api_key=${encode(cred.token)}" to mapOf("Accept" to "application/json")
            }
            TmdbAuthMethod.BEARER_READ_ACCESS_TOKEN -> {
                baseUrl to mapOf(
                    "Authorization" to "Bearer ${cred.token}",
                    "Accept" to "application/json"
                )
            }
        }

        return try {
            val response = http.getResponse(url, headers = headers)
            when (response.statusCode) {
                in 200..299 -> {
                    val obj = runCatching { json.parseToJsonElement(response.body).jsonObject }.getOrNull()
                    if (obj != null) {
                        TmdbFetchResult.Success(obj)
                    } else {
                        TmdbFetchResult.Failure(TmdbConnectionState.FAILED, "Request failed")
                    }
                }
                401, 403 -> {
                    NoirLogger.w(TAG_TMDB, "TMDB rejected credentials with HTTP ${response.statusCode}")
                    TmdbFetchResult.Failure(TmdbConnectionState.INVALID_KEY, "Invalid API key")
                }
                429 -> {
                    NoirLogger.w(TAG_TMDB, "TMDB rate limit reached (HTTP 429)")
                    TmdbFetchResult.Failure(TmdbConnectionState.RATE_LIMITED, "Rate limit reached")
                }
                404 -> {
                    TmdbFetchResult.Failure(TmdbConnectionState.FAILED, "Request failed")
                }
                else -> {
                    NoirLogger.w(TAG_TMDB, "TMDB HTTP failure status=${response.statusCode}")
                    TmdbFetchResult.Failure(TmdbConnectionState.FAILED, "Request failed")
                }
            }
        } catch (e: IOException) {
            NoirLogger.w(TAG_TMDB, "TMDB network failure: ${e.javaClass.simpleName}")
            TmdbFetchResult.Failure(TmdbConnectionState.NETWORK_UNAVAILABLE, "Network unavailable")
        } catch (e: Exception) {
            NoirLogger.w(TAG_TMDB, "TMDB request exception: ${e.javaClass.simpleName}")
            TmdbFetchResult.Failure(TmdbConnectionState.FAILED, "Request failed")
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    companion object {
        private const val BASE_API_URL = "https://api.themoviedb.org"
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private const val LONG_CACHE_TTL_MS = 30 * 60 * 1000L
        private const val TAG_TMDB = "NOIR_TMDB"

        private val WRITER_JOBS = setOf(
            "writer", "screenplay", "story", "characters", "novel", "teleplay", "adaptation"
        )
        private val PRODUCER_JOBS = setOf(
            "producer", "executive producer", "co-producer"
        )
    }
}
