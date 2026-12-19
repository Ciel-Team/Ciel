package app.ciel.haze.data.links

import app.ciel.haze.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals

class CielShareLinksTest {
    @Test fun canonicalLinksEncodeTheirValues() {
        assertEquals("https://ciel.party/watch?v=abc_123", CielShareLinks.watch("abc_123"))
        assertEquals("https://ciel.party/playlist?list=PL123", CielShareLinks.playlist("VLPL123"))
        assertEquals("https://ciel.party/channel/UC123", CielShareLinks.channel("UC123"))
        assertEquals("https://ciel.party/browse/MPRE%3A123", CielShareLinks.browse("MPRE:123"))
        assertEquals("https://ciel.party/search?q=night%20%26%20day", CielShareLinks.search("night & day"))
    }

    private val song = Song(
        videoId = "ZzZ_123-abc",
        title = "Nuit & jour",
        artist = "Björk",
        albumId = "MPREb_123",
        thumbnailUrl = "https://lh3.googleusercontent.com/art=w80-h80?token=private#fragment",
    )

    @Test fun songIncludesTheCoverAndPublicAlbumId() {
        assertEquals(
            "https://ciel.party/watch?v=ZzZ_123-abc&title=Nuit%20%26%20jour&by=Bj%C3%B6rk" +
                "&art=https%3A%2F%2Flh3.googleusercontent.com%2Fart%3Dw720-h720&album=MPREb_123",
            CielShareLinks.song(song),
        )
    }

    @Test fun albumsAndArtistsKeepTheirExistingRoutes() {
        assertEquals(
            "https://ciel.party/browse/MPREb_1?title=One&by=ABC&art=https%3A%2F%2Fi.scdn.co%2Fimage%2Fcover",
            CielShareLinks.album("MPREb_1", "One", "ABC", "https://i.scdn.co/image/cover"),
        )
        assertEquals(
            "https://ciel.party/channel/UC1?title=ABC&art=https%3A%2F%2Fis1-ssl.mzstatic.com%2Fhero.jpg",
            CielShareLinks.artist("UC1", "ABC", "https://is1-ssl.mzstatic.com/hero.jpg"),
        )
        assertEquals(
            "https://ciel.party/channel/UC1?title=ABC&art=https%3A%2F%2Fyt3.ggpht.com%2Fhero%3Dw900-h300",
            CielShareLinks.artist("UC1", "ABC", "https://yt3.ggpht.com/hero=w900-h300"),
        )
        assertEquals(
            "https://ciel.party/browse/VLOLAK_1?title=One&kind=album",
            CielShareLinks.album("VLOLAK_1", "One", "", null),
        )
        assertEquals(
            "https://ciel.party/browse/other?title=ABC&kind=artist",
            CielShareLinks.artist("other", "ABC", null),
        )
    }

    @Test fun playlistsDescribeThemselvesWithoutASignedCoverThatWouldNotLoad() {
        assertEquals(
            "https://ciel.party/playlist?list=PL1&title=Late%20night&by=haze&art=https%3A%2F%2Fi.scdn.co%2Fimage%2Fcover",
            CielShareLinks.playlist("VLPL1", "Late night", "haze", "https://i.scdn.co/image/cover"),
        )
        assertEquals(
            "https://ciel.party/playlist?list=PL1&title=Mix",
            CielShareLinks.playlist("PL1", "Mix", null, "https://i.ytimg.com/pl_c/PL1/studio_square_thumbnail.jpg?sqp=a&rs=b"),
        )
    }

    @Test fun privateOrMalformedArtworkAndNonCatalogAlbumIdsAreOmitted() {
        for (art in listOf(
            "content://device/cover", "file:///home/cover.jpg", "http://i.ytimg.com/cover",
            "https://i.ytimg.com.evil.example/cover", "https://user:secret@i.ytimg.com/cover",
            "https://i.ytimg.com@evil.example/cover", "https://i.ytimg.com:8888/cover",
            "https://i.ytimg.com/clip.mp4", "https://i.ytimg.com/" + "x".repeat(512),
        )) {
            assertEquals(
                CielShareLinks.watch(song.videoId),
                CielShareLinks.song(song.copy(title = "", artist = "  ", thumbnailUrl = art, albumId = "local:1")),
            )
        }
    }

    @Test fun boundedTitlesDoNotSplitEmojiOrInjectQueryParameters() {
        val prefix = "x".repeat(119)
        assertEquals(
            "https://ciel.party/channel/UC1?title=$prefix",
            CielShareLinks.artist("UC1", " $prefix🎵&title=other", null),
        )
        assertEquals(
            "https://ciel.party/channel/UC1?title=A%20B%3F%23",
            CielShareLinks.artist("UC1", " A\n B?#  ", null),
        )
    }

    @Test fun onlyPublicDirectCanvasClipsAreShared() {
        val base = CielShareLinks.song(song)
        assertEquals(
            "$base&clip=https%3A%2F%2Fcanvaz.scdn.co%2Fupload%2Ftrack.cnvs.mp4",
            CielShareLinks.song(song, "https://canvaz.scdn.co/upload/track.cnvs.mp4"),
        )
        assertEquals(
            "$base&clip=https%3A%2F%2Fresources.tidal.com%2Fvideos%2F01%2Ff3%2F1280x1280.mp4",
            CielShareLinks.song(song, "https://resources.tidal.com/videos/01/f3/1280x1280.mp4"),
        )
        for (url in listOf(
            "https://video.scdn.co/a.cnvs.mp4?token=abc", "https://video.scdn.co/a.cnvs.mp4#abc",
            "https://video.scdn.co/../a.cnvs.mp4", "https://video.scdn.co/./a.cnvs.mp4",
            "https://video.scdn.co@evil.example/a.cnvs.mp4", "https://evil.example/a.cnvs.mp4",
            "https://video.scdn.co/track.m3u8", "https://video.scdn.co/" + "x".repeat(256) + ".cnvs.mp4",
        )) {
            assertEquals(base, CielShareLinks.song(song, url))
        }
    }
}
