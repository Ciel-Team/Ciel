package app.ciel.haze.ui.haptics

import androidx.compose.runtime.Composable
import kotlin.math.PI
import kotlin.math.sin

/** Shared by the splash drawing and its vibration envelope. */
object SplashPulseEnvelope {
    const val DURATION_MS = 220
    const val PEAK_MS = DURATION_MS / 2

    fun valueAt(elapsedMs: Float): Float = if (elapsedMs in 0f..DURATION_MS.toFloat()) {
        sin(PI.toFloat() * elapsedMs / DURATION_MS).coerceAtLeast(0f)
    } else 0f
}

enum class Haptic {
    Tick,

    Tap,

    Select,

    ToggleOn,

    ToggleOff,

    SkipNext,

    SkipPrevious,

    Resume,

    Pause,

    Expand,

    Slam,

    TrackChange,

    Spin,
}

object HapticsSettings {
    @Volatile var enabled: Boolean = true

    @Volatile var strength: Float = DEFAULT_STRENGTH

    @Volatile var splash: Boolean = true

    /** The launch pulses, 0.1 to 1: 1 is the strongest the motor gives. */
    @Volatile var splashStrength: Float = 1f

    const val MIN_STRENGTH = 0.5f
    const val MAX_STRENGTH = 2f
    const val DEFAULT_STRENGTH = 1.5f
}

expect class Haptics {
    fun play(haptic: Haptic)

    /** Start the remaining part of a splash pulse at the displayed elapsed time. */
    fun playSplashPulse(elapsedMs: Float)

    fun playPlayback(haptic: Haptic)
}

@Composable
expect fun rememberHaptics(): Haptics
