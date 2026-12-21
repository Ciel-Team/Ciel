package app.ciel.haze.data

import android.content.Context
import android.content.SharedPreferences
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.ShelfItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object GuestLibrary {
    private const val KEY_SAVED = "saved"
    private const val KEY_FOLLOWED = "followed"

    private lateinit var prefs: SharedPreferences
    private lateinit var shelvesFile: File
    private val _saved = MutableStateFlow<List<ShelfItem>>(emptyList())
    private val _followed = MutableStateFlow<List<ShelfItem>>(emptyList())
    val saved: StateFlow<List<ShelfItem>> = _saved.asStateFlow()
    val followed: StateFlow<List<ShelfItem>> = _followed.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("ciel_guest_library", Context.MODE_PRIVATE)
        _saved.value = read(KEY_SAVED)
        _followed.value = read(KEY_FOLLOWED)
        shelvesFile = File(context.filesDir, "library_shelves.json")
    }

    /** Keeps the last library YouTube Music sent for [owner], so Library still shows it offline. */
    fun rememberShelves(owner: String?, shelves: List<HomeShelf>) {
        if (!::shelvesFile.isInitialized) return
        val json = JSONObject().put("owner", owner.orEmpty()).put("shelves", JSONArray().apply {
            shelves.forEach { shelf ->
                put(JSONObject().put("title", shelf.title).put("items", JSONArray().apply { shelf.items.forEach { put(it.toJson()) } }))
            }
        })
        runCatching { shelvesFile.writeText(json.toString()) }
    }

    fun shelvesFor(owner: String?): List<HomeShelf>? = runCatching {
        val json = JSONObject(shelvesFile.readText())
        if (json.optString("owner") != owner.orEmpty()) return null
        val shelves = json.getJSONArray("shelves")
        (0 until shelves.length()).map { i ->
            val shelf = shelves.getJSONObject(i)
            val items = shelf.getJSONArray("items")
            HomeShelf(shelf.getString("title"), (0 until items.length()).mapNotNull { shelfFrom(items.getJSONObject(it)) })
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun forgetShelves() {
        if (::shelvesFile.isInitialized) shelvesFile.delete()
    }

    fun isSaved(browseId: String): Boolean = _saved.value.any { it.browseId == browseId }
    fun isFollowed(browseId: String): Boolean = _followed.value.any { it.browseId == browseId }

    fun toggleSaved(item: ShelfItem): Boolean = toggle(_saved, KEY_SAVED, item)

    fun toggleFollowed(item: ShelfItem): Boolean = toggle(_followed, KEY_FOLLOWED, item)

    @Synchronized
    fun merge(saved: List<ShelfItem>, followed: List<ShelfItem>): Int =
        add(_saved, KEY_SAVED, saved) + add(_followed, KEY_FOLLOWED, followed)

    private fun add(flow: MutableStateFlow<List<ShelfItem>>, key: String, items: List<ShelfItem>): Int {
        val known = flow.value.mapTo(HashSet()) { it.browseId }
        val fresh = items.filter { it.browseId != null && known.add(it.browseId) }
        if (fresh.isNotEmpty()) {
            flow.value = flow.value + fresh
            persist(key, flow.value)
        }
        return fresh.size
    }

    @Synchronized
    private fun toggle(flow: MutableStateFlow<List<ShelfItem>>, key: String, item: ShelfItem): Boolean {
        val id = item.browseId ?: return false
        val had = flow.value.any { it.browseId == id }
        flow.value = if (had) flow.value.filterNot { it.browseId == id } else listOf(item) + flow.value
        persist(key, flow.value)
        return !had
    }

    private fun persist(key: String, items: List<ShelfItem>) {
        if (!::prefs.isInitialized) return
        val array = JSONArray()
        items.forEach { array.put(it.toJson()) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun read(key: String): List<ShelfItem> = runCatching {
        val array = JSONArray(prefs.getString(key, null) ?: return emptyList())
        (0 until array.length()).mapNotNull { i -> shelfFrom(array.getJSONObject(i)) }
    }.getOrDefault(emptyList())

    internal fun shelfFrom(obj: JSONObject): ShelfItem? {
        val id = obj.optString("browseId").takeIf { it.isNotEmpty() } ?: return null
        return ShelfItem(
            title = obj.optString("title"),
            subtitle = obj.optString("subtitle"),
            thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotEmpty() },
            videoId = null,
            browseId = id,
        )
    }

    internal fun ShelfItem.toJson() = JSONObject()
        .put("browseId", browseId)
        .put("title", title)
        .put("subtitle", subtitle)
        .putOpt("thumbnailUrl", thumbnailUrl)
}
