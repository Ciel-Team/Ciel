package app.ciel.haze.data.settings

enum class AudioQuality(
    val maxKbps: Int,
    val label: String,
    val detail: String,
    val hourly: String,
) {
    LOW(64, "Low", "~64 kbps · smallest download", "29 MB/hr"),
    MEDIUM(Int.MAX_VALUE, "Medium", "Best available · ~171 kbps Opus", "77 MB/hr"),
    HIGH(Int.MAX_VALUE, "High", "JioSaavn up to 320kbps, YouTube fallback", "144 MB/hr"),
    LOSSLESS(Int.MAX_VALUE, "Lossless", "Your addons + JioSaavn, bit-exact where available", "300+ MB/hr"),
    ;
}

enum class PlayerTheme {
    DEFAULT,

    LEGACY,

    SIMPLE,
}

enum class LastPlayerScreen {
    MAIN,
    LYRICS,
    QUEUE,
}

/** How the accent fills a control: one ink colour, a moving gradient or a drifting mesh. */
enum class AccentStyle { SINGLE, GRADIENT, MESH, MULTI }

/** The live backgrounds behind onboarding and the Replay cards, newest first. */
enum class LiveMotion { RIBBON_GLOW, COBALT_LOUVRE, SINE_GLOW, INK_VIDEO, SCANLINE_RIBBONS }
