package app.ciel.haze.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/**
 * ListenBrainz's open, keyless sitewide stats. The yearly artist chart is used: shorter ranges are swamped by single
 * fan bases, and a year is steady enough for the global stars the onboarding picker starts from.
 */
object ListenBrainz {

    private val json = Json { ignoreUnknownKeys = true }

    fun parseArtists(body: String): List<String> = runCatching {
        json.parseToJsonElement(body).jsonObject["payload"]!!.jsonObject["artists"]!!.jsonArray
            .mapNotNull { it.jsonObject["artist_name"]?.jsonPrimitive?.content }
    }.getOrDefault(emptyList())

    suspend fun topArtists(): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.listenbrainz.org/1/stats/sitewide/artists?range=year&count=100").build()
        runCatching {
            Http.client.newCall(request).apply { timeout().timeout(AppleCharts.CHART_WAIT_SECONDS, TimeUnit.SECONDS) }.execute()
                .use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull()?.let(::parseArtists).orEmpty()
    }
}
