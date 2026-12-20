package app.ciel.haze.data.stats

import android.content.Context
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.ai.AiMusic
import app.ciel.haze.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * YouTube's radio for each song the user really listened to, fetched once and kept on the device. The personal home
 * shelves rank songs across these saved radios, so Home builds without a network round trip per seed.
 */
object RadioStore {

    private var file: File? = null

    // seed videoId -> its radio, oldest first so the cap drops songs not played for the longest time.
    private val radios = LinkedHashMap<String, List<Song>>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        val target = File(context.filesDir, FILE_NAME)
        file = target
        scope.launch {
            val stored = runCatching { JSONObject(target.readText()) }.getOrNull() ?: return@launch
            synchronized(radios) {
                stored.keys().forEach { seed ->
                    radios.putIfAbsent(seed, runCatching { decode(stored.getJSONArray(seed)) }.getOrDefault(emptyList()))
                }
            }
        }
    }

    fun radio(seed: String): List<Song>? = synchronized(radios) { radios[seed] }

    /** Saves [seed]'s radio in the background the first time it is heard long enough. */
    fun remember(seed: String) {
        if (!AiMusic.isYouTubeId(seed) || radio(seed) != null || !inFlight.add(seed)) return
        scope.launch {
            try {
                fetch(seed)
            } finally {
                inFlight.remove(seed)
            }
        }
    }

    /** The saved radio for [seed], fetching and saving it now when there is none yet. */
    suspend fun radioOrFetch(seed: String): List<Song> = radio(seed) ?: fetch(seed)

    private suspend fun fetch(seed: String): List<Song> {
        val songs = YtMusicRepository.radio(seed).getOrNull().orEmpty()
            .filter { it.videoId != seed && !it.isPodcast && !it.isUgc }
            .take(SONGS_PER_RADIO)
        if (songs.isEmpty()) return songs
        val snapshot = synchronized(radios) {
            radios.remove(seed)
            radios[seed] = songs
            while (radios.size > MAX_RADIOS) radios.remove(radios.keys.first())
            JSONObject().apply { radios.forEach { (id, list) -> put(id, encode(list)) } }.toString()
        }
        runCatching { file?.writeText(snapshot) }
        return songs
    }

    private fun encode(songs: List<Song>) = JSONArray().apply {
        songs.forEach { song ->
            put(
                JSONObject()
                    .put("id", song.videoId)
                    .put("title", song.title)
                    .put("artist", song.artist)
                    .put("art", song.thumbnailUrl ?: "")
                    .put("video", song.isVideo),
            )
        }
    }

    private fun decode(array: JSONArray): List<Song> = List(array.length()) { i ->
        val song = array.getJSONObject(i)
        Song(
            videoId = song.getString("id"),
            title = song.getString("title"),
            artist = song.getString("artist"),
            thumbnailUrl = song.optString("art").ifBlank { null },
            isVideo = song.optBoolean("video"),
        )
    }

    private const val FILE_NAME = "radio_store.json"
    private const val MAX_RADIOS = 300
    private const val SONGS_PER_RADIO = 20
}
