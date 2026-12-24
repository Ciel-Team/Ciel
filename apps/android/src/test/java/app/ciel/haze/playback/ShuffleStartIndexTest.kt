package app.ciel.haze.playback

import app.ciel.haze.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleStartIndexTest {

    private fun song(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)

    @Test
    fun `it doesn't always start on the first song`() {
        val songs = (0 until 10).map { song("s$it") }
        val starts = (0 until 50).map { shuffleStartIndex(songs, Random(it)) }.toSet()
        assertTrue(starts.size > 1)
    }

    @Test
    fun `nothing playable, nothing to start`() {
        assertNull(shuffleStartIndex(emptyList(), Random(1)))
        assertEquals(0, shuffleStartIndex(listOf(song("only")), Random(1)))
    }
}
