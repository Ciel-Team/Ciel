package app.ciel.haze.data.ai

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import app.ciel.haze.playback.smart.VersionAudioAligner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin

/**
 * Whether a song sounds made by an AI music generator. A generator's decoder leaves evenly
 * spaced peaks in the spectrum; this measures them (a "fakeprint") and weighs them with a
 * small linear model. Ported from Ciel's Qt app (SFG545, AGPL-3.0). The weights
 * (assets/fakeprint.f32) are Matěj Štágl's, MIT licensed: assets/licenses/AiMusicDetector-MIT.
 */
@OptIn(UnstableApi::class)
object Fakeprint {
    /** A song at or above this is marked. */
    const val THRESHOLD = 0.9f

    /** The model never looks past this much of a song. */
    const val SECONDS = 300.0

    private const val MODEL_RATE = 16_000
    private const val FFT = 8192
    private const val HOP = FFT / 4
    private const val LOW = 512
    private const val HIGH = 4096
    private const val BINS = HIGH - LOW + 1

    fun weights(bytes: ByteArray): FloatArray {
        require(bytes.size == (BINS + 1) * 4) { "not the detector's weights" }
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(BINS + 1).also { floats.get(it) }
    }

    /** The chance, from 0 to 1, that this mono sound is generated. */
    fun probability(mono: FloatArray, rate: Int, weights: FloatArray): Float =
        1f / (1f + exp(-logit(mono, rate, weights)))

    fun logit(mono: FloatArray, rate: Int, weights: FloatArray): Float {
        val print = fakeprint(meanDb(atModelRate(mono, rate)))
        var sum = weights[0]
        for (i in print.indices) sum += print[i] * weights[i + 1]
        return sum
    }

    /** Filtered as torchaudio's resampler does it (Hann-windowed sinc, width 6, roll-off
     *  0.99), which is what the model learned from. */
    private fun atModelRate(sound: FloatArray, rate: Int): FloatArray {
        if (rate == MODEL_RATE) return sound
        var a = rate
        var b = MODEL_RATE
        while (b != 0) a = b.also { b = a % b }
        val from = rate / a
        val to = MODEL_RATE / a
        val reach = 6.0
        val base = minOf(from, to) * 0.99
        val width = ceil(reach * from / base).toInt()
        val taps = 2 * width + from
        val kernels = Array(to) { phase ->
            FloatArray(taps) { tap ->
                var t = ((-phase.toDouble() / to + (tap - width).toDouble() / from) * base).coerceIn(-reach, reach)
                val window = cos(t * PI / reach / 2).let { it * it }
                t *= PI
                val sinc = if (t == 0.0) 1.0 else sin(t) / t
                (sinc * window * base / from).toFloat()
            }
        }
        val input = FloatArray(width + sound.size)
        for (i in sound.indices) input[width + i] = if (sound[i].isFinite()) sound[i] else 0f
        val blocks = if (input.size < taps) 0 else (input.size - taps) / from + 1
        val out = FloatArray(blocks * to)
        for (block in 0 until blocks) {
            val start = block * from
            for (phase in 0 until to) {
                val kernel = kernels[phase]
                // Only the taps around this phase are not zero.
                val first = (phase.toLong() * from / to).toInt()
                var sum = 0f
                for (tap in first until minOf(taps, first + 2 * width + 2)) sum += kernel[tap] * input[start + tap]
                out[block * to + phase] = sum
            }
        }
        return out
    }

    /** The average loudness of each bin over the whole song, in decibels. */
    private fun meanDb(mono: FloatArray): FloatArray {
        val window = DoubleArray(FFT) { 0.5 - 0.5 * cos(2 * PI * it / FFT) }
        val last = mono.size - 1
        val frames = 1 + mono.size / HOP
        val sums = DoubleArray(BINS)
        val re = DoubleArray(FFT)
        val im = DoubleArray(FFT)
        for (number in 0 until frames) {
            val start = number * HOP - FFT / 2
            for (i in 0 until FFT) {
                // The ends are mirrored, so the first and last frames are full.
                var index = abs(start + i)
                if (index > last) index = 2 * last - index
                re[i] = mono[index.coerceIn(0, last)] * window[i]
                im[i] = 0.0
            }
            VersionAudioAligner.fft(re, im)
            for (bin in 0 until BINS) {
                val power = re[LOW + bin] * re[LOW + bin] + im[LOW + bin] * im[LOW + bin]
                sums[bin] += 10 * log10(power.coerceIn(1e-10, 1e6))
            }
        }
        return FloatArray(BINS) { (sums[it] / frames).toFloat() }
    }

    /** How far each bin stands above its quietest neighbours, scaled so the tallest is 1. */
    private fun fakeprint(spectrum: FloatArray): FloatArray {
        val residue = FloatArray(spectrum.size) { i ->
            var floor = Float.MAX_VALUE
            for (j in i - 5 until i + 5) floor = minOf(floor, spectrum[j.coerceIn(0, spectrum.size - 1)])
            (spectrum[i] - maxOf(floor, -45f)).coerceIn(0f, 5f)
        }
        val peak = residue.max() + 1e-6f
        for (i in residue.indices) residue[i] /= peak
        return residue
    }
}
