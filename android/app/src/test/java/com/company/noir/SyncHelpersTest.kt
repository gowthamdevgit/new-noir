package com.company.noir

import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.SyncAnchorPoint
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.FirestoreSchemaMapper
import com.company.noir.data.remote.firebase.SyncHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncHelpersTest {

    @Test
    fun sanitizesFirestoreDocIdsStrictly() {
        assertEquals("tt12345_s1_e2", SyncHelpers.sanitizeDocId("tt12345/s1/e2"))
        assertEquals("anilist_12345_s1e2", SyncHelpers.sanitizeDocId("anilist:12345:s1e2"))
        assertTrue(SyncHelpers.isValidFirestoreId(SyncHelpers.sanitizeDocId("tmdb:999.movie?a=1")))
        assertTrue(SyncHelpers.isValidFirestoreId(SyncHelpers.sanitizeDocId("///")))
    }

    @Test
    fun stripsSensitiveStreamFields() {
        val raw = mapOf(
            "mediaId" to "tt123",
            "audioOffsetMs" to 1500L,
            "streamUrl" to "https://secret.example/video.m3u8",
            "headers" to mapOf("Authorization" to "Bearer secret"),
            "accessToken" to "tok_abc"
        )
        val clean = SyncHelpers.stripSensitiveStreamFields(raw)
        assertTrue(clean.containsKey("mediaId"))
        assertTrue(clean.containsKey("audioOffsetMs"))
        assertFalse(clean.containsKey("streamUrl"))
        assertFalse(clean.containsKey("headers"))
        assertFalse(clean.containsKey("accessToken"))
    }

    @Test
    fun chunksBackupsAtMax50Items() {
        val items = (1..120).toList()
        val chunks = SyncHelpers.chunkItems(items, 50)
        assertEquals(3, chunks.size)
        assertEquals(50, chunks[0].size)
        assertEquals(50, chunks[1].size)
        assertEquals(20, chunks[2].size)
    }

    @Test
    fun resolvesPlaybackConflictPreferringNewerOrFurtherProgress() {
        val local = WatchProgress("tt1", "Film", MediaType.MOVIE, positionMs = 10_000L, durationMs = 100_000L, lastWatchedEpochMs = 100_000L)
        val remoteNewer = local.copy(positionMs = 5_000L, lastWatchedEpochMs = 140_000L)
        assertEquals(remoteNewer, SyncHelpers.resolvePlaybackConflict(local, remoteNewer))

        val remoteClose = local.copy(positionMs = 18_000L, lastWatchedEpochMs = 105_000L)
        assertEquals(remoteClose, SyncHelpers.resolvePlaybackConflict(local, remoteClose))
    }

    @Test
    fun validatesLoginAndRegisterInputs() {
        assertNotNull(SyncHelpers.validateLoginInput("bad-email", "123456"))
        assertNotNull(SyncHelpers.validateLoginInput("user@example.com", "123"))
        assertNull(SyncHelpers.validateLoginInput("user@example.com", "secret12"))

        assertNotNull(SyncHelpers.validateRegisterInput("", "user@example.com", "secret12", "secret12"))
        assertNotNull(SyncHelpers.validateRegisterInput("Alex", "user@example.com", "secret12", "mismatch"))
        assertNull(SyncHelpers.validateRegisterInput("Alex", "user@example.com", "secret12", "secret12"))
        assertTrue(SyncHelpers.passwordStrengthScore("Noir@2026!") >= 3)
    }

    @Test
    fun mapsFirestoreSchemasStrictlyToRules() {
        val ts = "SERVER_TS"
        val userMap = FirestoreSchemaMapper.buildUserAccountCreateMap(
            uid = "uid_abc",
            displayName = "Noir Tester",
            email = "tester@noir.app",
            authProvider = "password",
            photoUrl = "ftp://invalid-url",
            lastProfileId = "default",
            cloudSyncEnabled = true,
            migrationVersion = 1,
            serverTimestampSentinel = ts
        )
        assertTrue(userMap.keys.containsAll(listOf("uid", "displayName", "email", "authProvider", "createdAt", "updatedAt", "lastLoginAt")))
        assertFalse(userMap.containsKey("photoUrl")) // invalid URL omitted

        val (profileId, profileMap) = FirestoreSchemaMapper.buildProfileCreateMap(
            uid = "uid_abc",
            profile = UserProfile(id = "default", name = "Main"),
            isDefault = true,
            settings = AppSettings(defaultAspectRatio = AspectRatioMode.FIT),
            serverTimestampSentinel = ts
        )
        assertEquals("default", profileId)
        assertTrue(profileMap.keys.containsAll(listOf("profileId", "uid", "name", "avatarColorHex", "avatarGlyph", "isKids", "isDefault", "preferredAudioLanguage", "preferredSubtitleLanguage", "createdAt", "updatedAt")))

        val (cwId, cwMap) = FirestoreSchemaMapper.buildContinueWatchingCreateMap(
            uid = "uid_abc",
            profileId = "default",
            progress = WatchProgress(
                mediaId = "anilist:42",
                title = "Sample",
                type = MediaType.ANIME,
                season = 1,
                episode = 3,
                positionMs = 45_000L,
                durationMs = 120_000L,
                lastWatchedEpochMs = 5000L
            ),
            deviceId = "android:123",
            serverTimestampSentinel = ts
        )
        assertEquals("anilist_42_s1e3", cwId)
        assertEquals("anime", cwMap["mediaType"])
        assertEquals("android_123", cwMap["deviceId"])
        assertTrue(cwMap.keys.containsAll(listOf("contentId", "uid", "profileId", "mediaId", "title", "mediaType", "playbackPositionMs", "durationMs", "progressPercentage", "isCompleted", "deviceId", "playbackSessionId", "lastWatchedAt", "updatedAt")))

        val (mapId, audioMap) = FirestoreSchemaMapper.buildAudioMappingCreateMap(
            uid = "uid_abc",
            profileId = "default",
            config = AudioSyncConfig(
                mediaId = "tt12345",
                audioOffsetMs = 350L,
                languageLabel = "ta",
                anchors = listOf(SyncAnchorPoint(id = "a1", label = "sync", videoPositionMs = 10_000L, audioPositionMs = 10_350L))
            ),
            serverTimestampSentinel = ts
        )
        assertEquals("tt12345", mapId)
        assertFalse(audioMap.containsKey("streamUrl"))
        assertTrue(audioMap.keys.containsAll(listOf("mappingId", "uid", "profileId", "contentId", "source1ProviderId", "source2ProviderId", "audioOffsetMs", "manualDelayMs", "createdAt", "updatedAt")))

        val addonPair = FirestoreSchemaMapper.buildCloudAddonCreateMap(
            uid = "uid_abc",
            ext = ExtensionItem(
                id = "custom.tamil",
                name = "Tamil Addon",
                kind = ExtensionKind.STREMIO,
                manifestUrl = "https://example.com/manifest.json",
                priority = 90
            ),
            serverTimestampSentinel = ts
        )
        assertNotNull(addonPair)
        assertEquals("STREMIO", addonPair!!.second["type"])

        val (_, mediaMap) = FirestoreSchemaMapper.buildMediaListCreateMap(
            uid = "uid_abc",
            profileId = "default",
            item = MediaItem(id = "tt999", title = "Movie", type = MediaType.MOVIE, year = 2025),
            serverTimestampSentinel = ts
        )
        assertEquals("movie", mediaMap["mediaType"])
        assertTrue(mediaMap.keys.containsAll(listOf("contentId", "uid", "profileId", "mediaId", "title", "mediaType", "addedAt", "updatedAt")))

        val prefMap = FirestoreSchemaMapper.buildProfilePreferencesMap(
            uid = "uid_abc",
            profileId = "default",
            settings = AppSettings(defaultAspectRatio = AspectRatioMode.STRETCH),
            serverTimestampSentinel = ts
        )
        assertEquals("Fit", prefMap["aspectRatioMode"])

        val (_, devMap) = FirestoreSchemaMapper.buildDeviceCreateMap(
            uid = "uid_abc",
            deviceId = "dev_1",
            deviceName = "Pixel",
            userAgent = "NOIR",
            appVersion = "1.0.0",
            serverTimestampSentinel = ts
        )
        assertEquals("android", devMap["platform"])
    }
}
