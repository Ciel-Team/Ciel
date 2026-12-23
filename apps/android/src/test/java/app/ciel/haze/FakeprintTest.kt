package app.ciel.haze

import app.ciel.haze.data.ai.Fakeprint
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Test

/** The expected numbers are what the C++ detector this is ported from said of the same
 *  made-up 20 seconds. */
class FakeprintTest {
    private val weights = Fakeprint.weights(File("src/main/assets/fakeprint.f32").readBytes())

    private fun sound(rate: Int): FloatArray {
        var state = 1
        return FloatArray(20 * rate) { i ->
            state = state * 1664525 + 1013904223
            val noise = (state ushr 8) / 16777216f - 0.5f
            val tones = 0.2 * sin(2 * PI * 3000.0 * i / rate) + 0.1 * sin(2 * PI * 5000.0 * i / rate)
            0.1f * noise + tones.toFloat()
        }
    }

    @Test
    fun scoresAsTheOriginalDoes() {
        assertEquals(-9.618263f, Fakeprint.logit(sound(48_000), 48_000, weights), 0.01f)
        assertEquals(-9.097845f, Fakeprint.logit(sound(44_100), 44_100, weights), 0.01f)
    }
}
