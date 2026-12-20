package app.ciel.haze.playback

import app.ciel.haze.data.model.Song
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QueueBuilderVaryTest {
    private val radio = (0..9).map { Song(videoId = "v$it", title = "Song $it", artist = "Artist $it", thumbnailUrl = null) }

    @Test fun leadComesFromTheFirstFewUnqueuedSongsAndNothingIsLost() {
        val leads = (0 until 200).map { seed ->
            val varied = QueueBuilder.varyStart(radio, queuedIds = setOf("v0"), window = 3, random = Random(seed))
            assertEquals(radio.toSet(), varied.toSet())
            varied.first().videoId
        }.toSet()
        // v0 is the song playing, so the next one is v1, v2 or v3, and over many plays it is not always the same.
        assertEquals(setOf("v1", "v2", "v3"), leads)
    }

    @Test fun tooFewFreshSongsKeepsYouTubesOrder() {
        val two = radio.take(2)
        assertEquals(two, QueueBuilder.varyStart(two, queuedIds = setOf("v0")))
        assertTrue(QueueBuilder.varyStart(emptyList(), emptySet()).isEmpty())
    }
}
