package app.ciel.haze.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.ciel.haze.R
import app.ciel.haze.data.canvas.CANVAS_UA
import app.ciel.haze.data.imports.ImportList
import app.ciel.haze.data.imports.allSongs
import app.ciel.haze.data.imports.expiredCookies
import app.ciel.haze.data.imports.parseLists
import app.ciel.haze.data.imports.parseSongs
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.spotify.SpotifyImporter
import app.ciel.haze.data.web.QuietWebChromeClient
import app.ciel.haze.data.web.disposeWebView
import app.ciel.haze.ui.PlaylistSave
import app.ciel.haze.ui.components.IosButton
import app.ciel.haze.ui.components.IosOutlinedButton
import app.ciel.haze.ui.icons.SfIcons
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * A service whose own site Ciel reads playlists from, with the script of the same name in
 * `assets/imports`. The scripts are ciel-pc's, unchanged.
 */
enum class ImportService(
    val key: String,
    val title: String,
    val url: String,
    val origin: String,
    /** Where its sign-in keeps cookies. */
    val cookieUrls: List<String>,
) {
    APPLE(
        "apple",
        "Apple Music",
        "https://music.apple.com/",
        "https://music.apple.com",
        listOf("https://music.apple.com", "https://idmsa.apple.com"),
    ),
    DEEZER(
        "deezer",
        "Deezer",
        "https://www.deezer.com/channels/explore",
        "https://www.deezer.com",
        listOf("https://www.deezer.com", "https://account.deezer.com", "https://auth.deezer.com"),
    ),
    QOBUZ(
        "qobuz",
        "Qobuz",
        "https://play.qobuz.com/",
        "https://play.qobuz.com",
        listOf("https://play.qobuz.com", "https://www.qobuz.com"),
    ),
}

private class SignedOut : Exception()

/** The service's page, and the questions waiting on it. All of it runs on the main thread. */
private class ServicePage {
    var view: WebView? = null
    var signedIn by mutableStateOf(false)
    private var number = 0
    private val waiting = mutableMapOf<Int, CompletableDeferred<JsonObject>>()

    fun heard(message: String) {
        val said = runCatching { Json.parseToJsonElement(message).jsonObject }.getOrNull() ?: return
        val asked = (said["number"] as? JsonPrimitive)?.intOrNull ?: return
        // Question 0 is the one that looks whether you are in.
        if (asked == 0) {
            if (status(said) == 200) signedIn = true
            return
        }
        waiting.remove(asked)?.complete(said)
    }

    fun look() {
        view?.evaluateJavascript("window.ciel && window.ciel(0, 'me', {})", null)
    }

    suspend fun ask(operation: String, variables: JsonObject = JsonObject(emptyMap())): JsonObject {
        val asked = ++number
        val reply = CompletableDeferred<JsonObject>()
        waiting[asked] = reply
        view?.evaluateJavascript("window.ciel($asked, ${JsonPrimitive(operation)}, $variables)", null)
        val said = withTimeoutOrNull(45_000) { reply.await() }
        waiting.remove(asked)
        return when (said?.let(::status)) {
            200 -> said.getValue("body").jsonObject
            401 -> {
                signedIn = false
                throw SignedOut()
            }
            else -> error("no answer")
        }
    }

    private fun status(said: JsonObject) = (said["status"] as? JsonPrimitive)?.intOrNull
}

/** Playlists and liked songs from a service besides Spotify, each read through its own site. */
@Composable
fun ImportScreen(
    onCreate: suspend (name: String, songs: List<Song>) -> PlaylistSave,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var picked by rememberSaveable { mutableStateOf<ImportService?>(null) }
    val service = picked
    if (service == null) {
        Column(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding),
        ) {
            SettingsGroup {
                ImportService.entries.forEachIndexed { place, one ->
                    if (place > 0) RowDivider()
                    SettingsRow(icon = SfIcons.Link, title = one.title, onClick = { picked = one })
                }
            }
        }
    } else {
        BackHandler { picked = null }
        key(service) { ServiceImport(service, onCreate, modifier.padding(contentPadding)) }
    }
}

