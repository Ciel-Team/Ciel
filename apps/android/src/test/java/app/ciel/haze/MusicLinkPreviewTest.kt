package app.ciel.haze

import app.ciel.haze.data.model.Song
import app.ciel.haze.playback.MusicLink
import app.ciel.haze.ui.screens.parseDetailSubtitle
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicLinkPreviewTest {
    private val song = Song("ZzZ_123-abc", "Song", "Artist", "https://lh3.googleusercontent.com/art")

    @Test fun shareUsesTheSongCoverWithoutChangingIntegrationUrls() {
        val canonical = "https://ciel.party/watch?v=ZzZ_123-abc"
        assertEquals(canonical, MusicLink.shareUrl(song))
        assertEquals(
            "$canonical&title=Song&by=Artist&art=https%3A%2F%2Flh3.googleusercontent.com%2Fart",
            MusicLink.shareUrl(song, preview = true),
        )
    }

    @Test fun localAndPrivateSourcesStillShareOnlyASearch() {
        for (privateSong in listOf(
            song.copy(localPath = "/local/file.mp3"),
            song.copy(localUri = "content://private/file"),
            song.copy(videoId = "webdav:private"),
        )) {
            assertEquals("https://ciel.party/search?q=Song%20Artist", MusicLink.shareUrl(privateSong, preview = true))
        }
    }

    @Test fun artistUsesThePageThumbnailWhenTheHeroIsNotCached() {
        assertEquals(
            "https://ciel.party/channel/UC1?title=Artist&art=https%3A%2F%2Fyt3.ggpht.com%2Fportrait",
            MusicLink.artistShareUrl("UC1", "Artist", "https://yt3.ggpht.com/portrait"),
        )
    }

    @Test fun playlistUsesItsCreatorAndFallsBackToTheFirstSongCover() {
        assertEquals(
            "https://ciel.party/playlist?list=PL1&title=Mix&by=haze&art=https%3A%2F%2Fi.scdn.co%2Fimage%2Ffirst",
            MusicLink.playlistShareUrl(
                "VLPL1", "Mix", "Playlist • haze • 23 songs • 1.2M views • 2026",
                "https://i.ytimg.com/pl_c/PL1/studio_square_thumbnail.jpg?sqp=a&rs=b",
                listOf(song.copy(thumbnailUrl = "https://i.scdn.co/image/first")),
            ),
        )
        assertEquals(
            "https://ciel.party/playlist?list=PL1&title=Mix&by=50%20Cent",
            MusicLink.playlistShareUrl("PL1", "Mix", "50 Cent", null, emptyList()),
        )
    }

    @Test fun albumCreditMatchesTheDetailHeader() {
        assertEquals("Artist", parseDetailSubtitle("Album • Artist · 2025").credit)
        assertEquals("", parseDetailSubtitle("Single · 2026").credit)
    }
}
