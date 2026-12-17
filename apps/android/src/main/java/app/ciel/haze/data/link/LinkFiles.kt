// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Audio sharing uses the paired device's LAN address only. It never uses the relay. */
object LinkFiles {
    private const val CHUNK = 128 * 1024
    private const val MAX_BYTES = 1024L * 1024 * 1024
    private val extensions = Regex("""\.(mp3|m4a|aac|flac|wav|ogg|opus|alac|aiff|aif)$""", RegexOption.IGNORE_CASE)
    private val random = SecureRandom()
    var enabled: Boolean
        get() = LinkHub.prefs.getBoolean("file_sharing", false)
        set(value) { LinkHub.prefs.edit().putBoolean("file_sharing", value).apply() }

    private fun localAddress(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4 || parts.any { it.isEmpty() || it.length > 3 || it.any { c -> !c.isDigit() } }) return false
        val n = parts.map { it.toIntOrNull() ?: return false }
        if (n.any { it !in 0..255 }) return false
        return n[0] == 10 || n[0] == 127 || n[0] == 192 && n[1] == 168 || n[0] == 172 && n[1] in 16..31
    }

    private fun encrypt(bytes: ByteArray, length: Int, key: String): String {
        val secret = MessageDigest.getInstance("SHA-256").digest(("ciel-link-file-v1:" + key).toByteArray())
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, iv))
        return Base64.encodeToString(iv + cipher.doFinal(bytes, 0, length), Base64.NO_WRAP)
    }

    private fun post(device: LinkDevice, path: String, json: JSONObject): JSONObject {
        val host = device.host?.takeIf(::localAddress) ?: error("No local network address for this device.")
        require(device.port in 1..65535)
        val url = URL("http://$host:${device.port}$path")
        val bytes = json.toString().toByteArray()
        val conn = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.connectTimeout = 5000
            conn.readTimeout = if (path == "/files/start") 120000 else 15000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty(LinkAuth.HEADER, LinkAuth.header(LinkHub.me, device.key, "POST", url.toString(), bytes))
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) error(if (code == 403) "File sharing is off on the desktop." else "Desktop declined the transfer (HTTP $code).")
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally { conn.disconnect() }
    }

    suspend fun send(context: Context, device: LinkDevice, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(enabled) { "Turn on audio file sharing first." }
            require(device.kind == "desktop") { "Choose a paired desktop." }
            val resolver = context.contentResolver
            var name = ""
            var size = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val ni = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0 && !cursor.isNull(ni)) name = cursor.getString(ni)
                    if (si >= 0 && !cursor.isNull(si)) size = cursor.getLong(si)
                }
            }
            require(name.length in 1..180 && extensions.containsMatchIn(name) && name.none { it == '/' || it == '\\' || it.code < 32 }) {
                "Choose a supported audio file."
            }
            require(size in 1..MAX_BYTES) { "The file must have a known size up to 1 GB." }
            resolver.openInputStream(uri)?.use { input ->
                val id = post(device, "/files/start", JSONObject().put("name", name).put("size", size)).getString("id")
                val buffer = ByteArray(CHUNK)
                var index = 0
                var sent = 0L
                while (true) {
                    check(enabled) { "File sharing was turned off." }
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    sent += count
                    require(sent <= size) { "File size changed." }
                    post(device, "/files/chunk", JSONObject().put("id", id).put("index", index++)
                        .put("data", encrypt(buffer, count, device.key)))
                }
                require(sent == size) { "File size changed." }
                post(device, "/files/finish", JSONObject().put("id", id))
            } ?: error("Could not open the file.")
        }.map { Unit }
    }
}
