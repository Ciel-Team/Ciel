package app.ciel.haze.ui.haptics

import android.content.Context
import android.database.ContentObserver
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.atomic.AtomicBoolean

actual class Haptics internal constructor(context: Context) {
    private val app = context.applicationContext

    actual fun play(haptic: Haptic) {
        if (!HapticsSettings.enabled) return
        if (HapticDevice.of(app)?.play(haptic) == true) PlaybackHapticGate.mark()
    }

    actual fun playSplashPulse(elapsedMs: Float) {
        if (!HapticsSettings.enabled || !HapticsSettings.splash) return
        if (HapticDevice.of(app)?.playSplashPulse(elapsedMs) == true) PlaybackHapticGate.mark()
    }

    actual fun playPlayback(haptic: Haptic) {
        if (!HapticsSettings.enabled) return
        if (PlaybackHapticGate.recent()) return
        if (HapticDevice.of(app)?.play(haptic) == true) PlaybackHapticGate.mark()
    }
}

private object PlaybackHapticGate {
    private const val WINDOW_MS = 600L

    @Volatile private var lastAt = 0L

    fun mark() {
        lastAt = SystemClock.uptimeMillis()
    }

    fun recent(): Boolean = SystemClock.uptimeMillis() - lastAt < WINDOW_MS
}

fun hapticsFor(context: Context): Haptics = Haptics(context)

@Composable
actual fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    return remember(context) { Haptics(context) }
}

private class Beat(val kind: Kind, val scale: Float, val gapMs: Long) {
    enum class Kind(
        val pulseMs: Long,
        val amplitude: Int,
    ) {
        Tick(8, 110),
        LowTick(10, 95),
        Click(14, 210),
    }
}

private fun rhythmOf(haptic: Haptic): List<Beat> = when (haptic) {
    Haptic.Tick -> listOf(Beat(Beat.Kind.Tick, 0.35f, 0))
    Haptic.Tap -> listOf(Beat(Beat.Kind.Click, 0.5f, 0))
    Haptic.Select -> listOf(
        Beat(Beat.Kind.Tick, 0.4f, 0),
        Beat(Beat.Kind.Click, 0.75f, 18),
    )
    Haptic.ToggleOn -> listOf(
        Beat(Beat.Kind.Tick, 0.4f, 0),
        Beat(Beat.Kind.Click, 0.9f, 14),
    )
    Haptic.ToggleOff -> listOf(
        Beat(Beat.Kind.Click, 0.75f, 0),
        Beat(Beat.Kind.Tick, 0.3f, 14),
    )
    Haptic.SkipNext -> listOf(
        Beat(Beat.Kind.Tick, 0.4f, 0),
        Beat(Beat.Kind.Tick, 0.55f, 16),
        Beat(Beat.Kind.Click, 0.7f, 16),
    )
    Haptic.SkipPrevious -> listOf(
        Beat(Beat.Kind.Click, 0.7f, 0),
        Beat(Beat.Kind.Tick, 0.55f, 16),
        Beat(Beat.Kind.Tick, 0.4f, 16),
    )
    Haptic.Resume -> listOf(
        Beat(Beat.Kind.LowTick, 0.5f, 0),
        Beat(Beat.Kind.Click, 0.85f, 22),
    )
    Haptic.Pause -> listOf(
        Beat(Beat.Kind.Click, 0.85f, 0),
        Beat(Beat.Kind.LowTick, 0.4f, 22),
    )
    Haptic.Expand -> listOf(
        Beat(Beat.Kind.Tick, 0.3f, 0),
        Beat(Beat.Kind.Tick, 0.45f, 12),
        Beat(Beat.Kind.Click, 0.6f, 12),
    )
    Haptic.Slam -> listOf(
        Beat(Beat.Kind.Click, 1f, 0),
        Beat(Beat.Kind.LowTick, 0.6f, 24),
    )
    Haptic.TrackChange -> listOf(
        Beat(Beat.Kind.LowTick, 0.45f, 0),
        Beat(Beat.Kind.Click, 0.6f, 45),
    )
    Haptic.Spin -> SPIN_GAPS_MS.mapIndexed { i, gap ->
        Beat(if (i == SPIN_GAPS_MS.lastIndex) Beat.Kind.Click else Beat.Kind.Tick, 0.45f + 0.35f * i / SPIN_GAPS_MS.lastIndex, gap)
    }
}

private val SPIN_GAPS_MS = longArrayOf(0, 70, 56, 46, 38, 32, 28, 26, 28, 34, 44, 60).toList()

