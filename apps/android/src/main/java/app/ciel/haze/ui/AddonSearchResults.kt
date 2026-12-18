package app.ciel.haze.ui

internal fun <T> interleaveAddonResults(sources: List<List<T>>): List<T> = buildList {
    val longest = sources.maxOfOrNull { it.size } ?: 0
    for (index in 0 until longest) sources.forEach { rows -> rows.getOrNull(index)?.let(::add) }
}
