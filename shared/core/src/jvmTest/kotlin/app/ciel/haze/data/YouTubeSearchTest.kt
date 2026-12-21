package app.ciel.haze.data

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YouTubeSearchTest {
    @Test fun parsesVideosAndSkipsInvalidOrDuplicateRows() {
        val page = Json.parseToJsonElement("""{"contents":[
            {"videoRenderer":{"videoId":"abcdefghijk","title":{"runs":[{"text":"Moon "},{"text":"landing"}]},
                "ownerText":{"simpleText":"NASA"},"lengthText":{"simpleText":"12:34"}}},
            {"videoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"Duplicate"}}},
            {"videoRenderer":{"videoId":"bad","title":{"simpleText":"Invalid"}}}
        ]}""")
        val songs = YouTubeSearch.parse(page)
        assertEquals(1, songs.size)
        assertEquals("Moon landing", songs.single().title)
        assertEquals("NASA", songs.single().artist)
        assertEquals("12:34", songs.single().durationText)
        assertTrue(songs.single().isVideo)
    }

    @Test fun parsesChannelsWithTheirSubscriberCount() {
        val page = Json.parseToJsonElement("""{"contents":[
            {"channelRenderer":{"channelId":"UCabc","title":{"simpleText":"Lofi Girl"},
                "thumbnail":{"thumbnails":[{"url":"//yt3.ggpht.com/a.jpg"}]},
                "subscriberCountText":{"simpleText":"@LofiGirl"},"videoCountText":{"simpleText":"15M subscribers"}}},
            {"channelRenderer":{"channelId":"not-a-channel","title":{"simpleText":"Bad"}}}
        ]}""")
        val channel = YouTubeSearch.channels(page).single()
        assertEquals("Lofi Girl", channel.name)
        assertEquals("https://yt3.ggpht.com/a.jpg", channel.photo)
        assertEquals("15M subscribers", channel.subscribers)
    }

    @Test fun fallsBackToTheOwnerTheSearchNames() {
        val page = Json.parseToJsonElement("""{"contents":[
            {"videoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"beats"},
                "ownerText":{"runs":[{"text":"Lofi Girl","navigationEndpoint":{"browseEndpoint":{"browseId":"UCSJ"}}}]}}}
        ]}""")
        assertEquals("UCSJ", YouTubeSearch.channels(page, "lofi girl").single().channelId)
        assertTrue(YouTubeSearch.channels(page, "beats").isEmpty())
    }
}
