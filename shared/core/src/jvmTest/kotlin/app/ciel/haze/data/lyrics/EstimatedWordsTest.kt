package app.ciel.haze.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EstimatedWordsTest {

    @Test
    fun lineTimedLyricsSweepWordByWord() {
        val lines = listOf(LyricLine(1_000, "I been tryna call"), LyricLine(5_000, "long enough"))
            .withEstimatedWords()
        val first = lines[0]
        assertEquals(listOf("I", "been", "tryna", "call"), first.words.map { it.text })
        assertEquals(1_000L, first.words.first().startMs)
        // Letters + floor of 2 each = 22 weights at 70 ms, well inside the 3.6 s room.
        assertEquals(2_540L, first.words.last().endMs)
        assertTrue(first.words.zipWithNext().all { (a, b) -> a.endMs == b.startMs })
        assertTrue(first.growingWords.isEmpty())
    }

    @Test
    fun aQuickNextLineSqueezesTheWords() {
        val line = listOf(LyricLine(1_000, "I been tryna call"), LyricLine(2_000, "next"))
            .withEstimatedWords()[0]
        assertEquals(1_900L, line.words.last().endMs)
    }

    @Test
    fun realWordTimingAndPlainLyricsAreLeftAlone() {
        val timed = listOf(LyricLine(1_000, "hi", words = listOf(LyricWord(1_000, 1_200, "hi"))), LyricLine(2_000, "there"))
        assertSame(timed, timed.withEstimatedWords())
        val plain = listOf(LyricLine(0, "hi"), LyricLine(0, "there"))
        assertSame(plain, plain.withEstimatedWords())
    }
}
