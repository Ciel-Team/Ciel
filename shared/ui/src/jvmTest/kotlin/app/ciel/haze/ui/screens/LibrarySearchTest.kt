package app.ciel.haze.ui.screens

import app.ciel.haze.data.model.ShelfItem
import kotlin.test.Test
import kotlin.test.assertEquals

class LibrarySearchTest {
    private fun item(title: String, subtitle: String = "") = ShelfItem(title, subtitle, null, null, title)

    @Test
    fun `search keeps titles and subtitles that hold the words`() {
        val items = listOf(item("Road Trip", "12 songs"), item("Chill", "Adele"), item("Gym"))
        assertEquals(listOf("Road Trip"), items.matching(" road ").map { it.title })
        assertEquals(listOf("Chill"), items.matching("ade").map { it.title })
        assertEquals(items, items.matching("  "))
    }
}
