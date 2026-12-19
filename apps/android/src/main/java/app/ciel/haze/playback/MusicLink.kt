package app.ciel.haze.playback

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import app.ciel.haze.data.ai.AiMusic
import app.ciel.haze.data.canvas.AppleArtistArtRepository
import app.ciel.haze.data.canvas.CanvasRepository
import app.ciel.haze.data.links.CielShareLinks
import app.ciel.haze.data.model.Song
import app.ciel.haze.ui.screens.parseDetailSubtitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface LinkRequest {
    data class Track(val videoId: String) : LinkRequest

    data class Page(val browseId: String) : LinkRequest

    data class Search(val query: String, val play: Boolean) : LinkRequest

    data object Resume : LinkRequest

    data class LocalFile(val uri: Uri) : LinkRequest
}

object MusicLink {
    const val CIEL_HOST = "ciel.party"

    private const val EXTRA_CONSUMED = "ciel.linkConsumed"

    private val _pending = MutableStateFlow<LinkRequest?>(null)

    val pending: StateFlow<LinkRequest?> = _pending.asStateFlow()

    // Discord buttons and canvas submissions use the short, canonical URL.
    fun shareUrl(song: Song, preview: Boolean = false): String {
        return if (song.localUri == null && song.localPath == null && AiMusic.isYouTubeId(song.videoId)) {
            if (preview) CielShareLinks.song(song, CanvasRepository.cached(song)?.url)
            else CielShareLinks.watch(song.videoId)
        } else {
            val query = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")
            CielShareLinks.search(query)
        }
    }

    fun artistShareUrl(id: String, title: String, thumbnailUrl: String?): String =
        CielShareLinks.artist(id, title, AppleArtistArtRepository.cached(id)?.heroUrl ?: thumbnailUrl)

    fun playlistShareUrl(id: String, title: String, subtitle: String, thumbnailUrl: String?, songs: List<Song>): String {
        // The subtitle can also hold counts such as "23 songs" or "1.2M views".
        val creator = parseDetailSubtitle(subtitle).credit.split(", ")
            .filterNot(COUNT::containsMatchIn).joinToString(", ")
        val cover = thumbnailUrl?.takeUnless { "/pl_c/" in it } ?: songs.firstOrNull()?.thumbnailUrl
        return CielShareLinks.playlist(id, title, creator, cover)
    }

    // Counts continue in lower case, unlike a name such as "50 Cent".
    private val COUNT = Regex("""^\d\S*\s\p{Ll}""")

    fun consume(intent: Intent?): Boolean {
        if (intent == null || intent.getBooleanExtra(EXTRA_CONSUMED, false)) return false
        val request = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { uri ->
                if (uri.scheme == "content" || uri.scheme == "file") LinkRequest.LocalFile(uri) else parse(uri)
            }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.let(::firstUrl)
                ?.let { parse(Uri.parse(it)) }
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = intent.getStringExtra(SearchManager.QUERY).orEmpty().trim()
                if (query.isEmpty()) LinkRequest.Resume else LinkRequest.Search(query, play = true)
            }
            else -> null
        } ?: return false
        intent.putExtra(EXTRA_CONSUMED, true)
        _pending.value = request
        return true
    }

    fun handled() {
        _pending.value = null
    }

    fun parse(uri: Uri): LinkRequest? {
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val segments = uri.pathSegments.orEmpty()
        if (uri.scheme == "ciel") {
            return when (host) {
                "watch" -> uri.getQueryParameter("v")?.let(::track)
                "playlist" -> playlist(uri.getQueryParameter("list").orEmpty())
                "browse", "channel" -> segments.firstOrNull()?.takeIf { it.isNotBlank() }?.let(LinkRequest::Page)
                "search" -> uri.getQueryParameter("q")?.trim()?.takeIf { it.isNotEmpty() }?.let { LinkRequest.Search(it, play = false) }
                else -> null
            }
        }
        if (host == "youtu.be") {
            return segments.firstOrNull()?.let(::track)
        }
        if (host != "youtube.com" && host != "music.youtube.com" && host != "m.youtube.com" && host != CIEL_HOST) {
            return null
        }
        val list = uri.getQueryParameter("list")?.trim().orEmpty()
        return when (segments.firstOrNull()) {
            "watch" -> uri.getQueryParameter("v")?.let(::track) ?: playlist(list)
            "playlist" -> playlist(list)
            "shorts", "embed", "v" -> segments.getOrNull(1)?.let(::track)
            "channel", "browse" -> segments.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?.let(LinkRequest::Page)
            "search" -> uri.getQueryParameter("q")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { LinkRequest.Search(it, play = false) }
            else -> list.takeIf { it.isNotEmpty() }?.let { playlist(it) }
        }
    }

    private fun track(videoId: String): LinkRequest.Track? =
        videoId.trim().takeIf { it.isNotEmpty() }?.let(LinkRequest::Track)

    private fun playlist(listId: String): LinkRequest.Page? {
        if (listId.isEmpty()) return null
        return LinkRequest.Page(if (listId.startsWith("VL")) listId else "VL$listId")
    }

    private fun firstUrl(text: String): String? =
        URL_IN_TEXT.find(text)?.value

    private val URL_IN_TEXT = Regex("""https?://\S+""")
}
