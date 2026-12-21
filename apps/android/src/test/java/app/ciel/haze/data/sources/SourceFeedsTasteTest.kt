package app.ciel.haze.data.sources

import org.junit.Assert.assertEquals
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
}
