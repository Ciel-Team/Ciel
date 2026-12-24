package app.ciel.haze.data.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import app.ciel.haze.playback.AudioCache
import app.ciel.haze.playback.smart.AudioDecoder
import app.ciel.haze.playback.smart.LocalAudioSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Listens to a playing song with [Fakeprint]. */
@OptIn(UnstableApi::class)
object AiSound {
    /** About five minutes of the best audio, so a long mix isn't fetched whole. */
    private const val MOST_BYTES = 16L * 1024 * 1024
    private const val LEAST_SECONDS = 30

    /** Whether the song at [uri], a file or a YouTube song, sounds made by AI. Null when
     *  too little of it can be read to tell. */
    suspend fun listen(context: Context, uri: Uri): Boolean? {
        val source = if (LocalAudioSource.isLocal(uri)) {
            null
        } else {
            if (uri.getQueryParameter("v") == null) return null
            val length = AudioCache.contentLengthOf(uri)
            if (length <= 0) return null
            // What is fetched here is what the player then plays from.
            AudioCache.warmRange(uri, 0, minOf(length, MOST_BYTES))
            val own = AudioCache.cacheKeyOf(uri)
            val held = AudioCache.renditionsOf(uri)
            held.firstOrNull { it.key == own } ?: held.maxByOrNull { it.cachedPrefix } ?: return null
        }
        return withContext(Dispatchers.Default) {
            // Running out of memory on a small phone only means the song goes unmarked.
            runCatching {
                val data = source?.let { AudioCache.renditionDataSource(uri, it) }
                    ?: LocalAudioSource.open(context.contentResolver, uri)
                val (pcm, _) = data?.use { AudioDecoder.decodeRegion(it, 0.0, Fakeprint.SECONDS) }
                    ?: return@runCatching null
                val rate = pcm.sampleRate.roundToInt()
                if (rate <= 0 || pcm.samples.size < LEAST_SECONDS * rate) return@runCatching null
                val weights = Fakeprint.weights(context.assets.open("fakeprint.f32").use { it.readBytes() })
                Fakeprint.probability(pcm.samples, rate, weights) >= Fakeprint.THRESHOLD
            }.onFailure { Log.w("CielAiSound", "Could not listen to $uri", it) }.getOrNull()
        }
    }
}
