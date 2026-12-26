package com.sademuzik.player.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import com.sademuzik.player.R
import com.sademuzik.player.data.Art
import com.sademuzik.player.data.Song
import com.sademuzik.player.data.SongIndex
import com.sademuzik.player.data.Store
import com.sademuzik.player.data.formatTime
import com.sademuzik.player.playback.PlayerClient
import com.sademuzik.player.playback.Playing
import com.sademuzik.player.playback.Sleep
import com.sademuzik.player.playback.SleepTimer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Calma konumu; yalnizca ekran gorunurken ve calarken yoklanir. */
@Composable
private fun rememberPosition(player: PlayerClient, playing: Playing): MutableLongState {
    val position = remember { mutableLongStateOf(player.position()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(playing.songId, playing.index, playing.isPlaying, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                position.longValue = player.position()
                delay(300)
            } while (playing.isPlaying)
        }
    }
    return position
}

@Composable
fun MiniPlayer(player: PlayerClient, playing: Playing, onOpen: () -> Unit) {
    val position = rememberPosition(player, playing)
    val line = MaterialTheme.colorScheme.primary
    Row(
        Modifier.navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().height(MiniPlayerHeight - 8.dp)
            .shadow(10.dp, RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onOpen)
            .drawWithContent {
                drawContent()
                val f = if (playing.durationMs > 0) (position.longValue.toFloat() / playing.durationMs).coerceIn(0f, 1f) else 0f
                val h = 2.5.dp.toPx()
                drawRect(line, topLeft = Offset(0f, size.height - h), size = Size(size.width * f, h))
            }.padding(start = 9.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(playing.songId ?: -1, playing.title, Modifier.size(46.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                playing.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            )
            if (playing.artist.isNotEmpty()) Text(
                playing.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PlayPause(playing.isPlaying, player::toggle, Modifier.size(48.dp), 30.dp, Color.Transparent, MaterialTheme.colorScheme.onSurface)
        IconButton(player::next, Modifier.size(48.dp)) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.next), Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PlayPause(isPlaying: Boolean, onClick: () -> Unit, modifier: Modifier, icon: Dp, back: Color, tint: Color) {
    Box(modifier.clip(CircleShape).background(back).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            stringResource(if (isPlaying) R.string.pause else R.string.play), Modifier.size(icon), tint = tint,
        )
    }
}

@Composable
fun PlayerScreen(player: PlayerClient, playing: Playing, index: SongIndex?, onClose: () -> Unit, onMenu: (Song) -> Unit) {
    val context = LocalContext.current
    val songId = playing.songId ?: return
    val song = index?.find(songId)
    val base = MaterialTheme.colorScheme.background
    val plain = Color.hsv(coverHue(playing.title), 0.6f, 0.6f)
    val accent by produceState(plain, songId) {
        value = Art.load(context, songId, Art.SMALL)?.let { Art.accent(it) }?.let(::Color) ?: plain
    }
    val glow by animateColorAsState(accent.copy(alpha = 0.42f).compositeOver(base), tween(500), label = "glow")
    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }

    // Asagi cekince kapanir.
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxSize().graphicsLayer { translationY = drag.value }
            .draggable(
                rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d).coerceAtLeast(0f)) } }, Orientation.Vertical,
                onDragStopped = { v -> if (drag.value > 380f || v > 1800f) onClose() else drag.animateTo(0f) },
            )
            .background(Brush.verticalGradient(0f to glow, 0.72f to base)).systemBarsPadding(),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.close), Modifier.size(32.dp)) }
                    Spacer(Modifier.weight(1f))
                    if (song != null) IconButton({ onMenu(song) }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val controls: @Composable (Modifier) -> Unit = { m ->
                        Controls(player, playing, song, m, { showQueue = true }) { showSleep = true }
                    }
                    if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        BigCover(songId, playing, Modifier.weight(0.8f))
                        controls(Modifier.weight(1.2f))
                    } else Column(Modifier.fillMaxSize()) {
                        BigCover(songId, playing, Modifier.weight(1f))
                        controls(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    if (showQueue) QueueSheet(player, playing) { showQueue = false }
    if (showSleep) SleepSheet { showSleep = false }
}

@Composable
private fun BigCover(songId: Long, playing: Playing, modifier: Modifier) {
    val inset by animateDpAsState(if (playing.isPlaying) 0.dp else 18.dp, label = "cover")
    BoxWithConstraints(modifier.padding(horizontal = 30.dp, vertical = 12.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(Modifier.size(side).padding(inset).shadow(24.dp, RoundedCornerShape(28.dp))) {
            Cover(songId, playing.title, Modifier.fillMaxSize(), Art.LARGE, 28.dp)
        }
    }
}

@Composable
private fun Controls(player: PlayerClient, playing: Playing, song: Song?, modifier: Modifier, onQueue: () -> Unit, onSleep: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val favorite = isFavorite(song)
    val sleep by SleepTimer.state.collectAsStateWithLifecycle()
    Column(modifier.padding(horizontal = 26.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(playing.title, Modifier.basicMarquee(), maxLines = 1, style = MaterialTheme.typography.headlineSmall)
                Text(
                    playing.artist.ifEmpty { stringResource(R.string.unknown_artist) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge, color = dim,
                )
            }
            IconButton({ song?.let(Store::toggleFavorite) }) {
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add), Modifier.size(28.dp),
                    tint = if (favorite) primary else LocalContentColor.current,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Seek(player, playing)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton(player::toggleShuffle) {
                Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), tint = if (playing.shuffle) primary else dim)
            }
            IconButton(player::previous, Modifier.size(60.dp)) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), Modifier.size(42.dp)) }
            PlayPause(playing.isPlaying, player::toggle, Modifier.size(76.dp), 44.dp, primary, MaterialTheme.colorScheme.onPrimary)
            IconButton(player::next, Modifier.size(60.dp)) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next), Modifier.size(42.dp)) }
            IconButton(player::cycleRepeat) {
                val (icon, name) = when (playing.repeat) {
                    Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne to R.string.repeat_one
                    Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat to R.string.repeat_all
                    else -> Icons.Rounded.Repeat to R.string.repeat_off
                }
                Icon(icon, stringResource(name), tint = if (playing.repeat == Player.REPEAT_MODE_OFF) dim else primary)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onSleep) {
                Icon(Icons.Rounded.Bedtime, stringResource(R.string.sleep_timer), tint = if (sleep == Sleep.Off) dim else primary)
                (sleep as? Sleep.At)?.let { at ->
                    val left by produceState(at.elapsedRealtime - SystemClock.elapsedRealtime(), at) {
                        while (true) {
                            value = at.elapsedRealtime - SystemClock.elapsedRealtime()
                            delay(1000)
                        }
                    }
                    Text(formatTime(left), Modifier.padding(start = 8.dp))
                }
            }
            TextButton(onQueue) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = dim)
                Text(stringResource(R.string.queue), Modifier.padding(start = 8.dp), color = dim)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Seek(player: PlayerClient, playing: Playing) {
    val position = rememberPosition(player, playing)
    var dragged by remember(playing.songId, playing.index) { mutableStateOf<Float?>(null) }
    val duration = playing.durationMs.coerceAtLeast(1).toFloat()
    val value = (dragged ?: position.longValue.toFloat()).coerceIn(0f, duration)
    val on = MaterialTheme.colorScheme.onBackground
    val state = remember(duration) { SliderState(value = value, trackRange = 0f..duration) }
    SideEffect { state.value = value }
    Slider(
        state, { dragged = it },
        onValueChangeFinished = {
            dragged?.let { player.seekTo(it.toLong()); position.longValue = it.toLong() }
            dragged = null
        },
        enabled = playing.durationMs > 0,
        thumb = {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (dragged != null) 20.dp else 14.dp).background(on, CircleShape))
            }
        },
        track = {
            val f = (value / duration).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(on.copy(alpha = 0.18f))) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(on))
            }
        },
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelMedium
        val dim = MaterialTheme.colorScheme.onSurfaceVariant
        Text(formatTime(value.toLong()), style = style, color = dim)
        Text(formatTime(playing.durationMs), style = style, color = dim)
    }
}
