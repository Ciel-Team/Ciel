package app.ciel.haze.data.stats

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.model.ArtistRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the personal home shelves learn from, kept on the device: early skips and finished plays per song, and the
 * artists picked during onboarding for people with no history yet.
 */
object TasteProfile {

    private var prefs: SharedPreferences? = null

    // videoId -> [skips, finishes], oldest first so the cap drops stale songs.
    private val signals = LinkedHashMap<String, IntArray>()

    private val _seedArtists = MutableStateFlow<List<ArtistRef>>(emptyList())
    val seedArtists: StateFlow<List<ArtistRef>> = _seedArtists.asStateFlow()

    fun init(context: Context) {
        val store = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        runCatching {
            val stored = JSONObject(store.getString(KEY_SIGNALS, null) ?: "{}")
            synchronized(signals) {
                stored.keys().forEach { id ->
                    val pair = stored.getJSONArray(id)
                    signals[id] = intArrayOf(pair.getInt(0), pair.getInt(1))
                }
            }
        }
        _seedArtists.value = runCatching {
            val stored = JSONArray(store.getString(KEY_SEED_ARTISTS, null) ?: "[]")
            List(stored.length()) { i ->
                val artist = stored.getJSONObject(i)
                ArtistRef(name = artist.getString("name"), browseId = artist.optString("browseId").ifBlank { null })
            }
        }.getOrDefault(emptyList())
    }

    fun skipped(videoId: String) = bump(videoId, SKIPS)

    fun finished(videoId: String) = bump(videoId, FINISHES)

    /** More early skips than finished plays: keep it out of recommendations. */
    fun dislikes(videoId: String): Boolean =
        synchronized(signals) { signals[videoId]?.let { it[SKIPS] > it[FINISHES] } ?: false }

    /** Finished plays minus early skips. */
    fun score(videoId: String): Int =
        synchronized(signals) { signals[videoId]?.let { it[FINISHES] - it[SKIPS] } ?: 0 }

    fun setSeedArtists(artists: List<ArtistRef>) {
        _seedArtists.value = artists
        val stored = JSONArray()
        artists.forEach { stored.put(JSONObject().put("name", it.name).put("browseId", it.browseId.orEmpty())) }
        prefs?.edit()?.putString(KEY_SEED_ARTISTS, stored.toString())?.apply()
    }

    /** Forgets every skip, finish and onboarding artist pick. */
    fun clear() {
        synchronized(signals) { signals.clear() }
        _seedArtists.value = emptyList()
        prefs?.edit()?.remove(KEY_SIGNALS)?.remove(KEY_SEED_ARTISTS)?.apply()
    }

    private fun bump(videoId: String, slot: Int) {
        val snapshot = synchronized(signals) {
            val counts = signals.remove(videoId) ?: intArrayOf(0, 0)
            counts[slot] = (counts[slot] + 1).coerceAtMost(COUNT_CAP)
            signals[videoId] = counts
            while (signals.size > SONG_CAP) signals.remove(signals.keys.first())
            JSONObject().apply { signals.forEach { (id, c) -> put(id, JSONArray().put(c[SKIPS]).put(c[FINISHES])) } }
        }
        prefs?.edit()?.putString(KEY_SIGNALS, snapshot.toString())?.apply()
    }

    private const val PREFS = "taste_profile"
    private const val KEY_SIGNALS = "signals"
    private const val KEY_SEED_ARTISTS = "seed_artists"
    private const val SKIPS = 0
    private const val FINISHES = 1
    private const val SONG_CAP = 1000
    private const val COUNT_CAP = 99
}
