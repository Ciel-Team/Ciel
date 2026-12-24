package app.ciel.haze.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import app.ciel.haze.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import app.ciel.haze.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.icons.tintIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.YtMusicRepository
import app.ciel.haze.data.model.HomeShelf
import app.ciel.haze.data.model.LibraryPage
import app.ciel.haze.data.model.ShelfItem
import app.ciel.haze.data.model.UiState
import app.ciel.haze.data.settings.LibrarySort
import app.ciel.haze.ui.AppUi
import app.ciel.haze.ui.icons.CielIcons
import app.ciel.haze.ui.icons.Glyphs
import app.ciel.haze.ui.components.LIBRARY_GRID_SPACING
import app.ciel.haze.ui.components.MessageState
import app.ciel.haze.ui.components.PAGE_GUTTER
import app.ciel.haze.ui.components.PullToRefresh
import app.ciel.haze.ui.components.SHELF_CARD_WIDTH
import app.ciel.haze.ui.components.libraryGrid
import app.ciel.haze.ui.components.librarySkeleton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.ciel.haze.ui.components.SearchField
import app.ciel.haze.ui.components.contextClick
import app.ciel.haze.ui.components.longPressMenuClickable
import org.jetbrains.compose.resources.pluralStringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onShowAll: (HomeShelf) -> Unit,
    replay: @Composable () -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    links: List<LibraryLink>,
    deviceItems: List<ShelfItem>,
    showTitle: Boolean = true,
    /** Your saves on this phone, shown in the same rows when you're signed out. */
    ownShelves: List<HomeShelf> = emptyList(),
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val onDevice = stringResource(Res.string.on_device)
    val newPlaylistLabel = stringResource(Res.string.new_playlist)
    val importSpotifyLabel = stringResource(Res.string.import_spotify)
    val recentlyAddedLabel = stringResource(Res.string.library_recently_added)
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            if (showTitle) {
                item {
                    Text(
                        text = stringResource(Res.string.library),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                    )
                }
            }
            val shelves = if (signedIn) (state as? UiState.Success)?.data?.shelves.orEmpty() else ownShelves.filter { it.items.isNotEmpty() }
            val kinds = shelves.filter { it.title in CHIP_SHELVES }.sortedBy { CHIP_SHELVES.indexOf(it.title) }
            if (kinds.isNotEmpty()) item(key = "kinds") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                ) {
                    kinds.forEach { kind ->
                        HomeChipItem(kind.title, selected = kind.title == chosen) {
                            chosen = kind.title.takeIf { it != chosen }
                        }
                    }
                }
            }
            val only = kinds.firstOrNull { it.title == chosen }
            if (only != null) {
                val items = if (only.title == PLAYLISTS) only.pinnedFirst(pinnedPlaylists).items else only.items
                coverGrid("only", only.title, items, onShelfItemClick, onShelfItemLongPress)
                return@LazyColumn
            }
            item(key = "replay") { replay() }
            val playlists = (shelves.firstOrNull { it.title == PLAYLISTS } ?: HomeShelf(PLAYLISTS, emptyList()))
                .pinnedFirst(pinnedPlaylists)
            fun row(title: String, icon: ImageVector, logo: DrawableResource? = null, open: () -> Unit) =
                LibraryLink(ShelfItem(title, "", null, null, null), icon, logo, open)
            val rows = buildList {
                add(row(PLAYLISTS, shelfGlyph(PLAYLISTS)) { onShowAll(playlists) })
                shelves.filter { it.title != PLAYLISTS }.forEach { shelf -> add(row(shelf.title, shelfGlyph(shelf.title)) { onShowAll(shelf) }) }
                addAll(links)
                add(row(newPlaylistLabel, CielIcons.Plus, open = onNewPlaylist))
                onImportSpotifyPlaylist?.let { add(row(importSpotifyLabel, CielIcons.Download, Res.drawable.spotify_logo, it)) }
            }
            item(key = "links") { LibraryLinkList(links = rows, onClick = onShelfItemClick) }
            if (signedIn && state is UiState.Loading) librarySkeleton()
            else if (signedIn && state is UiState.Error) item {
                MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
            } else {
                val albums = shelves.firstOrNull { it.title == "Albums" }?.items.orEmpty()
                val recent = (playlists.items.zip(albums) { a, b -> listOf(a, b) }.flatten() +
                    playlists.items.drop(albums.size) + albums.drop(playlists.items.size)).take(RECENT_COUNT)
                coverGrid("recent", recentlyAddedLabel, recent, onShelfItemClick, onShelfItemLongPress)
            }
            coverGrid("device", onDevice, deviceItems.take(DEVICE_COUNT), onShelfItemClick, onShelfItemLongPress)
            if (!signedIn) {
                item {
                    MessageState(
                        message = stringResource(Res.string.library_sign_in_description),
                        actionLabel = stringResource(Res.string.sign_in),
                        onAction = onSignIn,
                    )
                }
            }
        }
    }
}

private const val RECENT_COUNT = 12

private const val DEVICE_COUNT = 8

