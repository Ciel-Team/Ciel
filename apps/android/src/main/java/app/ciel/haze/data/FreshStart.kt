package app.ciel.haze.data

import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Erases everything Ciel keeps, as on a new install, then starts again at onboarding.
 * Songs saved to the Music folder are outside the app's own storage, so they stay.
 */
fun freshStart(context: Context) {
    val app = context.applicationContext
    // Cleared through the system, so nothing still held in memory is written back.
    File(app.dataDir, "shared_prefs").list().orEmpty().forEach {
        app.getSharedPreferences(it.removeSuffix(".xml"), Context.MODE_PRIVATE).edit().clear().commit()
    }
    val own = app.dataDir.listFiles().orEmpty().filter { it.name != "lib" && it.name != "shared_prefs" }
    (own + app.getExternalFilesDirs(null).filterNotNull() + listOfNotNull(app.externalCacheDir))
        .forEach { it.deleteRecursively() }
    app.startActivity(
        app.packageManager.getLaunchIntentForPackage(app.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
    // The old process holds the old state in memory; the new start must not see it.
    Runtime.getRuntime().exit(0)
}
