package app.ciel.haze.data.intelligence

import java.util.Locale

/**
 * Names and sentences for a playlist or a Studio prompt, read from what is typed, the songs
 * in it and their genres. Word lists only, so it answers as you type. Matches the desktop app.
 */
object Suggest {

    /** A song as this reads it: its title and its artists. */
    data class Heard(val title: String, val artist: String)

    /** Fewer letters than this finish too many everyday words into moods. */
    private const val SHORTEST = 3

    /** Up to three names; the ones that carry on from [typed] when any do. */
    fun names(typed: String, songs: List<Heard> = emptyList(), genres: List<String> = emptyList()): List<String> {
        val finished = finished(typed)
        val (mood, genre) = flavour(finished ?: typed, songs, genres)
        val all = buildList {
            if (mood != null && genre != null) add("$mood $genre")
            if (mood != null) {
                if (' ' in mood) add(mood)
                add("$mood mix")
                add("$mood hours")
            }
            if (genre != null) {
                add("$genre essentials")
                add("$genre mix")
            }
            artists(songs).firstOrNull()?.let { add("$it and more") }
        }
        val start = typed.trim()
        fun carriesOn(name: String) = name.startsWith(start, ignoreCase = true)
        val done = listOfNotNull(finished?.trim()?.capital())
        val picked = if (done.isEmpty() && all.none(::carriesOn)) all else done + all.filter(::carriesOn)
        return tidy(picked, typed)
    }

    /** Up to three ways to carry on the sentence, each starting with what is typed. */
    fun sentences(typed: String, songs: List<Heard> = emptyList(), genres: List<String> = emptyList()): List<String> {
        val finished = finished(typed)
        val base = (finished ?: typed).trim()
        val (mood, genre) = flavour(base, songs, genres)
        val who = listed(artists(songs))
        val time = mood?.let(::occasion)
        if (base.isEmpty()) {
            val kind = when {
                mood != null && genre != null -> "$mood $genre"
                mood != null -> "$mood songs"
                else -> genre ?: "Songs"
            }
            return tidy(listOfNotNull(who?.let { "$kind with $it." }, time?.let { "$kind for $it." }), typed)
        }
        val lower = base.lowercase(Locale.ROOT)
        val out = when (lower.split(' ').last()) {
            "with", "by", "from", "like" -> listOfNotNull(who?.let { "$base $it." })
            "for" -> listOf("$base ${time ?: "any time"}.")
            else -> buildList {
                finished?.let { add(it.trim()) }
                val stem = base.trimEnd('.', ',')
                val named = artists(songs).firstOrNull()?.let { lower.contains(it.lowercase(Locale.ROOT)) } == true
                if (who != null && !named) add("$stem with $who.")
                // "Rainy night for rainy days" says it twice, so not after a mood.
                val said = " for " in lower || Lexicon.MOODS.keys.any { lower.endsWith(it) }
                if (time != null && !said) add("$stem for $time.")
            }
        }
        return tidy(out, typed)
    }

    /** [typed] with its last words finished into a mood or genre, when they begin one. */
    internal fun finished(typed: String): String? {
        // ASCII only, so every index stays where it was.
        val lower = String(CharArray(typed.length) { i -> typed[i].let { if (it in 'A'..'Z') it.lowercaseChar() else it } })
        val starts = lower.indices.filter { lower[it] != ' ' && (it == 0 || lower[it - 1] == ' ') }.takeLast(3)
        val words = Lexicon.MOODS.keys + Lexicon.GENRES
        // Longest tail first, so "late ni" is read before "ni".
        for (at in starts) {
            val tail = lower.substring(at)
            if (tail.endsWith(' ') || tail.length < SHORTEST) continue
            if (words.any { it == tail }) return null
            words.firstOrNull { it.startsWith(tail) }?.let { return typed + it.substring(tail.length) }
        }
        return null
    }

    /** Each artist once, the one with the most songs first. */
    fun artists(songs: List<Heard>): List<String> = ranked(
        songs.map { it.artist.substringBefore(',').trim() }
            .filter { it.isNotEmpty() && !it.equals("unknown artist", ignoreCase = true) },
    ).map { it.first }

    /** Counted, most frequent first, ties in the order met. */
    fun ranked(words: List<String>): List<Pair<String, Int>> =
        words.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

    /** The mood and genre: what is typed first, else what the songs show. */
    private fun flavour(text: String, songs: List<Heard>, genres: List<String>): Pair<String?, String?> {
        // One title saying "hard" doesn't make the list hard.
        val mood = Lexicon.moodsIn(text).firstOrNull()
            ?: ranked(songs.flatMap { Lexicon.moodsIn(it.title) }).firstOrNull { it.second > 1 }?.first
        val genre = Lexicon.genresIn(text).firstOrNull()?.let(::spelled) ?: genres.firstOrNull()
        return mood?.let { spelled(if (it == "rain") "rainy" else it) } to genre
    }

    private fun listed(artists: List<String>): String? = when (artists.size) {
        0 -> null
        1 -> artists[0]
        2 -> "${artists[0]} and ${artists[1]}"
        else -> "${artists[0]}, ${artists[1]} and more"
    }

    /** When a mood's music is for. */
    private fun occasion(mood: String): String {
        val lower = mood.lowercase(Locale.ROOT)
        fun has(vararg words: String) = words.any { it in lower }
        return when {
            has("late") -> "late nights"
            has("road trip") -> "the road"
            has("driv") -> "the drive"
            has("rain") -> "rainy days"
            has("night") -> "the night"
            has("morning", "sunrise") -> "slow mornings"
            has("sunset") -> "the sunset"
            has("summer") -> "summer days"
            has("winter") -> "winter evenings"
            has("autumn") -> "autumn walks"
            has("study", "focus") -> "getting work done"
            has("sleep") -> "falling asleep"
            has("workout", "gym", "running") -> "the workout"
            has("party", "club", "danc") -> "the party"
            has("ride", "riding", "biking", "cycling") -> "the ride"
            else -> {
                val energy = Lexicon.energyOf(lower)
                when {
                    energy != null && energy < 0.4f -> "winding down"
                    energy != null && energy >= 0.7f -> "turning it up"
                    else -> "any time"
                }
            }
        }
    }

    /** A word from the lists as a sentence writes it. */
    private fun spelled(word: String): String = when (word) {
        "edm", "idm" -> word.uppercase(Locale.ROOT)
        "dnb" -> "DnB"
        else -> word.replace("r&b", "R&B").replace("rnb", "R&B").replace("uk ", "UK ")
    }.capital()

    private fun String.capital() = replaceFirstChar { it.uppercase(Locale.ROOT) }

    /** No repeats, nothing that only says what is already typed, and no more than three. */
    private fun tidy(all: List<String>, typed: String): List<String> = all
        .filterNot { it.equals(typed.trim(), ignoreCase = true) }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .take(3)
}
