package app.ciel.haze.data.intelligence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SuggestTest {

    private val songs = listOf(
        Suggest.Heard("Midnight Rain", "SZA"),
        Suggest.Heard("Rain on Me", "SZA, Kendrick Lamar"),
        Suggest.Heard("Ivy", "Frank Ocean"),
    )
    private val genres = listOf("R&B")

    @Test fun whatIsTypedIsFinishedAndTheSongsFillInTheRest() {
        assertEquals("Late night drive", Suggest.names("Late ni").first())
        assertEquals("Rainy R&B", Suggest.names("", songs, genres).first())
        assertEquals("Rainy R&B with SZA and Frank Ocean.", Suggest.sentences("", songs, genres).first())
        assertEquals(listOf("Songs by SZA and Frank Ocean."), Suggest.sentences("Songs by", songs, genres))
        assertEquals(listOf("40 songs for a rainy"), Suggest.sentences("40 songs for a rai"))
        // Whole words and short ones stay as typed.
        assertNull(Suggest.finished("so chill"))
        assertNull(Suggest.finished("made in"))
    }
}
