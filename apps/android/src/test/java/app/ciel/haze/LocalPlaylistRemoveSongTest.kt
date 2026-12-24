package app.ciel.haze

import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylistStore
import app.ciel.haze.data.spotify.SpotifyMatches
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalPlaylistRemoveSongTest {

    private val made = mutableListOf<String>()

    @After
    fun tearDown() = made.forEach(LocalPlaylistStore::deletePlaylist)

    private fun song(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)

    private fun save(vararg ids: String) =
        LocalPlaylistStore.savePlaylist("Imported", ids.map(::song)).also { made += it.browseId }

    private fun idsOf(browseId: String) =
        LocalPlaylistStore.getPlaylist(browseId)!!.songs.map { it.videoId }

    @Test
    fun `removes the picked song and keeps the rest in order`() {
        val playlist = save("a", "b", "c")
        LocalPlaylistStore.removeSong(playlist.browseId, song("b"))
        assertEquals(listOf("a", "c"), idsOf(playlist.browseId))
    }

    @Test
    fun `a song held twice loses one copy`() {
        val playlist = save("a", "b", "a")
        LocalPlaylistStore.removeSong(playlist.browseId, song("a"))
        assertEquals(listOf("b", "a"), idsOf(playlist.browseId))
    }

    @Test
    fun `a song not on the playlist changes nothing`() {
        val playlist = save("a", "b")
        LocalPlaylistStore.removeSong(playlist.browseId, song("z"))
        assertEquals(listOf("a", "b"), idsOf(playlist.browseId))
    }

    @Test
    fun `a Spotify playlist is kept unsearched and only once`() {
        repeat(2) { LocalPlaylistStore.savePlaylist("Mine", listOf(song("sp:r1"), song("sp:r2")), "sp_local_mine").also { made += it.browseId } }
        assertEquals(1, LocalPlaylistStore.playlists.value.count { it.title == "Mine" })
        assertEquals(listOf("sp:r1", "sp:r2"), idsOf("sp_local_mine"))
    }

    @Test
    fun `a Spotify song is removed by the song it turned out to be`() {
        val playlist = save("sp:r3", "sp:r4")
        val found = runBlocking { SpotifyMatches.find(song("sp:r3")) { song("yt-r3") } }!!
        LocalPlaylistStore.removeSong(playlist.browseId, found)
        assertEquals(listOf("sp:r4"), idsOf(playlist.browseId))
    }
}
