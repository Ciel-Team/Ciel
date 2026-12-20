package app.ciel.haze

import app.ciel.haze.data.PersonalFeed
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.stats.RankedSong
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalFeedTest {

    private fun song(id: String) = Song(videoId = id, title = id, artist = "Lorde", thumbnailUrl = null)

    @Test
    fun songsInMoreRadiosRankFirstThenByPosition() {
        val radios = listOf(
            listOf(song("a"), song("b"), song("c")),
            listOf(song("d"), song("c"), song("e")),
            listOf(song("c"), song("e"), song("skip")),
        )
        val ranked = PersonalFeed.rankByVotes(radios) { it.videoId == "skip" }
        assertEquals(listOf("c", "e", "a", "d", "b"), ranked.map { it.videoId })
    }

    @Test
    fun forgottenFavoritesAreWellPlayedButNotHeardForAMonth() {
        val day = 24 * 60 * 60 * 1000L
        val now = 400 * day
        val songs = listOf(
            RankedSong(song("old-favourite"), ms = 9_000_000, plays = 20, last = now - 60 * day),
            RankedSong(song("still-playing"), ms = 8_000_000, plays = 30, last = now - 2 * day),
            RankedSong(song("played-twice"), ms = 500_000, plays = 2, last = now - 90 * day),
            RankedSong(song("unknown-date"), ms = 7_000_000, plays = 10, last = 0L),
            RankedSong(song("older-favourite"), ms = 6_000_000, plays = 12, last = now - 200 * day),
        )
        assertEquals(
            listOf("old-favourite", "older-favourite"),
            PersonalFeed.forgottenFavorites(songs, now).map { it.videoId },
        )
    }

    @Test
    fun accountHistoryShareShrinksAsCielHistoryGrowsButNeverGoes() {
        assertEquals(listOf(8, 7, 5, 3, 3), listOf(0, 10, 30, 50, 500).map(PersonalFeed::accountShare))
    }
}
