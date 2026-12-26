package com.sademuzik.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.sademuzik.player.MainActivity
import com.sademuzik.player.R
import com.sademuzik.player.data.EventLog
import com.sademuzik.player.data.Library
import com.sademuzik.player.data.SongIndex
import com.sademuzik.player.data.SongRef
import com.sademuzik.player.data.SortBy
import com.sademuzik.player.data.Store
import com.sademuzik.player.data.LibraryState
import com.sademuzik.player.data.songUri
import com.sademuzik.player.data.sortedFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileDescriptor
import java.io.PrintWriter

/** Muzigi calan servis. Ekrandan bagimsizdir; sira ve konum burada tutulup diske yazilir. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var saved: Deferred<MediaItemsWithStartPosition?>
    private var failures = 0

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true, // arama gelince durur, bitince surer
            )
            .setHandleAudioBecomingNoisy(true) // kulaklik cikinca hoparlorden calmaz
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.setShuffleOrder(QueueShuffleOrder(IntArray(0)))
        player.addListener(listener)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setCallback(callback)
            .setSessionActivity(open)
            .setBitmapLoader(CacheBitmapLoader(ArtBitmapLoader(this)))
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_note) }
        )

        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() = EventLog.error("Android arka planda calmaya izin vermedi")
        })
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(devices, null)
        EventLog.info("Calma servisi basladi")

        saved = scope.async { loadSaved() }
        scope.launch {
            val s = saved.await() ?: return@launch
            if (player.mediaItemCount == 0) player.setMediaItems(s.mediaItems, s.startIndex, s.startPositionMs)
        }
        scope.launch { while (true) { delay(5_000); if (player.isPlaying) savePosition() } }
        scope.launch { SleepTimer.state.collectLatest(::sleep) }
    }

    override fun onGetSession(controllerInfo: ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        EventLog.info("Uygulama listeden kaldirildi, caliyor=${player.isPlaying}")
        super.onTaskRemoved(rootIntent)
    }

    /** Gunlugu kabloyla okumak icin: adb shell dumpsys activity service com.sademuzik.player */
    override fun dump(fd: FileDescriptor?, out: PrintWriter, args: Array<out String>?) {
        out.println(runCatching { EventLog.read() }.getOrElse { it.toString() })
    }

    private val devices = object : AudioDeviceCallback() {
        private var first = true // kayit olunca mevcut cihazlar da gelir
        private fun names(d: Array<out AudioDeviceInfo>) = d.filter {
            it.isSink && it.type in setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE_HEADSET */, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
            )
        }.joinToString { if (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == 26) "Bluetooth" else "kablolu" }

        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            names(added).takeIf { it.isNotEmpty() }?.let { EventLog.info(if (first) "Kulaklik bagli: $it" else "Kulaklik baglandi: $it") }
            first = false
        }

        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            names(removed).takeIf { it.isNotEmpty() }?.let { EventLog.info("Kulaklik ayrildi: $it") }
        }
    }

    override fun onDestroy() {
        EventLog.info("Calma servisi kapandi")
        getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(devices)
        savePosition()
        SleepTimer.state.value = Sleep.Off
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }

    // --- kaydet / geri yukle

    private suspend fun loadSaved(): MediaItemsWithStartPosition? = try {
        val q = withContext(Dispatchers.IO) { Store.loadQueue() }
        if (q == null || !Library.hasPermission(this)) null
        else {
            val index = (Library.state.value as? LibraryState.Ready)?.index ?: SongIndex(Library.query(this))
            val found = q.songs.map(index::find)
            val songs = found.filterNotNull()
            if (songs.isEmpty()) null
            else {
                player.repeatMode = q.repeat
                player.shuffleModeEnabled = q.shuffle
                val current = found.getOrNull(q.index)
                val at = found.take(q.index.coerceAtLeast(0)).count { it != null }.coerceAtMost(songs.lastIndex)
                MediaItemsWithStartPosition(songs.map { it.toMediaItem() }, at, if (current != null) q.positionMs else 0L)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        EventLog.error("Calma sirasi geri yuklenemedi", e); null
    }

    private fun savePosition() {
        if (player.mediaItemCount == 0) return
        Store.savePosition(player.currentMediaItemIndex, player.currentPosition, player.shuffleModeEnabled, player.repeatMode)
    }

    private fun saveQueue() {
        if (player.mediaItemCount == 0) return
        val paths = (Library.state.value as? LibraryState.Ready)?.index
        Store.saveQueue((0 until player.mediaItemCount).map { i ->
            val id = player.getMediaItemAt(i).mediaId.toLongOrNull() ?: -1
            SongRef(id, paths?.find(id)?.path.orEmpty())
        })
    }

    private val listener = object : Player.Listener {
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) { saveQueue(); savePosition() }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            savePosition()
            val why = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "onceki bitti"
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "atlandi" + by()
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "tekrar"
                else -> "sira degisti"
            }
            mediaItem?.let { EventLog.info("Sarki: ${it.mediaMetadata.title} ($why)") }
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            EventLog.info(if (reason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) "Gecici duraklama bitti" else "Gecici duraklama: baska ses ya da arama (kod $reason)")
        }

        /** Komutu kim verdi: bizim ekran, bildirim ya da Bluetooth. */
        private fun by() = session.controllerForCurrentRequest?.packageName?.let { if (it == packageName) ", uygulamadan" else ", komut: $it" }.orEmpty()

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            EventLog.playing(isPlaying)
            if (isPlaying) failures = 0
            savePosition()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val why = when (reason) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "istek" + by()
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "baska uygulama sesi aldi"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "kulaklik koptu"
                Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "uyku: sarki bitti"
                else -> "kod $reason"
            }
            EventLog.info("${if (playWhenReady) "Cal" else "Durdu"} ${player.currentPosition / 1000}. sn ($why)")
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.state.value = Sleep.Off
        }

        override fun onShuffleModeEnabledChanged(on: Boolean) {
            if (on && player.mediaItemCount > 0)
                player.setShuffleOrder(QueueShuffleOrder.startingAt(player.currentMediaItemIndex, player.mediaItemCount))
            savePosition()
        }

        override fun onRepeatModeChanged(repeatMode: Int) = savePosition()

        /** Bozuk ya da silinmis dosya calmayi durdurmaz: siradakine gec. */
        override fun onPlayerError(error: PlaybackException) {
            val title = player.currentMediaItem?.mediaMetadata?.title ?: "?"
            EventLog.error("Calinamadi: $title (${error.errorCodeName})", error)
            Toast.makeText(this@PlaybackService, getString(R.string.cant_play, title), Toast.LENGTH_SHORT).show()
            failures++
            if (player.playWhenReady && player.hasNextMediaItem() && failures < minOf(player.mediaItemCount, 20)) {
                player.seekToNextMediaItem()
                player.prepare()
            } else {
                player.pause()
            }
        }
    }

    private suspend fun sleep(s: Sleep) {
        player.pauseAtEndOfMediaItems = s is Sleep.EndOfSong
        if (s !is Sleep.At) return
        delay((s.elapsedRealtime - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        try {
            for (v in 20 downTo 1) { player.volume = v / 20f; delay(150) }
            player.pause()
        } finally {
            player.volume = 1f
        }
        SleepTimer.state.value = Sleep.Off
    }

    // --- kulaklik, bildirim ve uygulamadan gelen istekler

    private val callback = object : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: ControllerInfo, mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            QueueShuffleOrder.appendIsNext = mediaItems.firstOrNull()?.mediaMetadata?.extras?.getBoolean(PLAY_NEXT) == true
            return Futures.immediateFuture(
                mediaItems.mapNotNull { item -> item.mediaId.toLongOrNull()?.let { item.buildUpon().setUri(songUri(it)).build() } }
            )
        }

        /** Uygulama kapaliyken kulakliktan "cal": kalinan yerden, kayit yoksa tum sarkilar. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val result = SettableFuture.create<MediaItemsWithStartPosition>()
            scope.launch {
                try {
                    val items = saved.await() ?: Library.query(this@PlaybackService).sortedFor(SortBy.NAME)
                        .map { it.toMediaItem() }.let { MediaItemsWithStartPosition(it, 0, 0L) }
                    if (items.mediaItems.isEmpty()) error("no music") else result.set(items)
                } catch (e: Exception) {
                    result.setException(e)
                }
            }
            return result
        }
    }
}