@Composable
private fun ServiceImport(
    service: ImportService,
    onCreate: suspend (name: String, songs: List<Song>) -> PlaylistSave,
    modifier: Modifier,
) {
    val supported = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }
    if (!supported) {
        Text(stringResource(R.string.import_webview_old), modifier.padding(20.dp))
        return
    }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val page = remember { ServicePage() }
    var popup by remember { mutableStateOf<WebView?>(null) }
    // Counts the times the page was thrown away, to make it anew.
    var generation by remember { mutableIntStateOf(0) }
    var lists by remember { mutableStateOf<List<ImportList>?>(null) }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun nameOf(list: ImportList) = when (list.id) {
        "liked" -> resources.getString(R.string.import_liked_songs)
        "library" -> resources.getString(R.string.import_library_songs)
        else -> list.name
    }

    val noAnswer = stringResource(R.string.import_no_answer, service.title)
    LaunchedEffect(page.signedIn, generation) {
        if (!page.signedIn) {
            lists = null
            while (!page.signedIn) {
                delay(2_000)
                page.look()
            }
            return@LaunchedEffect
        }
        try {
            lists = parseLists(page.ask("lists"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SignedOut) {
            // The page shows again, to sign in on.
        } catch (e: Exception) {
            status = noAnswer
        }
    }

    suspend fun import(wanted: List<ImportList>) {
        var made = 0
        var failed = 0
        var missing = 0
        var unsaved = 0
        var refused = false
        for ((place, list) in wanted.withIndex()) {
            val label = "${place + 1}/${wanted.size}"
            status = resources.getString(R.string.import_reading, label, service.title)
            val tracks = try {
                allSongs { from ->
                    val asked = buildJsonObject {
                        put("id", list.id)
                        put("from", from)
                    }
                    parseSongs(page.ask("songs", asked))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SignedOut) {
                // What was saved stays.
                failed += wanted.size - place
                break
            } catch (e: Exception) {
                failed++
                continue
            }
            val (songs, missed) = SpotifyImporter.resolveToSongs(tracks) { done, total ->
                status = resources.getString(R.string.spotify_import_matching, done, total)
            }
            if (songs.isEmpty()) {
                failed++
                // shortcut: five or more songs and no match reads as YouTube Music refusing;
                // ask it directly if that turns out wrong.
                if (tracks.size >= 5) {
                    failed += wanted.size - place - 1
                    break
                }
                continue
            }
            missing += missed.size
            val saved = onCreate(nameOf(list), songs)
            unsaved += saved.unsaved
            made++
            if (saved.refused) {
                // This one is on the phone; the rest would fare no better.
                refused = true
                failed += wanted.size - place - 1
                break
            }
        }
        status = buildString {
            append(resources.getString(R.string.import_done, made, wanted.size))
            if (missing > 0) append(' ').append(resources.getString(R.string.import_missing, missing))
            if (unsaved > 0) append(' ').append(resources.getString(R.string.import_unsaved, unsaved))
            if (failed > 0) append(' ').append(resources.getString(R.string.import_lists_failed, failed))
            if (refused) append(' ').append(resources.getString(R.string.import_refused))
        }
    }

    Box(modifier.fillMaxSize()) {
        // The page stays while the lists show: it is what reads them.
        Column {
            if (!page.signedIn) {
                Text(
                    listOfNotNull(status, stringResource(R.string.import_sign_in, service.title))
                        .joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            key(generation) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        servicePage(context, service, page, onPopup = { popup = it }, onGone = {
                            popup = null
                            page.signedIn = false
                            generation++
                        })
                    },
                    // Matching thousands of songs outlasts the screen timeout.
                    update = { it.keepScreenOn = busy },
                    onRelease = ::disposeWebView,
                )
            }
        }
        if (page.signedIn) {
            val shown = lists
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Row(
                            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IosButton(
                                enabled = !busy && chosen.isNotEmpty(),
                                onClick = {
                                    val wanted = shown.orEmpty().filter { it.id in chosen }
                                    busy = true
                                    // shortcut: leaving the screen stops it; move it into
                                    // the view model if that bites.
                                    scope.launch {
                                        try {
                                            import(wanted)
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            ) { Text(stringResource(R.string.import_selected, chosen.size)) }
                            val every = shown != null && chosen.size == shown.size
                            IosOutlinedButton(
                                enabled = !busy && shown != null,
                                onClick = {
                                    chosen = if (every) emptySet() else shown.orEmpty().map { it.id }.toSet()
                                },
                            ) { Text(stringResource(if (every) R.string.clear else R.string.select_all)) }
                            IosOutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    signOut(service, page.view) {
                                        page.signedIn = false
                                        chosen = emptySet()
                                        status = null
                                        generation++
                                    }
                                },
                            ) { Text(stringResource(R.string.disconnect)) }
                        }
                        val said = listOfNotNull(
                            status,
                            stringResource(R.string.import_stay).takeIf { busy },
                        )
                        if (said.isNotEmpty()) {
                            Text(
                                said.joinToString(" "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                    }
                    items(shown.orEmpty(), key = { it.id }) { list ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    chosen = if (list.id in chosen) chosen - list.id else chosen + list.id
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Checkbox(checked = list.id in chosen, onCheckedChange = null)
                            AsyncImage(
                                model = list.picture,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Text(
                                nameOf(list),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        popup?.let { window ->
            BackHandler { popup = null }
            key(window) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { window },
                    onRelease = ::disposeWebView,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun browser(context: Context) = WebView(context).apply {
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    // The sites' desktop players are what the scripts read.
    settings.userAgentString = CANVAS_UA
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

private class HttpsOnly(private val gone: () -> Unit) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.url.scheme != "https"

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        disposeWebView(view)
        gone()
        return true
    }
}

/** The service's site, with its script, a way for it to answer and room for pop-ups. */
@SuppressLint("RequiresFeature")
private fun servicePage(
    context: Context,
    service: ImportService,
    page: ServicePage,
    onPopup: (WebView?) -> Unit,
    onGone: () -> Unit,
): WebView = browser(context).apply {
    val script = context.assets.open("imports/${service.key}.js").bufferedReader().use { it.readText() }
    // Both are kept to the service's own origin.
    WebViewCompat.addWebMessageListener(this, "ipc", setOf(service.origin)) { _, message, _, isMainFrame, _ ->
        if (isMainFrame) message.data?.let(page::heard)
    }
    WebViewCompat.addDocumentStartJavaScript(this, script, setOf(service.origin))
    // A sign-in may open a window of its own and wait for it to answer.
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.setSupportMultipleWindows(true)
    webChromeClient = object : QuietWebChromeClient() {
        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            val window = browser(view.context)
            window.webViewClient = HttpsOnly { onPopup(null) }
            window.webChromeClient = object : QuietWebChromeClient() {
                override fun onCloseWindow(closed: WebView) = onPopup(null)
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = window
            resultMsg.sendToTarget()
            onPopup(window)
            return true
        }
    }
    webViewClient = HttpsOnly {
        page.view = null
        onGone()
    }
    page.view = this
    loadUrl(service.url)
}

/** Ends this service's sign-in and no other: the app's sign-ins share one cookie store. */
private fun signOut(service: ImportService, view: WebView?, done: () -> Unit) {
    val cookies = CookieManager.getInstance()
    for (url in service.cookieUrls) {
        expiredCookies(url.substringAfter("://"), cookies.getCookie(url))
            .forEach { cookies.setCookie(url, it) }
        WebStorage.getInstance().deleteOrigin(url)
    }
    cookies.flush()
    view?.evaluateJavascript("localStorage.clear(); sessionStorage.clear()") { done() } ?: done()
}
