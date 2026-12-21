package app.ciel.haze.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ciel.haze.R
import app.ciel.haze.data.AppleCatalogue
import app.ciel.haze.data.AppleCharts
import app.ciel.haze.data.ContentCountries
import app.ciel.haze.data.GuestLibrary
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.model.ArtistRef
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.stats.TasteProfile
import app.ciel.haze.ui.icons.CielIcons
import app.ciel.haze.ui.icons.Icon
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ArtistChoice(val artist: ArtistRef, val photo: String?)

/**
 * The picker's artists, looked up from app start (behind the splash) so the grid is full when the page opens. Each
 * shows as soon as it is found, and more are looked up as the user picks.
 */
internal object ArtistPool {
    val artists = MutableStateFlow<List<ArtistChoice>>(emptyList())
    private val wanted = MutableStateFlow(0)
    private var job: Job? = null

    fun want(count: Int) {
        wanted.update { maxOf(it, count) }
        if (job?.isActive != true) job = CoroutineScope(Dispatchers.IO).launch { fill() }
    }

    private suspend fun fill() {
        val have = artists.value.map { AppleCatalogue.matchKey(it.artist.name) }.toSet()
        // The charts can be slow or out of reach: the stars below keep the grid full either way.
        val names = (AppleCharts.artistNames(ContentCountries.primary) + FALLBACK_ARTISTS)
            .distinctBy(AppleCatalogue::matchKey)
            .filterNot { AppleCatalogue.matchKey(it) in have }
        names.chunked(LOOKUPS_AT_ONCE).forEach { chunk ->
            wanted.first { it > artists.value.size }
            coroutineScope {
                chunk.forEach { name ->
                    launch {
                        val found = AppleCharts.findArtist(name) ?: return@launch
                        val choice = ArtistChoice(ArtistRef(found.title, found.browseId), found.thumbnailUrl)
                        artists.update { list -> if (list.any { it.artist.browseId == found.browseId }) list else list + choice }
                    }
                }
            }
        }
    }

    private const val LOOKUPS_AT_ONCE = 12
    private val FALLBACK_ARTISTS = listOf(
        "Taylor Swift", "The Weeknd", "Drake", "Bad Bunny", "Billie Eilish", "Ariana Grande", "Ed Sheeran", "Dua Lipa",
        "SZA", "Kendrick Lamar", "Bruno Mars", "Lady Gaga", "Post Malone", "Travis Scott", "Rihanna", "Beyoncé",
        "Coldplay", "Imagine Dragons", "BTS", "BLACKPINK", "Olivia Rodrigo", "Sabrina Carpenter", "Doja Cat",
        "Harry Styles", "Eminem", "Arctic Monkeys", "Linkin Park", "Shakira", "Karol G", "Peso Pluma", "Arijit Singh",
        "Justin Bieber", "Miley Cyrus", "Chappell Roan", "Tyler, The Creator", "Frank Ocean", "Lana Del Rey", "Metallica",
    )
}

