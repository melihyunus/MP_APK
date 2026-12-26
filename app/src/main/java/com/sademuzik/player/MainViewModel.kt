package com.sademuzik.player

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sademuzik.player.data.Library
import com.sademuzik.player.data.LibraryState
import com.sademuzik.player.data.Song
import com.sademuzik.player.data.SongIndex
import com.sademuzik.player.data.SortBy
import com.sademuzik.player.data.Store
import com.sademuzik.player.data.search
import com.sademuzik.player.data.sortedFor
import com.sademuzik.player.playback.PlayerClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@Immutable data class Artist(val name: String, val songs: List<Song>)

@Immutable
data class Content(val all: List<Song>, val recent: List<Song>, val artists: List<Artist>, val index: SongIndex)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val player = PlayerClient(app)
    val query = MutableStateFlow("")
    /** Bildirime dokununca acilacak yer. */
    val openRequest = MutableStateFlow<String?>(null)

    /** null: henuz hazir degil. */
    val content: StateFlow<Content?> = combine(Library.state, Store.sort, Store.hideShort) { lib, sort, hide ->
        val ready = lib as? LibraryState.Ready ?: return@combine null
        val visible = if (hide) ready.songs.filter { it.durationMs !in 1 until 30_000 } else ready.songs
        val byName = visible.sortedFor(SortBy.ARTIST)
        Content(
            all = visible.sortedFor(sort),
            recent = visible.sortedFor(SortBy.NEWEST).take(100),
            artists = byName.groupBy { it.artist }.map { Artist(it.key, it.value) },
            index = ready.index,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val found: StateFlow<List<Song>?> = combine(content, query) { c, q -> c?.all?.search(q) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override fun onCleared() = player.release()
}
