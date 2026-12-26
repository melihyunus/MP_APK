package com.sademuzik.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sademuzik.player.Content
import com.sademuzik.player.MainViewModel
import com.sademuzik.player.R
import com.sademuzik.player.data.*
import com.sademuzik.player.playback.Playing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ColumnScope.Home(
    vm: MainViewModel, c: Content, playing: Playing, bottom: Dp,
    tab: Int, onTab: (Int) -> Unit, onOpen: (String) -> Unit, onMenu: (SongMenu) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val change: (String) -> Unit = { text = it; vm.query.value = it }
    LaunchedEffect(Unit) { vm.query.value = text }
    BackHandler(text.isNotEmpty()) { change(""); focus.clearFocus() }

    Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(text, change, Modifier.weight(1f))
        SortMenu()
    }
    if (text.isBlank()) {
        Row(Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            listOf(R.string.songs, R.string.playlists, R.string.artists).forEachIndexed { i, name ->
                Text(
                    stringResource(name),
                    Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onTab(i) }.padding(vertical = 6.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (tab == i) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                )
            }
        }
        when (tab) {
            0 -> SongList(vm, c.all, playing, bottom, onMenu)
            1 -> Playlists(c, bottom, onOpen)
            else -> Artists(c, bottom, onOpen)
        }
    } else {
        val found by vm.found.collectAsStateWithLifecycle()
        val list = found ?: return
        if (list.isEmpty()) Message(stringResource(R.string.no_results))
        else SongList(vm, list, playing, bottom, onMenu, buttons = false)
    }
}

@Composable
fun SearchField(text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    BasicTextField(
        text, onChange, modifier.height(48.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Normal),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() },
    ) { field ->
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                if (text.isEmpty()) Text(stringResource(R.string.search), color = MaterialTheme.colorScheme.onSurfaceVariant)
                field()
            }
            if (text.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) }
        }
    }
}

@Composable
private fun SortMenu() {
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sort by Store.sort.collectAsStateWithLifecycle()
    val hide by Store.hideShort.collectAsStateWithLifecycle()
    val check: @Composable (Boolean) -> Unit = { if (it) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
    Box {
        IconButton({ open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort)) }
        DropdownMenu(open, { open = false }) {
            listOf(
                SortBy.NAME to R.string.sort_name, SortBy.NEWEST to R.string.sort_newest,
                SortBy.ARTIST to R.string.sort_artist, SortBy.DURATION to R.string.sort_duration,
            ).forEach { (by, name) ->
                DropdownMenuItem({ Text(stringResource(name)) }, { Store.setSort(by); open = false }, trailingIcon = { check(sort == by) })
            }
            HorizontalDivider()
            DropdownMenuItem({ Text(stringResource(R.string.hide_short)) }, { Store.setHideShort(!hide) }, trailingIcon = { check(hide) })
            HorizontalDivider()
            DropdownMenuItem({ Text(stringResource(R.string.share_log)) }, {
                open = false
                scope.launch {
                    runCatching { context.startActivity(withContext(Dispatchers.IO) { EventLog.shareIntent() }) }
                        .onFailure { EventLog.error("Gunluk paylasilamadi", it) }
                }
            })
        }
    }
}

@Composable
private fun SongList(
    vm: MainViewModel, songs: List<Song>, playing: Playing, bottom: Dp,
    onMenu: (SongMenu) -> Unit, buttons: Boolean = true, playlistId: String? = null, sortable: Boolean = true,
) {
    if (songs.isEmpty()) {
        Message(stringResource(R.string.empty_title), stringResource(R.string.empty_text))
        return
    }
    val state = rememberLazyListState()
    val sort by Store.sort.collectAsStateWithLifecycle()
    // Siralama degisince basa don; ekrana donuste yeri koru.
    var lastSort by rememberSaveable { mutableStateOf(sort) }
    LaunchedEffect(songs) { if (sortable && lastSort != sort) { lastSort = sort; state.scrollToItem(0) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = state, contentPadding = PaddingValues(bottom = bottom)) {
            if (buttons) item(contentType = "head") {
                PlayButtons(songs.size, { vm.player.playInOrder(songs) }, { vm.player.shuffle(songs) }) {
                    Text(songCount(songs.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(songs.size, key = { songs[it].id }, contentType = { "song" }) { i ->
                val s = songs[i]
                SongRow(s, s.id == playing.songId, playing.isPlaying, { vm.player.play(songs, i) }, { onMenu(SongMenu(s, playlistId)) })
            }
        }
        FastScroller(state, if (buttons) 1 else 0, songs.size, bottom) { i ->
            val s = songs.getOrNull(i)
            val key = if (sortable && sort == SortBy.ARTIST) s?.artist else s?.title
            key?.firstOrNull()?.uppercase() ?: "–"
        }
    }
}

@Composable
private fun Playlists(c: Content, bottom: Dp, onOpen: (String) -> Unit) {
    val playlists by Store.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = bottom)) {
        items(playlists, key = { it.id }) { p ->
            val songs = remember(p, c) { c.index.resolve(p.songs) }
            val favorites = p.id == FAVORITES
            EntryRow(
                if (favorites) stringResource(R.string.favorites) else p.name, songCount(songs.size),
                icon = if (favorites) Icons.Rounded.Favorite else null, cover = songs.firstOrNull(),
            ) { onOpen(PLAYLIST + p.id) }
            if (favorites) EntryRow(stringResource(R.string.recent), songCount(c.recent.size), Icons.Rounded.Schedule) { onOpen(RECENT) }
        }
        item { EntryRow(stringResource(R.string.new_playlist), null, Icons.Rounded.Add) { creating = true } }
    }
    if (creating) NameDialog(stringResource(R.string.new_playlist), "", stringResource(R.string.create), { creating = false }) {
        creating = false
        onOpen(PLAYLIST + Store.createPlaylist(it))
    }
}

@Composable
private fun Artists(c: Content, bottom: Dp, onOpen: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = bottom)) {
        items(c.artists, key = { "a" + it.name }) { a ->
            EntryRow(
                a.name.ifEmpty { stringResource(R.string.unknown_artist) }, songCount(a.songs.size), Icons.Rounded.Person, round = true,
            ) { onOpen(ARTIST + a.name) }
        }
    }
}

