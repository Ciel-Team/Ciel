package app.ciel.haze.data.lyrics

/**
 * Line-timed lyrics get paced word timings so the player lights them word by word.
 * Lists with real word timing, or no timing at all, come back unchanged.
 */
fun List<LyricLine>.withEstimatedWords(): List<LyricLine> {
    if (none { it.timeMs > 0L } || any { it.isWordSynced }) return this
    return mapIndexed { index, line ->
        if (line.isGap) return@mapIndexed line
        val next = subList(index + 1, size).firstOrNull { it.timeMs > line.timeMs }?.timeMs
        line.withPacedWords(next)
    }
}

private fun LyricLine.withPacedWords(nextMs: Long?): LyricLine {
    val tokens = WORD.findAll(text).map { it.value }.toList()
    if (tokens.isEmpty()) return this
    // Weight by letters, with a floor so short words still take a beat.
    val weights = tokens.map { token -> token.count { it.isLetterOrDigit() } + WEIGHT_FLOOR }
    val natural = weights.sum() * MS_PER_WEIGHT
    // Finish a little before the next line: singers breathe between lines.
    val room = nextMs?.let { (it - timeMs) * 9 / 10 } ?: natural
    val span = minOf(natural, room).coerceAtLeast(tokens.size.toLong())
    var at = timeMs
    var spent = 0L
    val total = weights.sum()
    val words = tokens.mapIndexed { i, token ->
        spent += weights[i]
        val end = timeMs + span * spent / total
        LyricWord(at, end, token).also { at = end }
    }
    return copy(words = words)
}

private val WORD = Regex("""\S+""")
private const val WEIGHT_FLOOR = 2
private const val MS_PER_WEIGHT = 70L