private class HapticDevice private constructor(
    private val vibrator: Vibrator,
    private val canCompose: Boolean,
    private val canScaleAmplitude: Boolean,
    private val systemHapticsEnabled: () -> Boolean,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val compiled = HashMap<Haptic, VibrationEffect>()
    private var compiledStrength = Float.NaN

    fun playSplashPulse(elapsedMs: Float): Boolean {
        if (!systemHapticsEnabled() || !elapsedMs.isFinite() || elapsedMs < 0f ||
            elapsedMs >= SplashPulseEnvelope.DURATION_MS) return false
        // One crisp click at the visual peak: a 220 ms envelope per beat blurred the three beats into one buzz.
        if (elapsedMs > SplashPulseEnvelope.PEAK_MS + 40) return false
        val delay = (SplashPulseEnvelope.PEAK_MS - elapsedMs).toInt().coerceAtLeast(0)
        val effect = when {
            canCompose && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                Primitives.splashClick(delay, HapticsSettings.splashStrength)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                // The system's prebaked click is the crisp tap; a raw waveform buzzes on motors without composition.
                val click = VibrationEffect.createPredefined(
                    if (HapticsSettings.splashStrength > 0.5f) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK,
                )
                if (delay == 0) send(click) else mainHandler.postDelayed({ send(click) }, delay.toLong())
                return true
            }
            else -> VibrationEffect.createWaveform(longArrayOf(delay.toLong(), 25L), -1)
        }
        send(effect)
        return true
    }

    fun play(haptic: Haptic): Boolean {
        if (!systemHapticsEnabled()) return false

        val strength = HapticsSettings.strength
        val effect = synchronized(compiled) {
            if (strength != compiledStrength) {
                compiled.clear()
                compiledStrength = strength
            }
            compiled.getOrPut(haptic) {
                compile(rhythmOf(haptic).map { Beat(it.kind, (it.scale * strength).coerceIn(0.05f, 1f), it.gapMs) })
            }
        }
        send(effect)
        return true
    }

    private fun send(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            TouchVibration.send(vibrator, effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, LEGACY_ATTRIBUTES)
        }
    }

    private fun compile(beats: List<Beat>): VibrationEffect = when {
        canCompose && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            Primitives.compose(beats)
        canScaleAmplitude -> waveform(beats, coarse = false)
        else -> waveform(beats.outerTwo(), coarse = true)
    }

    private fun waveform(beats: List<Beat>, coarse: Boolean): VibrationEffect {
        val timings = LongArray(beats.size * 2)
        val amplitudes = IntArray(beats.size * 2)
        beats.forEachIndexed { i, beat ->
            timings[i * 2] = if (coarse) beat.gapMs.coerceAtLeast(if (i == 0) 0 else 20) else beat.gapMs
            timings[i * 2 + 1] = if (coarse) coarsePulseMs(beat) else beat.kind.pulseMs
            amplitudes[i * 2] = 0
            amplitudes[i * 2 + 1] = (beat.kind.amplitude * beat.scale).toInt().coerceIn(1, 255)
        }
        return if (coarse) {
            VibrationEffect.createWaveform(timings, -1)
        } else {
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        }
    }

    private fun coarsePulseMs(beat: Beat): Long =
        (beat.kind.pulseMs * 2.5f * (0.6f + 0.4f * beat.scale)).toLong().coerceIn(18, 40)

    companion object {
        private fun List<Beat>.outerTwo(): List<Beat> =
            if (size > 2) listOf(first(), last()) else this

        private val LEGACY_ATTRIBUTES by lazy {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }

        @Volatile
        private var instance: HapticDevice? = null

        @Volatile
        private var probed = false

        fun of(app: Context): HapticDevice? {
            instance?.let { return it }
            synchronized(this) {
                if (probed) return instance
                probed = true
                instance = probe(app)
                return instance
            }
        }

        private fun probe(app: Context): HapticDevice? {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                app.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                app.getSystemService(Vibrator::class.java)
            }
            if (vibrator == null || !vibrator.hasVibrator()) return null

            val canCompose = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                Primitives.supportedBy(vibrator)

            return HapticDevice(
                vibrator = vibrator,
                canCompose = canCompose,
                canScaleAmplitude = vibrator.hasAmplitudeControl(),
                systemHapticsEnabled = systemHapticsWatcher(app),
            )
        }

        @Suppress("DEPRECATION")
        private fun systemHapticsWatcher(app: Context): () -> Boolean {
            val resolver = app.contentResolver
            val uri = Settings.System.getUriFor(Settings.System.HAPTIC_FEEDBACK_ENABLED)
            fun read() = Settings.System.getInt(
                resolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1,
            ) != 0

            val enabled = AtomicBoolean(read())
            val observer = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    enabled.set(read())
                }
            }
            runCatching { resolver.registerContentObserver(uri, false, observer) }
            return { enabled.get() }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private object Primitives {
    /** Full strength is two full clicks back to back, the strongest crisp pulse a motor gives; lower drops the second first. */
    fun splashClick(delayMs: Int, strength: Float): VibrationEffect {
        val total = strength.coerceIn(0f, 1f) * 2f
        var composition = VibrationEffect.startComposition()
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, total.coerceIn(0.05f, 1f), delayMs)
        if (total > 1.05f) composition = composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, (total - 1f).coerceAtMost(1f), 0)
        return composition.compose()
    }

    fun supportedBy(vibrator: Vibrator): Boolean = vibrator.areAllPrimitivesSupported(
        VibrationEffect.Composition.PRIMITIVE_TICK,
        VibrationEffect.Composition.PRIMITIVE_CLICK,
    )

    fun compose(beats: List<Beat>): VibrationEffect {
        var composition = VibrationEffect.startComposition()
        beats.forEach { beat ->
            composition = composition.addPrimitive(
                beat.kind.primitive(),
                beat.scale,
                beat.gapMs.toInt(),
            )
        }
        return composition.compose()
    }

    private fun Beat.Kind.primitive(): Int = when (this) {
        Beat.Kind.Tick -> VibrationEffect.Composition.PRIMITIVE_TICK
        Beat.Kind.Click -> VibrationEffect.Composition.PRIMITIVE_CLICK
        Beat.Kind.LowTick -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object TouchVibration {
    private val attributes: VibrationAttributes = VibrationAttributes.Builder()
        .setUsage(VibrationAttributes.USAGE_TOUCH)
        .build()

    fun send(vibrator: Vibrator, effect: VibrationEffect) {
        vibrator.vibrate(effect, attributes)
    }
}
