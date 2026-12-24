package app.ciel.haze.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcSpeakerTest {
    @Test
    fun `a picked song is sent to the desktop even when it is the one already there`() {
        assertEquals(DesktopMove.Load, desktopMove(picked = true, same = true, newList = true, at = 0, loading = false))
        assertEquals(DesktopMove.Queue, desktopMove(picked = false, same = true, newList = true, at = 0, loading = false))
        assertEquals(DesktopMove.Jump, desktopMove(picked = false, same = false, newList = false, at = 3, loading = false))
        assertEquals(DesktopMove.Load, desktopMove(picked = false, same = false, newList = true, at = 3, loading = false))
    }

    @Test
    fun `only a desktop in the middle of its own song is followed`() {
        val song = ConnectTrack(id = "abc", title = "A", artist = "B")
        val playing = State(active = true, playing = true, track = song)
        val queue = Queue(listOf(song), 0)
        assertTrue(follows(playing, queue))
        assertFalse(follows(playing.copy(playing = false), queue))
        assertFalse(follows(playing.copy(active = false), queue))
        assertFalse(follows(playing, Queue(listOf(song.copy(id = "other")), 0)))
    }
}
