package app.ciel.haze.data.imports

import app.ciel.haze.data.spotify.SpotifyImportTrack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The same shape ciel-pc reads: see `crates/ciel-core/src/accounts.rs` there. */
class ImportReplyTest {
    private fun obj(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun songsKeepTitleAndArtistAndSkipOnesWithoutATitle() {
        val page = parseSongs(
            obj("""{"songs":[{"id":"1","title":"A","artist":"X"},{"id":"2","title":"","artist":"Y"},
                {"id":"3","title":"C","artist":null}],"next":null}"""),
        )
        assertEquals(listOf(SpotifyImportTrack("A", "X"), SpotifyImportTrack("C", "")), page.songs)
        assertNull(page.next)
    }

    @Test
    fun theNextPageIsKept() {
        assertEquals(500, parseSongs(obj("""{"songs":[],"next":500}""")).next)
    }

    @Test
    fun likedSongsAndTheLibraryAreNamed() {
        val lists = parseLists(
            obj("""{"lists":[{"id":"liked","title":"","picture":null},{"id":"library","title":""},
                {"id":"7","title":"Road","picture":"p.jpg"},{"id":"8"}]}"""),
        )
        assertEquals(listOf("Liked Songs", "Library Songs", "Road"), lists.map { it.name })
        assertEquals(listOf(null, null, "p.jpg"), lists.map { it.picture })
    }

    @Test
    fun everyPageIsReadAndOneThatDoesNotMoveOnEndsTheList() {
        val asked = mutableListOf<Int>()
        val songs = allSongs { from ->
            asked += from
            val next = if (from < 4) from + 2 else 0
            ImportPage(listOf(SpotifyImportTrack("song $from", "")), next)
        }
        assertEquals(listOf(0, 2, 4), asked)
        assertEquals(3, songs.size)
    }

    @Test
    fun aReplyWithoutItsRowsIsAProblem() {
        assertFailsWith<IllegalStateException> { parseLists(obj("{}")) }
        assertFailsWith<IllegalStateException> { parseSongs(obj("{}")) }
    }

    @Test
    fun everyWayASignInCookieMayHaveBeenSetIsExpired() {
        val expired = expiredCookies("music.apple.com", "media-user-token=a; itua=b")
        assertEquals(6, expired.size)
        assertEquals(
            listOf("", ".music.apple.com", ".apple.com"),
            expired.filter { it.startsWith("media-user-token=;") }.map { it.substringAfter("Domain=", "") },
        )
        assertEquals(emptyList(), expiredCookies("music.apple.com", null))
    }

    @Test
    fun aListGivenTwiceShowsOnce() {
        val row = """{"id":"p1","title":"Road","picture":null}"""
        assertEquals(1, parseLists(obj("""{"lists":[$row,$row]}""")).size)
    }
}
