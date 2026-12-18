package app.ciel.haze

import app.ciel.haze.ui.intro.IntroPulse
import app.ciel.haze.ui.haptics.SplashPulseEnvelope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroPulseTest {
    @Test
    fun hapticsStartOncePerVisiblePulseAtDifferentFrameRates() {
        listOf(30, 60, 90, 120).forEach { fps ->
            var before = 0f
            val starts = mutableListOf<Float>()
            for (frame in 1..(2 * fps)) {
                val after = frame * 1000f / fps
                IntroPulse.startedBetween(before, after)?.let(starts::add)
                before = after
            }
            assertEquals(3, starts.size)
            starts.forEach { assertTrue(it >= 0f && it <= 1000f / fps + 0.01f) }
        }
    }

    @Test
    fun envelopeMatchesVisualPeakAndSkipsExpiredPulses() {
        assertEquals(0f, IntroPulse.valueAt(0f), 0.0001f)
        assertEquals(1f, IntroPulse.valueAt(SplashPulseEnvelope.PEAK_MS.toFloat()), 0.0001f)
        assertEquals(0f, IntroPulse.valueAt(SplashPulseEnvelope.DURATION_MS.toFloat()), 0.0001f)
        assertEquals(80f, IntroPulse.startedBetween(590f, 680f)!!, 0.0001f)
        assertNull(IntroPulse.startedBetween(590f, 840f))
        assertNull(IntroPulse.startedBetween(600f, 616f))
    }
}
