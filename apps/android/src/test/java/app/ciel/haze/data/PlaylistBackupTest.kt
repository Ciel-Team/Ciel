package app.ciel.haze.data

import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylist
import app.ciel.haze.data.spotify.LocalPlaylistStore
import java.io.File
import java.net.URI
import kotlin.io.path.createTempDirectory
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistBackupTest {
    private val folder = createTempDirectory().toFile()
    private val song = Song("abc", "Title", "Artist", "https://art")

    private fun written(backup: PlaylistBackup) =
        Json.decodeFromString(PlaylistBackup.serializer(), Json.encodeToString(PlaylistBackup.serializer(), backup))

    @Test
    fun playlists_and_their_edits_come_back_on_a_phone_without_them() {
        val cover = File(folder, "mine.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        LocalPlaylistStore.restore(listOf(LocalPlaylist("sp_local_1", "Imported", listOf(song))))
        OfflinePlaylists.merge("p1", "Road", listOf(song))
        GuestLibrary.merge(listOf(ShelfItem("Saved", "Playlist", null, null, "VLs")), emptyList())
        PlaylistLooks.set("VLa", PlaylistLook(title = "Mine", cover = cover.toURI().toString()))

        val backup = written(PlaylistBackup.now())
        LocalPlaylistStore.deletePlaylist("sp_local_1")
        OfflinePlaylists.delete(OfflinePlaylists.PREFIX + "p1")
        GuestLibrary.toggleSaved(ShelfItem("Saved", "Playlist", null, null, "VLs"))
        PlaylistLooks.set("VLa", PlaylistLook())
        backup.restore(folder)

        assertEquals(listOf(song), LocalPlaylistStore.getPlaylist("sp_local_1")?.songs)
        assertEquals(listOf("abc"), OfflinePlaylists.get(OfflinePlaylists.PREFIX + "p1")?.songs?.map { it.videoId })
        assertEquals(true, GuestLibrary.isSaved("VLs"))
        assertEquals("Mine", PlaylistLooks["VLa"]?.title)
        assertArrayEquals(byteArrayOf(1, 2, 3), File(URI(PlaylistLooks["VLa"]!!.cover!!)).readBytes())
    }

    @Test
    fun what_is_already_on_the_phone_stays_and_a_cover_too_big_to_carry_is_left_out() {
        val cover = File(folder, "big.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        PlaylistLooks.set("VLc", PlaylistLook(title = "Old", cover = cover.toURI().toString()))

        val backup = written(PlaylistBackup.now(coverBytes = 2))
        assertEquals("Old", backup.looks["VLc"]?.title)
        assertNull(backup.looks["VLc"]?.cover)
        PlaylistLooks.set("VLc", PlaylistLook(title = "Newer"))
        backup.restore(folder)

        assertEquals("Newer", PlaylistLooks["VLc"]?.title)
    }
}
