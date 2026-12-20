package app.ciel.haze.data

import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedQualityTest {
    private fun song(id: String, title: String, artist: String, ugc: Boolean = false) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, isUgc = ugc)

    @Test fun uploadTagsAndFeaturesShareOneKey() {
        val key = FeedQuality.songKey("Daft Punk", "One More Time")
        assertEquals(key, FeedQuality.songKey("Daft Punk feat. Romanthony", "One More Time (Official Video)"))
        assertEquals(key, FeedQuality.songKey("daft punk", "One More Time [Lyrics]"))
        assertEquals(key, FeedQuality.songKey("Daft Punk, Romanthony", "One More Time - Official Audio"))
        // A remix or live take is a different recording and keeps its own key.
        assert(key != FeedQuality.songKey("Daft Punk", "One More Time (Live)"))
    }

    @Test fun dropsFanUploadsAndRepeatsButKeepsTheChosenSong() {
        val songs = listOf(
            song("seed0000001", "Cover", "Someone", ugc = true),
            song("a0000000001", "Song", "Artist"),
            song("a0000000002", "Song (Official Video)", "Artist"),
            song("u0000000001", "Song (fan edit)", "Uploader", ugc = true),
            song("b0000000001", "Other", "Artist"),
        )
        assertEquals(
            listOf("seed0000001", "a0000000001", "b0000000001"),
            FeedQuality.songs(songs, keepVideoId = "seed0000001").map { it.videoId },
        )
    }

    @Test fun shelvesShowEachSongOnceAndKeepAlbums() {
        val first = HomeShelf("Quick picks", listOf(ShelfItem("Song", "Song • Lorde", null, "a0000000001", null)))
        val second = HomeShelf(
            "More",
            listOf(
                ShelfItem("Song (Official Video)", "Lorde • 2M views", null, "a0000000002", null, isVideo = true),
                ShelfItem("Album", "Album • Lorde", null, null, "MPREb_x"),
            ),
        )
        val onlyUgc = HomeShelf("Covers", listOf(ShelfItem("Cover", "Fan", null, "u0000000001", null, isUgc = true)))
        val cleaned = FeedQuality.shelves(listOf(first, second, onlyUgc))
        assertEquals(listOf("Quick picks", "More"), cleaned.map { it.title })
        assertEquals(listOf("Album"), cleaned[1].items.map { it.title })
    }

    @Test fun artistPickerKeepsRealArtistsOncePerName() {
        fun artist(id: String, name: String, subtitle: String) = BrowseItem(id, name, subtitle, null, BrowseType.ARTIST)
        val search = listOf(
            artist("real", "Shreya Ghoshal", "Artist • 728M monthly audience"),
            artist("arijit", "Arijit Singh", "Artist • 659M monthly audience"),
            artist("fan", "Shreya Ghoshal", "Artist • 205 subscribers"),
            artist("bare", "Shreya Ghoshal", "Artist"),
            artist("big-fan", "shreya ghoshal", "Artist • 2.1M subscribers"),
            artist("small", "Indie Act", "Artist • 99.9K subscribers"),
            artist("mid", "Known Act", "Artist • 120K subscribers"),
        )
        assertEquals(listOf("real", "arijit", "mid"), FeedQuality.establishedArtists(search).map { it.browseId })
    }
}
