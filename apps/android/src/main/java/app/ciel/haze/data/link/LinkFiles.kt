// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Audio sharing goes straight to the paired device: its LAN address, or Bluetooth. It never uses the relay. */
object LinkFiles {
    private const val CHUNK = 128 * 1024
    internal const val MAX_BYTES = 1024L * 1024 * 1024
    private val extensions = Regex("""\.(mp3|m4a|aac|flac|wav|ogg|opus|alac|aiff|aif)$""", RegexOption.IGNORE_CASE)
    private val random = SecureRandom()

    /** Sending and receiving files. */
    var enabled: Boolean
        get() = LinkHub.prefs.getBoolean("file_sharing", false)
        set(value) {
            LinkHub.prefs.edit().putBoolean("file_sharing", value).apply()
            LinkBluetooth.sync()
        }

    internal fun isAudioName(name: String): Boolean = name.length in 1..180 && !name.startsWith('.') &&
        extensions.containsMatchIn(name) && name.none { it == '/' || it == '\\' || it.code < 32 }

    internal fun localAddress(host: String): Boolean {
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

    private fun secretFor(key: String) =
        SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(("ciel-link-file-v1:" + key).toByteArray()), "AES")

    /** A piece another device sealed for us: a 12-byte nonce, then the ciphertext. */
    internal fun decrypt(data: String, key: String): ByteArray {
        val bytes = Base64.decode(data, Base64.NO_WRAP)
        require(bytes.size > 12) { "That piece didn't open" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretFor(key), GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12)
    }

    /** One signed call on a way to the device: its status and reply. */
    private fun interface Way {
        fun ask(method: String, path: String, body: ByteArray): Pair<Int, String>
    }

    /** The way over the network, if the device answers at its address. */
    private fun network(device: LinkDevice): Way? {
        val host = device.host?.takeIf(::localAddress) ?: return null
        val way = Way { method, path, body ->
            Socket(Proxy.NO_PROXY).use { socket ->
                socket.connect(InetSocketAddress(host, device.port), 4000)
                socket.soTimeout = 120000
                LinkWire.ask(socket.getInputStream(), socket.getOutputStream(), device, method, path, body)
            }
        }
        val there = runCatching { LinkWire.isFrom(way.ask("GET", "/hello", ByteArray(0)), device) }.getOrDefault(false)
        return way.takeIf { there }
    }

    private fun post(way: Way, device: LinkDevice, path: String, json: JSONObject): JSONObject {
        val (code, text) = way.ask("POST", path, json.toString().toByteArray())
        if (code !in 200..299) {
            error(if (code == 403) "File sharing is off on ${device.name}." else "${device.name} declined the transfer: $text")
        }
        return JSONObject(text)
    }

    private fun nameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        if (uri.scheme == "file") {
            val file = File(uri.path.orEmpty())
            return file.name to file.length()
        }
        var name = ""
        var size = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val ni = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0 && !cursor.isNull(ni)) name = cursor.getString(ni)
                if (si >= 0 && !cursor.isNull(si)) size = cursor.getLong(si)
            }
        }
        return name to size
    }

    private fun upload(context: Context, device: LinkDevice, uri: Uri, way: Way) {
        val (name, size) = nameAndSize(context, uri)
        require(isAudioName(name)) { "Choose a supported audio file." }
        require(size in 1..MAX_BYTES) { "The file must have a known size up to 1 GB." }
        context.contentResolver.openInputStream(uri)?.use { input ->
            val id = post(way, device, "/files/start", JSONObject().put("name", name).put("size", size)).getString("id")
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
                post(way, device, "/files/chunk", JSONObject().put("id", id).put("index", index++)
                    .put("data", encrypt(buffer, count, device.key)))
            }
            require(sent == size) { "File size changed." }
            post(way, device, "/files/finish", JSONObject().put("id", id))
        } ?: error("Could not open the file.")
    }

    suspend fun send(context: Context, device: LinkDevice, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(enabled) { "Turn on audio file sharing first." }
            val near = network(device)
            if (near != null) {
                upload(context, device, uri, near)
            } else {
                val line = LinkBluetooth.connect(context, device)
                    ?: error("Couldn't reach ${device.name}. Open Ciel on it, on this network, or pair the two in Bluetooth settings.")
                line.use { socket ->
                    val input = socket.inputStream.buffered()
                    upload(context, device, uri) { method, path, body ->
                        LinkWire.ask(input, socket.outputStream, device, method, path, body)
                    }
                }
            }
        }
    }
}
