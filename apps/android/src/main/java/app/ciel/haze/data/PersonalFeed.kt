package app.ciel.haze.data

import app.ciel.haze.data.ai.AiMusic
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.ShelfLayout
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.normalizedArtistName
import app.ciel.haze.data.stats.ListeningStats
import app.ciel.haze.data.stats.RadioStore
import app.ciel.haze.data.stats.RankedSong
import app.ciel.haze.data.stats.ReplayPeriod
import app.ciel.haze.data.stats.TasteProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Home shelves built from the user's own listening instead of YouTube's generic feed. Seeds are the last few songs
 * played, this week's favourites and the all-time top; their saved radios ([RadioStore]) vote for what comes next.
 * People with no history yet start from the artists picked in onboarding.
 */
object PersonalFeed {

    class Titles(
        val quickPicks: String,
        val becauseYouPlayed: (String) -> String,
        val mix: String,
        val discover: String,
        val forgotten: String,
        // Radio shelves take turns between the song title above and these, so they don't all read "More like".
        val similarTo: (String) -> String = becauseYouPlayed,
        val artistRadio: (String) -> String = becauseYouPlayed,
        val artistAndSimilar: (String) -> String = becauseYouPlayed,
    )

    /** [explore] holds the radios of the seeds [home] leaves out, so Explore adds songs instead of repeating Home. */
    class Feed(val home: List<HomeShelf>, val explore: List<HomeShelf>)

