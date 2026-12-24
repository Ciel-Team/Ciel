package app.ciel.haze.playback.karaoke

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import app.ciel.haze.BuildConfig
import app.ciel.haze.playback.smart.AutomixModels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object KaraokeDevice {
    enum class Verdict { Unknown, Capable, TooSlow }

    private val _verdict = MutableStateFlow(Verdict.Unknown)
    val verdict: StateFlow<Verdict> = _verdict.asStateFlow()

    private val _unsupported = MutableStateFlow(false)
    val unsupported: StateFlow<Boolean> = _unsupported.asStateFlow()

    /** The full stem model is out of reach here, so only the voice can be turned down. */
    private val _vocalsOnly = MutableStateFlow(false)
    val vocalsOnly: StateFlow<Boolean> = _vocalsOnly.asStateFlow()

    /** Set by a slow first timing: the separator then gets every core for its second one. */
    @Volatile private var boosted = false

    val separatorThreads: Int
        get() {
            val cores = Runtime.getRuntime().availableProcessors()
            return if (boosted) cores.coerceIn(4, 8) else (cores / 2).coerceIn(2, 4)
        }

    @Volatile var mayRun = false
        private set

    private var prefs: SharedPreferences? = null
    private var warmupDone = false
    private var measuredMillis = 0L
    private var measuredSeconds = 0.0
    private var samples = 0

    fun install(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
        mayRun = manager != null &&
            !manager.isLowRamDevice &&
            memory.totalMem >= MIN_MEMORY_BYTES &&
            Runtime.getRuntime().availableProcessors() >= MIN_CORES &&
            Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
        val timedHere = stored.getInt(KEY_REVISION, -1) == BENCHMARK_REVISION &&
            stored.getInt(KEY_VERSION, -1) == BuildConfig.VERSION_CODE &&
            stored.getString(KEY_MODEL, null) == AutomixModels.STEMS.fileName
        _verdict.value = if (timedHere) {
            Verdict.entries.getOrNull(stored.getInt(KEY_VERDICT, 0)) ?: Verdict.Unknown
        } else {
            Verdict.Unknown
        }
        boosted = timedHere && stored.getBoolean(KEY_BOOSTED, false)
        judged(_verdict.value)
        Log.i(TAG, "memory ${memory.totalMem / 1_000_000} MB, ${Runtime.getRuntime().availableProcessors()} cores: " +
            "may run $mayRun, verdict ${_verdict.value}")
    }

    @Synchronized fun record(audioSeconds: Double, millis: Long): Verdict {
        if (_verdict.value != Verdict.Unknown) return _verdict.value
        if (!warmupDone) {
            warmupDone = true
            return Verdict.Unknown
        }
        measuredMillis += millis.coerceAtLeast(1)
        measuredSeconds += audioSeconds
        samples++
        val speed = measuredSeconds * 1000.0 / measuredMillis
        Log.i(TAG, "window $samples, sustained speed ${"%.2f".format(speed)}x")
        if (samples < 3) return Verdict.Unknown
        val verdict = judge(speed, boosted) ?: run {
            Log.i(TAG, "${"%.2f".format(speed)}x is too slow; timing again with more threads")
            boosted = true
            warmupDone = false
            measuredMillis = 0L
            measuredSeconds = 0.0
            samples = 0
            return Verdict.Unknown
        }
        Log.i(TAG, "separated ${"%.1f".format(audioSeconds)} s in $millis ms (${"%.2f".format(speed)}x): $verdict")
        _verdict.value = verdict
        judged(verdict)
        prefs?.edit()
            ?.putInt(KEY_VERDICT, verdict.ordinal)
            ?.putInt(KEY_VERSION, BuildConfig.VERSION_CODE)
            ?.putInt(KEY_REVISION, BENCHMARK_REVISION)
            ?.putBoolean(KEY_BOOSTED, boosted)
            ?.putString(KEY_MODEL, AutomixModels.STEMS.fileName)
            ?.apply()
        return verdict
    }

    /** What [verdict] leaves this phone with: the full model, or the voice alone. */
    private fun judged(verdict: Verdict) {
        val able = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        _unsupported.value = !able
        _vocalsOnly.value = able && (!mayRun || verdict == Verdict.TooSlow)
    }

    /** The verdict at [speed] times realtime; null means time it once more, with more threads. */
    internal fun judge(speed: Double, boosted: Boolean): Verdict? = when {
        speed >= MIN_SPEED -> Verdict.Capable
        boosted -> Verdict.TooSlow
        else -> null
    }

    private const val TAG = "KaraokeDevice"
    private const val PREFS = "karaoke_device"
    private const val KEY_VERDICT = "verdict"
    private const val KEY_VERSION = "version"
    private const val KEY_MODEL = "model"
    private const val KEY_REVISION = "benchmark_revision"
    private const val KEY_BOOSTED = "benchmark_boosted"
    private const val BENCHMARK_REVISION = 4

    private const val MIN_MEMORY_BYTES = 7_000_000_000L
    private const val MIN_CORES = 8

    private const val MIN_SPEED = 1.25
}
