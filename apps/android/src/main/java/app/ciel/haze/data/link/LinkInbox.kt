// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import app.ciel.haze.download.DownloadStore
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.UUID

/** Audio files arriving from a paired device, saved in Music/Ciel where local songs are found. */
internal object LinkInbox {
    private const val AT_ONCE = 4
    private const val IDLE_MS = 10 * 60_000L

    /** A file being written: kept out of sight until [keep], removed by [drop]. */
    private class Target(val stream: OutputStream, val keep: () -> Unit, val drop: () -> Unit)

    private class Arriving(val from: String, val target: Target, val size: Long) {
        var got = 0L
        var next = 0
        var heard = SystemClock.elapsedRealtime()
    }

    private val arriving = HashMap<String, Arriving>()

    @Synchronized
    fun handle(path: String, body: String, from: LinkDevice): Pair<Int, String> {
        if (!LinkFiles.enabled) return 403 to "file sharing is off"
        return runCatching {
            val json = JSONObject(body)
            when (path) {
                "/files/start" -> start(json, from)
                "/files/chunk" -> chunk(json, from)
                else -> finish(json, from)
            }
        }.fold({ 200 to it.toString() }, { 400 to (it.message ?: "transfer failed") })
    }

    private fun start(json: JSONObject, from: LinkDevice): JSONObject {
        val now = SystemClock.elapsedRealtime()
        arriving.filterValues { now - it.heard > IDLE_MS }.keys.toList().forEach(::drop)
        check(arriving.size < AT_ONCE) { "Too many files at once" }
        val name = json.getString("name")
        val size = json.getLong("size")
        require(LinkFiles.isAudioName(name)) { "That isn't an audio file" }
        require(size in 1..LinkFiles.MAX_BYTES) { "The file is too large" }
        val context = LinkHub.appContext
        DownloadStore.requireTransferSpace(context, size)
        val id = UUID.randomUUID().toString()
        arriving[id] = Arriving(from.id, open(context, name), size)
        return JSONObject().put("id", id)
    }

    private fun mine(json: JSONObject, from: LinkDevice): Pair<String, Arriving> {
        val id = json.getString("id")
        val one = arriving[id]?.takeIf { it.from == from.id } ?: error("No such transfer")
        return id to one
    }

    private fun chunk(json: JSONObject, from: LinkDevice): JSONObject {
        val (id, one) = mine(json, from)
        require(json.getInt("index") == one.next) { "A piece is missing" }
        val bytes = LinkFiles.decrypt(json.getString("data"), from.key)
        if (one.got + bytes.size > one.size) {
            drop(id)
            error("The file is larger than it said")
        }
        one.target.stream.write(bytes)
        one.got += bytes.size
        one.next++
        one.heard = SystemClock.elapsedRealtime()
        return JSONObject()
    }

    private fun finish(json: JSONObject, from: LinkDevice): JSONObject {
        val (id, one) = mine(json, from)
        if (one.got != one.size) {
            drop(id)
            error("The file didn't arrive whole")
        }
        arriving.remove(id)
        one.target.stream.close()
        one.target.keep()
        return JSONObject()
    }

    private fun drop(id: String) {
        val one = arriving.remove(id) ?: return
        runCatching { one.target.stream.close() }
        runCatching { one.target.drop() }
    }

    private fun mimeOf(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "m4a", "alac" -> "audio/mp4"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "wav" -> "audio/x-wav"
        "ogg", "opus" -> "audio/ogg"
        "aiff", "aif" -> "audio/x-aiff"
        else -> "audio/mpeg"
    }

    private fun open(context: Context, name: String): Target {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name))
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/${DownloadStore.FOLDER}")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri: Uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Android won't store this file in Music")
            val stream = resolver.openOutputStream(uri) ?: error("Couldn't write $name")
            return Target(
                stream,
                keep = { resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) },
                drop = { resolver.delete(uri, null, null) },
            )
        }
        @Suppress("DEPRECATION")
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), DownloadStore.FOLDER)
        check(folder.isDirectory || folder.mkdirs()) { "Allow storage access to receive files" }
        val dot = name.lastIndexOf('.')
        var file = File(folder, name)
        var number = 2
        while (file.exists()) file = File(folder, "${name.substring(0, dot)} (${number++})${name.substring(dot)}")
        val part = File(folder, ".${file.name}.part")
        return Target(
            part.outputStream(),
            keep = {
                check(part.renameTo(file)) { "Couldn't finish writing ${file.name}" }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            },
            drop = { part.delete() },
        )
    }
}
