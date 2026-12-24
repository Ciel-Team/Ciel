package app.ciel.haze.data

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.SpotifyMatches
import app.ciel.haze.data.spotify.SpotifyTrack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun a_whole_playlist_is_found_in_order_leaving_out_what_youtube_does_not_have() = runBlocking {
        val counted = mutableListOf<Int>()
        val songs = listOf(pending("a1"), pending("a2"), Song("already", "Title", "Artist", null), pending("a3"))
        val search: suspend (SpotifyTrack) -> Song? = { if (it.id == "a2") null else Song("yt-${it.id}", "Title", "Artist", null) }

        val found = SpotifyMatches.findAll(songs, search) { counted += it }

        assertEquals(listOf("yt-a1", "already", "yt-a3"), found.map { it.videoId })
        assertEquals(listOf(1, 2, 3, 4), counted)
    }

    @Test
    fun a_refused_search_stops_the_playlist_and_keeps_what_was_already_found() = runBlocking {
        val searched = mutableListOf<String>()
        var refusing = true
        val search: suspend (SpotifyTrack) -> Song? = {
            searched += it.id
            if (refusing && it.id == "b2") error("403 Forbidden")
            Song("yt-${it.id}", "Title", "Artist", null)
        }
        val songs = listOf(pending("b1"), pending("b2"))

        assertTrue(runCatching { SpotifyMatches.findAll(songs, search) {} }.isFailure)
        refusing = false

        assertEquals(2, SpotifyMatches.findAll(songs, search) {}.size)
        assertEquals(listOf("b1", "b2", "b2"), searched)
    }

    @Test
    fun playback_gets_nothing_rather_than_a_crash_when_the_search_is_refused() = runBlocking {
        assertNull(SpotifyMatches.find(pending("c1")) { error("403 Forbidden") })
    }
}
