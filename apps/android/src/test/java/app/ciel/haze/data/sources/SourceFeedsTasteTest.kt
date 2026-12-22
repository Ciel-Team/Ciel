package app.ciel.haze.data.sources

import org.junit.Assert.assertEquals
import app.ciel.haze.data.model.Song
import org.junit.Test

class SourceFeedsTasteTest {
    @Test
    fun takesTurnsBetweenPickedPlayedAndRecommendedArtists() {
        val artists = SourceFeeds.tasteArtists(
            picked = listOf("Doechii", "SZA"),
            played = listOf("The Weeknd", "sza", "Drake"),
            recommended = listOf("Lady Gaga", " "),
        )
        assertEquals(listOf("Doechii", "The Weeknd", "Lady Gaga", "SZA", "Drake"), artists)
    }

    @Test
    fun fallsBackWhenThereIsNoTasteYet() {
        assertEquals(listOf("Top hits", "New music"), SourceFeeds.tasteArtists(emptyList(), emptyList(), emptyList()))
    }

    @Test
    fun addonRowsTakeTurnsAndShowEachRecordingOnce() {
        fun song(id: String, title: String) = Song(id, title, "Doechii", null, durationText = "3:00")
        val flac = listOf(song("src:a::1", "Anxiety"), song("src:a::2", "Denial Is a River"), song("src:a::3", "Boiled Peanuts"))
        val other = listOf(song("src:b::1", "anxiety"), song("src:b::2", "Nissan Altima"))
        assertEquals(
            listOf("src:a::1", "src:a::2", "src:b::2", "src:a::3"),
            SourceFeeds.interleave(listOf(flac, other)).map { it.videoId },
        )
    }
}
