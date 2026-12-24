package app.ciel.haze.data

import app.ciel.haze.data.model.SearchFilter
import app.ciel.haze.data.model.SearchResult
import app.ciel.haze.data.model.Song
import java.time.LocalDate

/** Home's snow and the logo's music, until the season ends. */
object Christmas {
    private val LAST_DAY: LocalDate = LocalDate.of(2027, 1, 5)

    fun isOn(today: LocalDate = LocalDate.now()): Boolean = !today.isAfter(LAST_DAY)

    /** A shuffled mix from YouTube Music's Christmas playlists. */
    suspend fun mix(): Result<List<Song>> =
        YtMusicRepository.search("Christmas hits", SearchFilter.PLAYLISTS).mapCatching { rows ->
            val found = rows.filterIsInstance<SearchResult.Browse>().map { it.item.browseId }
            TopPicks.songsOf(found.take(6).shuffled().take(3))
                .also { check(it.isNotEmpty()) { "no Christmas songs" } }
        }
}