    suspend fun build(titles: Titles): Feed = coroutineScope {
        suspend fun songsOf(period: ReplayPeriod) = runCatching { ListeningStats.summary(period) }.getOrNull()?.songs.orEmpty()
            .filter { AiMusic.isYouTubeId(it.song.videoId) && !it.song.isPodcast }
        val allTime = songsOf(ReplayPeriod.ALL_TIME)
        val week = songsOf(ReplayPeriod.THIS_WEEK)
        val month = runCatching { ListeningStats.summary(ReplayPeriod.THIS_MONTH) }.getOrNull()
        val now = System.currentTimeMillis()
        val lastPlayed = allTime.associate { it.song.videoId to it.last }

        val played = (
            week.take(WEEK_SEEDS) +
                allTime.sortedByDescending { it.last }.take(RECENT_SEEDS) +
                allTime.take(ALL_TIME_SEEDS)
            )
            .map { it.song }
            .filterNot { TasteProfile.dislikes(it.videoId) }
            .distinctBy { it.videoId }
        // A signed-in account's YouTube Music history always seeds too, its share shrinking as Ciel's own grows;
        // the onboarding picks only stand in until Ciel has a few plays.
        val account = accountSeeds(accountShare(allTime.size))
        // The onboarding picks always seed: all of them at first, a few once Ciel has plays of its own.
        val picks = starterSeeds(if (played.size < FEW_PLAYED) Int.MAX_VALUE else PICKS_WITH_HISTORY)
        val seeds = (played + account + picks).distinctBy { it.videoId }
        val topArtists = month?.artists.orEmpty().take(TOP_ARTISTS).map { artistKey(it.title) }.toSet() +
            TasteProfile.seedArtists.value.map { artistKey(it.name) } + account.map { artistKey(it.artist) }

        // Saved radios cost nothing; a few missing ones are fetched now and the rest saved in the background.
        // With no history at all the picks are all there is, so every one is fetched now.
        val liveFetches = if (played.isEmpty()) seeds.size else LIVE_FETCHES
        val missing = seeds.filter { RadioStore.radio(it.videoId) == null }
        missing.drop(liveFetches).forEach { RadioStore.remember(it.videoId) }
        val fetchNow = missing.take(liveFetches).mapTo(HashSet()) { it.videoId }
        val radios = seeds.map { seed ->
            async {
                val radio = RadioStore.radio(seed.videoId)
                    ?: if (seed.videoId in fetchNow) RadioStore.radioOrFetch(seed.videoId) else emptyList()
                seed to radio
            }
        }.awaitAll().filter { it.second.isNotEmpty() }

        val seedIds = seeds.mapTo(HashSet()) { it.videoId }
        val heard = (allTime.map { it.song } + account).mapTo(HashSet()) { FeedQuality.songKey(it.artist, it.title) }
        fun usable(song: Song) = song.videoId !in seedIds && !song.isPodcast && !song.isUgc &&
            !TasteProfile.dislikes(song.videoId)

        val ranked = rankByVotes(radios.map { it.second }) { !usable(it) }
        val used = HashSet<String>()
        fun take(from: List<Song>, limit: Int) = FeedQuality.songs(from.filter { it.videoId !in used })
            .take(limit).onEach { used += it.videoId }

        val byArtist = listOf(titles.similarTo, titles.artistRadio, titles.artistAndSimilar)
        val namedArtists = HashSet<String>()
        var radioShelves = 0
        fun radioTitle(seed: Song): String {
            val artist = ListeningStats.primaryArtist(seed.artist) ?: seed.artist
            val turn = radioShelves++ % (byArtist.size + 1)
            // An artist is named once; a second shelf from them is titled by its song.
            return if (turn == 0 || artist.isBlank() || !namedArtists.add(artistKey(artist))) {
                titles.becauseYouPlayed(shortTitle(seed.title))
            } else {
                byArtist[turn - 1](artist)
            }
        }

        val quickPicks = take(ranked.filter { now - (lastPlayed[it.videoId] ?: 0L) > DAY_MS }, QUICK_PICKS)
            .takeIf { it.size >= MIN_SHELF }?.let { shelf(titles.quickPicks, it, ShelfLayout.LIST) }
        val because = radios.take(BECAUSE_SHELVES).mapNotNull { (seed, radio) ->
            take(radio.filter(::usable), SHELF_SIZE).takeIf { it.size >= MIN_SHELF }
                ?.let { shelf(radioTitle(seed), it) }
        }
        val familiar = ranked.filter { artistKey(it.artist) in topArtists }
        val mix = take(familiar + ranked, SHELF_SIZE).takeIf { it.size >= MIN_SHELF }?.let { shelf(titles.mix, it) }
        val discover = take(
            ranked.filter { artistKey(it.artist) !in topArtists && FeedQuality.songKey(it.artist, it.title) !in heard },
            DISCOVER_SIZE,
        ).takeIf { it.size >= MIN_SHELF }?.let { shelf(titles.discover, it) }
        val forgotten = forgottenFavorites(allTime, now).filterNot { TasteProfile.dislikes(it.videoId) }
            .take(SHELF_SIZE).takeIf { it.size >= MIN_SHELF }?.let { shelf(titles.forgotten, it) }

        // Explore's radios only avoid repeating each other: with few seeds, Home's shelves would use up every song.
        val exploreUsed = HashSet<String>()
        val explore = radios.drop(BECAUSE_SHELVES).take(EXPLORE_SHELVES).mapNotNull { (seed, radio) ->
            FeedQuality.songs(radio.filter { usable(it) && it.videoId !in exploreUsed }).take(SHELF_SIZE)
                .takeIf { it.size >= MIN_SHELF }
                ?.onEach { exploreUsed += it.videoId }
                ?.let { shelf(radioTitle(seed), it) }
        }

        Feed(listOfNotNull(quickPicks) + because + listOfNotNull(mix, discover, forgotten), explore)
    }

    /** Just the Quick picks songs, for Android Auto's browse tree. */
    suspend fun quickPicks(): List<Song> =
        build(Titles(quickPicks = "", becauseYouPlayed = { "" }, mix = "", discover = "", forgotten = ""))
            .home.firstOrNull { it.layout == ShelfLayout.LIST }?.items.orEmpty()
            .mapNotNull { item -> item.videoId?.let { Song(it, item.title, item.subtitle, item.thumbnailUrl, isVideo = item.isVideo) } }

