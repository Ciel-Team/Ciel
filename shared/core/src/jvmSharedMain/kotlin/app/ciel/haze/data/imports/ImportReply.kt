package app.ciel.haze.data.imports

import app.ciel.haze.data.spotify.SpotifyImportTrack
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

// Reads what a service's script answers. The scripts in the phone app's `assets/imports` are
// ciel-pc's, and every service answers in this one shape.

data class ImportList(val id: String, val name: String, val picture: String?)

data class ImportPage(val songs: List<SpotifyImportTrack>, val next: Int?)

private fun JsonObject.word(name: String): String? =
    (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

private fun JsonObject.rows(name: String): List<JsonObject> =
    (this[name] as? JsonArray ?: error("the service didn’t give your $name"))
        .filterIsInstance<JsonObject>()

/** Liked Songs or the library first, then every playlist that has a name. */
fun parseLists(body: JsonObject): List<ImportList> = body.rows("lists").mapNotNull { row ->
    val id = row.word("id") ?: return@mapNotNull null
    val name = when (id) {
        "liked" -> "Liked Songs"
        "library" -> "Library Songs"
        else -> row.word("title") ?: return@mapNotNull null
    }
    ImportList(id, name, row.word("picture"))
}

/** A song with no title can't be searched for. */
fun parseSongs(body: JsonObject): ImportPage {
    val songs = body.rows("songs").mapNotNull { row ->
        row.word("title")?.let { SpotifyImportTrack(it, row.word("artist").orEmpty()) }
    }
    return ImportPage(songs, (body["next"] as? JsonPrimitive)?.intOrNull)
}

/** Every song in a list, a page at a time. A page that doesn't move on ends it. */
inline fun allSongs(page: (from: Int) -> ImportPage): List<SpotifyImportTrack> {
    val songs = mutableListOf<SpotifyImportTrack>()
    var from = 0
    while (true) {
        val read = page(from)
        songs += read.songs
        val next = read.next
        if (next == null || next <= from) return songs
        from = next
    }
}
