package app.ciel.haze.playback

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToneBarTest {
    @Test
    fun handlesChangeTheDspParameters() {
        assertEquals(-3 to 2, ToneBar.move(ToneHandle.LOW, 3, 0, 2))
        assertEquals(1 to -5, ToneBar.move(ToneHandle.MID, -9, 1, 0))
        assertEquals(5 to 2, ToneBar.move(ToneHandle.HIGH, 9, 0, 2))
    }

    @Test
    fun curvePassesThroughTheThreeControls() {
        assertTrue(abs(ToneBar.shape(0f, 3, 2) + .6f) < .001f)
        assertTrue(abs(ToneBar.shape(.5f, 3, 2) - .4f) < .001f)
        assertTrue(abs(ToneBar.shape(1f, 3, 2) - .6f) < .001f)
        assertEquals(5, ToneBar.gainAt(-1f))
        assertEquals(-5, ToneBar.gainAt(2f))
    }
}
