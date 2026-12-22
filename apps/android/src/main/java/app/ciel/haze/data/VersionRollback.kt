package app.ciel.haze.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.RequiresApi
import app.ciel.haze.BuildConfig
import app.ciel.haze.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Installs an older Ciel. Android refuses to install an older copy of an app over a newer one, so Ciel
 * downloads and checks the release, saves it to Downloads, and leaves the uninstall and install to the person.
 * Kept apart from [AppUpdateChecker]'s own download so the update prompt never shows a rollback's progress.
 */
object VersionRollback {
    data class Release(val version: String, val pageUrl: String, val asset: AppUpdateChecker.UpdateAsset)

    sealed interface Releases {
        data object Loading : Releases
        data class Loaded(val releases: List<Release>) : Releases
        data class Failed(val rateLimited: Boolean) : Releases
    }

    sealed interface Step {
        data object Idle : Step
        data class Downloading(val version: String, val fraction: Float) : Step
        data class Saved(val version: String, val fileName: String) : Step
        data class Failed(val version: String, val message: String) : Step
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var cancelled = false
    @Volatile private var call: Call? = null

    private val _releases = MutableStateFlow<Releases>(Releases.Loading)
    val releases = _releases.asStateFlow()

    private val _step = MutableStateFlow<Step>(Step.Idle)
    val step = _step.asStateFlow()

    /** Saving to Downloads without a storage permission needs MediaStore's Downloads, Android 10 and up. */
    val savesToDownloads = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun load() {
        _releases.value = Releases.Loading
        scope.launch {
            _releases.value = runCatching {
                val request = Request.Builder().url(AppUpdateChecker.RECENT_RELEASES_URL).build()
                Http.client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val limited = response.code == 429 ||
                            (response.code == 403 && response.header("X-RateLimit-Remaining") == "0")
                        return@runCatching Releases.Failed(limited)
                    }
                    val body = response.body?.string() ?: return@runCatching Releases.Failed(false)
                    val list = AppUpdateChecker.json.parseToJsonElement(body) as? JsonArray
                        ?: return@runCatching Releases.Failed(false)
                    Releases.Loaded(
                        AppUpdateChecker.findRollbacks(
                            list,
                            Build.SUPPORTED_ABIS.toList(),
                            BuildConfig.UPDATE_APK_PREFIX,
                            AppUpdateChecker.nightly.value,
                            BuildConfig.VERSION_CODE,
                            BuildConfig.VERSION_NAME,
                        ).mapNotNull { c ->
                            val page = c.release["html_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                            Release(c.version, page, c.asset ?: return@mapNotNull null)
                        },
                    )
                }
            }.getOrElse { Releases.Failed(false) }
        }
    }

    fun start(context: Context, release: Release) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        cancelled = false
        _step.value = Step.Downloading(release.version, 0f)
        job = scope.launch {
            val dir = File(app.cacheDir, "rollback").apply { mkdirs() }
            val partial = File(dir, "ciel-${release.version}.apk.part")
            dir.listFiles()?.forEach { if (it != partial) it.delete() }
            _step.value = try {
                if (!AppUpdateChecker.transfer(
                        release.asset.url,
                        partial,
                        isCancelled = { cancelled },
                        onCall = { call = it },
                        onProgress = { _step.value = Step.Downloading(release.version, it) },
                    )
                ) {
                    Step.Idle
                } else {
                    val failure = verify(app, release, partial)
                    if (failure != null) {
                        partial.delete()
                        Step.Failed(release.version, failure)
                    } else {
                        val name = "Ciel-${release.version}.apk"
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException("Couldn't save to Downloads")
                        saveToDownloads(app, partial, name)
                        partial.delete()
                        Step.Saved(release.version, name)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cancelled) Step.Idle else Step.Failed(release.version, e.message ?: app.getString(R.string.rollback_load_failed))
            }
        }
    }

    /** Null when the file is the release it claims to be, from the same developer as this Ciel. */
    private fun verify(context: Context, release: Release, file: File): String? {
        AppUpdateChecker.verifyDownload(release.asset.size, release.asset.sha256, file)?.let { return it }
        val archive = runCatching { context.packageManager.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
        if (!AppUpdateChecker.isExpectedPackage(archive?.packageName, context.packageName)) {
            return "Downloaded APK is not ${context.packageName}"
        }
        // Android checks no signature after an uninstall, so an unreadable one fails here.
        if (AppUpdateChecker.signedLikeInstalled(context, file) != true) {
            return context.getString(R.string.rollback_signature_mismatch)
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToDownloads(context: Context, file: File, name: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Couldn't save to Downloads")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: throw IOException("Couldn't save to Downloads")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun cancel() {
        cancelled = true
        call?.cancel()
        job?.cancel()
        _step.value = Step.Idle
    }

    fun reset() {
        if (job?.isActive != true) _step.value = Step.Idle
    }

    /** Opens Ciel's page in system settings, where the person taps Uninstall themselves. */
    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
