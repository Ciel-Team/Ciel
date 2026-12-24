package app.ciel.haze.data.sources.addon

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class AddonRateLimitTest {
    @Test
    fun `a long rate limit fails at once instead of holding the caller`() {
        val server = MockWebServer()
        repeat(3) { server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "30")) }
        server.start()
        try {
            val client = AddonClient(server.url("/").toString())
            val millis = measureTimeMillis {
                val failure = runBlocking { client.manifest() }.exceptionOrNull()
                assertTrue("$failure", failure is AddonUnavailable)
            }
            assertTrue("waited $millis ms", millis < 4_000)
        } finally {
            server.shutdown()
        }
    }
}
