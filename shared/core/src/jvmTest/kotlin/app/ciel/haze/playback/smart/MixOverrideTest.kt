package app.ciel.haze.playback.smart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MixOverrideTest {
    // 120 BPM: a beat is 0.5 s, a bar 2 s.
    private val plan = TransitionPlan(
        transitionStart = 180.0, transitionEnd = 188.0, fadeSeconds = 8.0,
        incomingCueTime = 16.0, incomingHandoffTime = 24.0, beatSeconds = 0.5,
        transitionStyle = TransitionStyle.DJ_BLEND, reason = "phrase",
    )

    @Test
    fun barsMoveTheMixAndChangeItsLength() {
        val out = plan.withOverride(MixOverride(outShiftBars = -2, cueShiftBars = 1, lengthBars = 8), 100.0, 210.0, 200.0)
        assertEquals(176.0, out.transitionStart)
        assertEquals(16.0, out.fadeSeconds)
        assertEquals(192.0, out.transitionEnd)
        assertEquals(18.0, out.incomingCueTime)
        assertEquals(26.0, out.incomingHandoffTime)
        assertEquals(32, out.transitionBeats)
        assertTrue(out.reason.endsWith("+custom"))
    }

    @Test
    fun theMixStaysInsideBothSongs() {
        val out = plan.withOverride(MixOverride(outShiftBars = 50, cueShiftBars = 200), 100.0, 190.0, 60.0)
        assertEquals(182.0, out.transitionStart) // 190 s song minus the 8 s mix
        assertEquals(42.0, out.incomingCueTime) // 60 s next song minus mix and 10 s clearance
    }

    @Test
    fun choosingFilterTurnsTheSweepOn() {
        val out = plan.withOverride(MixOverride(style = TransitionStyle.DJ_FILTER), 0.0, 210.0, 200.0)
        assertEquals(TransitionStyle.DJ_FILTER, out.transitionStyle)
        assertEquals(FILTER_SWEEP, out.filterSweep)
    }

    @Test
    fun noChangesOrABlockedPlanAreLeftAlone() {
        assertSame(plan, plan.withOverride(null, 0.0, 210.0, 200.0))
        assertSame(plan, plan.withOverride(MixOverride(), 0.0, 210.0, 200.0))
        val blocked = plan.copy(blocked = true)
        assertSame(blocked, blocked.withOverride(MixOverride(outShiftBars = 1), 0.0, 210.0, 200.0))
    }

    @Test
    fun aNewPairOfSongsDropsTheOldOverride() {
        MixOverrides.forPair("a", "b")
        MixOverrides.edit { it.copy(outShiftBars = 1) }
        assertEquals(1, MixOverrides.forPair("a", "b")?.outShiftBars)
        assertNull(MixOverrides.forPair("b", "c"))
        MixOverrides.reset()
    }
}
