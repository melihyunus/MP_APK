package com.sademuzik.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sademuzik.player.R
import com.sademuzik.player.data.FAVORITES
import com.sademuzik.player.data.Song
import com.sademuzik.player.data.Store
import com.sademuzik.player.playback.PlayerClient
import com.sademuzik.player.playback.Playing
import com.sademuzik.player.playback.Sleep
import com.sademuzik.player.playback.SleepTimer

@Composable
fun isFavorite(song: Song?): Boolean {
    val playlists by Store.playlists.collectAsStateWithLifecycle()
    return remember(playlists, song) {
        song != null && playlists.any { p -> p.id == FAVORITES && p.songs.any { it.path == song.path || it.id == song.id } }
    }
}

@Composable
private fun Action(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, Modifier.padding(start = 18.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(player: PlayerClient, menu: SongMenu, onClose: () -> Unit) {
    val song = menu.song
    var choosing by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val favorite = isFavorite(song)
    val playlists by Store.playlists.collectAsStateWithLifecycle()
    if (creating) {
        NameDialog(stringResource(R.string.new_playlist), "", stringResource(R.string.create), onClose) {
            Store.createPlaylist(it, listOf(song))
            onClose()
        }
        return
    }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.id, song.title, Modifier.size(52.dp))
                Column(Modifier.padding(start = 16.dp)) {
                    Text(song.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    if (song.artist.isNotEmpty()) Text(
                        song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()
            if (choosing) {
                Action(Icons.Rounded.Add, stringResource(R.string.new_playlist)) { creating = true }
                playlists.filter { it.id != FAVORITES }.forEach { p ->
                    Action(Icons.AutoMirrored.Rounded.QueueMusic, p.name) { Store.addTo(p.id, listOf(song)); onClose() }
                }
            } else {
                Action(Icons.Rounded.SkipNext, stringResource(R.string.play_next)) { player.playNext(song); onClose() }
                Action(Icons.Rounded.AddToQueue, stringResource(R.string.add_to_queue)) { player.enqueue(song); onClose() }
                Action(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                ) { Store.toggleFavorite(song); onClose() }
                Action(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist)) { choosing = true }
                if (menu.playlistId != null && menu.playlistId != FAVORITES) {
                    Action(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.remove_from_playlist)) {
                        Store.removeFrom(menu.playlistId, song)
                        onClose()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(player: PlayerClient, playing: Playing, onClose: () -> Unit) {
    val queue by player.queue.collectAsStateWithLifecycle()
    val start = remember { queue.indexOfFirst { it.index == playing.index }.coerceAtLeast(0) }
    ModalBottomSheet(onClose) {
        Text(stringResource(R.string.queue), Modifier.padding(start = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall)
        LazyColumn(state = rememberLazyListState(start), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(queue, key = { it.index }) { e ->
                val now = e.index == playing.index
                Row(
                    Modifier.fillMaxWidth().clickable { player.jumpTo(e.index) }.padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(e.songId, e.title, Modifier.size(42.dp), corner = 8.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(
                            e.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                            color = if (now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        if (e.artist.isNotEmpty()) Text(
                            e.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (now) Spacer(Modifier.size(48.dp))
                    else IconButton({ player.removeAt(e.index) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.remove_from_queue), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSheet(onClose: () -> Unit) {
    val state by SleepTimer.state.collectAsStateWithLifecycle()
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Text(stringResource(R.string.sleep_timer), Modifier.padding(start = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall)
            listOf(15, 30, 45, 60).forEach { m ->
                Action(Icons.Rounded.Bedtime, stringResource(R.string.sleep_minutes, m)) { SleepTimer.minutes(m); onClose() }
            }
            Action(Icons.Rounded.MusicNote, stringResource(R.string.sleep_end)) { SleepTimer.state.value = Sleep.EndOfSong; onClose() }
            if (state != Sleep.Off) Action(Icons.Rounded.Close, stringResource(R.string.sleep_off)) { SleepTimer.state.value = Sleep.Off; onClose() }
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, action: String, onCancel: () -> Unit, onDone: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            OutlinedTextField(value, { value = it }, Modifier.focusRequester(focus), singleLine = true, label = { Text(stringResource(R.string.playlist_name)) })
        },
        confirmButton = { TextButton({ onDone(value.text) }, enabled = value.text.isNotBlank()) { Text(action) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
