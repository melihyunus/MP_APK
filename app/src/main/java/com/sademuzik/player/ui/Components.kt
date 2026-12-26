package com.sademuzik.player.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sademuzik.player.R
import com.sademuzik.player.data.Art
import com.sademuzik.player.data.Song
import com.sademuzik.player.data.formatTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Kapagi olmayan sarkilar icin isme bagli, hep ayni kalan renk. */
fun coverHue(seed: String): Float = listOf(8f, 28f, 162f, 188f, 212f, 338f, 350f, 140f)[(seed.hashCode() % 8).absoluteValue]

@Composable
fun Cover(songId: Long, seed: String, modifier: Modifier = Modifier, size: Int = Art.SMALL, corner: Dp = 10.dp) {
    val context = LocalContext.current
    val bitmap by produceState(Art.cached(songId, size) ?: Art.cached(songId, Art.SMALL), songId, size) {
        value = Art.cached(songId, size) ?: Art.cached(songId, Art.SMALL)
        Art.load(context, songId, size)?.let { value = it }
    }
    Box(modifier.clip(RoundedCornerShape(corner)), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val hue = coverHue(seed)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color.hsv(hue, 0.45f, 0.72f), Color.hsv(hue, 0.62f, 0.42f)))
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.46f), tint = Color.White.copy(alpha = 0.85f)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(song: Song, active: Boolean, playing: Boolean, onClick: () -> Unit, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val unknown = stringResource(R.string.unknown_artist)
    Row(
        modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onMenu).padding(start = 20.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Cover(song.id, song.title, Modifier.fillMaxSize())
            if (active) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.68f)))
                PlayingBars(playing)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                (song.artist.ifEmpty { unknown }) + "  ·  " + formatTime(song.durationMs),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onMenu) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Calan sarkinin ustundeki uc cubuk; duraklatinca durur (pil harcamaz). */
@Composable
private fun PlayingBars(playing: Boolean) {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing) { while (playing) { delay(260); step++ } }
    Row(Modifier.height(18.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        val shapes = listOf(floatArrayOf(.4f, .9f, .6f), floatArrayOf(.9f, .5f, .8f), floatArrayOf(.6f, 1f, .4f), floatArrayOf(1f, .4f, .7f))
        repeat(3) { i ->
            val h by animateFloatAsState(if (playing) shapes[step % 4][i] else 0.3f, label = "bar")
            Box(Modifier.width(4.dp).fillMaxHeight().graphicsLayer { scaleY = h; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
                .background(Color.White, CircleShape))
        }
    }
}

@Composable
fun PlayButtons(count: Int, onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onShuffle, enabled = count > 0, contentPadding = PaddingValues(start = 16.dp, end = 20.dp)) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.shuffle))
        }
        Spacer(Modifier.width(10.dp))
        FilledTonalButton(onClick = onPlay, enabled = count > 0, contentPadding = PaddingValues(start = 14.dp, end = 20.dp)) {
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.play))
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun songCount(n: Int) = pluralStringResource(R.plurals.song_count, n, n)

@Composable
fun Message(title: String, text: String? = null, button: String? = null, onClick: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 40.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (text != null) Text(
            text, Modifier.padding(top = 10.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (button != null) Button(onClick, Modifier.padding(top = 24.dp)) { Text(button) }
    }
}

/** Uzun listede sag kenardan tutup hizli kaydirma. */
@Composable
fun BoxScope.FastScroller(state: LazyListState, header: Int, count: Int, bottom: Dp, label: (Int) -> String) {
    if (count < 40) return
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val alpha by animateFloatAsState(if (dragging || state.isScrollInProgress) 1f else 0f, label = "scroller")
    val fraction by remember(count) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo.size
            (state.firstVisibleItemIndex.toFloat() / (count + header - visible).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    val thumb = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.toPx() }
    fun moveTo(y: Float) {
        dragY = y.coerceIn(0f, height.toFloat())
        scope.launch { state.scrollToItem(((dragY / height) * (count + header - 1)).toInt().coerceAtLeast(0)) }
    }
    val y = (if (dragging) dragY - thumb / 2 else fraction * (height - thumb)).coerceIn(0f, (height - thumb).coerceAtLeast(0f))
    Box(
        Modifier.align(Alignment.TopEnd).padding(bottom = bottom).fillMaxHeight().width(20.dp).onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(count, header) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true; moveTo(it.y) },
                    onDragEnd = { dragging = false }, onDragCancel = { dragging = false },
                ) { change, _ -> change.consume(); moveTo(change.position.y) }
            },
    ) {
        Box(
            Modifier.offset { IntOffset(0, y.toInt()) }.graphicsLayer { this.alpha = alpha }.align(Alignment.TopEnd).padding(end = 5.dp)
                .size(5.dp, 52.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
        )
    }
    if (dragging) Box(
        Modifier.align(Alignment.TopEnd).offset { IntOffset(-34.dp.roundToPx(), y.toInt()) }.size(56.dp)
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp, 28.dp, 6.dp, 28.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label((state.firstVisibleItemIndex - header).coerceIn(0, count - 1)), color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
    }
}