@Composable
private fun EntryRow(title: String, subtitle: String?, icon: ImageVector?, cover: Song? = null, round: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = if (round) CircleShape else RoundedCornerShape(12.dp)
        if (icon == null && cover != null) Cover(cover.id, cover.title, Modifier.size(56.dp), corner = 12.dp)
        else Box(Modifier.size(56.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(icon ?: Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Playlist, son eklenenler ya da bir sanatcinin sarkilari. */
@Composable
fun Detail(
    vm: MainViewModel, key: String, c: Content, playing: Playing, bottom: Dp,
    onBack: () -> Unit, onOpen: (String) -> Unit, onMenu: (SongMenu) -> Unit,
) {
    val playlists by Store.playlists.collectAsStateWithLifecycle()
    val id = key.removePrefix(PLAYLIST).takeIf { key.startsWith(PLAYLIST) }
    val playlist = playlists.find { it.id == id }
    if (id != null && playlist == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val songs = remember(key, playlist, c) {
        when {
            playlist != null -> c.index.resolve(playlist.songs).distinctBy { it.id }
            key == RECENT -> c.recent
            else -> c.artists.find { it.name == key.removePrefix(ARTIST) }?.songs.orEmpty()
        }
    }
    val title = when {
        id == FAVORITES -> stringResource(R.string.favorites)
        playlist != null -> playlist.name
        key == RECENT -> stringResource(R.string.recent)
        else -> key.removePrefix(ARTIST).ifEmpty { stringResource(R.string.unknown_artist) }
    }
    var more by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
        Text(title, Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
        if (playlist != null) {
            IconButton({ onOpen(PICK + playlist.id) }) { Icon(Icons.Rounded.Add, stringResource(R.string.add_songs)) }
            if (id != FAVORITES) Box {
                IconButton({ more = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(more, { more = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.rename)) }, { more = false; renaming = true })
                    DropdownMenuItem({ Text(stringResource(R.string.delete_playlist)) }, { more = false; deleting = true })
                }
            }
        }
    }
    if (songs.isEmpty() && playlist != null) {
        Message(stringResource(R.string.playlist_empty), button = stringResource(R.string.add_songs)) { onOpen(PICK + playlist.id) }
    } else SongList(vm, songs, playing, bottom, onMenu, playlistId = id, sortable = false)

    if (renaming && playlist != null) {
        NameDialog(stringResource(R.string.rename), playlist.name, stringResource(R.string.save), { renaming = false }) {
            renaming = false
            Store.renamePlaylist(playlist.id, it)
        }
    }
    if (deleting && playlist != null) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.delete_playlist)) },
        text = { Text(stringResource(R.string.delete_playlist_q, playlist.name)) },
        confirmButton = { TextButton({ deleting = false; Store.deletePlaylist(playlist.id) }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Listeye sarki secme; secimler "Bitti" deyince eklenir. */
@Composable
fun PickSongs(id: String, c: Content, bottom: Dp, onDone: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val playlists by Store.playlists.collectAsStateWithLifecycle()
    val have = remember(playlists, c) { playlists.find { it.id == id }?.let { c.index.resolve(it.songs) }.orEmpty().mapTo(HashSet()) { it.id } }
    val songs = remember(text, c) { c.all.search(text) }
    val chosen = remember(picked) { picked.toHashSet() }
    Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onDone) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) }
        Text(stringResource(R.string.add_songs), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.headlineSmall)
        Button({ Store.addTo(id, picked.mapNotNull { c.index.find(it) }); onDone() }, enabled = picked.isNotEmpty()) {
            Text(stringResource(R.string.done) + if (picked.isEmpty()) "" else " (${picked.size})")
        }
    }
    SearchField(text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp))
    LazyColumn(contentPadding = PaddingValues(bottom = bottom)) {
        items(songs, key = { it.id }) { s ->
            val already = s.id in have
            Row(
                Modifier.fillMaxWidth()
                    .clickable(enabled = !already, role = Role.Checkbox) { picked = if (s.id in chosen) picked - s.id else picked + s.id }
                    .padding(start = 20.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(s.id, s.title, Modifier.size(46.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    if (s.artist.isNotEmpty()) Text(
                        s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(already || s.id in chosen, null, enabled = !already)
            }
        }
    }
}
