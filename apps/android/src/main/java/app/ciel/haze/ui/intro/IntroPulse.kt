package app.ciel.haze.ui.intro

import kotlin.math.PI
import kotlin.math.sin

internal object IntroPulse {
    val beatsMs = listOf(600f, 850f, 1100f)
    private const val DURATION_MS = 220f

    fun valueAt(elapsedMs: Float): Float =
        if (elapsedMs in 0f..DURATION_MS) sin(PI.toFloat() * elapsedMs / DURATION_MS) else 0f

    fun crossedPeak(beforeMs: Float, afterMs: Float): Boolean = beatsMs.any { beat ->
        val peak = beat + DURATION_MS / 2f
        beforeMs < peak && afterMs >= peak
    }
}
