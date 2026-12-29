package com.company.noir

import com.company.noir.core.OttCatalogHelper
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaRatings
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.OttContentTypeFilter
import com.company.noir.data.model.OttFilterState
import com.company.noir.data.model.OttMonetizationType
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.OttSortBy
import com.company.noir.data.model.OttYearPreset
import com.company.noir.data.remote.TmdbClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OttPlatformAndRatingsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun mergeWatchProviderResultsDeduplicatesMoviesAndTvWithIndiaPriority() {
        val movieJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "provider_id": 8,
                  "provider_name": "Netflix",
                  "logo_path": "/pbpMk2JmcoNnQwx5JGpXngfoWtp.jpg",
                  "display_priority": 10,
                  "display_priorities": { "IN": 1, "US": 5 }
                },
                {
                  "provider_id": 237,
                  "provider_name": "Sony Liv",
                  "logo_path": "/3973zlBbBxtXwxAwktm7m1r4s.jpg",
                  "display_priority": 15,
                  "display_priorities": { "IN": 4 }
                }
              ]
            }
            """.trimIndent()
        ).jsonObject

        val tvJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "provider_id": 8,
                  "provider_name": "Netflix",
                  "logo_path": "/pbpMk2JmcoNnQwx5JGpXngfoWtp.jpg",
                  "display_priority": 12,
                  "display_priorities": { "IN": 2 }
                },
                {
                  "provider_id": 283,
                  "provider_name": "Crunchyroll",
                  "logo_path": "/fzN53R76fA6cM0y8H71cL4uQ.jpg",
                  "display_priority": 8,
                  "display_priorities": { "IN": 9 }
                }
              ]
            }
            """.trimIndent()
        ).jsonObject

        val client = TmdbClient()
        val merged = client.mergeWatchProviderResults(movieJson, tvJson, watchRegion = "IN")

        assertEquals(3, merged.size)
        val netflix = merged.first { it.providerId == 8 }
        assertTrue(netflix.supportsMovies)
        assertTrue(netflix.supportsTv)
        assertEquals(1, netflix.displayPriority)
        assertEquals("https://image.tmdb.org/t/p/w185/pbpMk2JmcoNnQwx5JGpXngfoWtp.jpg", netflix.logoUrl)

        val sony = merged.first { it.providerId == 237 }
        assertTrue(sony.supportsMovies)
        assertFalse(sony.supportsTv)

        val crunchy = merged.first { it.providerId == 283 }
        assertFalse(crunchy.supportsMovies)
        assertTrue(crunchy.supportsTv)
    }

    @Test
    fun prioritizeProvidersPlacesFavoritesFirstAndOrdersIndiaPlatforms() {
        val crunchy = OttProviderInfo(providerId = 283, providerName = "Crunchyroll", displayPriority = 10)
        val netflix = OttProviderInfo(providerId = 8, providerName = "Netflix", displayPriority = 5)
        val prime = OttProviderInfo(providerId = 119, providerName = "Amazon Prime Video", displayPriority = 6)
        val hotstar = OttProviderInfo(providerId = 122, providerName = "JioHotstar", displayPriority = 7)

        val prioritized = OttCatalogHelper.prioritizeProviders(
            providers = listOf(crunchy, hotstar, prime, netflix),
            favoriteIds = listOf(283)
        )

        assertEquals(listOf(283, 8, 119, 122), prioritized.map { it.providerId })
        assertNotNull(OttCatalogHelper.findProviderByKeywords(prioritized, "jiohotstar", "hotstar"))
    }

    @Test
    fun dedupeConsecutiveSectionsRemovesRepeatsWhenEnoughUniqueItemsRemain() {
        val items = (1..8).map { idx ->
            MediaItem(id = "tmdb:$idx", title = "Movie $idx", type = MediaType.MOVIE)
        }
        val prevIds = setOf("tmdb:1", "tmdb:2")
        val deduped = OttCatalogHelper.dedupeConsecutiveSections(items, prevIds, minDesired = 4)
        assertEquals(6, deduped.size)
        assertFalse(deduped.any { it.id in prevIds })

        // Falls back to original list if filtering would drop below minDesired
        val smallList = items.take(4)
        val preserved = OttCatalogHelper.dedupeConsecutiveSections(smallList, setOf("tmdb:1", "tmdb:2"), minDesired = 4)
        assertEquals(4, preserved.size)
    }

    @Test
    fun mediaRatingsNeverFabricatesImdbFromTmdbScore() {
        val tmdbOnly = MediaRatings(tmdb = 8.7, tmdbVotes = 1420)
        assertNull(tmdbOnly.imdb)
        assertEquals(8.7, tmdbOnly.tmdb ?: 0.0, 0.001)
        assertEquals(1420, tmdbOnly.tmdbVotes)

        val verified = MediaRatings(imdb = 8.3, imdbVotes = 45000, tmdb = 7.9, tmdbVotes = 2100)
        assertEquals(8.3, verified.imdb ?: 0.0, 0.001)
        assertEquals(45000, verified.imdbVotes)
        assertEquals(7.9, verified.tmdb ?: 0.0, 0.001)
    }

    @Test
    fun ottFilterStateTracksSelectedFiltersCleanly() {
        val customFilter = OttFilterState(
            contentType = OttContentTypeFilter.MOVIES,
            languages = setOf("ta", "ml"),
            yearPreset = OttYearPreset.CUSTOM,
            customYearFrom = 2020,
            customYearTo = 2026,
            minRating = 7.5f,
            sortBy = OttSortBy.HIGHEST_IMDB,
            genreIds = setOf(28, 53),
            monetizations = setOf(OttMonetizationType.FLATRATE, OttMonetizationType.FREE)
        )
        assertEquals(OttContentTypeFilter.MOVIES, customFilter.contentType)
        assertEquals(setOf("ta", "ml"), customFilter.languages)
        assertEquals(2020, customFilter.customYearFrom)
        assertEquals(2026, customFilter.customYearTo)
        assertEquals(7.5f, customFilter.minRating)
        assertEquals(OttSortBy.HIGHEST_IMDB, customFilter.sortBy)
    }

    @Test
    fun mergeWatchProviderResultsShowsOnlyOneAmazonPrimeWithoutWithAdsVariant() {
        val movieJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "provider_id": 119,
                  "provider_name": "Amazon Prime Video",
                  "logo_path": "/d2huf9yR9G1vP1dL3P1fZ6k2Z9.jpg",
                  "display_priority": 2,
                  "display_priorities": { "IN": 2 }
                },
                {
                  "provider_id": 2100,
                  "provider_name": "Amazon Prime Video with Ads",
                  "logo_path": "/pvske1MyAoymrs5bguRfVqYiM9a.jpg",
                  "display_priority": 3,
                  "display_priorities": { "IN": 3 }
                },
                {
                  "provider_id": 10,
                  "provider_name": "Amazon Video",
                  "logo_path": "/seGSXajazLMCKGB5hnRCidtjay1.jpg",
                  "display_priority": 14,
                  "display_priorities": { "IN": 14 }
                },
                {
                  "provider_id": 1898,
                  "provider_name": "Amazon MX Player",
                  "logo_path": "/mxplayer.jpg",
                  "display_priority": 8,
                  "display_priorities": { "IN": 8 }
                }
              ]
            }
            """.trimIndent()
        ).jsonObject

        val tvJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "provider_id": 2100,
                  "provider_name": "Amazon Prime Video with Ads",
                  "logo_path": "/pvske1MyAoymrs5bguRfVqYiM9a.jpg",
                  "display_priority": 4,
                  "display_priorities": { "IN": 4 }
                }
              ]
            }
            """.trimIndent()
        ).jsonObject

        val client = TmdbClient()
        val merged = client.mergeWatchProviderResults(movieJson, tvJson, watchRegion = "IN")

        assertEquals(2, merged.size)
        val amazon = merged.first { it.providerId == 119 }
        assertEquals("Amazon Prime Video", amazon.providerName)
        assertTrue(amazon.supportsMovies)
        assertTrue(amazon.supportsTv)
        assertFalse(merged.any { it.providerName.contains("with Ads", ignoreCase = true) })
        assertTrue(merged.any { it.providerName == "Amazon MX Player" })
    }
}
