package app.ciel.haze.data

import app.ciel.haze.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistLooksTest {
    @Test
    fun only_what_was_chosen_replaces_the_original() {
        val item = ShelfItem("Theirs", "12 songs", "https://cover", null, "VLa")
        val looks = mapOf("VLa" to PlaylistLook(cover = "file:///mine.jpg"))
        assertEquals("Theirs" to "file:///mine.jpg", item.dressed(looks).let { it.title to it.thumbnailUrl })
        assertEquals(item, item.dressed(mapOf("VLb" to PlaylistLook(title = "Mine"))))
    }
}
