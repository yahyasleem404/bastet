package io.github.yahyasleem404.bastet

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupMigrationTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("bastet_podcasts.db")
    }

    @After
    fun tearDown() {
        context.deleteDatabase("bastet_podcasts.db")
    }

    @Test
    fun podcastBackupRoundTripPreservesSubscriptionsAndProgressButNotPrivateFiles() {
        val store = PodcastStore(context)
        store.subscribe(
            PodcastShow(
                feed = "https://example.org/feed.xml",
                title = "Test show",
                author = "Test author",
                image = "https://example.org/cover.jpg",
                description = "A migration fixture",
            )
        )
        store.autoDownload("https://example.org/feed.xml", false)
        store.upsert(
            PodcastEpisode(
                guid = "episode-1",
                feed = "https://example.org/feed.xml",
                title = "Episode one",
                description = "Test episode",
                audioUrl = "https://example.org/episode.mp3",
                image = "https://example.org/episode.jpg",
                published = "2026-01-01T00:00:00Z",
                duration = "10:00",
                localPath = "/data/user/0/example/files/podcasts/private.audio",
                playedPosition = 0L,
                isPlayed = false,
            )
        )
        store.downloaded("episode-1", "/data/user/0/example/files/podcasts/private.audio")
        store.updateProgress("episode-1", 42_000L, 600_000L)

        val exported = store.exportJson()
        assertTrue(PodcastStore.isValidExport(exported))
        assertFalse(exported.getJSONArray("episodes").getJSONObject(0).has("localPath"))

        store.importJson(exported)
        val restoredShow = store.shows().single()
        val restoredEpisode = store.episodes().single()
        assertEquals("Test show", restoredShow.title)
        assertTrue(store.autoDownloadFeeds().isEmpty())
        assertEquals("episode-1", restoredEpisode.guid)
        assertEquals(42_000L, restoredEpisode.playedPosition)
        assertFalse(restoredEpisode.isPlayed)
        assertNull(restoredEpisode.localPath)

        store.updateProgress("episode-1", 590_000L, 600_000L)
        assertTrue(store.episodes().single().isPlayed)
        store.close()
    }

    @Test
    fun playbackSnapshotImportsQueueIndexAndPositionWithoutStartingPlayer() {
        val preferences = context.getSharedPreferences("bastet_playback", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        try {
            val snapshot = JSONObject()
                .put("version", 1)
                .put("items", JSONArray().put(JSONObject()
                    .put("mediaId", "track-42")
                    .put("uri", "content://media/external/audio/media/42")
                    .put("title", "Test track")
                    .put("artist", "Test artist")))
                .put("currentIndex", 0)
                .put("positionMs", 98_765L)
                .put("shuffleEnabled", true)
                .put("repeatMode", 2)

            val store = PlaybackStateStore(context)
            assertTrue(store.importJson(snapshot))
            val restored = store.read()
            assertNotNull(restored)
            assertEquals(0, restored!!.currentIndex)
            assertEquals(98_765L, restored.positionMs)
            assertTrue(restored.shuffleEnabled)
            assertEquals(2, restored.repeatMode)
            assertEquals("Test track", restored.items.single().mediaMetadata.title.toString())
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test
    fun playbackBackupRejectsMalformedQueueAndAcceptsValidSnapshot() {
        val valid = JSONObject()
            .put("version", 1)
            .put("items", JSONArray().put(JSONObject()
                .put("mediaId", "42")
                .put("uri", "content://media/external/audio/media/42")))
            .put("currentIndex", 0)
            .put("positionMs", 12_345L)

        assertTrue(PlaybackStateStore.isValidExport(valid))
        assertFalse(
            PlaybackStateStore.isValidExport(
                JSONObject().put("items", JSONArray()).put("currentIndex", 0).put("positionMs", 0L)
            )
        )
        assertFalse(
            PlaybackStateStore.isValidExport(
                JSONObject().put("items", JSONArray().put(JSONObject().put("uri", "")))
                    .put("currentIndex", 0).put("positionMs", 0L)
            )
        )
    }
}
