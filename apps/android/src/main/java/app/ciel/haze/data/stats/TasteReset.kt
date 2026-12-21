package app.ciel.haze.data.stats

import app.ciel.haze.ai.TasteFeedback
import app.ciel.haze.data.YtMusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Wipes the music taste Ciel learned and, when signed in, the YouTube Music history behind YouTube's own picks. */
object TasteReset {
    // Its own scope, so the wipe finishes even if Settings is closed halfway.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val running = MutableStateFlow(false)

    /** [onDone] gets how many YouTube history entries went, on the main thread. */
    fun start(onDone: (Result<Int>) -> Unit) {
        if (running.value) return
        running.value = true
        scope.launch {
            TasteFeedback.clear()
            TasteProfile.clear()
            val youtube = if (app.ciel.haze.data.innertube.Innertube.cookie != null) YtMusicRepository.clearHistory() else Result.success(0)
            running.value = false
            withContext(Dispatchers.Main) { onDone(youtube) }
        }
    }
}
