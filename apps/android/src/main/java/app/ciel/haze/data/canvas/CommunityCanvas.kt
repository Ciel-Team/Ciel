package app.ciel.haze.data.canvas

import app.ciel.haze.data.DebugLog as Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

object CommunityCanvas {

    private const val TAG = "CommunityCanvas"
    private const val CIEL_MANIFEST = "https://listen.ciel.party/canvas.json"
    private const val COMMUNITY_MANIFEST = "https://vivimusicanvas.mkmdevilmi.workers.dev/canvas.json"
    private const val TTL_MS = 30L * 60 * 1000

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class Entry(
        val song: String,
        val artist: String,
        val album: String,
        val url: String,
        val kind: String = "",
        val id: String = "",
    )

    @Volatile private var entries: List<Entry> = emptyList()
    @Volatile private var fetchedAtMs = 0L

    fun search(title: String, artist: String, album: String?, videoId: String = ""): CanvasArtwork? {
        val index = manifest().ifEmpty { return null }

        val exact = index.firstOrNull { it.kind == "song" && it.id == videoId && videoId.isNotBlank() }
        if (exact != null) return CanvasArtwork(
            url = exact.url, title = title, artist = artist, album = album,
        )

        val wantTitle = title.normalizeForMatch()
        val wantArtist = artist.normalizeForMatch()
        val wantAlbum = album?.normalizeForMatch()

        val hit = index.firstOrNull { entry ->
            val song = entry.song.normalizeForMatch()
            val credited = entry.artist.normalizeForMatch()
            val listed = entry.album.normalizeForMatch()
            val titleOk = song.isNotBlank() &&
                (wantTitle.contains(song) || song.contains(wantTitle))
            val artistOk = credited.isNotBlank() &&
                (wantArtist.contains(credited) || credited.contains(wantArtist))
            val albumOk = listed.isBlank() || wantAlbum.isNullOrBlank() || listed == wantAlbum
            titleOk && artistOk && albumOk
        } ?: return null

        Log.d(TAG, "manifest hit for '${hit.song}' by '${hit.artist}'")
        return CanvasArtwork(
            url = hit.url,
            title = hit.song,
            artist = hit.artist,
            album = hit.album.takeIf { it.isNotBlank() },
        )
    }

    fun searchAlbum(album: String, artist: String): CanvasArtwork? {
        val index = manifest().ifEmpty { return null }

        val wantAlbum = album.normalizeForMatch()
        val wantArtist = artist.normalizeForMatch()
        if (wantAlbum.isBlank()) return null

        val hit = index.firstOrNull { entry ->
            val listed = entry.album.normalizeForMatch()
            val credited = entry.artist.normalizeForMatch()
            listed == wantAlbum && credited.isNotBlank() &&
                (wantArtist.contains(credited) || credited.contains(wantArtist))
        } ?: return null

        Log.d(TAG, "manifest hit for album '${hit.album}' by '${hit.artist}'")
        return CanvasArtwork(
            url = hit.url,
            title = hit.album,
            artist = hit.artist,
            album = hit.album,
        )
    }

    @Synchronized
    private fun manifest(): List<Entry> {
        val now = System.currentTimeMillis()
        if (fetchedAtMs != 0L && now - fetchedAtMs < TTL_MS) return entries

        val ciel = fetchManifest(CIEL_MANIFEST, paginated = true)
        val community = fetchManifest(COMMUNITY_MANIFEST, paginated = false)
        val parsed = (ciel ?: entries.filter { it.kind.isNotBlank() }) +
            (community ?: entries.filter { it.kind.isBlank() })
        entries = parsed
        Log.d(TAG, "manifest holds ${parsed.size} entries")
        fetchedAtMs = now
        return entries
    }

    private fun fetchManifest(base: String, paginated: Boolean): List<Entry>? {
        val result = mutableListOf<Entry>()
        var cursor: String? = null
        repeat(100) {
            val url = cursor?.let { "$base?cursor=${URLEncoder.encode(it, "UTF-8")}" } ?: base
            val body = canvasGet(url, mapOf("User-Agent" to CANVAS_UA)) ?: return null
            val page = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val items = runCatching { page["items"]?.jsonArray }.getOrNull() ?: return null
            for (item in items) {
                val obj = runCatching { item.jsonObject }.getOrNull() ?: continue
                fun field(name: String) = runCatching { obj[name]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
                val video = field("url")
                if (video.isBlank()) continue
                result += Entry(field("song"), field("artist"), field("album"), video,
                    if (paginated) field("kind") else "", if (paginated) field("id") else "")
            }
            cursor = if (paginated) runCatching { page["next_cursor"]?.jsonPrimitive?.contentOrNull }.getOrNull() else null
            if (cursor.isNullOrBlank()) return result
        }
        return null
    }
}