    /** Songs ranked by how many radios carry them, then by their best position in any of them. */
    internal fun rankByVotes(radios: List<List<Song>>, skip: (Song) -> Boolean): List<Song> {
        val votes = HashMap<String, Int>()
        val best = HashMap<String, Int>()
        val byId = LinkedHashMap<String, Song>()
        radios.forEach { radio ->
            radio.filterNot(skip).distinctBy { it.videoId }.forEachIndexed { i, song ->
                byId.putIfAbsent(song.videoId, song)
                votes.merge(song.videoId, 1, Int::plus)
                best.merge(song.videoId, i, ::minOf)
            }
        }
        return byId.values.sortedWith(
            compareByDescending<Song> { votes[it.videoId] ?: 0 }.thenBy { best[it.videoId] ?: Int.MAX_VALUE },
        )
    }

    /** Well-played songs, most played first, not heard for a month. */
    internal fun forgottenFavorites(songs: List<RankedSong>, now: Long): List<Song> =
        songs.filter { it.plays >= FORGOTTEN_MIN_PLAYS && it.last in 1 until now - FORGOTTEN_AFTER_MS }.map { it.song }

    // Recent account plays, one per artist so a single binge doesn't fill every shelf.
    private suspend fun accountSeeds(limit: Int): List<Song> = YtMusicRepository.accountHistory()
        .filter { AiMusic.isYouTubeId(it.videoId) && !it.isPodcast && !it.isUgc && !TasteProfile.dislikes(it.videoId) }
        .distinctBy { artistKey(it.artist) }
        .take(limit)

    /** Account seeds for a listener with [cielSongs] distinct songs played in Ciel: 8 at first, one fewer per 10, at least 3. */
    internal fun accountShare(cielSongs: Int): Int =
        (ACCOUNT_SEEDS - cielSongs / CIEL_SONGS_PER_ACCOUNT_SEED).coerceAtLeast(MIN_ACCOUNT_SEEDS)

    // Cold start: each picked artist's best-known song stands in for a played one.
    private suspend fun starterSeeds(limit: Int): List<Song> = coroutineScope {
        TasteProfile.seedArtists.value.mapNotNull { it.browseId }.take(limit).map { id ->
            async {
                YtMusicRepository.artistPage(id).getOrNull()?.songs
                    ?.firstOrNull { !it.isUgc && AiMusic.isYouTubeId(it.videoId) }
            }
        }.awaitAll().filterNotNull()
    }

    /** "Song (feat. X) [Remastered]" and "Song - From Film" become "Song", so the shelf title stays short. */
    internal fun shortTitle(title: String): String =
        title.split(" (", " [", " - ").first().trim().ifEmpty { title }

    private fun artistKey(credit: String): String =
        normalizedArtistName(ListeningStats.primaryArtist(credit) ?: credit)

    private fun shelf(title: String, songs: List<Song>, layout: ShelfLayout = ShelfLayout.CARDS) = HomeShelf(
        title = title,
        items = songs.map { ShelfItem(it.title, it.artist, it.thumbnailUrl, it.videoId, null, isVideo = it.isVideo) },
        layout = layout,
    )

    private const val WEEK_SEEDS = 5
    private const val RECENT_SEEDS = 5
    private const val ALL_TIME_SEEDS = 10
    private const val LIVE_FETCHES = 5
    private const val FEW_PLAYED = 5
    private const val PICKS_WITH_HISTORY = 4
    private const val ACCOUNT_SEEDS = 8
    private const val MIN_ACCOUNT_SEEDS = 3
    private const val CIEL_SONGS_PER_ACCOUNT_SEED = 10
    private const val EXPLORE_SHELVES = 8
    private const val TOP_ARTISTS = 10
    private const val BECAUSE_SHELVES = 2
    private const val QUICK_PICKS = 20
    private const val SHELF_SIZE = 15
    private const val DISCOVER_SIZE = 10
    private const val MIN_SHELF = 5
    private const val FORGOTTEN_MIN_PLAYS = 3
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val FORGOTTEN_AFTER_MS = 30 * DAY_MS
}
