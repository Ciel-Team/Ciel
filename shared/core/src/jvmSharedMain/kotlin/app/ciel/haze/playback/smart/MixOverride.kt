package app.ciel.haze.playback.smart

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max
import kotlin.math.roundToInt

/** The listener's own changes to the next Automix transition, made live in the mix view. */
data class MixOverride(
    val outShiftBars: Int = 0,
    val cueShiftBars: Int = 0,
    val lengthBars: Int? = null,
    val style: TransitionStyle? = null,
)

object MixOverrides {
    val current = MutableStateFlow<MixOverride?>(null)

    @Volatile private var pair: Pair<String, String>? = null

    /** The override for this pair of songs; a different pair drops the old one. */
    fun forPair(outgoing: String, incoming: String): MixOverride? {
        val next = outgoing to incoming
        if (pair != next) {
            pair = next
            current.value = null
        }
        return current.value
    }

    fun edit(change: (MixOverride) -> MixOverride) = current.update { change(it ?: MixOverride()) }

    fun reset() {
        current.value = null
    }
}

/** Applies [override] on top of the planner's choice, kept inside both songs. */
fun TransitionPlan.withOverride(
    override: MixOverride?,
    currentTime: Double,
    length: Double,
    nextLength: Double,
): TransitionPlan {
    if (override == null || override == MixOverride() || blocked || fadeSeconds <= 0.0) return this
    // shortcut: without a beat grid a "bar" is a flat 2 s, fine until untimed songs need finer steps.
    val bar = if (beatSeconds > 0) 4 * beatSeconds else FALLBACK_BAR_SECONDS
    val fade = (override.lengthBars?.let { it * bar } ?: fadeSeconds).coerceIn(MIN_FADE_SECONDS, MAX_FADE_SECONDS)
    val start = (transitionStart + override.outShiftBars * bar)
        .coerceIn(0.0, (length - fade).coerceAtLeast(0.0))
    val cue = if (override.cueShiftBars == 0) {
        incomingCueTime
    } else {
        val latest = if (nextLength > 0) (nextLength - fade - CUE_CLEARANCE_SECONDS).coerceAtLeast(0.0) else Double.MAX_VALUE
        (incomingCueTime + override.cueShiftBars * bar).coerceIn(0.0, latest)
    }
    val style = override.style ?: transitionStyle
    return copy(
        shouldStart = currentTime >= start,
        transitionStart = start,
        transitionEnd = start + fade,
        fadeSeconds = fade,
        incomingCueTime = cue,
        incomingHandoffTime = max(cue, incomingHandoffTime + (cue - incomingCueTime)),
        handoffDuration = if (override.lengthBars != null) fade else handoffDuration,
        transitionBeats = if (beatSeconds > 0) (fade / beatSeconds).roundToInt() else transitionBeats,
        transitionStyle = style,
        filterSweep = if (style == TransitionStyle.DJ_FILTER && filterSweep <= 0.0) FILTER_SWEEP else filterSweep,
        reason = "$reason+custom",
    )
}

private const val FALLBACK_BAR_SECONDS = 2.0
private const val MIN_FADE_SECONDS = 1.0
private const val MAX_FADE_SECONDS = 40.0
private const val CUE_CLEARANCE_SECONDS = 10.0
