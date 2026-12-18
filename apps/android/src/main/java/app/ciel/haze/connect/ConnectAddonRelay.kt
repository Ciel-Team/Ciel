package app.ciel.haze.connect

import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.BuildConfig
import app.ciel.haze.data.Http
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.sources.addon.AddonAuth
import app.ciel.haze.data.sources.addon.AddonClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

/** Runs only requests for enabled sources on an already paired Connect session. */
internal object ConnectAddonRelay {
    private val client = Http.transportClient.newBuilder().followRedirects(false).followSslRedirects(false)
        .callTimeout(40, TimeUnit.SECONDS).build()
    private val slots = Semaphore(8)
    private val manifests = ConcurrentHashMap<String, AddonClient>()
    private const val MAX_BODY = 4_000_000L

    internal fun matches(raw: String, base: String): Boolean {
        val url = raw.toHttpUrlOrNull() ?: return false
        val root = AddonClient.normalizeBase(base).toHttpUrlOrNull() ?: return false
        if (!url.isHttps || url.host != root.host || url.port != root.port ||
            url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        for (i in 0 until root.querySize) {
            if (url.queryParameterValues(root.queryParameterName(i)).none { it == root.queryParameterValue(i) }) return false
        }
        val prefix = root.encodedPath.trimEnd('/')
        if (url.host == "signature.ciel.party" && prefix.isEmpty())
            return url.encodedPath in setOf("/v1/health", "/v1/signatures")
        if (!url.encodedPath.startsWith("$prefix/")) return false
        return Regex("(?:manifest\\.json|search|stream/[^/]+)").matches(url.encodedPath.removePrefix("$prefix/"))
    }

    suspend fun answer(request: AddonRelayRequest): AddonRelayResponse {
        fun failure(status: Int) = AddonRelayResponse(request.id, status, "")
        if (request.id.length > 128 || request.url.length > 8192) return failure(400)
        val url: HttpUrl = request.url.toHttpUrlOrNull() ?: return failure(400)
        val signature = matches(request.url, "https://signature.ciel.party")
        if (signature && (!AppSettings.signatureApiEnabled.value ||
                AppSettings.normalizeSignatureApiUrl(AppSettings.signatureApiUrl.value) != AppSettings.DEFAULT_SIGNATURE_API_URL)) {
            return failure(403)
        }
        val source = SourceRegistry.configs.value.firstOrNull {
            it.enabled && it.kind == SourceKind.ADDON && matches(request.url, it.baseUrl)
        }
        if (!signature && source == null) return failure(403)
        if (!slots.tryAcquire()) return failure(429)
        try {
            return withContext(Dispatchers.IO) {
                if (!signature && source != null) {
                    if (manifests.size > 64) manifests.clear()
                    val addon = manifests.computeIfAbsent(source.baseUrl) { AddonClient(it) }
                    if (addon.manifest().getOrNull()?.requiresCielAuth != true) return@withContext failure(403)
                }
                var rejected: String? = null
                repeat(2) {
                    val auth = AddonAuth.headersFor(url.host, rejected)
                    val upstream = Request.Builder().url(url).header("Accept", "application/json")
                        .header("User-Agent", "Ciel/v${BuildConfig.VERSION_NAME}")
                        .apply { auth.forEach { (name, value) -> header(name, value) } }.build()
                    val answer = client.newCall(upstream).execute().use { response ->
                        if (response.code == 401 && AddonAuth.refreshableChallenge(response.header("WWW-Authenticate"))) {
                            rejected = auth[AddonAuth.TOKEN_HEADER]
                            return@use null
                        }
                        // Never follow redirects with the phone's proof or return unbounded bodies.
                        if (!response.isSuccessful) return@use failure(response.code)
                        val body = response.body ?: return@use failure(502)
                        val source = body.source()
                        if (source.request(MAX_BODY + 1)) return@use failure(502)
                        AddonRelayResponse(request.id, response.code, source.readUtf8(), response.header("Content-Type"))
                    }
                    if (answer != null) return@withContext answer
                }
                failure(401)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return failure(503)
        } finally {
            slots.release()
        }
    }
}
