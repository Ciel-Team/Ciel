package app.ciel.haze.data

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChristmasTest {

    @Test
    fun theSeasonEndsAfterFifthJanuary2027() {
        assertTrue(Christmas.isOn(LocalDate.of(2026, 12, 24)))
        assertTrue(Christmas.isOn(LocalDate.of(2027, 1, 5)))
        assertFalse(Christmas.isOn(LocalDate.of(2027, 1, 6)))
        assertFalse(Christmas.isOn(LocalDate.of(2027, 12, 25)))
    }
}
