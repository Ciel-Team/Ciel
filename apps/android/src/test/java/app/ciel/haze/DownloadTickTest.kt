package app.ciel.haze

import app.ciel.haze.ui.screens.marksDownloads
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadTickTest {
    @Test
    fun `downloaded songs are ticked wherever others may not be downloaded`() {
        val ticked = listOf("VLPL1", "spotify:playlist:1", "local:playlist:sp_local_1", "local:playlist:VLPL1", "local:offline:1")
        val plain = listOf("local:downloads", "local:all", "local:cache", "local:group:album:all:X")
        assertEquals(ticked, (ticked + plain).filter(::marksDownloads))
    }
}
