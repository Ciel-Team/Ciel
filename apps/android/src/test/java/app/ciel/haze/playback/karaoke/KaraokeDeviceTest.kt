package app.ciel.haze.playback.karaoke

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KaraokeDeviceTest {
    @Test
    fun `a slow first timing is tried again before the full model is ruled out`() {
        assertEquals(KaraokeDevice.Verdict.Capable, KaraokeDevice.judge(speed = 1.3, boosted = false))
        assertNull(KaraokeDevice.judge(speed = 1.0, boosted = false))
        assertEquals(KaraokeDevice.Verdict.Capable, KaraokeDevice.judge(speed = 1.3, boosted = true))
        assertEquals(KaraokeDevice.Verdict.TooSlow, KaraokeDevice.judge(speed = 1.0, boosted = true))
    }
}
