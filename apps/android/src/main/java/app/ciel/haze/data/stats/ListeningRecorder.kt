package app.ciel.haze.data.stats

import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.durationMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID
import kotlin.math.min

object ListeningRecorder {

    private var currentId: String? = null
    private var currentSessionId: String? = null
    private var currentStartedAt: Long = 0L
    private var lastSampleAt: Long = 0L
    private var playedThisTrack: Long = 0L
    private var lengthThisTrack: Long = 0L
    private var playCounted = false
    private var listenedLongEnough = false
    private var samplesSinceFlush = 0

    @Volatile var onListened: ((Song) -> Unit)? = null
    @Volatile var listenedThresholdMs: Long = Long.MAX_VALUE

    @Synchronized
    fun onSample(song: Song, durationMs: Long) {
        val now = System.currentTimeMillis()
        if (song.videoId != currentId) {
            currentId?.let(::judgeLeftTrack)
            currentId = song.videoId
            lengthThisTrack = 0L
            lastSampleAt = now
            playedThisTrack = 0L
            playCounted = false
            listenedLongEnough = false
            currentSessionId = UUID.randomUUID().toString()
            currentStartedAt = now
            return
        }
        val step = (now - lastSampleAt).coerceIn(0L, MAX_STEP_MS)
        lastSampleAt = now
        if (step <= 0L) return
        playedThisTrack += step

        val length = durationMs.takeIf { it > 0 } ?: song.durationMillis()
        lengthThisTrack = length
        val threshold = if (length > 0) {
            min(length / 2, PLAY_CEILING_MS).coerceAtLeast(PLAY_FLOOR_MS)
        } else {
            PLAY_FLOOR_MS
        }
        val counts = !playCounted && playedThisTrack >= threshold
        if (counts) playCounted = true
        if (!listenedLongEnough && playedThisTrack >= listenedThresholdMs) {
            listenedLongEnough = true
            onListened?.invoke(song)
        }

        ListeningStats.record(
            song = enriched(song),
            playedMs = step,
            countsAsPlay = counts,
            sessionId = currentSessionId ?: return,
            startedAt = currentStartedAt,
            sessionListenedMs = playedThisTrack,
            sessionCountsAsPlay = playCounted,
        )

        if (++samplesSinceFlush >= FLUSH_EVERY) {
            samplesSinceFlush = 0
            ListeningStats.flush()
        }
    }

    @Synchronized
    // Moving on within 30 s counts against a song, hearing 90 % of it counts for it. Nothing played at all (a failed
    // load) and stopping playback are neither.
    private fun judgeLeftTrack(videoId: String) {
        val played = playedThisTrack
        val length = lengthThisTrack
        if (played >= SKIP_WINDOW_MS) RadioStore.remember(videoId)
        when {
            played in 1 until SKIP_WINDOW_MS && (length <= 0L || length > SKIP_WINDOW_MS) -> TasteProfile.skipped(videoId)
            length > 0L && played >= length * 9 / 10 -> TasteProfile.finished(videoId)
        }
    }

    fun onStopped() {
        currentId = null
        currentSessionId = null
        currentStartedAt = 0L
        playedThisTrack = 0L
        playCounted = false
        samplesSinceFlush = 0
        ListeningStats.flush()
    }

    private val extras = ConcurrentHashMap<String, Song>()

    private val asked = ConcurrentHashMap.newKeySet<String>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun enriched(song: Song): Song {
        extras[song.videoId]?.let { extra ->
            return song.copy(
                artistId = song.artistId ?: extra.artistId,
                albumId = song.albumId ?: extra.albumId,
                albumName = song.albumName ?: extra.albumName,
                isPodcast = song.isPodcast || extra.isPodcast,
            )
        }
        if (song.albumName != null && song.artistId != null) return song
        if (song.localUri != null || song.videoId.length != YOUTUBE_ID_LENGTH) return song
        if (asked.add(song.videoId)) {
            scope.launch {
                YtMusicRepository.trackLinks(song.videoId).getOrNull()?.let {
                    extras[song.videoId] = it
                }
            }
        }
        return song
    }

    private const val MAX_STEP_MS = 8_000L

    private const val SKIP_WINDOW_MS = 30_000L

    private const val PLAY_FLOOR_MS = 30_000L

    private const val PLAY_CEILING_MS = 4 * 60 * 1000L

    private const val FLUSH_EVERY = 6

    private const val YOUTUBE_ID_LENGTH = 11
}
