package app.ciel.haze.playback.smart

import kotlin.test.Test
import kotlin.test.assertTrue

class LastQuarterTest {
    @Test
    fun `no mix starts before the last quarter of a song`() {
        // Music that stops half way, which would otherwise be mixed out there.
        val beats = (0..200).map { it * 0.5 }
        val analysis = TrackAnalysis(bpm = 120.0, beatInterval = 0.5, contentEndTime = 100.0, downbeats = beats)
        val plan = planTransition(
            analysis = analysis,
            nextAnalysis = analysis,
            duration = 200.0,
            mode = CrossfadeMode.SMART,
        )
        assertTrue(plan.blocked || plan.transitionStart >= 150.0, "starts at ${plan.transitionStart}: ${plan.reason}")
        assertTrue(plan.blocked || plan.transitionEnd > plan.transitionStart, "no room left to mix")
    }
}
