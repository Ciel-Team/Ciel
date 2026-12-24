package app.ciel.haze.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test

class SnowfallTest {

    @Test
    fun flakesStayOnScreenAndFall() {
        for (index in 0 until 60) {
            for (seconds in listOf(0f, 3.5f, 600f, 36_000f)) {
                val now = snowflake(index, seconds)
                assertTrue(now.x in 0f..1f && now.y in 0f..1f)
            }
            val before = snowflake(index, 1f)
            val after = snowflake(index, 1.1f)
            // Lower a moment later, unless it has just wrapped to the top.
            assertTrue(after.y > before.y || before.y - after.y > 0.9f)
        }
    }
}
