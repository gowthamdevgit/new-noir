package com.company.noir

import com.company.noir.core.AnimeIdResolver
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeIdResolverTest {

    private val attackOnTitan = MediaItem(
        id = "anilist:16498",
        anilistId = 16498,
        malId = 16498,
        kitsuId = 7442,
        imdbId = "tt2560140",
        title = "Attack on Titan",
        alternativeTitles = listOf("Shingeki no Kyojin", "進撃の巨人"),
        animeFormat = "TV",
        type = MediaType.ANIME,
        year = 2013,
        seasonNumber = 1,
        totalEpisodes = 25
    )

    @Test
    fun parsesEpisodeReferencesForImdbAndAnimePrefixes() {
        val imdbRef = AnimeIdResolver.parseEpisodeRef("tt2560140:2:7")
        assertNotNull(imdbRef)
        assertEquals("tt2560140", imdbRef?.baseId)
        assertEquals(2, imdbRef?.season)
        assertEquals(7, imdbRef?.episode)

        val anilistRef = AnimeIdResolver.parseEpisodeRef("anilist:16498:5")
        assertEquals("anilist:16498", anilistRef?.baseId)
        assertEquals(1, anilistRef?.season)
        assertEquals(5, anilistRef?.episode)

        val kitsuRef = AnimeIdResolver.parseEpisodeRef("kitsu:7442:12")
        assertEquals("kitsu:7442", kitsuRef?.baseId)
        assertEquals(12, kitsuRef?.episode)
    }

    @Test
    fun buildsSelectableEpisodesForAniListSeries() {
        val eps = AnimeIdResolver.buildAnimeEpisodes(attackOnTitan)
        assertEquals(25, eps.size)
        assertEquals("kitsu:7442:1", eps.first().id)
        assertEquals(1, eps.first().season)
        assertEquals(25, eps.last().episode)
    }

    @Test
    fun matchesAlternativeTitleAndYearAccurately() {
        val candidates = listOf(
            MediaItem(id = "tt9999999", imdbId = "tt9999999", title = "Attack on Titan Live Action", type = MediaType.MOVIE, year = 2015),
            MediaItem(id = "tt2560140", imdbId = "tt2560140", title = "Shingeki no Kyojin", type = MediaType.SERIES, year = 2013)
        )
        val match = AnimeIdResolver.bestTitleMatch(attackOnTitan, candidates)
        assertEquals("tt2560140", match?.imdbId)
    }

    @Test
    fun resolvesProviderTargetRespectingTypesAndIdPrefixes() {
        val torrentio = ExtensionItem(
            id = "com.stremio.torrentio.addon",
            name = "Torrentio",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://torrentio.strem.fun/manifest.json",
            types = listOf("movie", "series", "anime", "other"),
            resources = listOf("stream")
        )
        val cncverse = ExtensionItem(
            id = "com.cncverse.stremiobridge",
            name = "CNCVerse",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://cncverse.dpdns.org/manifest.json",
            types = listOf("movie", "series", "other", "tv"),
            idPrefixes = listOf("cnc:", "tt", "tmdb:", "mal:", "kitsu:", "anilist:"),
            resources = listOf("stream")
        )
        val inMaxMovieOnly = ExtensionItem(
            id = "org.tamilmv.recent",
            name = "InMax",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://inmax-tmv.onrender.com/manifest.json",
            types = listOf("movie"),
            idPrefixes = listOf("tt", "tamilmv-"),
            resources = listOf("stream")
        )
        val sportsOnly = ExtensionItem(
            id = "community.sports.fly",
            name = "Sports Streams",
            kind = ExtensionKind.STREMIO,
            manifestUrl = "https://sports.highfly.to/manifest.json",
            types = listOf("sport"),
            resources = listOf("stream")
        )

        val tRes = AnimeIdResolver.resolveTargetForProvider(torrentio, attackOnTitan, episodeOverride = 3)
        assertTrue(tRes.compatible)
        assertEquals("anime", tRes.stremioType)
        assertEquals("tt2560140:1:3", tRes.requestId)

        val cRes = AnimeIdResolver.resolveTargetForProvider(cncverse, attackOnTitan, episodeOverride = 3)
        assertTrue(cRes.compatible)
        assertEquals("series", cRes.stremioType)
        assertEquals("tt2560140:1:3", cRes.requestId)

        val mRes = AnimeIdResolver.resolveTargetForProvider(inMaxMovieOnly, attackOnTitan, episodeOverride = 3)
        assertFalse(mRes.compatible)

        val sRes = AnimeIdResolver.resolveTargetForProvider(sportsOnly, attackOnTitan, episodeOverride = 3)
        assertFalse(sRes.compatible)
    }
}
