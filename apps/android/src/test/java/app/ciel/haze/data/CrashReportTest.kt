package app.ciel.haze.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashReportTest {
    @Test
    fun keepsTheReadablePartsOfABinaryCrashRecord() {
        val record = byteArrayOf(8, 1, 18, 7) + "SIGSEGV".toByteArray() + byteArrayOf(0, 2) +
            "ok".toByteArray() + byteArrayOf(-1) + "/lib/libonnxruntime.so".toByteArray()

        assertEquals("SIGSEGV\n/lib/libonnxruntime.so", CrashReport.readable(record))
    }

    // The user sends this file on, and stream addresses carry session keys after the "?".
    @Test
    fun dropsWhatFollowsTheQuestionMarkInAnAddress() {
        val trace = "IOException: https://example.com/a?key=abc&sig=def failed\n\tat a.b(C.kt:1)"

        assertEquals("IOException: https://example.com/a?… failed\n\tat a.b(C.kt:1)", CrashReport.scrub(trace))
    }
}
