package app.ciel.haze.data

import app.ciel.haze.data.innertube.Innertube
import app.ciel.haze.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object YouTubeSearch {
    /** A YouTube channel in the results, shown above the videos the way YouTube Music shows an artist. */
    data class Channel(val channelId: String, val name: String, val photo: String?, val subscribers: String?)

    data class Results(val channels: List<Channel>, val videos: List<Song>)

    suspend fun search(query: String): Result<List<Song>> = searchAll(query).map { it.videos }

    suspend fun searchAll(query: String): Result<Results> = try {
        val response = Innertube.webSearch(query)
        check(response["contents"] != null) { "YouTube search returned no results page" }
        Result.success(Results(channels(response, query), parse(response)))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    internal fun channels(root: JsonElement, query: String = ""): List<Channel> {
        fun JsonElement.rows(type: String): Sequence<JsonObject> = sequence {
            when (val node = this@rows) {
                is JsonObject -> for ((key, value) in node) {
                    if (key == type && value is JsonObject) yield(value) else yieldAll(value.rows(type))
                }
                is JsonArray -> for (value in node) yieldAll(value.rows(type))
                else -> Unit
            }
        }
        fun JsonElement?.lastUrl(): String? =
            ((this as? JsonObject)?.get("thumbnails") as? JsonArray)?.lastOrNull()
                ?.let { ((it as? JsonObject)?.get("url") as? JsonPrimitive)?.contentOrNull }
                ?.let { if (it.startsWith("//")) "https:$it" else it }
        fun JsonElement?.text(): String? {
            val obj = this as? JsonObject ?: return null
            return (obj["simpleText"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["runs"] as? JsonArray)?.joinToString("") {
                    (((it as? JsonObject)?.get("text")) as? JsonPrimitive)?.contentOrNull.orEmpty()
                }
        }
        val cards = root.rows("channelRenderer").mapNotNull { row ->
            val id = (row["channelId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
            val name = row["title"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            // Newer pages put the @handle in subscriberCountText and the count in videoCountText.
            val counts = listOfNotNull(row["subscriberCountText"].text(), row["videoCountText"].text())
            Channel(id, name, (row["thumbnail"]).lastUrl(), counts.firstOrNull { !it.startsWith("@") })
        }.distinctBy { it.channelId }.take(MAX_CHANNELS).toList()
        if (cards.isNotEmpty() || query.isBlank()) return cards
        // Big channels often get no card; when the search names a video's owner, show that owner instead.
        val wanted = query.trim().lowercase()
        return root.rows("videoRenderer").take(OWNER_LOOKAHEAD).mapNotNull { row ->
            val owner = ((row["ownerText"] as? JsonObject)?.get("runs") as? JsonArray)?.singleOrNull() as? JsonObject
                ?: return@mapNotNull null
            val name = (owner["text"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val id = ((((owner["navigationEndpoint"] as? JsonObject)?.get("browseEndpoint") as? JsonObject)
                ?.get("browseId")) as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
            if (name.lowercase() != wanted) return@mapNotNull null
            val photo = (((row["channelThumbnailSupportedRenderers"] as? JsonObject)
                ?.get("channelThumbnailWithLinkRenderer") as? JsonObject)?.get("thumbnail")).lastUrl()
            Channel(id, name, photo, null)
        }.firstOrNull()?.let(::listOf).orEmpty()
    }

    private const val OWNER_LOOKAHEAD = 5

    private const val MAX_CHANNELS = 2

    internal fun parse(root: JsonElement): List<Song> {
        fun JsonElement.renderers(): Sequence<JsonObject> = sequence {
            when (val node = this@renderers) {
                is JsonObject -> for ((key, value) in node) {
                    if (key == "videoRenderer" && value is JsonObject) yield(value)
                    else yieldAll(value.renderers())
                }
                is JsonArray -> for (value in node) yieldAll(value.renderers())
                else -> Unit
            }
        }
        fun JsonElement?.text(): String? {
            val obj = this as? JsonObject ?: return null
            return (obj["simpleText"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["runs"] as? JsonArray)?.joinToString("") {
                    (((it as? JsonObject)?.get("text")) as? JsonPrimitive)?.contentOrNull.orEmpty()
                }
        }
        fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
        return root.renderers().mapNotNull { row ->
            val id = row.string("videoId")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return@mapNotNull null
            val title = row["title"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val thumbnails = (row["thumbnail"] as? JsonObject)?.get("thumbnails") as? JsonArray
            val thumbnail = thumbnails?.lastOrNull()?.let { (it as? JsonObject)?.string("url") }
            Song(
                videoId = id,
                title = title,
                artist = row["ownerText"].text() ?: row["shortBylineText"].text().orEmpty(),
                thumbnailUrl = thumbnail ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                durationText = row["lengthText"].text(),
                isVideo = true,
            )
        }.distinctBy { it.videoId }.take(50).toList()
    }
}
