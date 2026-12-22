package app.ciel.haze.data.sources

import app.ciel.haze.data.innertube.InnertubeParser
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.ShelfItem
import kotlin.math.abs

/**
 * Tells when two providers list the same recording, so a feed shows it once.
 *
 * Conservative: the same id is always the same recording; otherwise the title must reduce to the same words, the
 * same version markers (live, remix, acoustic, a remaster…) and the same extra words, the artists must overlap, and
 * known lengths must agree. Anything less certain stays separate, so covers and other versions are never merged.
 */
object Recordings {
    data class Ref(val id: String?, val title: String, val artist: String, val durationSec: Int? = null)

    /** Remembers what a feed has shown so far; not thread-safe, one per merge. */
    class Seen {
        private val ids = HashSet<String>()
        private val byTitle = HashMap<String, MutableList<Ref>>()

        /** True, and remembered, when [ref] is not a recording already shown. */
        fun add(ref: Ref): Boolean {
            if (ref.id != null && !ids.add(ref.id)) return false
            val key = titleKey(ref.title, ref.artist) ?: return true
            val same = byTitle[key]
            if (same != null && same.any { sameRecording(it, ref) }) return false
            byTitle.getOrPut(key) { ArrayList(1) } += ref
            return true
        }
    }

    internal fun titleKey(title: String, artist: String): String? {
        val parts = TrackMatcher.parseTitle(title, artist)
        if (parts.core.isBlank()) return null
        // context (feat. credits, "official video", "from <film>") is ignored: artist and length already guard the match
        return parts.core + "|" + parts.versions.joinToString(",")
    }

    private fun sameRecording(a: Ref, b: Ref): Boolean {
        if (a.artist.isBlank() || b.artist.isBlank() || !TrackMatcher.sharesArtist(a.artist, b.artist)) return false
        val x = a.durationSec
        val y = b.durationSec
        return x == null || y == null || abs(x - y) <= LENGTH_SLACK_SEC
    }

    private const val LENGTH_SLACK_SEC = 3
}

/** Mixes other sources' shelves into YouTube Music's Home, each recording once, YouTube's copy first. */
object UnifiedFeed {
    /** One source shelf after every [every] YouTube shelves; any left over follow at the end. */
    fun merge(youtube: List<HomeShelf>, extras: List<HomeShelf>, every: Int = 2, minItems: Int = 4): List<HomeShelf> {
        if (extras.isEmpty()) return youtube
        val seen = Recordings.Seen()
        youtube.forEach { shelf -> shelf.items.forEach { item -> item.recording()?.let(seen::add) } }
        val kept = extras.mapNotNull { shelf ->
            shelf.items.filter { item -> item.recording()?.let(seen::add) ?: true }
                .takeIf { it.size >= minItems }
                ?.let { shelf.copy(items = it) }
        }
        if (kept.isEmpty()) return youtube
        var next = 0
        return buildList(youtube.size + kept.size) {
            youtube.forEachIndexed { index, shelf ->
                add(shelf)
                if ((index + 1) % every == 0 && next < kept.size) add(kept[next++])
            }
            addAll(kept.subList(next, kept.size))
        }
    }

    // Songs only: albums, playlists and artists are already kept apart by the shelf-level repeat check.
    private fun ShelfItem.recording(): Recordings.Ref? =
        videoId?.let { Recordings.Ref(it, title, InnertubeParser.artistFromSubtitle(subtitle)) }
}
