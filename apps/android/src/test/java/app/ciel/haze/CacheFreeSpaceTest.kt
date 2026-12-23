package app.ciel.haze

import app.ciel.haze.playback.DynamicLruCacheEvictor
import org.junit.Assert.assertEquals
import org.junit.Test

class CacheFreeSpaceTest {
    private val mb = 1024L * 1024

    @Test
    fun `a roomy disk leaves the cache at its setting`() {
        assertEquals(512 * mb, DynamicLruCacheEvictor.limitFor(512 * mb, 100 * mb, 50_000 * mb))
        assertEquals(512 * mb, DynamicLruCacheEvictor.limitFor(512 * mb, 0, Long.MAX_VALUE))
    }

    @Test
    fun `a nearly full disk shrinks the cache to keep the floor free`() {
        // 300 MB cached, 250 MB free: only 50 MB more may be used before the 200 MB floor.
        assertEquals(350 * mb, DynamicLruCacheEvictor.limitFor(512 * mb, 300 * mb, 250 * mb))
        // Below the floor already: the cache gives back the difference.
        assertEquals(250 * mb, DynamicLruCacheEvictor.limitFor(512 * mb, 300 * mb, 150 * mb))
    }
}
