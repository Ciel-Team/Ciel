package app.ciel.haze.data.spotify

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.PlaylistBackup
import app.ciel.haze.data.model.SPOTIFY_PENDING_PREFIX
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.isMatchPending
import app.ciel.haze.data.sources.TrackMatcher
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/** Which YouTube Music song each Spotify one turned out to be. Looked up when first wanted, then kept. */
object SpotifyMatches {
    private var prefs: SharedPreferences? = null
    private val json = Json { ignoreUnknownKeys = true }

    private val _found = MutableStateFlow<Map<String, Song>>(emptyMap())
    /** By the id the song has until then. */
    val found: StateFlow<Map<String, Song>> = _found.asStateFlow()

    // One search at a time: a burst of them gets a whole network refused by YouTube.
    private val searching = Mutex()

    fun init(context: Context) {
        if (prefs != null) return
        val saved = context.applicationContext.getSharedPreferences("ciel_spotify_matches", Context.MODE_PRIVATE)
        prefs = saved
        _found.value = saved.all.mapNotNull { (id, value) ->
            runCatching { id to json.decodeFromString(PlaylistBackup.Track.serializer(), value as String).song() }.getOrNull()
        }.toMap()
    }

    /** [song] as matched before, in the same place in the queue. Null if it hasn't been. */
    fun known(song: Song): Song? = _found.value[song.videoId]?.let { match ->
        match.copy(
            thumbnailUrl = match.thumbnailUrl ?: song.thumbnailUrl,
            queueTier = song.queueTier,
            queueEntryId = song.queueEntryId,
            playbackSource = song.playbackSource,
            playbackSourceType = song.playbackSourceType,
            playbackSourceId = song.playbackSourceId,
        )
    }

    /** Every one of [songs] that YouTube Music has. Throws if a search fails; what was found stays found. */
    suspend fun findAll(
        songs: List<Song>,
        search: suspend (SpotifyTrack) -> Song? = SpotifyImporter::matchTrack,
        progress: (Int) -> Unit,
    ): List<Song> = songs.mapIndexedNotNull { index, song ->
        progress(index + 1)
        lookUp(song, search)
    }

    /** [lookUp] for the player, which has nobody to tell: a failed search counts as not found. */
    suspend fun find(song: Song, search: suspend (SpotifyTrack) -> Song? = SpotifyImporter::matchTrack): Song? =
        try {
            lookUp(song, search)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    /** The song to play for [song], searching YouTube Music if it is a new one. Null if it has none. */
    suspend fun lookUp(song: Song, search: suspend (SpotifyTrack) -> Song? = SpotifyImporter::matchTrack): Song? {
        if (!song.isMatchPending) return song
        return known(song) ?: searching.withLock {
            known(song) ?: search(
                SpotifyTrack(
                    id = song.videoId.removePrefix(SPOTIFY_PENDING_PREFIX),
                    title = song.title,
                    artist = song.artist,
                    album = song.albumName,
                    durationMs = (TrackMatcher.secondsOf(song.durationText) ?: 0) * 1000,
                    imageUrl = song.thumbnailUrl,
                ),
            )?.let { match ->
                _found.update { it + (song.videoId to match) }
                prefs?.edit()?.putString(song.videoId, json.encodeToString(PlaylistBackup.Track.serializer(), PlaylistBackup.Track.of(match)))?.apply()
                known(song)
            }
        }
    }
}
