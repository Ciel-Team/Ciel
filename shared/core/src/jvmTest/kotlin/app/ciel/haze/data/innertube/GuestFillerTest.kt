package app.ciel.haze.data.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class GuestFillerTest {

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun item(title: String, browseId: String, pageType: String) = """
        { "musicTwoRowItemRenderer": {
          "title": { "runs": [ { "text": "$title" } ] },
          "navigationEndpoint": { "browseEndpoint": { "browseId": "$browseId",
            "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": { "pageType": "$pageType" } } } }
        } }"""

    private fun carousel(title: String, more: String?, vararg items: String) = """
        { "musicCarouselShelfRenderer": {
          "header": { "musicCarouselShelfBasicHeaderRenderer": {
            "title": { "runs": [ { "text": "$title" } ] }
            ${more?.let { """, "moreContentButton": { "buttonRenderer": { "navigationEndpoint": $it } }""" }.orEmpty()}
          } },
          "contents": [ ${items.joinToString(",")} ]
        } }"""

    private fun home(vararg sections: String) = json(
        """
        { "contents": { "singleColumnBrowseResultsRenderer": { "tabs": [
          { "tabRenderer": { "content": { "sectionListRenderer": { "contents": [ ${sections.joinToString(",")} ] } } } }
        ] } } }
        """,
    )

    private val feed = home(
        carousel(
            "Song mixes",
            """{ "watchEndpoint": { "videoId": "v1" } }""",
            item("Mix", "VLmix", "MUSIC_PAGE_TYPE_PLAYLIST"),
        ),
        carousel(
            "Old School Romance",
            null,
            item("80s Romance", "VLp1", "MUSIC_PAGE_TYPE_PLAYLIST"),
            item("90s Romance", "VLp2", "MUSIC_PAGE_TYPE_PLAYLIST"),
        ),
        carousel(
            "Featured playlists for you",
            """{ "browseEndpoint": { "browseId": "FEmusic_charts" } }""",
            item("Top Weekly Videos", "VLc1", "MUSIC_PAGE_TYPE_PLAYLIST"),
        ),
        carousel("Albums for you", null, item("An Album", "MPREa1", "MUSIC_PAGE_TYPE_ALBUM")),
    )

    @Test
    fun guestHomeLosesPlayAllListsAndEditorialPlaylistRows() {
        assertEquals(
            listOf("Featured playlists for you", "Albums for you"),
            InnertubeParser.parseHome(feed, withoutGuestFiller = true).map { it.title },
        )
    }

    @Test
    fun everyShelfStaysWithoutTheFlag() {
        assertEquals(
            listOf("Song mixes", "Old School Romance", "Featured playlists for you", "Albums for you"),
            InnertubeParser.parseHome(feed).map { it.title },
        )
    }

    @Test
    fun communityPlaylistsGoEvenWhenSignedIn() {
        val signedIn = home(
            carousel("From the community", null, item("divine feminine workout", "VLPLu1", "MUSIC_PAGE_TYPE_PLAYLIST")),
            carousel("Albums for you", null, item("An Album", "MPREa1", "MUSIC_PAGE_TYPE_ALBUM")),
        )
        assertEquals(listOf("Albums for you"), InnertubeParser.parseHome(signedIn).map { it.title })
    }
}
