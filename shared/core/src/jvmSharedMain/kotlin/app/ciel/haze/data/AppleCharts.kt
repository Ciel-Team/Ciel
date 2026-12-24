package app.ciel.haze.data

import java.util.concurrent.TimeUnit
import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.BrowseType
import app.ciel.haze.data.model.SearchFilter
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/**
 * Home chart shelves from Apple Music's most-played charts, each found on YT Music so it plays like
 * anything else. They replace YouTube's new-releases and trending shelves, which in some regions
 * are mostly low-effort uploads.
 */
object AppleCharts {

    /** [hasArtistPage] is false for compilations ("Various Artists" in any language): Apple links no artist. */
    data class Entry(val title: String, val artist: String, val hasArtistPage: Boolean = true)

    private val json = Json { ignoreUnknownKeys = true }

    // Apple refreshes its charts daily: one fetch and lookup round per chart per day.
    private val cache = ConcurrentHashMap<String, Pair<LocalDate, List<ShelfItem>>>()

    /** Where the app keeps [found] between starts. */
    var store: File? = null
        set(value) {
            field = value
            found = null
            cache.clear()
        }

    // What each chart entry turned out to be, so a start only searches for the new ones. All of them at once, at every
    // start, was some 80 searches, and YouTube answered none after that.
    private var found: LinkedHashMap<String, ShelfItem>? = null
    private val searching = Mutex()

    fun parse(body: String, limit: Int = CHART_SIZE): List<Entry> = runCatching {
        json.parseToJsonElement(body).jsonObject["feed"]!!.jsonObject["results"]!!.jsonArray.mapNotNull { row ->
            val o = row.jsonObject
            val title = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val artist = o["artistName"]?.jsonPrimitive?.content ?: return@mapNotNull null
            Entry(title, artist, hasArtistPage = o["artistUrl"] != null)
        }.take(limit)
    }.getOrDefault(emptyList())

    /**
     * Apple publishes no worldwide chart, so several countries' charts are merged: a song scores more the higher it
     * ranks and the more charts it is on.
     */
    fun merge(charts: List<List<Entry>>, limit: Int = GLOBAL_SIZE): List<Entry> {
        val score = LinkedHashMap<String, Int>()
        val first = HashMap<String, Entry>()
        charts.forEach { chart ->
            chart.forEachIndexed { rank, entry ->
                val key = key(entry.title) + "|" + AppleCatalogue.matchKey(lead(entry.artist))
                first.putIfAbsent(key, entry)
                score[key] = (score[key] ?: 0) + (CHART_SIZE - rank)
            }
        }
        return score.entries.sortedByDescending { it.value }.take(limit).map { first.getValue(it.key) }
    }

    /** The YT Music album with the same title, preferring one that credits the chart's lead artist. */
    fun match(entry: Entry, results: List<BrowseItem>): BrowseItem? {
        val albums = results.filter { it.type == BrowseType.ALBUM && key(it.title) == key(entry.title) }
        val lead = AppleCatalogue.matchKey(lead(entry.artist))
        return albums.firstOrNull { AppleCatalogue.matchKey(it.subtitle).contains(lead) } ?: albums.firstOrNull()
    }

    /** The YT Music song with the same title by the chart's lead artist; fan uploads never count. */
    fun matchSong(entry: Entry, results: List<Song>): Song? {
        val lead = AppleCatalogue.matchKey(lead(entry.artist))
        return results.firstOrNull {
            !it.isUgc && key(it.title) == key(entry.title) && AppleCatalogue.matchKey(it.artist).contains(lead)
        }
    }

    /** Albums merged across the same countries as [globalSongs]; compilations are left out. */
    suspend fun topAlbums(): List<ShelfItem> = cached("albums:global", {
        merge(charts("albums").map { chart -> chart.filter { it.hasArtistPage } })
    }) { entry ->
        YtMusicRepository.search(query(entry), SearchFilter.ALBUMS).getOrThrow()
            .mapNotNull { (it as? SearchResult.Browse)?.item }
            .let { match(entry, it) }
            ?.let { ShelfItem(it.title, it.subtitle, it.thumbnailUrl, videoId = null, browseId = it.browseId) }
    }

    suspend fun globalSongs(): List<ShelfItem> = cached("songs:global", { merge(charts("songs")) }) { entry ->
        YtMusicRepository.search(query(entry), SearchFilter.SONGS).getOrThrow()
            .mapNotNull {
                when (it) {
                    is SearchResult.Track -> it.song
                    is SearchResult.TopTrack -> it.song
                    else -> null
                }
            }
            .let { matchSong(entry, it) }
            ?.let { ShelfItem(it.title, it.artist, it.thumbnailUrl, videoId = it.videoId, browseId = null) }
    }

    private suspend fun charts(kind: String): List<List<Entry>> =
        coroutineScope { GLOBAL_COUNTRIES.map { async { fetch(it, kind) } }.awaitAll() }

