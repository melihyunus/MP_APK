package com.sademuzik.player.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.sademuzik.player.notify.NewMusic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LibraryState {
    data object Loading : LibraryState
    data object NeedsPermission : LibraryState
    data object Failed : LibraryState
    data class Ready(val songs: List<Song>) : LibraryState { val index = SongIndex(songs) }
}

/** Telefondaki muzikler. MediaStore degisince kendini yeniler. */
object Library {
    val audioPermission: String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private val _state = MutableStateFlow<LibraryState>(LibraryState.Loading)
    val state: StateFlow<LibraryState> = _state

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private var observing = false

    fun hasPermission(context: Context) =
        context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED

    fun init(context: Context) {
        app = context.applicationContext
        scope.launch {
            for (r in requests) {
                reload()
                delay(700) // toplu kopyalamada art arda taramayi onler; son istek kaybolmaz
            }
        }
        refresh()
    }

    fun refresh() { requests.trySend(Unit) }

    /** Izin geri geldiyse ya da hata olduysa yeniden dener. */
    fun onForeground() { if (_state.value !is LibraryState.Ready || !hasPermission(app)) refresh() }

    private suspend fun reload() {
        if (!hasPermission(app)) { _state.value = LibraryState.NeedsPermission; return }
        observe()
        try {
            val songs = query(app)
            _state.value = LibraryState.Ready(songs)
            NewMusic.check(app, songs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EventLog.error("Muzik taramasi basarisiz", e)
            if (_state.value !is LibraryState.Ready) _state.value = LibraryState.Failed
        }
    }

    private fun observe() {
        if (observing) return
        observing = true
        app.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh()
            },
        )
    }

    suspend fun query(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val m = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION")
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATE_ADDED,
        )
        val cursor = context.contentResolver.query(m, cols, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)
            ?: error("MediaStore returned no cursor")
        cursor.use { c ->
            buildList(c.count) {
                while (c.moveToNext()) {
                    val path = c.getString(5).orEmpty()
                    val name = c.getString(6) ?: path.substringAfterLast('/')
                    val (title, artist) = cleanTags(c.getString(1), c.getString(2), name)
                    // Etiket yoksa Android albume klasor adini yazar.
                    val album = c.getString(3).orEmpty().takeUnless { it == path.substringBeforeLast('/').substringAfterLast('/') }.orEmpty()
                    add(Song(c.getLong(0), title, artist, album, c.getLong(4), path, c.getLong(7)))
                }
            }
        }
    }
}
