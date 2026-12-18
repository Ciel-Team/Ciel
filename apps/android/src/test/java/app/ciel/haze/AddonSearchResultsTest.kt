package app.ciel.haze

import app.ciel.haze.ui.interleaveAddonResults
import org.junit.Assert.assertEquals
import org.junit.Test

class AddonSearchResultsTest {
    @Test
    fun `available results are interleaved even when another source is empty`() {
        assertEquals(listOf("a1", "c1", "a2"), interleaveAddonResults(listOf(listOf("a1", "a2"), emptyList(), listOf("c1"))))
        assertEquals(emptyList<String>(), interleaveAddonResults<String>(emptyList()))
    }
}