    /**
     * Artists ranked across the same countries' charts: more songs, ranked higher, score more.
     * Keyed by lead artist so features do not count twice.
     */
    fun rankArtists(charts: List<List<Entry>>): List<String> {
        val score = LinkedHashMap<String, Int>()
        val name = HashMap<String, String>()
        charts.forEach { chart ->
            chart.forEachIndexed { rank, entry ->
                if (!entry.hasArtistPage) return@forEachIndexed
                val lead = lead(entry.artist)
                val key = AppleCatalogue.matchKey(lead)
                name.putIfAbsent(key, lead)
                score[key] = (score[key] ?: 0) + (CHART_SIZE - rank)
            }
        }
        return score.entries.sortedByDescending { it.value }.map { name.getValue(it.key) }
    }

    /**
     * Onboarding picker artists: ListenBrainz's global stars with the user's country's Apple chart artists woven in
     * (albums before songs, which swing with the season), each as its established YT Music artist page.
     */
    suspend fun topArtists(limit: Int, country: String): List<ShelfItem> =
        // Some names find no YT Music artist; look up a few extra so the grid still fills.
        cached("artists:$country", { artistNames(country).take(limit + limit / 2) }) { findArtist(it).getOrThrow() }.take(limit)

    /** The names behind [topArtists], before any lookup. */
    suspend fun artistNames(country: String): List<String> = coroutineScope {
        val global = async { ListenBrainz.topArtists() }
        val albums = async { fetch(country, "albums") }
        val songs = async { fetch(country, "songs") }
        mixArtists(global.await(), rankArtists(listOf(albums.await())) + rankArtists(listOf(songs.await())))
    }

    /** [artist]'s own YT Music artist page, never a same-name lookalike. */
    suspend fun findArtist(artist: String): Result<ShelfItem?> = YtMusicRepository.searchArtists(artist).map { artists ->
        artists.firstOrNull { AppleCatalogue.matchKey(it.title) == AppleCatalogue.matchKey(artist) }
            ?.let { ShelfItem(it.title, it.subtitle, it.thumbnailUrl, videoId = null, browseId = it.browseId) }
    }

    /** Three global artists, then one local, repeated; each name once, the rest of either list appended. */
    fun mixArtists(global: List<String>, local: List<String>): List<String> {
        val g = global.iterator()
        val l = local.iterator()
        val mixed = ArrayList<String>()
        while (g.hasNext() || l.hasNext()) {
            repeat(GLOBAL_PER_LOCAL) { if (g.hasNext()) mixed += g.next() }
            if (l.hasNext()) mixed += l.next()
        }
        return mixed.distinctBy { AppleCatalogue.matchKey(it) }
    }

    /** [chart]'s entries on YT Music, searched one at a time. A search that fails ends the round, to be finished next time. */
    internal suspend fun <T> cached(
        name: String,
        chart: suspend () -> List<T>,
        find: suspend (T) -> ShelfItem?,
    ): List<ShelfItem> = searching.withLock {
        val today = LocalDate.now()
        cache[name]?.takeIf { it.first == today }?.let { return it.second }
        val known = found ?: read().also { found = it }
        val before = known.size
        var failed = false
        try {
            chart().mapNotNull { entry ->
                val key = "$name|$entry"
                known[key] ?: if (failed) null else try {
                    find(entry)?.also { known[key] = it }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                    null
                }
            }.distinctBy { it.browseId ?: it.videoId }.also { if (it.isNotEmpty() && !failed) cache[name] = today to it }
        } finally {
            if (known.size > before) write(known)
        }
    }

    private fun read(): LinkedHashMap<String, ShelfItem> =
        runCatching { LinkedHashMap(json.decodeFromString<Map<String, ShelfItem>>(store!!.readText())) }.getOrDefault(LinkedHashMap())

    private fun write(known: Map<String, ShelfItem>) {
        runCatching { store?.writeText(json.encodeToString(known.entries.toList().takeLast(KEPT).associate { it.toPair() })) }
    }

    private suspend fun fetch(country: String, kind: String): List<Entry> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://rss.marketingtools.apple.com/api/v2/${country.lowercase(Locale.ROOT)}/music/most-played/$CHART_SIZE/$kind.json")
            .build()
        runCatching {
            // A chart is a few KB: a slow answer is given up on so nothing waiting on it (the onboarding picker) stalls.
            Http.client.newCall(request).apply { timeout().timeout(CHART_WAIT_SECONDS, TimeUnit.SECONDS) }.execute()
                .use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull()?.let(::parse).orEmpty()
    }

    private fun query(entry: Entry): String {
        val artist = lead(entry.artist).takeUnless { it.equals("Various Artists", ignoreCase = true) }.orEmpty()
        return "${entry.title.substringBefore(" (")} $artist".trim()
    }

    private fun key(title: String): String = AppleCatalogue.titleKey(title) ?: AppleCatalogue.matchKey(title)

    private fun lead(artist: String): String = artist.split(LEAD_SPLIT).first()

    private val LEAD_SPLIT = Regex("""\s*(?:,|&|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)
    private const val GLOBAL_PER_LOCAL = 3
    private val GLOBAL_COUNTRIES = listOf("us", "gb", "ca", "au", "de", "fr", "br", "mx", "in", "jp")
    private const val CHART_SIZE = 25
    private const val GLOBAL_SIZE = 25
    private const val KEPT = 400
    const val CHART_WAIT_SECONDS = 6L
}
