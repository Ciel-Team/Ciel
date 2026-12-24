package app.ciel.haze.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import kotlinx.serialization.Serializable
import app.ciel.haze.data.model.DetailPage
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.LibraryPage
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.ui.components.encodeAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.UUID

/** A name, description and cover chosen for a playlist, over the ones it came with. */
@Serializable
data class PlaylistLook(val title: String? = null, val about: String? = null, val cover: String? = null)

fun DetailPage.dressed(looks: Map<String, PlaylistLook>): DetailPage {
    val look = looks[browseId] ?: return this
    return copy(
        title = look.title ?: title,
        description = look.about ?: description,
        thumbnailUrl = look.cover ?: thumbnailUrl,
    )
}

fun ShelfItem.dressed(looks: Map<String, PlaylistLook>): ShelfItem {
    val look = browseId?.let(looks::get) ?: return this
    return copy(title = look.title ?: title, thumbnailUrl = look.cover ?: thumbnailUrl)
}

fun HomeShelf.dressed(looks: Map<String, PlaylistLook>): HomeShelf =
    if (looks.isEmpty()) this else copy(items = items.map { it.dressed(looks) })

fun LibraryPage.dressed(looks: Map<String, PlaylistLook>): LibraryPage =
    if (looks.isEmpty()) this else copy(shelves = shelves.map { it.dressed(looks) })

/** Kept on this phone, by the playlist's page. */
object PlaylistLooks {
    private const val COVER_SIDE = 544
    private const val COVER_BYTES = 256 * 1024

    private var prefs: SharedPreferences? = null

    private val _looks = MutableStateFlow<Map<String, PlaylistLook>>(emptyMap())
    val looks: StateFlow<Map<String, PlaylistLook>> = _looks.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val saved = context.applicationContext.getSharedPreferences("ciel_playlist_looks", Context.MODE_PRIVATE)
        prefs = saved
        _looks.value = saved.all.mapNotNull { (id, value) ->
            runCatching {
                val json = JSONObject(value as String)
                fun read(name: String) = if (json.has(name)) json.getString(name) else null
                id to PlaylistLook(read("title"), read("about"), read("cover"))
            }.getOrNull()
        }.toMap()
    }

    operator fun get(browseId: String): PlaylistLook? = _looks.value[browseId]

    /** Keeps it in place of the one before. One with nothing chosen is forgotten. */
    fun set(browseId: String, look: PlaylistLook) {
        val old = _looks.value[browseId]
        // Only a kept file is ours to delete; a song's picture is a web address.
        if (old?.cover != null && old.cover != look.cover && old.cover.startsWith("file:")) {
            runCatching { File(URI(old.cover)).delete() }
        }
        val empty = look == PlaylistLook()
        _looks.value = if (empty) _looks.value - browseId else _looks.value + (browseId to look)
        prefs?.edit()?.apply {
            if (empty) {
                remove(browseId)
            } else {
                val json = JSONObject().putOpt("title", look.title).putOpt("about", look.about).putOpt("cover", look.cover)
                putString(browseId, json.toString())
            }
        }?.apply()
    }

    fun covers(context: Context) = File(context.filesDir, "playlist-covers")

    /** A picked picture, made square and small, as the address it is saved under. */
    suspend fun keepCover(context: Context, picked: Uri): String = withContext(Dispatchers.IO) {
        val encoded = encodeAvatar(context, picked, COVER_SIDE, COVER_BYTES)
        val file = File(covers(context).apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        file.writeBytes(Base64.decode(encoded.substringAfter(','), Base64.DEFAULT))
        Uri.fromFile(file).toString()
    }
}
