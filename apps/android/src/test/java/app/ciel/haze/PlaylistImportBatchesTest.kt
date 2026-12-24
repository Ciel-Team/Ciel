package app.ciel.haze

import app.ciel.haze.ui.addBatches
import app.ciel.haze.ui.playlistImportBatches
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistImportBatchesTest {
    @Test
    fun aVideoMatchedTwiceIsSentOnce() {
        val ids = (1..50).map { "v$it" } + "v7" + listOf("x", "y")
        val batches = playlistImportBatches(ids)
        assertEquals(listOf(50, 2), batches.map { it.size })
        assertEquals(ids.toSet(), batches.flatten().toSet())
        assertEquals(batches.flatten().size, batches.flatten().toSet().size)
    }

    @Test
    fun batchesHoldFiftyAtMost() {
        val batches = playlistImportBatches((1..120).map { "v$it" })
        assertEquals(listOf(50, 50, 20), batches.map { it.size })
    }

    @Test
    fun songsInABatchThatIsNotTakenAreCounted() = runBlocking {
        val asked = mutableListOf<Int>()
        val unsaved = addBatches(listOf(listOf("a", "b"), listOf("c"), listOf("d", "e", "f"))) {
            asked += it.size
            it.size != 1
        }
        assertEquals(1, unsaved)
        assertEquals(listOf(2, 1, 3), asked)
    }
}
