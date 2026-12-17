package app.ciel.haze.data.links

/** Public links always use the website so recipients without Ciel can still open them. */
object CielShareLinks {
    const val ORIGIN = "https://ciel.party"

    fun watch(videoId: String) = "$ORIGIN/watch?v=${encode(videoId)}"
    fun playlist(id: String) = "$ORIGIN/playlist?list=${encode(id.removePrefix("VL"))}"
    fun browse(id: String) = "$ORIGIN/browse/${encode(id)}"
    fun channel(id: String) = "$ORIGIN/channel/${encode(id)}"
    fun search(query: String) = "$ORIGIN/search?q=${encode(query)}"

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
