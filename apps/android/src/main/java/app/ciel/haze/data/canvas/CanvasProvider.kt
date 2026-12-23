package app.ciel.haze.data.canvas

enum class CanvasProvider(val label: String) {
    COMMUNITY("Ciel Community"),
    APPLE("Apple Music"),
    TIDAL("Tidal"),
    SPOTIFY("Spotify"),
    ;

    companion object {
        /** Ciel Community last: the stores' own moving covers come first. */
        val DEFAULT = listOf(APPLE, TIDAL, SPOTIFY, COMMUNITY)
        private val OLD_DEFAULT = listOf(COMMUNITY, APPLE, TIDAL, SPOTIFY)

        fun parse(stored: String?): List<CanvasProvider> {
            val saved = stored.orEmpty().split(",").mapNotNull { n -> entries.firstOrNull { it.name == n } }.distinct()
            // If the saved value is still the old default, use the new one.
            if (saved == OLD_DEFAULT) return DEFAULT
            return saved + DEFAULT.filter { it !in saved }
        }
    }
}
