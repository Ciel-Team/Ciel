package app.ciel.haze.data

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class RejectedRetryTest {
    @Test
    fun a_refused_request_is_made_once_more_after_renewing() = runBlocking {
        var renewed = 0
        var calls = 0
        val result = onceMoreIfRejected(renew = { renewed++ }) {
            if (++calls == 1) error("Client request invalid: 403 Forbidden")
            "ok"
        }
        assertEquals(listOf<Any>("ok", 1, 2), listOf(result, renewed, calls))
    }

    @Test
    fun a_second_refusal_or_any_other_failure_is_passed_on() = runBlocking {
        var renewed = 0
        assertFails { onceMoreIfRejected<String>(renew = { renewed++ }) { error("403") } }
        assertFails { onceMoreIfRejected<String>(renew = { renewed++ }) { error("timeout") } }
        assertEquals(1, renewed)
    }
}
