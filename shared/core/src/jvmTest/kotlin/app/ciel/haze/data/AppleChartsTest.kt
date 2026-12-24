package app.ciel.haze.data

import app.ciel.haze.data.AppleCharts.Entry
import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import java.io.File
import kotlin.test.AfterTest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppleChartsTest {
    private fun album(id: String, title: String, subtitle: String, type: BrowseType = BrowseType.ALBUM) =
        BrowseItem(id, title, subtitle, null, type)

    private fun song(id: String, title: String, artist: String, ugc: Boolean = false) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, isUgc = ugc)

    @AfterTest fun forget() {
        AppleCharts.store = null
    }

    private fun item(title: String) = ShelfItem(title, "Artist", null, videoId = "yt-$title", browseId = null)

    @Test fun aRestartOnlySearchesForWhatIsNewOnTheChart() = runBlocking {
        val file = File.createTempFile("charts", ".json").apply { deleteOnExit() }
        val searched = ArrayList<String>()
        suspend fun start(vararg chart: String): List<String> {
            AppleCharts.store = file
            return AppleCharts.cached("songs", { chart.toList() }) { searched += it; item(it) }.map { it.title }
        }
        assertEquals(listOf("a", "b"), start("a", "b"))
        assertEquals(listOf("b", "c"), start("b", "c"))
        assertEquals(listOf("a", "b", "c"), searched)
    }

    @Test fun aRefusedSearchEndsTheRoundAndIsTriedAgainLater() = runBlocking {
        AppleCharts.store = null
        var refusing = true
        val searched = ArrayList<String>()
        suspend fun round() = AppleCharts.cached("songs", { listOf("a", "b", "c") }) {
            searched += it
            if (refusing && it == "b") error("403 Forbidden")
            item(it)
        }.map { it.title }
        assertEquals(listOf("a"), round())
        assertEquals(listOf("a", "b"), searched)
        refusing = false
        assertEquals(listOf("a", "b", "c"), round())
        assertEquals(listOf("a", "b", "b", "c"), searched)
    }

    @Test fun parsesTheChartInOrder() {
        val body = """{"feed":{"results":[{"name":"Area 51","artistName":"Cheema Y & Gur Sidhu"},{"name":"NITROUS","artistName":"Don Toliver","artistUrl":"https://music.apple.com/us/artist/don-toliver/1"},{"artistName":"No title"}]}}"""
        assertEquals(
            listOf(Entry("Area 51", "Cheema Y & Gur Sidhu", hasArtistPage = false), Entry("NITROUS", "Don Toliver")),
            AppleCharts.parse(body),
        )
        assertTrue(AppleCharts.parse("not json").isEmpty())
    }

    @Test fun mergedChartFavoursSongsHighOnManyCharts() {
        val us = listOf(Entry("Alpha", "One"), Entry("Big Song", "Star"), Entry("Gamma", "Three"))
        val uk = listOf(Entry("Big Song (Single)", "Star"), Entry("Delta", "Four"))
        val jp = listOf(Entry("Epsilon", "Five"), Entry("Big Song", "Star feat. Guest"))
        val merged = AppleCharts.merge(listOf(us, uk, jp))
        assertEquals(Entry("Big Song", "Star"), merged.first())
        assertEquals(5, merged.size)
    }

    @Test fun matchesTheSameAlbumAndPrefersTheChartArtist() {
        val entry = Entry("Dhurandhar (Original Motion Picture Soundtrack)", "Various Artists")
        val results = listOf(
            album("UCartist", "Dhurandhar", "Artist", BrowseType.ARTIST),
            album("MPREb_a", "Dhurandhar", "Album • Shashwat Sachdev • 2025"),
        )
        assertEquals("MPREb_a", AppleCharts.match(entry, results)?.browseId)

        val ep = Entry("AUJLA SZN 1 - EP", "Karan Aujla")
        val eps = listOf(album("MPREb_x", "Aujla SZN 1", "EP • Someone Else"), album("MPREb_y", "AUJLA SZN 1", "EP • Karan Aujla"))
        assertEquals("MPREb_y", AppleCharts.match(ep, eps)?.browseId)

        assertNull(AppleCharts.match(entry, listOf(album("MPREb_z", "Sheru Bhai Trance", "Single • DeeJay"))))
    }

    @Test fun songNeedsTitleAndArtistAndNeverTakesAFanUpload() {
        val entry = Entry("Jingle Bell Rock", "Bobby Helms")
        val results = listOf(
            song("ugc00000001", "Jingle Bell Rock", "Bobby Helms", ugc = true),
            song("cover000001", "Jingle Bell Rock", "Someone Else"),
            song("atv00000001", "Jingle Bell Rock", "Bobby Helms"),
        )
        assertEquals("atv00000001", AppleCharts.matchSong(entry, results)?.videoId)
        assertNull(AppleCharts.matchSong(entry, results.take(2)))
    }

    @Test fun artistsRankByChartPositionAcrossCountriesLeadArtistOnly() {
        val us = listOf(Entry("A", "Taylor Swift"), Entry("B", "Don Toliver feat. Travis Scott"), Entry("C", "Various Artists", hasArtistPage = false))
        val gb = listOf(Entry("D", "Don Toliver"), Entry("E", "Taylor Swift & Ed Sheeran"), Entry("F", "Travis Scott"))
        assertEquals(listOf("Taylor Swift", "Don Toliver", "Travis Scott"), AppleCharts.rankArtists(listOf(us, gb)))
    }

    @Test fun globalStarsComeThreeToOneLocalEachOnce() {
        val global = listOf("Taylor Swift", "Drake", "The Weeknd", "Kendrick Lamar", "Karan Aujla")
        val local = listOf("Karan Aujla", "Arijit Singh", "Anirudh Ravichander")
        assertEquals(
            listOf("Taylor Swift", "Drake", "The Weeknd", "Karan Aujla", "Kendrick Lamar", "Arijit Singh", "Anirudh Ravichander"),
            AppleCharts.mixArtists(global, local),
        )
    }

    @Test fun readsListenBrainzArtistNames() {
        val body = """{"payload":{"artists":[{"artist_name":"Linkin Park","listen_count":1},{"listen_count":2},{"artist_name":"Taylor Swift"}]}}"""
        assertEquals(listOf("Linkin Park", "Taylor Swift"), ListenBrainz.parseArtists(body))
        assertTrue(ListenBrainz.parseArtists("not json").isEmpty())
    }
}
