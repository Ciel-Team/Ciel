package app.ciel.haze.data

import app.ciel.haze.data.innertube.InnertubeParser
import app.ciel.haze.data.model.BrowseItem
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.normalizedArtistName

/**
 * Cleans recommendation feeds (home shelves, quick picks, radio): fan uploads (UGC) are dropped and each song
 * appears once, however many uploads carry it. Search and the user's own library are left alone.
 */
object FeedQuality {

    /** "Artist|title" with upload noise removed: "Song (Official Video)" and "Song [Lyrics]" share a key. */
    fun songKey(artist: String, title: String): String {
        val lead = artist.split(ARTIST_SPLIT, limit = 2).first()
        val cleanTitle = title.lowercase()
            .replace(UPLOAD_NOISE, " ")
            .replace(NOT_WORD, " ")
            .trim()
            .replace(SPACES, " ")
        return normalizedArtistName(lead).replace(NOT_WORD, " ").trim().replace(SPACES, " ") + "|" + cleanTitle
    }

    fun songs(songs: List<Song>, keepVideoId: String? = null): List<Song> {
        val seen = HashSet<String>()
        return songs.filter { song ->
            val fresh = seen.add(songKey(song.artist, song.title))
            // The song the user chose stays even if it is a fan upload; it also claims its key.
            song.videoId == keepVideoId || (fresh && !song.isUgc)
        }
    }

    /** Shelves keep their order; a song already shown higher up is not shown again, and emptied shelves go. */
    fun shelves(shelves: List<HomeShelf>): List<HomeShelf> {
        val seen = HashSet<String>()
        return shelves.mapNotNull { shelf ->
            val items = shelf.items.filter { item ->
                item.videoId == null || item.browseId != null ||
                    (!item.isUgc && seen.add(songKey(InnertubeParser.artistFromSubtitle(item.subtitle), item.title)))
            }
            if (items.isEmpty() && shelf.items.isNotEmpty()) null else shelf.copy(items = items)
        }
    }

    /**
     * Artist search results (requested in English) that are real artists, one per name in YouTube's order. Official
     * artist pages show a monthly audience; fan channels named after a star show a handful of subscribers.
     */
    fun establishedArtists(artists: List<BrowseItem>): List<BrowseItem> =
        artists.filter { isEstablished(it.subtitle) }.distinctBy { normalizedArtistName(it.title) }

    internal fun isEstablished(subtitle: String): Boolean {
        if (subtitle.contains("monthly audience", ignoreCase = true)) return true
        val match = SUBSCRIBERS.find(subtitle) ?: return false
        val scale = when (match.groupValues[2].uppercase()) {
            "K" -> 1e3
            "M" -> 1e6
            "B" -> 1e9
            else -> 1.0
        }
        return match.groupValues[1].toDouble() * scale >= MIN_SUBSCRIBERS
    }

    private val SUBSCRIBERS = Regex("""([\d.]+)\s*([KMB])?\s+subscribers?""", RegexOption.IGNORE_CASE)
    private const val MIN_SUBSCRIBERS = 100_000

    private val ARTIST_SPLIT = Regex("""\s*(?:,|&|\bx\b|\bfeat\.?|\bft\.?|\bwith\b)\s*""", RegexOption.IGNORE_CASE)

    // Bracketed or dashed tags that mark an upload, not a different recording.
    private val UPLOAD_NOISE = Regex(
        """[(\[][^)\]]*\b(?:official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|4k|hq|explicit|clean)\b[^)\]]*[)\]]""" +
            """|\s-\s*(?:official\b.*|lyrics?\b.*|audio\b.*)$""",
        RegexOption.IGNORE_CASE,
    )

    private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val SPACES = Regex("""\s+""")
}
