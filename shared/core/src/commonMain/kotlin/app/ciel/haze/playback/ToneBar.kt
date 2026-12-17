package app.ciel.haze.playback

import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.PI

enum class ToneHandle { LOW, MID, HIGH }

/** The two tone parameters control the opposing shelves and the midrange bell. */
object ToneBar {
    fun handleAt(fraction: Float): ToneHandle = when {
        fraction < 0.25f -> ToneHandle.LOW
        fraction > 0.75f -> ToneHandle.HIGH
        else -> ToneHandle.MID
    }

    fun move(handle: ToneHandle, gain: Int, x: Int, y: Int): Pair<Int, Int> {
        val steps = EqLayout.TONE_STEPS
        val value = gain.coerceIn(-steps, steps)
        return when (handle) {
            ToneHandle.LOW -> -value to y
            ToneHandle.MID -> x to value
            ToneHandle.HIGH -> value to y
        }
    }

    /** A visual interpolation through the three tone controls, in the range -1 to 1. */
    fun shape(fraction: Float, x: Int, y: Int): Float {
        val t = fraction.coerceIn(0f, 1f)
        val steps = EqLayout.TONE_STEPS.toFloat()
        val tilt = x.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS) / steps
        val mid = y.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS) / steps
        return (tilt * (2f * t - 1f) + mid * sin(PI.toFloat() * t)).coerceIn(-1f, 1f)
    }

    fun gainAt(verticalFraction: Float): Int =
        ((1f - 2f * verticalFraction.coerceIn(0f, 1f)) * EqLayout.TONE_STEPS).roundToInt()
}
