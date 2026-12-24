package app.ciel.haze.playback.karaoke

import app.ciel.haze.playback.smart.VocalTracker
import kotlin.test.Test
import kotlin.test.assertEquals

class VocalStemsTest {
    @Test
    fun `the voice and the rest of a mask add up to the whole mix`() {
        val frames = 2
        val values = ByteArray(StemSeparator.CHANNELS * StemSeparator.BINS * frames) { (it % 251).toByte() }
        val mask = VocalTracker.VocalMask(values, frames, StemSeparator.BINS)
        val stems = mask.asStems()
        val at = (1 * StemSeparator.BINS + 7) * frames + 1
        val voice = values[at].toInt() and 0xFF
        assertEquals(voice, stems.share(StemSeparator.VOCALS, 1, 7, 1))
        assertEquals(255 - voice, stems.share(StemSeparator.OTHER, 1, 7, 1))
        assertEquals(0, stems.share(StemSeparator.DRUMS, 1, 7, 1))
        assertEquals(0, stems.share(StemSeparator.BASS, 1, 7, 1))
    }
}
