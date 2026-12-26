package com.sademuzik.player.playback

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sademuzik.player.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Playing(
    val songId: Long? = null,
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0,
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val index: Int = 0,
)

data class QueueEntry(val index: Int, val songId: Long, val title: String, val artist: String)

/** Ekranin servisle konusan tarafi. Servis yoksa baglanir, komutlari baglanti kurulana kadar bekletir. */
@OptIn(UnstableApi::class)
class PlayerClient(private val context: Context) {
    private val _playing = MutableStateFlow(Playing())
    val playing: StateFlow<Playing> = _playing
    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue: StateFlow<List<QueueEntry>> = _queue

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val waiting = ArrayDeque<(MediaController) -> Unit>()

    fun connect() {
        if (future != null) return
        val f = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(c: MediaController) { controller = null; future = null }
            }).buildAsync()
        future = f
        f.addListener({
            try {
                val c = f.get()
                controller = c
                c.addListener(listener)
                publish(c); publishQueue(c)
                while (waiting.isNotEmpty()) waiting.removeFirst()(c)
            } catch (_: Exception) {
                if (future === f) future = null
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        future?.let(MediaController::releaseFuture)
        future = null; controller = null
    }

    private fun run(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null && c.isConnected) action(c) else { waiting.addLast(action); connect() }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) publishQueue(player)
        }
    }

    private fun publish(p: Player) {
        val item = p.currentMediaItem
        val m = p.mediaMetadata
        _playing.value = if (item == null) Playing() else Playing(
            songId = item.mediaId.toLongOrNull(),
            title = (item.mediaMetadata.title ?: m.title ?: "").toString(),
            artist = (item.mediaMetadata.artist ?: "").toString(),
            durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: item.mediaMetadata.durationMs ?: 0,
            isPlaying = !Util.shouldShowPlayButton(p),
            shuffle = p.shuffleModeEnabled,
            repeat = p.repeatMode,
            index = p.currentMediaItemIndex,
        )
    }

    private fun publishQueue(p: Player) {
        val t = p.currentTimeline
        val out = ArrayList<QueueEntry>(t.windowCount)
        var i = t.getFirstWindowIndex(p.shuffleModeEnabled)
        while (i != C.INDEX_UNSET && out.size < t.windowCount) {
            val item = p.getMediaItemAt(i)
            out.add(QueueEntry(i, item.mediaId.toLongOrNull() ?: -1, item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty()))
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
        }
        _queue.value = out
    }

    fun position(): Long = controller?.currentPosition ?: 0

    fun play(songs: List<Song>, start: Int) = run { c ->
        if (songs.isEmpty()) return@run
        c.setMediaItems(songs.map { it.toMediaItem() }, start.coerceIn(songs.indices), 0)
        c.prepare(); c.play()
    }

    fun playInOrder(songs: List<Song>) = run { it.shuffleModeEnabled = false; play(songs, 0) }
    fun shuffle(songs: List<Song>) = run { if (songs.isNotEmpty()) { it.shuffleModeEnabled = true; play(songs, songs.indices.random()) } }

    fun toggle() = run { Util.handlePlayPauseButtonAction(it) }
    fun next() = run { it.seekToNext(); it.wake() }
    fun previous() = run { it.seekToPrevious(); it.wake() }
    fun seekTo(ms: Long) = run { it.seekTo(ms) }
    fun toggleShuffle() = run { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = run {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playNext(song: Song) = run { c ->
        if (c.mediaItemCount == 0) play(listOf(song), 0) else c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem(playNext = true))
    }
    fun enqueue(song: Song) = run { c ->
        if (c.mediaItemCount == 0) play(listOf(song), 0) else c.addMediaItem(song.toMediaItem())
    }
    fun jumpTo(index: Int) = run { if (index < it.mediaItemCount) { it.seekToDefaultPosition(index); it.wake(); it.play() } }
    fun removeAt(index: Int) = run { if (index < it.mediaItemCount) it.removeMediaItem(index) }

    /** Geri yuklenen sira hazirlanmamis bekler; ileri/geri basilinca hazirla. */
    private fun MediaController.wake() { if (playbackState == Player.STATE_IDLE) prepare() }
}
