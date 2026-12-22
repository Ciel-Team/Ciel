package app.ciel.haze.data.sources

import app.ciel.haze.data.stats.TasteProfile

import app.ciel.haze.data.sources.addon.AddonAuth

import app.ciel.haze.data.ai.AiMusic
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.stats.ListeningStats
import app.ciel.haze.data.stats.ReplayPeriod
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

object SourceFeeds {
    data class Row(val key: String, val title: String, val songs: List<Song>)

    data class Feeds(
        val home: List<Row> = emptyList(),
        val explore: List<Row> = emptyList(),
        val radio: List<Row> = emptyList(),
    )

    private val _feeds = MutableStateFlow(Feeds())
    val feeds = _feeds.asStateFlow()

    /** Artists from Top Picks, Ciel's recommendations, kept here so the addon rows follow them too. */
    val recommended = MutableStateFlow<List<String>>(emptyList())

    private val lock = Mutex()
    private var builtFor: Pair<List<String>, List<String>>? = null

    private const val ROW_SIZE = 15
    private const val HOME_ARTISTS = 6
    private const val SEARCH_TIMEOUT_MS = 12_000L
    val FALLBACK_ARTISTS = listOf("Top hits", "New music")
    private val FALLBACK_GENRES = listOf("Pop", "Hip hop", "Rock")

    fun sources(): List<MusicSource> = SourceRegistry.active().filter { it.kind != SourceKind.YOUTUBE }

    suspend fun prepareAddons() {
        val unknown = SourceRegistry.active().filterIsInstance<AddonSource>().filter {
            SourceRegistry.config(it.configId)?.cielAuth == null
        }
        coroutineScope {
            unknown.map { source ->
                async { withTimeoutOrNull(8_000L) { source.refreshPolicy() } }
            }.awaitAll()
        }
        val needsVerification = SourceRegistry.configs.value.any {
            it.enabled && it.kind == SourceKind.ADDON && it.cielAuth == true && !it.awaitsLosslessOutput
        }
        if (needsVerification) AddonAuth.verifyDevice()
    }

    suspend fun refresh(force: Boolean = false) = lock.withLock {
        prepareAddons()
        val sources = sources()
        val ids = sources.map { it.configId }
        if (sources.isEmpty()) {
            builtFor = ids to emptyList()
            _feeds.value = Feeds()
            return@withLock
        }
        val taste = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME) }.getOrNull()
        val artists = tasteArtists(
            picked = TasteProfile.seedArtists.value.map { it.name },
            played = taste?.artists?.map { it.title }.orEmpty(),
            recommended = recommended.value,
        ).take(HOME_ARTISTS)
        val built = ids to artists
        if (!force && built == builtFor) return@withLock
        // A new source empties the rows at once; new taste swaps them when the new ones are ready.
        if (ids != builtFor?.first) _feeds.value = Feeds()
        val genres = taste?.genres?.map { it.title }?.filter { it.isNotBlank() }.orEmpty().ifEmpty { FALLBACK_GENRES }.take(3)
        coroutineScope {
            // One row per artist or genre, drawn from every addon together; the title is just the query.
            val home = artists.map { a -> async { row("home:$a", sources, a) } }
            val explore = genres.map { g -> async { row("explore:$g", sources, g) } }
            val radio = artists.take(3).map { a -> async { row("radio:$a", sources, a, shuffle = true) } }
            val result = Feeds(home.awaitAll().filterNotNull(), explore.awaitAll().filterNotNull(), radio.awaitAll().filterNotNull())
            _feeds.value = result
            if (result.home.isNotEmpty() || result.explore.isNotEmpty() || result.radio.isNotEmpty()) builtFor = built
        }
    }

    /** Takes turns: an artist you picked, one you play most, one recommended; each once, whatever its case. */
    internal fun tasteArtists(picked: List<String>, played: List<String>, recommended: List<String>): List<String> {
        val turns = (0 until maxOf(picked.size, played.size, recommended.size)).flatMap { i ->
            listOfNotNull(picked.getOrNull(i), played.getOrNull(i), recommended.getOrNull(i))
        }
        return turns.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.ifEmpty { FALLBACK_ARTISTS }
    }

    suspend fun continuation(seed: Song, existing: List<Song>, limit: Int): List<Song> {
        val artist = seed.artist.split(',', '&', '•').first().trim().ifBlank { return emptyList() }
        val known = existing.mapTo(HashSet()) { it.videoId }
        return coroutineScope {
            sources().map { s -> async { search(s, artist) } }.awaitAll().flatten()
        }
            .filter { it.videoId !in known && it.videoId != seed.videoId }
            .distinctBy { it.videoId }
            .shuffled()
            .take(limit)
    }

    private suspend fun row(key: String, sources: List<MusicSource>, query: String, shuffle: Boolean = false): Row? {
        val found = coroutineScope { sources.map { s -> async { search(s, query) } }.awaitAll() }
        val songs = interleave(found).let { if (shuffle) it.shuffled() else it }.take(ROW_SIZE)
        return if (songs.isEmpty()) null else Row(key, query, songs)
    }

    /** Takes one song from each source in turn, in registry order, showing each recording once. */
    internal fun interleave(perSource: List<List<Song>>): List<Song> {
        val seen = Recordings.Seen()
        return (0 until (perSource.maxOfOrNull { it.size } ?: 0))
            .flatMap { i -> perSource.mapNotNull { it.getOrNull(i) } }
            .filter { seen.add(Recordings.Ref(it.videoId, it.title, it.artist, TrackMatcher.secondsOf(it.durationText))) }
    }

    private suspend fun search(source: MusicSource, query: String): List<Song> =
        withTimeoutOrNull(SEARCH_TIMEOUT_MS) { runCatching { source.search(query, ROW_SIZE * 2) }.getOrNull() }
            .orEmpty()
            .filterNot { it.isVideo || AiMusic.hides(it) }
            .distinctBy { it.videoId }
}
