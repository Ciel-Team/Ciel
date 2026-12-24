package app.ciel.haze.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import app.ciel.haze.data.stats.ArtistFacts
import app.ciel.haze.data.intelligence.Suggest
import app.ciel.haze.ui.icons.Glyphs
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import app.ciel.haze.ui.icons.SfIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import app.ciel.haze.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import app.ciel.haze.R
import app.ciel.haze.data.model.PlaylistPrivacy
import app.ciel.haze.data.model.ROW_ART_PX
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.UserPlaylist
import app.ciel.haze.data.model.artworkAt
import app.ciel.haze.ui.components.thumbnailBorder
import app.ciel.haze.ui.icons.CielIcons
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    playlists: List<UserPlaylist>,
    loading: Boolean,
    onAdd: (List<UserPlaylist>) -> Unit,
    onCreate: (String, PlaylistPrivacy) -> Unit,
    onDismiss: () -> Unit,
    song: Song? = null,
    startCreating: Boolean = false,
    offline: Boolean = false,
    headerTitle: String? = null,
    songs: List<Song> = emptyList(),
    onDescribe: (() -> Unit)? = null,
) {
    var creating by remember { mutableStateOf(startCreating) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(query) { listState.scrollToItem(0) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val closeAfter: (() -> Unit) -> Unit = { action ->
        if (!closing) {
            closing = true
            action()
            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RectangleShape,
        modifier = Modifier.sheetGlass(RoundedCornerShape(0.dp)),
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        BackHandler {
            if (creating && !startCreating) creating = false else closeAfter {}
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            if (creating) {
                NewPlaylistForm(
                    onBack = if (startCreating) null else ({ creating = false }),
                    onClose = { closeAfter {} },
                    onCreate = { name, privacy -> closeAfter { onCreate(name, privacy) } },
                    offline = offline,
                )
                onDescribe?.let { describe ->
                    ActionRow(
                        icon = SfIcons.AutoAwesome,
                        label = stringResource(R.string.studio_describe_instead),
                        onClick = { closeAfter { describe() } },
                    )
                }
            } else {
                SheetTopBar(
                    leadingIcon = SfIcons.Close,
                    leadingDescription = stringResource(R.string.close),
                    onLeading = { closeAfter {} },
                    confirmDescription = if (selected.isEmpty()) {
                        stringResource(R.string.add_to_playlist)
                    } else {
                        pluralStringResource(R.plurals.add_to_playlists_count, selected.size, selected.size)
                    },
                    confirmEnabled = selected.isNotEmpty(),
                    onConfirm = { closeAfter { onAdd(playlists.filter { it.playlistId in selected }) } },
                )
                if (songs.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.queue_selected_count, songs.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                } else if (song != null) {
                    SheetTrackHeader(song, title = headerTitle)
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }
                SheetHeading(
                    stringResource(if (song != null || songs.isNotEmpty()) R.string.add_to_playlist else R.string.your_playlists)
                        .uppercase(LocalLocale.current.platformLocale),
                )

                ActionRow(
                    icon = CielIcons.Plus,
                    label = stringResource(R.string.new_playlist),
                    onClick = { creating = true },
                )

                when {
                    loading && playlists.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    playlists.isEmpty() -> Text(
                        text = stringResource(R.string.no_playlists_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                    )

                    else -> {
                        PlaylistSearchField(query = query, onQueryChange = { query = it })
                        val shown = remember(playlists, query) { filterPlaylists(playlists, query) { it.title } }
                        if (shown.isEmpty()) {
                            Text(
                                text = stringResource(R.string.no_playlists_match, query.trim()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                            )
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f),
                            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
                        ) {
                            items(shown, key = { it.playlistId }) { playlist ->
                                val ticked = playlist.playlistId in selected
                                PlaylistRow(
                                    playlist = playlist,
                                    selected = ticked,
                                    onClick = {
                                        selected = if (ticked) selected - playlist.playlistId else selected + playlist.playlistId
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Glyphs.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.find_a_playlist),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Glyphs.Close,
                    contentDescription = stringResource(R.string.clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetTopBar(
    leadingIcon: ImageVector,
    leadingDescription: String,
    onLeading: () -> Unit,
    confirmDescription: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    title: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) },
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onLeading) {
            Icon(
                leadingIcon,
                contentDescription = leadingDescription,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        title()
        IconButton(onClick = onConfirm, enabled = confirmEnabled) {
            Icon(
                SfIcons.Check,
                contentDescription = confirmDescription,
                tint = if (confirmEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
            )
        }
    }
}

@Composable
private fun PlaylistRow(playlist: UserPlaylist, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = playlist.thumbnailUrl.artworkAt(ROW_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(7.dp))
                .thumbnailBorder(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.subtitle.isNotBlank()) {
                Text(
                    text = playlist.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = if (selected) Glyphs.CheckCircle else Glyphs.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun NewPlaylistForm(
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    onCreate: (String, PlaylistPrivacy) -> Unit,
    offline: Boolean,
) {
    var name by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val submit: () -> Unit = {
        if (name.isNotBlank()) {
            focusManager.clearFocus()
            onCreate(name, privacy)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SheetTopBar(
            leadingIcon = if (onBack != null) SfIcons.ArrowBack else SfIcons.Close,
            leadingDescription = stringResource(if (onBack != null) R.string.back else R.string.close),
            onLeading = {
                focusManager.clearFocus()
                (onBack ?: onClose)()
            },
            confirmDescription = stringResource(R.string.create_playlist),
            confirmEnabled = name.isNotBlank(),
            onConfirm = submit,
            title = {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.new_playlist),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(
                            if (offline) R.string.saved_on_this_device else R.string.saved_to_youtube_music_account,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        Suggestions(
            Suggest.names(name),
            { name = it },
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 12.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (name.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_name),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            if (name.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { name = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Glyphs.Close,
                        contentDescription = stringResource(R.string.clear_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (!offline) {
            SheetHeading(stringResource(R.string.who_can_see_it).uppercase(LocalLocale.current.platformLocale))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlaylistPrivacy.entries.forEach { option ->
                    PrivacyPill(
                        icon = option.icon,
                        label = option.label,
                        selected = option == privacy,
                        onClick = { privacy = option },
                    )
                }
            }
        }

    }
}

@Composable
internal fun EditPlaylistForm(
    title: String,
    editing: PlaylistEditing,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf(title) }
    var about by remember { mutableStateOf(editing.about) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var dropCover by remember { mutableStateOf(false) }
    var songs by remember { mutableStateOf(editing.songs) }
    LaunchedEffect(Unit) { if (songs.isEmpty()) editing.loadSongs { songs = it } }
    // Each picture once, with its song's title: an album's songs share theirs.
    val artworks = remember(songs) {
        songs.mapNotNull { song -> song.thumbnailUrl.artworkAt(COVER_ART_PX)?.let { song.title to it } }
            .distinctBy { it.second }
    }
    val heard = remember(songs) { songs.map { Suggest.Heard(it.title, it.artist) } }
    // Only genres already looked up: none when the genre setting is off.
    val genres = remember(heard) {
        Suggest.ranked(Suggest.artists(heard).take(5).flatMap(ArtistFacts::genresFor)).map { it.first }
    }
    val focusManager = LocalFocusManager.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            picked = uri
            dropCover = false
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 22.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    SfIcons.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = stringResource(R.string.edit_playlist),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        Row(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = picked ?: editing.cover.takeIf { !dropCover },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(11.dp)),
            )
            Column(Modifier.padding(start = 12.dp)) {
                TextButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                ) {
                    Text(stringResource(R.string.choose_cover))
                }
                if (picked != null || (editing.chosenCover && !dropCover)) {
                    TextButton(
                        onClick = {
                            picked = null
                            dropCover = editing.chosenCover
                        },
                    ) {
                        Text(stringResource(R.string.remove_cover))
                    }
                }
            }
        }

        if (artworks.isNotEmpty()) {
            Text(
                text = stringResource(R.string.cover_from_song),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                items(artworks, key = { it.second }) { (song, art) ->
                    val chosen = picked?.toString() == art
                    AsyncImage(
                        model = art.artworkAt(ROW_ART_PX),
                        contentDescription = song,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                if (chosen) 2.dp else 1.dp,
                                if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable {
                                picked = Uri.parse(art)
                                dropCover = false
                            },
                    )
                }
            }
        }

        val field = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .padding(bottom = 12.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp)
        val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground)
        @Composable
        fun Field(value: String, hint: String, onChange: (String) -> Unit, oneLine: Boolean) {
            Box(field) {
                if (value.isEmpty()) {
                    Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = oneLine,
                    minLines = if (oneLine) 1 else 3,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val chips = Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 12.dp)
        Field(name, stringResource(R.string.playlist_name), { name = it }, oneLine = true)
        Suggestions(Suggest.names(name, heard, genres), { name = it }, chips)
        Field(about, stringResource(R.string.playlist_description), { about = it }, oneLine = false)
        Suggestions(Suggest.sentences(about, heard, genres), { about = it }, chips)
        Text(
            text = stringResource(R.string.cover_stays_here),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 12.dp),
        )
        IosButton(
            onClick = {
                focusManager.clearFocus()
                editing.save(PlaylistEdit(name, about, picked, dropCover))
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
        ) {
            Text(stringResource(R.string.save))
        }
        Spacer(Modifier.height(28.dp))
    }
}

/** How big a song's picture is asked for when it becomes the cover. */
private const val COVER_ART_PX = 544

private val PlaylistPrivacy.icon: ImageVector
    get() = when (this) {
        PlaylistPrivacy.PRIVATE -> Glyphs.Lock
        PlaylistPrivacy.UNLISTED -> Glyphs.Link
        PlaylistPrivacy.PUBLIC -> Glyphs.Public
    }

@Composable
private fun PrivacyPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            )
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = content,
        )
    }
}
