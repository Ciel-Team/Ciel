package app.ciel.haze.data.sources

import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.ShelfItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnifiedFeedTest {
    private fun song(id: String, title: String, artist: String) = ShelfItem(title, artist, null, id, null)
    private fun yt(n: Int) = HomeShelf("YouTube $n", (1..5).map { song("yt$n-$it", "Song $n-$it", "Artist $n") })
    private fun extra(name: String, items: List<ShelfItem>) = HomeShelf(name, items)
    private fun addonSongs(artist: String, from: Int = 1, count: Int = 5) =
        (from until from + count).map { song("src:a::$artist$it", "Track $it", artist) }

    @Test
    fun sameRecordingIsShownOnceAcrossProvidersButVersionsStaySeparate() {
        val seen = Recordings.Seen()
        assertTrue(seen.add(Recordings.Ref("yt1", "Blinding Lights", "The Weeknd")))
        assertFalse(seen.add(Recordings.Ref("src:a::1", "blinding lights", "The Weeknd")), "case")
        assertFalse(seen.add(Recordings.Ref("src:b::1", "Blinding  Lights!", "The Weeknd, Daft Punk")), "punctuation, more credits")
        assertFalse(seen.add(Recordings.Ref("src:c::1", "Blinding Lights (feat. Someone)", "The Weeknd")), "featuring")
        assertFalse(seen.add(Recordings.Ref("yt1", "Anything", "Anyone")), "same id")
        assertTrue(seen.add(Recordings.Ref("src:a::2", "Blinding Lights (Live)", "The Weeknd")), "live")
        assertTrue(seen.add(Recordings.Ref("src:a::3", "Blinding Lights - Remix", "The Weeknd")), "remix")
        assertTrue(seen.add(Recordings.Ref("src:a::4", "Blinding Lights (Acoustic)", "The Weeknd")), "acoustic")
        assertTrue(seen.add(Recordings.Ref("src:a::5", "Blinding Lights (Instrumental)", "The Weeknd")), "instrumental")
        assertTrue(seen.add(Recordings.Ref("src:a::6", "Blinding Lights", "Some Cover Band")), "cover by another artist")
    }

    @Test
    fun knownLengthsMustAgreeAndMissingMetadataNeverMerges() {
        val seen = Recordings.Seen()
        assertTrue(seen.add(Recordings.Ref("a", "Hello", "Adele", durationSec = 295)))
        assertFalse(seen.add(Recordings.Ref("b", "Hello", "Adele", durationSec = 297)))
        assertTrue(seen.add(Recordings.Ref("c", "Hello", "Adele", durationSec = 360)), "different length is another recording")
        assertTrue(seen.add(Recordings.Ref("d", "Hello", "")), "no artist: kept")
        assertTrue(seen.add(Recordings.Ref("e", "Hello", "")), "still no artist: kept")
        assertTrue(seen.add(Recordings.Ref("f", "!!!", "Adele")), "no title words: kept")
        assertTrue(seen.add(Recordings.Ref("g", "Hello", "Lionel Richie")), "same title, other artist")
    }

    @Test
    fun youTubeShelvesStayAsTheyAreAndSourceShelvesTakeTurns() {
        val youtube = (1..5).map(::yt)
        val a = extra("More from A", addonSongs("Alpha"))
        val b = extra("More from B", addonSongs("Bravo"))
        val merged = UnifiedFeed.merge(youtube, listOf(a, b))
        assertEquals(listOf("YouTube 1", "YouTube 2", "More from A", "YouTube 3", "YouTube 4", "More from B", "YouTube 5"), merged.map { it.title })
        assertEquals(youtube, merged.filter { it.title.startsWith("YouTube") })
        assertEquals(merged, UnifiedFeed.merge(youtube, listOf(a, b)), "deterministic")
    }

    @Test
    fun youTubesCopyWinsAndThinShelvesAreDropped() {
        val youtube = listOf(HomeShelf("Quick picks", listOf(song("yt", "Track 1", "Alpha"), song("yt2", "Track 2", "Alpha"))))
        val a = extra("More from A", addonSongs("Alpha", count = 6))
        val merged = UnifiedFeed.merge(youtube, listOf(a))
        assertEquals(listOf("Track 3", "Track 4", "Track 5", "Track 6"), merged.last().items.map { it.title })
        assertTrue(merged.last().items.all { it.videoId!!.startsWith("src:") }, "source ids kept for playback")
        val thin = extra("More from A", addonSongs("Alpha", count = 5))
        assertEquals(youtube, UnifiedFeed.merge(youtube, listOf(thin)), "3 left is under the minimum")
    }

    @Test
    fun sourceShelvesDoNotRepeatEachOtherAndFillInWhenYouTubeIsEmpty() {
        val a = extra("More from A", addonSongs("Alpha"))
        val again = extra("More from A again", addonSongs("Alpha") + addonSongs("Alpha", from = 6, count = 4))
        val merged = UnifiedFeed.merge(emptyList(), listOf(a, again))
        assertEquals(listOf("More from A", "More from A again"), merged.map { it.title })
        assertEquals((6..9).map { "Track $it" }, merged[1].items.map { it.title })
        assertEquals(emptyList(), UnifiedFeed.merge(emptyList(), emptyList()))
    }

    @Test
    fun largeFeedsMergeQuickly() {
        val youtube = (1..200).map { n -> HomeShelf("YT $n", (1..20).map { song("y$n-$it", "Song $n $it", "Artist ${n % 50}") }) }
        val extras = (1..100).map { n -> extra("X $n", (1..20).map { song("src:a::$n-$it", "Song ${n * 2} $it", "Artist ${n % 50}") }) }
        val started = System.nanoTime()
        val merged = UnifiedFeed.merge(youtube, extras)
        val ms = (System.nanoTime() - started) / 1_000_000
        assertEquals(200, merged.count { it.title.startsWith("YT") })
        assertTrue(ms < 2_000, "merging 6,000 items took $ms ms")
    }
}
