package app.ciel.haze.data.links

import app.ciel.haze.data.model.HEADER_ART_PX
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.artworkAt
import app.ciel.haze.data.model.youTubeThumbnailFallback

/** Public links always use the website so recipients without Ciel can still open them. */
object CielShareLinks {
    const val ORIGIN = "https://ciel.party"

    fun watch(videoId: String) = "$ORIGIN/watch?v=${encode(videoId)}"
    /** Private playlists cannot be looked up by the website, so the link describes them. */
    fun playlist(id: String, title: String = "", by: String? = null, artwork: String? = null): String =
        "$ORIGIN/playlist?list=${encode(id.removePrefix("VL"))}".preview(title, by, artwork.cover())
    fun browse(id: String) = "$ORIGIN/browse/${encode(id)}"
    fun channel(id: String) = "$ORIGIN/channel/${encode(id)}"
    fun search(query: String) = "$ORIGIN/search?q=${encode(query)}"

    fun song(song: Song, clip: String? = null): String =
        watch(song.videoId).preview(
            title = song.title,
            by = song.artist,
            artwork = song.thumbnailUrl.cover(),
            album = song.albumId?.takeIf(ALBUM_ID::matches),
            clip = clip?.takeIf {
                it.length <= 256 && CLIP.matches(it) && "/../" !in it && "/./" !in it
            },
        )

    fun album(id: String, title: String, artist: String, artwork: String?): String =
        browse(id).preview(title, artist, artwork.cover(), kind = "album".takeIf { needsKind(id) || id.startsWith("VLOLAK") })

    fun artist(id: String, name: String, artwork: String?): String {
        val link = if (id.startsWith("UC")) channel(id) else browse(id)
        return link.preview(name, null, artwork, kind = "artist".takeIf { needsKind(id) })
    }

    private fun needsKind(id: String) =
        !id.startsWith("UC") && !id.startsWith("MPREb_") && !id.startsWith("VL")

    // Request square song and album covers but keep artist banners at their original aspect ratio.
    private fun String?.cover(): String? {
        val sized = artworkAt(HEADER_ART_PX) ?: return null
        // Not every YouTube upload has a max-resolution rendition.
        return youTubeThumbnailFallback(sized) ?: sized
    }

    // Only expose public catalogue art. Private image URLs and request parameters stay on-device.
    private fun publicArt(artwork: String?): String? {
        val url = artwork?.substringBefore('?')?.substringBefore('#') ?: return null
        // Custom playlist covers only load with YouTube's signature, which was just dropped.
        if (url.startsWith(SIGNED_COVER)) return null
        return url.takeIf { it.length <= 512 && ART.matches(it) && !VIDEO.containsMatchIn(it) }
    }

    private fun String.preview(
        title: String,
        by: String?,
        artwork: String?,
        album: String? = null,
        clip: String? = null,
        kind: String? = null,
    ) = buildString {
        append(this@preview)
        fun param(key: String, value: String?) {
            if (value.isNullOrBlank()) return
            append(if ('?' in this) '&' else '?')
            append(key).append('=').append(encode(value))
        }
        param("title", title.label())
        param("by", by?.label())
        param("art", publicArt(artwork))
        param("album", album)
        param("clip", clip)
        param("kind", kind)
    }

    private fun String.label() = replace(WHITESPACE, " ").trim().take(120).dropLastWhile { it.isHighSurrogate() }

    private val WHITESPACE = Regex("""[\s\u0000-\u001F\u007F]+""")
    private const val SIGNED_COVER = "https://i.ytimg.com/pl_c/"
    private val ALBUM_ID = Regex("""MPREb_[A-Za-z0-9_-]{1,122}""")
    private val ART = Regex(
        """https://(?:(?:lh3|yt3)\.googleusercontent\.com|yt3\.ggpht\.com|i\.ytimg\.com|img\.youtube\.com|""" +
            """is[0-9]+-ssl\.mzstatic\.com|i\.scdn\.co|resources\.tidal\.com)/[A-Za-z0-9_~.%!=,/+()-]+""",
        RegexOption.IGNORE_CASE,
    )
    private val VIDEO = Regex("""\.(mp4|m3u8|mov|webm|m4v)$""", RegexOption.IGNORE_CASE)
    private val CLIP = Regex(
        """https://(?:(?:canvaz|video)\.scdn\.co/[A-Za-z0-9_/-][A-Za-z0-9_./-]*\.cnvs\.mp4|""" +
            """resources\.tidal\.com/videos/[0-9a-fA-F/-]+/1280x1280\.mp4)""",
    )

    private fun encode(value: String): String = buildString {
        for (byte in value.encodeToByteArray()) {
            val n = byte.toInt() and 0xff
            if (n in 65..90 || n in 97..122 || n in 48..57 || n == 45 || n == 46 || n == 95 || n == 126) {
                append(n.toChar())
            } else {
                append('%')
                append(HEX[n shr 4])
                append(HEX[n and 15])
            }
        }
    }

    private const val HEX = "0123456789ABCDEF"
}