/** Cold start: a few artists the user loves seed the personal home shelves until there is listening history. */
@Composable
internal fun ColumnScope.ArtistsPage(onBack: () -> Unit, onNext: () -> Unit, last: Boolean) {
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember {
        mutableStateOf(TasteProfile.seedArtists.value.map { ArtistChoice(it, null) })
    }
    val top by ArtistPool.artists.collectAsState()
    var results by remember { mutableStateOf<List<ArtistChoice>>(emptyList()) }
    val loadingTop = top.isEmpty()
    var searching by remember { mutableStateOf(false) }
    // Artists similar to each pick, newest pick first, the way Spotify grows the grid.
    var related by remember { mutableStateOf<List<Pair<String, List<ArtistChoice>>>>(emptyList()) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(SEARCH_DEBOUNCE_MS)
        results = YtMusicRepository.searchArtists(q).getOrNull().orEmpty()
            .map { ArtistChoice(ArtistRef(it.title, it.browseId), it.thumbnailUrl) }
            .take(MAX_RESULTS)
        searching = false
    }
    // Saved picks keep no picture: take it from the charts or a search once they come in, else look the artist up.
    // Keyed on the grid being ready, not on each artist streaming in, so the lookups aren't restarted before they finish.
    LaunchedEffect(picked.any { it.photo == null }, loadingTop, results) {
        val known = (top + results).associate { it.artist.browseId to it.photo }
        var filled = picked.map { if (it.photo == null) it.copy(photo = known[it.artist.browseId]) else it }
        if (!loadingTop) {
            filled = coroutineScope {
                filled.map { choice ->
                    async {
                        if (choice.photo != null) return@async choice
                        val found = YtMusicRepository.searchArtists(choice.artist.name).getOrNull().orEmpty()
                        choice.copy(photo = (found.firstOrNull { it.browseId == choice.artist.browseId } ?: found.firstOrNull())?.thumbnailUrl)
                    }
                }.awaitAll()
            }
        }
        // Picks may have changed while the lookups ran: only their photos are filled in.
        val photos = filled.associate { it.artist.browseId to it.photo }
        val updated = picked.map { if (it.photo == null) it.copy(photo = photos[it.artist.browseId]) else it }
        if (updated != picked) picked = updated
    }
    val pickedIds = picked.map { it.artist.browseId }.toSet()
    // Usually ready since the splash; each pick asks for a few more.
    LaunchedEffect(picked.size) { ArtistPool.want(START_ARTISTS + picked.size * MORE_PER_PICK) }
    var lastPicked by remember { mutableStateOf<String?>(null) }
    fun toggle(choice: ArtistChoice) {
        val id = choice.artist.browseId
        picked = if (id in pickedIds) {
            related = related.filterNot { it.first == id }
            picked.filterNot { it.artist.browseId == id }
        } else if (picked.size < MAX_PICKS) {
            lastPicked = id
            picked + choice
        } else picked
    }
    LaunchedEffect(lastPicked) {
        val id = lastPicked ?: return@LaunchedEffect
        if (related.any { it.first == id }) return@LaunchedEffect
        val similar = YtMusicRepository.artistLanding(id).getOrNull()?.sections.orEmpty()
            .flatMap { it.items }
            .filter { it.videoId == null && it.browseId?.startsWith("UC") == true && it.browseId != id }
            .distinctBy { it.browseId }
            .take(RELATED_PER_PICK)
            .map { ArtistChoice(ArtistRef(it.title, it.browseId), it.thumbnailUrl) }
        if (similar.isNotEmpty() && picked.any { it.artist.browseId == id }) related = listOf(id to similar) + related
    }

    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.onboarding_artists_title))
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.onboarding_artists_body, picked.size, MAX_PICKS),
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        color = Color.White.copy(alpha = 0.72f),
    )
    Spacer(Modifier.height(18.dp))
    SearchField(query, onChange = { query = it }, onDone = { focusManager.clearFocus() })
    Spacer(Modifier.height(12.dp))
    // Picked artists stay first so they can be removed after the search changes; no search shows the charts.
    val browsing = query.trim().length < 2
    val suggested = if (browsing) related.flatMap { it.second } else emptyList()
    val candidates = (suggested + (if (browsing) top else results))
        .distinctBy { it.artist.browseId ?: it.artist.name }
        .filterNot { it.artist.browseId in pickedIds }
    val shown = picked + candidates
    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(GRID_COLUMNS),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(shown, key = { it.artist.browseId ?: it.artist.name }) { choice ->
                ArtistTile(
                    choice,
                    on = choice.artist.browseId in pickedIds,
                    onClick = { toggle(choice) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(TILE_MOTION_MS, easing = FastOutSlowInEasing),
                        placementSpec = tween(TILE_MOTION_MS, easing = FastOutSlowInEasing),
                        fadeOutSpec = tween(TILE_MOTION_MS / 2, easing = FastOutSlowInEasing),
                    ),
                )
            }
        }
        if (candidates.isEmpty() && (if (browsing) loadingTop else searching)) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(32.dp),
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.5.dp,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = stringResource(if (last) R.string.onboarding_start else R.string.onboarding_next),
        onClick = {
            TasteProfile.setSeedArtists(picked.map { it.artist })
            follow(picked)
            onNext()
        },
        primary = true,
        enabled = picked.size >= MIN_PICKS,
    )
    Spacer(Modifier.height(12.dp))
    PillButton(label = stringResource(R.string.onboarding_skip_sign_in), onClick = onNext, primary = false)
    Spacer(Modifier.height(16.dp))
}

/** Picked artists are followed too: on YouTube Music when signed in, else in your library on this phone. */
private fun follow(picks: List<ArtistChoice>) {
    val ids = picks.mapNotNull { choice -> choice.artist.browseId?.let { it to choice } }
    if (!app.ciel.haze.CielApplication.authStore.isSignedIn) {
        ids.filterNot { (id, _) -> GuestLibrary.isFollowed(id) }.forEach { (id, choice) ->
            GuestLibrary.toggleFollowed(ShelfItem(choice.artist.name, "", choice.photo, videoId = null, browseId = id))
        }
        return
    }
    CoroutineScope(Dispatchers.IO).launch { ids.forEach { (id, _) -> YtMusicRepository.setSubscribed(id, true) } }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    val style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, color = Color.White)
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(stringResource(R.string.onboarding_artists_search), style = style, color = Color.White.copy(alpha = 0.45f))
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ArtistTile(choice: ArtistChoice, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = choice.photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .then(if (on) Modifier.border(3.dp, Color.White, CircleShape) else Modifier),
            )
            if (on) {
                Box(
                    Modifier.size(88.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CielIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = choice.artist.name,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 14.sp,
            fontWeight = FontWeight.W600,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

private const val MIN_PICKS = 3
private const val MAX_PICKS = 12
private const val MAX_RESULTS = 12
internal const val START_ARTISTS = 30
private const val MORE_PER_PICK = 6
private const val GRID_COLUMNS = 3
private const val SEARCH_DEBOUNCE_MS = 300L
private const val RELATED_PER_PICK = 6
private const val TILE_MOTION_MS = 420
