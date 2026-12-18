package app.ciel.haze.ui.intro

import app.ciel.haze.ui.haptics.SplashPulseEnvelope

internal object IntroPulse {
    val beatsMs = listOf(600f, 850f, 1100f)
    fun valueAt(elapsedMs: Float): Float = SplashPulseEnvelope.valueAt(elapsedMs)

    /** Return the elapsed time of a pulse that became visible on this frame. */
    fun startedBetween(beforeMs: Float, afterMs: Float): Float? = beatsMs
        .firstOrNull { beforeMs < it && afterMs >= it && afterMs < it + SplashPulseEnvelope.DURATION_MS }
        ?.let { afterMs - it }
}
