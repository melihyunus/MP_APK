package com.sademuzik.player.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sademuzik.player.MainActivity
import com.sademuzik.player.MainViewModel
import com.sademuzik.player.R
import com.sademuzik.player.data.Library
import com.sademuzik.player.data.LibraryState
import com.sademuzik.player.data.Song

const val RECENT = "recent"
const val PLAYLIST = "playlist:"
const val ARTIST = "artist:"
const val PICK = "pick:"
val MiniPlayerHeight = 72.dp

/** Bir sarkinin uc nokta menusu; listeden acildiysa o listeden cikarma secenegi de olur. */
data class SongMenu(val song: Song, val playlistId: String? = null)

@Composable
fun AppRoot(vm: MainViewModel) {
    val library by Library.state.collectAsStateWithLifecycle()
    val content by vm.content.collectAsStateWithLifecycle()
    val playing by vm.player.playing.collectAsStateWithLifecycle()
    val openRequest by vm.openRequest.collectAsStateWithLifecycle()
    var stack by rememberSaveable { mutableStateOf(listOf<String>()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf<SongMenu?>(null) }
    val holder = rememberSaveableStateHolder()

    LaunchedEffect(openRequest) {
        if (openRequest == MainActivity.OPEN_RECENT) {
            playerOpen = false
            stack = listOf(RECENT)
            vm.openRequest.value = null
        }
    }
    val pop: () -> Unit = { stack = stack.dropLast(1) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            when (library) {
                LibraryState.NeedsPermission -> PermissionScreen()
                LibraryState.Failed ->
                    Message(stringResource(R.string.scan_error), button = stringResource(R.string.retry), onClick = Library::refresh)
                else -> content?.let { c ->
                    BackHandler(stack.isNotEmpty(), pop)
                    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        if (playing.songId != null) MiniPlayerHeight + 20.dp else 12.dp
                    val top = stack.lastOrNull()
                    holder.SaveableStateProvider(top ?: "home") {
                        Column(Modifier.fillMaxSize().statusBarsPadding()) {
                            when {
                                top == null -> Home(vm, c, playing, bottom, tab, { tab = it }, { stack = stack + it }) { menu = it }
                                top.startsWith(PICK) -> PickSongs(top.removePrefix(PICK), c, bottom, pop)
                                else -> Detail(vm, top, c, playing, bottom, pop, { stack = stack + it }) { menu = it }
                            }
                        }
                    }
                }
            }
        }

        if (playing.songId != null) {
            AnimatedVisibility(
                !playerOpen, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(150)), exit = fadeOut(tween(150)),
            ) { MiniPlayer(vm.player, playing) { playerOpen = true } }
            AnimatedVisibility(
                playerOpen, enter = slideInVertically(tween(280)) { it }, exit = slideOutVertically(tween(240)) { it },
            ) {
                BackHandler { playerOpen = false }
                PlayerScreen(vm.player, playing, content?.index, onClose = { playerOpen = false }, onMenu = { menu = SongMenu(it) })
            }
        }
    }
    menu?.let { SongMenuSheet(vm.player, it) { menu = null } }
}

@Composable
private fun PermissionScreen() {
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { asked = true; Library.refresh() }
    Message(stringResource(R.string.perm_title), stringResource(R.string.perm_text), stringResource(R.string.perm_button)) {
        // Iki kez reddedilince Android bir daha sormaz; ayarlari ac.
        val blocked = asked && (context as? Activity)?.shouldShowRequestPermissionRationale(Library.audioPermission) == false
        if (blocked) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        } else {
            launcher.launch(
                if (Build.VERSION.SDK_INT >= 33) arrayOf(Library.audioPermission, Manifest.permission.POST_NOTIFICATIONS)
                else arrayOf(Library.audioPermission)
            )
        }
    }
}
