package app.ciel.haze.data

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.SpotifyMatches
import app.ciel.haze.data.spotify.SpotifyTrack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyMatchesTest {
    private fun pending(id: String) = Song(
        "sp:$id", "Title", "Artist", "https://spotify-art", durationText = "3:05", queueEntryId = "first", playbackSource = "Mix",
    )

    @Test
    fun a_song_is_searched_once_and_keeps_its_place_in_the_queue() = runBlocking {
        var searches = 0
        val search: suspend (SpotifyTrack) -> Song? = {
            searches++
            assertEquals("t1" to 185_000, it.id to it.durationMs)
            Song("yt1", "Title", "Artist", null)
        }
        val found = SpotifyMatches.find(pending("t1"), search)!!
        val again = SpotifyMatches.find(pending("t1").copy(queueEntryId = "second"), search)!!

        assertEquals(1, searches)
        assertEquals(listOf("yt1", "first", "Mix", "https://spotify-art"), listOf(found.videoId, found.queueEntryId, found.playbackSource, found.thumbnailUrl))
        assertEquals("second", again.queueEntryId)
    }

    @Test
    fun a_song_that_was_not_found_is_searched_again_next_time() = runBlocking {
        var searches = 0
        repeat(2) { assertNull(SpotifyMatches.find(pending("t2")) { searches++; null }) }
        assertEquals(2, searches)
    }
}
