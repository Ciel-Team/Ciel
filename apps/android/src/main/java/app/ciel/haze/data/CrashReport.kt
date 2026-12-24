package app.ciel.haze.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File

/**
 * Leaves the reason for a crash in Downloads, so it can be sent on from a phone that has no computer
 * beside it, even when the app never gets as far as its first screen.
 */
object CrashReport {

    fun install(context: Context) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { save(context, "Thread ${thread.name}\n${error.stackTraceToString()}") }
            before?.uncaughtException(thread, error)
        }
        runCatching { saveLastNativeCrash(context) }
            .onFailure { android.util.Log.w("CrashReport", "Could not save the last crash", it) }
    }

    /** A crash in native code, or a freeze, never reaches the handler above. Android keeps it. */
    private fun saveLastNativeCrash(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val prefs = context.getSharedPreferences("crash_report", Context.MODE_PRIVATE)
        val saved = prefs.getLong("saved", 0)
        // All the new ones: a freeze on a later start must not hide the crash before it.
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 16)
            .filter {
                it.timestamp > saved &&
                    (it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || it.reason == ApplicationExitInfo.REASON_ANR)
            }
            .take(4)
        if (exits.isEmpty()) return
        // Marked first: if reading them goes wrong, it must not go wrong again on every start.
        prefs.edit().putLong("saved", exits.maxOf { it.timestamp }).commit()
        save(
            context,
            exits.joinToString("\n\n") { exit ->
                val trace = exit.traceInputStream?.use { readable(it.readBytes()) }.orEmpty()
                "Exit ${exit.reason}, status ${exit.status}: ${exit.description}\n$trace"
            },
        )
    }

    private fun save(context: Context, reason: String) {
        val name = "Ciel-crash-${System.currentTimeMillis()}.txt"
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        val text = scrub("Ciel $version, Android ${Build.VERSION.SDK_INT}, ${Build.MODEL}\n$reason")
        // shortcut: below Android 10, the app's own folder; use the media store once a permission exists.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            File(context.getExternalFilesDir(null), name).writeText(text)
            return
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
    }

    /** The text inside Android's binary record of a native crash: signal, libraries and functions. */
    internal fun readable(record: ByteArray): String {
        // A plain loop: a regular expression over a record this long froze the start of the app.
        val text = StringBuilder()
        var start = 0
        for (i in 0..record.size) {
            if (i < record.size && record[i] >= ' '.code && record[i] <= '~'.code) continue
            if (i - start >= 4) {
                if (text.isNotEmpty()) text.append('\n')
                text.append(String(record, start, i - start, Charsets.US_ASCII))
            }
            start = i + 1
        }
        return text.toString()
    }

    internal fun scrub(text: String): String = text.replace(Regex("""\?[^\s"')\]]+"""), "?…")
}
