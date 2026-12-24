package app.ciel.haze.data

import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.LocalPlaylist
import app.ciel.haze.data.spotify.LocalPlaylistStore
import java.io.File
import java.net.URI
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.Serializable

private const val PICTURE = "data:image/jpeg;base64,"

/** The playlists kept on this phone and what was chosen for them, as a backup holds them. */
@Serializable
data class PlaylistBackup(
    val imported: List<Playlist> = emptyList(),
    val offline: List<Playlist> = emptyList(),
    val looks: Map<String, PlaylistLook> = emptyMap(),
    val saved: List<Shelf> = emptyList(),
    val followed: List<Shelf> = emptyList(),
) {
    @Serializable
    data class Playlist(val id: String, val title: String, val songs: List<Track>)

    @Serializable
    data class Track(
        val videoId: String,
        val title: String = "",
        val artist: String = "",
        val thumbnailUrl: String? = null,
        val durationText: String? = null,
        val artistId: String? = null,
        val albumId: String? = null,
        val albumName: String? = null,
        val isVideo: Boolean = false,
        val localUri: String? = null,
        val localPath: String? = null,
        val added: Long? = null,
        val modified: Long? = null,
        val track: Int? = null,
    ) {
        fun song() = Song(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbnailUrl,
            durationText = durationText,
            artistId = artistId,
            albumId = albumId,
            albumName = albumName,
            isVideo = isVideo,
            localUri = localUri,
            localPath = localPath,
            localDateAddedSeconds = added,
            localDateModifiedSeconds = modified,
            trackNumber = track,
        )

        companion object {
            fun of(song: Song) = with(song) {
                Track(
                    videoId, title, artist, thumbnailUrl, durationText, artistId, albumId, albumName, isVideo, localUri, localPath,
                    localDateAddedSeconds, localDateModifiedSeconds, trackNumber,
                )
            }
        }
    }

    @Serializable
    data class Shelf(val browseId: String, val title: String, val subtitle: String = "", val thumbnailUrl: String? = null) {
        fun item() = ShelfItem(title, subtitle, thumbnailUrl, null, browseId)
    }

    /** Adds what this phone is missing. Nothing already here is removed or replaced. */
    fun restore(covers: File) {
        LocalPlaylistStore.restore(imported.map { list -> LocalPlaylist(list.id, list.title, list.songs.map { it.song() }) })
        offline.forEach { list -> OfflinePlaylists.merge(list.id, list.title, list.songs.map { it.song() }) }
        GuestLibrary.merge(saved.map { it.item() }, followed.map { it.item() })
        looks.forEach { (page, look) ->
            if (PlaylistLooks[page] == null) {
                PlaylistLooks.set(page, look.copy(cover = look.cover?.let { unpacked(it, covers) }))
            }
        }
    }

    companion object {
        /** [coverBytes] is how many bytes of picked pictures to carry. The rest are left out. */
        fun now(coverBytes: Long = Long.MAX_VALUE): PlaylistBackup {
            var room = coverBytes
            fun packed(cover: String): String? {
                if (!cover.startsWith("file:")) return cover
                val file = runCatching { File(URI(cover)) }.getOrNull()?.takeIf { it.isFile && it.length() <= room }
                    ?: return null
                room -= file.length()
                return PICTURE + Base64.getEncoder().encodeToString(file.readBytes())
            }
            fun ShelfItem.shelf() = browseId?.let { Shelf(it, title, subtitle, thumbnailUrl) }
            return PlaylistBackup(
                imported = LocalPlaylistStore.playlists.value.map { list -> Playlist(list.id, list.title, list.songs.map(Track::of)) },
                offline = OfflinePlaylists.playlists.value.map { list -> Playlist(list.id, list.title, list.songs.map(Track::of)) },
                looks = PlaylistLooks.looks.value.mapValues { (_, look) -> look.copy(cover = look.cover?.let(::packed)) },
                saved = GuestLibrary.saved.value.mapNotNull { it.shelf() },
                followed = GuestLibrary.followed.value.mapNotNull { it.shelf() },
            )
        }

        private fun unpacked(cover: String, folder: File): String? {
            if (!cover.startsWith(PICTURE)) return cover
            return runCatching {
                folder.mkdirs()
                val file = File(folder, "${UUID.randomUUID()}.jpg")
                file.writeBytes(Base64.getDecoder().decode(cover.removePrefix(PICTURE)))
                // Three slashes, as Android writes a file's address.
                file.toURI().toString().replaceFirst(Regex("^file:/+"), "file:///")
            }.getOrNull()
        }
    }
}