private fun LazyListScope.coverGrid(
    key: String,
    title: String,
    items: List<ShelfItem>,
    onClick: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "$key:title") { SectionHeader(title = title) }
    val keys = shelfCardKeys(items)
    items(items.indices.chunked(2), key = { pair -> "$key:" + keys[pair.first()] }) { pair ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 18.dp),
        ) {
            pair.forEach { index ->
                val item = items[index]
                ShelfCard(
                    item = item,
                    onClick = { onClick(item) },
                    onLongPress = { onLongPress(item) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

private fun shelfGlyph(title: String): ImageVector = when (title) {
    PLAYLISTS -> Glyphs.QueueMusic
    "Albums" -> Glyphs.Album
    "Artists" -> Glyphs.Mic
    "Subscriptions" -> Glyphs.Person
    "Podcasts" -> Glyphs.Headphones
    else -> Glyphs.LibraryMusic
}

data class LibraryLink(
    val item: ShelfItem,
    val icon: ImageVector,
    val logo: DrawableResource? = null,
    val onOpen: (() -> Unit)? = null,
)

@Composable
private fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    Column(Modifier.padding(top = 4.dp, bottom = 22.dp)) {
        links.forEachIndexed { index, link ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable { link.onOpen?.invoke() ?: onClick(link.item) }
                    .padding(horizontal = PAGE_GUTTER),
            ) {
                if (link.logo != null) {
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE).tintIcon(),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                Text(
                    text = link.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = CielIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (index < links.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = PAGE_GUTTER + LINK_ICON_SIZE + LINK_ICON_GAP),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

private val LINK_ICON_SIZE = 23.dp
private val LINK_ICON_GAP = 16.dp

@Composable
private fun PlaylistShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onShowAll: () -> Unit,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val creationCards: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
            NewShelfCard(
                icon = CielIcons.Plus,
                label = stringResource(Res.string.new_playlist),
                subtitle = stringResource(Res.string.saved_to_youtube_music),
                onClick = onNewPlaylist,
            )
            if (onImportSpotifyPlaylist != null) {
                NewShelfCard(
                    icon = CielIcons.Download,
                    label = stringResource(Res.string.import_spotify),
                    subtitle = stringResource(Res.string.import_spotify_subtitle),
                    onClick = onImportSpotifyPlaylist,
                    logo = Res.drawable.spotify_logo,
                )
            }
        }
    }

    val hasPlaylists = shelf.items.isNotEmpty()

    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
        leadingCard = if (!hasPlaylists) creationCards else null,
        trailingCard = if (hasPlaylists) creationCards else null,
    )
}

private const val LIBRARY_ROW_MAX_ITEMS = 5

@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    trailingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val extraCount = (if (leadingCard != null) 1 else 0) + (if (trailingCard != null) 1 else 0)
    val visibleItems = shelf.items.take((LIBRARY_ROW_MAX_ITEMS - extraCount).coerceAtLeast(0))
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { shelf.items.size + extraCount > LIBRARY_ROW_MAX_ITEMS },
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            flingBehavior = ScrollableDefaults.flingBehavior(),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
            trailingCard?.let { card -> item(key = "trailing") { card() } }
        }
    }
}

internal fun shelfCardKeys(items: List<ShelfItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val base = "card:" + (item.browseId ?: item.videoId ?: item.title)
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base#$count"
    }
}

@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
    asList: Boolean = false,
    onViewChange: (Boolean) -> Unit = {},
    sort: @Composable () -> Unit = {},
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    var query by rememberSaveable(shelf.title) { mutableStateOf("") }
    val sortedShelf = shelf.pinnedFirst(pinnedPlaylists).sortedForLibrary(librarySort)
    val shown = sortedShelf.items.matching(query)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (asList) 1 else grid.columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(if (asList) 12.dp else 20.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        ) {
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onSubmit = {},
                    placeholder = stringResource(Res.string.library_search_hint),
                )
            }
            item(key = "tools", span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pluralStringResource(Res.plurals.library_item_count, shown.size, shown.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    sort()
                    IconButton(onClick = { onViewChange(!asList) }) {
                        Icon(
                            if (asList) CielIcons.GridView else Glyphs.QueueMusic,
                            contentDescription = stringResource(if (asList) Res.string.show_as_grid else Res.string.show_as_list),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (onNewPlaylist != null && query.isBlank()) {
                item(key = "leading") {
                    val label = stringResource(Res.string.new_playlist)
                    if (asList) {
                        LibraryListRow(label, stringResource(Res.string.saved_to_youtube_music), onNewPlaylist) {
                            Icon(CielIcons.Plus, contentDescription = null, modifier = Modifier.align(Alignment.Center))
                        }
                    } else {
                        NewShelfCard(
                            icon = CielIcons.Plus,
                            label = label,
                            subtitle = stringResource(Res.string.saved_to_youtube_music),
                            onClick = onNewPlaylist,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            items(shown, key = { it.browseId ?: it.title }) { item ->
                if (asList) {
                    LibraryListRow(item.title, item.subtitle, { onItemClick(item) }, { onItemLongPress(item) }) {
                        ShelfArt(item)
                    }
                } else {
                    ShelfCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = { onItemLongPress(item) },
                        modifier = Modifier.fillMaxWidth(),
                        isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryListRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    art: @Composable BoxScope.() -> Unit,
) {
    // No Surface behind the page, so the row names its own colour: the default is black.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .longPressMenuClickable(onClick = onClick, onLongClick = onLongClick)
                .contextClick(onLongClick),
        ) {
            Box(Modifier.size(56.dp), content = art)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The items a Library search keeps: [query] in the title or in the line under it. */
internal fun List<ShelfItem>.matching(query: String): List<ShelfItem> {
    val wanted = query.trim()
    if (wanted.isEmpty()) return this
    return filter { it.title.contains(wanted, ignoreCase = true) || it.subtitle.contains(wanted, ignoreCase = true) }
}

private fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    if (pinned.isEmpty()) return this
    val byId = items.filter { it.browseId != null }.associateBy { it.browseId }
    val pinnedItems = pinned.mapNotNull { byId[it] }
    if (pinnedItems.isEmpty()) return this
    val pinnedSet = pinnedItems.toSet()
    return copy(items = pinnedItems + items.filter { it !in pinnedSet })
}

private fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF
private val CHIP_SHELVES = listOf(PLAYLISTS, "Albums", "Artists")
