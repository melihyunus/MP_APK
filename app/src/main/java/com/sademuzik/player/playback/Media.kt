package com.sademuzik.player.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.sademuzik.player.R
import com.sademuzik.player.data.Art
import com.sademuzik.player.data.Song
import com.sademuzik.player.data.songUri
import java.util.concurrent.Executors

const val PLAY_NEXT = "playNext"

@OptIn(UnstableApi::class)
fun Song.toMediaItem(playNext: Boolean = false): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(songUri(id))
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist.ifEmpty { null })
            .setAlbumTitle(album.ifEmpty { null })
            .setArtworkUri(songUri(id))
            .setDurationMs(durationMs.takeIf { it > 0 })
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(if (playNext) Bundle().apply { putBoolean(PLAY_NEXT, true) } else null)
            .build()
    ).build()

/** Bildirim, kilit ekrani ve Bluetooth ekrani icin kapak; kapak yoksa uygulamanin kendi gorseli. */
@OptIn(UnstableApi::class)
class ArtBitmapLoader(private val context: Context) : BitmapLoader {
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val decoder = DataSourceBitmapLoader.Builder(context).build()

    private val fallback: Bitmap by lazy {
        val n = 512
        Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawPaint(Paint().apply {
                shader = LinearGradient(0f, 0f, n.toFloat(), n.toFloat(), 0xFFFF8A65.toInt(), 0xFFE8432E.toInt(), Shader.TileMode.CLAMP)
            })
            context.getDrawable(R.drawable.ic_note)?.run { setBounds(n / 4, n / 4, n * 3 / 4, n * 3 / 4); draw(c) }
        }
    }

    override fun supportsMimeType(mimeType: String) = decoder.supportsMimeType(mimeType)
    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = decoder.decodeBitmap(data)
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        uri.lastPathSegment?.toLongOrNull()?.let { Art.loadBlocking(context, it, 512) } ?: fallback
    }
}
