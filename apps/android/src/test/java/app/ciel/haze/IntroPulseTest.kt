package app.ciel.haze

import app.ciel.haze.ui.intro.IntroPulse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroPulseTest {
    @Test
    fun hapticsCrossEachVisualPeakOnce() {
        listOf(710f, 960f, 1210f).forEach { peak ->
            assertTrue(IntroPulse.crossedPeak(peak - 16f, peak))
            assertFalse(IntroPulse.crossedPeak(peak, peak + 16f))
            assertEquals(1f, IntroPulse.valueAt(110f), 0.0001f)
        }
        assertFalse(IntroPulse.crossedPeak(84f, 116f))
    }
}
