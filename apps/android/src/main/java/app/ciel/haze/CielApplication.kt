package app.ciel.haze

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import app.ciel.haze.auth.AuthStore
import app.ciel.haze.data.DebugLog
import app.ciel.haze.data.Http
import app.ciel.haze.data.YouTubeThumbnailFallback
import app.ciel.haze.data.lyrics.LyricsTranslation
import app.ciel.haze.ui.player.AndroidPlayerHost
import app.ciel.haze.ui.player.PlayerPlatform
import app.ciel.haze.data.canvas.CanvasCache
import app.ciel.haze.data.smb.SmbCoverFetcher
import app.ciel.haze.data.webdav.WebDavCoilAuth
import app.ciel.haze.data.canvas.SpotifyToken
import app.ciel.haze.data.spotify.SpotifyLibrary
import app.ciel.haze.playback.AudioCache
import app.ciel.haze.playback.LastPlayed
import app.ciel.haze.playback.BoundedContextPersistence
import app.ciel.haze.playback.OriginalVersion
import app.ciel.haze.data.innertube.Innertube
import app.ciel.haze.data.innertube.AndroidStreamHooks
import app.ciel.haze.data.listentogether.ListenTogether
import app.ciel.haze.data.scrobbling.LastFM
import app.ciel.haze.data.scrobbling.ScrobbleRetry
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.SearchHistory
import app.ciel.haze.ui.theme.accentInk
import app.ciel.haze.data.sources.SourceRegistry
import app.ciel.haze.data.stats.ArtistFacts
import app.ciel.haze.data.stats.ListeningStats
import app.ciel.haze.data.stats.RadioStore
import app.ciel.haze.data.stats.TasteProfile
import app.ciel.haze.download.Downloads
import app.ciel.haze.download.PlaylistSync
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class CielApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    init {
        if (!BuildConfig.DEBUG) System.setProperty("slf4j.internal.verbosity", "ERROR")
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        // Here and not in onCreate, so that a crash while the libraries start up is caught too.
        app.ciel.haze.data.CrashReport.install(this)
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        app.ciel.haze.ui.icons.SfIcons.installGlyphs()
        app.ciel.haze.ui.icons.SymbolMotion.paint = { it.accentInk() }
        app.ciel.haze.data.AppleCharts.store = java.io.File(filesDir, "chart_matches.json")
        app.ciel.haze.data.YtMusicRepository.discoveryOn = {
            runCatching { app.ciel.haze.data.sources.SourceResolver.youTubeOn() }.getOrDefault(true)
        }
        app.ciel.haze.ai.TasteFeedback.init(this)
        app.ciel.haze.ai.AiModels.init(this)
        AndroidStreamHooks.installEarly()
        PlayerPlatform.install(AndroidPlayerHost(this))
        app.ciel.haze.ui.screens.SpeedDialSetting.enabled = AppSettings.homeSpeedDial
        kotlin.concurrent.thread(name = "ciel-account-load") {
            app.ciel.haze.auth.CielAccounts.load(this)
            app.ciel.haze.auth.NeteaseAccount.load(this)
        }
        app.ciel.haze.ui.AppUi.install(app.ciel.haze.ui.AndroidAppUiHost)
        if (BuildConfig.DEBUG) {
            DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
                when (level) {
                    'D' -> android.util.Log.d(tag, message, error)
                    'I' -> android.util.Log.i(tag, message, error)
                    'W' -> android.util.Log.w(tag, message, error)
                    else -> android.util.Log.e(tag, message, error)
                }
            }
        } else {
            androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
            java.util.logging.LogManager.getLogManager().reset()
            java.util.logging.Logger.getLogger("").level = java.util.logging.Level.OFF
        }
        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            SpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, SpotifyToken.clientToken()) }
        }
        LyricsTranslation.cacheDir = cacheDir
        authStore = AuthStore(this)
        val backgroundInit = thread(name = "startup-init") {
            SourceRegistry.init(this)
            AndroidStreamHooks.initInnerTubeX(this)
            CanvasCache.init(this)
        }
        val restoredSession = authStore.activeSession
        if (restoredSession != null && authStore.activeAccountId == null) {
            authStore.select(restoredSession.accountId, restoredSession.activeProfileId)
        }
        authStore.cookie = restoredSession?.cookie
        Innertube.cookie = restoredSession?.cookie
        val guest = getSharedPreferences(GUEST_PREFS, MODE_PRIVATE)
        guest.getString(KEY_GUEST_VISITOR, null)?.let(Innertube::restoreGuestVisitorData)
        Innertube.onGuestVisitorData = { guest.edit().putString(KEY_GUEST_VISITOR, it).apply() }
        if (restoredSession != null) {
            restoredSession.profiles.firstOrNull { it.profileId == restoredSession.activeProfileId }
                ?.let { Innertube.selectChannel(it.pageId, it.dataSyncId, it.authUser) }
            CoroutineScope(Dispatchers.IO).launch { Innertube.ensureSessionScope() }
        }
        AppSettings.init(this, authStore)
        // The artist picker's grid loads behind the splash, so it is full by the time onboarding reaches it.
        if (!AppSettings.onboardingComplete.value) app.ciel.haze.ui.onboarding.ArtistPool.want(app.ciel.haze.ui.onboarding.START_ARTISTS)
        app.ciel.haze.data.AppUpdateChecker.init(this)
        ScrobbleRetry.install(this)
        app.ciel.haze.playback.karaoke.KaraokeDevice.install(this)
        app.ciel.haze.playback.smart.AutomixModels.install(this)
        app.ciel.haze.data.sources.addon.AddonAuth.init(this)
        app.ciel.haze.playback.audio.LosslessOutput.init(this)
        if (!BuildConfig.APPLICATION_ID.endsWith(".tv")) {
            app.ciel.haze.connect.LanConnect.init(this)
            // The TV starts Link from its own activity, as its own kind of device.
            app.ciel.haze.data.link.LinkHub.init(this, "phone")
            app.ciel.haze.data.link.LinkRelay.connect()
        }
        ListenTogether.init(this)
        SearchHistory.init(this)
        LastPlayed.init(this)
        BoundedContextPersistence.init(this)
        app.ciel.haze.playback.PartyPersonalQueueStash.init(this)
        OriginalVersion.init(this)
        val recordInit = thread(name = "startup-records") {
            Downloads.init(this)
        }
        ListeningStats.init(this)
        TasteProfile.init(this)
        RadioStore.init(this)
        ArtistFacts.init(this)
        AudioCache.init(this)
        SpotifyToken.init(this)
        if (AppSettings.consumeVersionUpdate(BuildConfig.VERSION_CODE)) {
            SingletonImageLoader.get(this).let { loader ->
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }
        recordInit.join()
        PlaylistSync.init(this)
        app.ciel.haze.data.backup.DriveBackup.init(this)
        app.ciel.haze.data.customization.ProfileSync.start(this)
        initLastfm()
        app.ciel.haze.data.presence.AndroidPresence.install(this)
        backgroundInit.join()
        CoroutineScope(Dispatchers.IO).launch {
            Downloads.reclaimOrphanedPackages(this@CielApplication)
            Downloads.reclaimOrphanedArtwork(this@CielApplication)
        }
        ScrobbleRetry.flushAsync()
    }

    private val coilHttpClient: OkHttpClient by lazy {
        Http.transportClient.newBuilder()
            .dispatcher(okhttp3.Dispatcher())
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "Ciel/${BuildConfig.VERSION_NAME} (Android; +https://ciel.party)",
                        )
                        .build(),
                )
            }
            .build()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(WebDavCoilAuth())
                add(YouTubeThumbnailFallback())
                add(app.ciel.haze.ai.ArtworkUpscaleInterceptor())
                add(SmbCoverFetcher.Factory())
                add(SvgDecoder.Factory())
                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .crossfade(200)
            .allowHardware(!emulatedGpu)
            .build()

    private val emulatedGpu: Boolean by lazy {
        listOf("/vendor/lib64", "/vendor/lib", "/system/lib64", "/system/lib")
            .any { java.io.File("$it/egl/libEGL_emulation.so").exists() }
    }

    private fun initLastfm() {
        val sessionKey = AppSettings.lastfmSessionKey.value
        if (sessionKey.isBlank()) return
        val endpoint = AppSettings.lastfmEndpoint.value.ifBlank { LastFM.DEFAULT_API_ENDPOINT }
        val apiKey = AppSettings.lastfmApiKey.value.trim()
        val secret = AppSettings.lastfmSecret.value.trim()
        if (apiKey.isBlank() || secret.isBlank()) return
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
        )
    }

    companion object {
        lateinit var authStore: AuthStore
            private set

        private const val GUEST_PREFS = "innertube_guest"
        private const val KEY_GUEST_VISITOR = "visitor_data"
    }
}
