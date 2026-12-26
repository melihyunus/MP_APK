package com.sademuzik.player.data

import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.util.UUID

/** Diskteki her sey: ayarlar, listeler, calma sirasi. */
@OptIn(ExperimentalCoroutinesApi::class)
object Store {
    private lateinit var prefs: SharedPreferences
    private lateinit var playlistFile: AtomicFile
    private lateinit var queueFile: AtomicFile
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists
    val sort = MutableStateFlow(SortBy.NAME)
    val hideShort = MutableStateFlow(false)

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        playlistFile = AtomicFile(File(context.filesDir, "playlists.json"))
        queueFile = AtomicFile(File(context.filesDir, "queue.json"))
        sort.value = SortBy.entries.find { it.name == prefs.getString("sort", null) } ?: SortBy.NAME
        hideShort.value = prefs.getBoolean("hideShort", false)
        val saved = read(playlistFile)?.let(::decodePlaylists).orEmpty()
        _playlists.value =
            if (saved.any { it.id == FAVORITES }) saved else listOf(Playlist(FAVORITES, "", emptyList())) + saved
    }

    fun setSort(by: SortBy) { sort.value = by; prefs.edit { putString("sort", by.name) } }
    fun setHideShort(on: Boolean) { hideShort.value = on; prefs.edit { putBoolean("hideShort", on) } }

    // --- listeler

    fun createPlaylist(name: String, songs: List<Song> = emptyList()): String {
        val id = UUID.randomUUID().toString()
        change { it + Playlist(id, name.trim(), songs.map(Song::ref)) }
        return id
    }

    fun renamePlaylist(id: String, name: String) = edit(id) { it.copy(name = name.trim()) }
    fun deletePlaylist(id: String) { if (id != FAVORITES) change { l -> l.filterNot { it.id == id } } }

    fun addTo(id: String, songs: List<Song>) = edit(id) { p ->
        val have = p.songs.mapTo(HashSet()) { it.path }
        p.copy(songs = p.songs + songs.filter { have.add(it.path) }.map(Song::ref))
    }

    fun removeFrom(id: String, song: Song) = edit(id) { p -> p.copy(songs = p.songs.filterNot { it.path == song.path || it.id == song.id }) }

    fun toggleFavorite(song: Song) {
        val on = _playlists.value.first { it.id == FAVORITES }.songs.any { it.path == song.path || it.id == song.id }
        if (on) removeFrom(FAVORITES, song) else addTo(FAVORITES, listOf(song))
    }

    private fun edit(id: String, f: (Playlist) -> Playlist) = change { l -> l.map { if (it.id == id) f(it) else it } }

    private fun change(f: (List<Playlist>) -> List<Playlist>) {
        _playlists.update(f)
        writer.launch { write(playlistFile, encodePlaylists(_playlists.value)) }
    }

    // --- calma sirasi

    class SavedQueue(val songs: List<SongRef>, val index: Int, val positionMs: Long, val shuffle: Boolean, val repeat: Int)

    fun saveQueue(songs: List<SongRef>) { writer.launch { write(queueFile, encodeRefs(songs).toString()) } }

    fun savePosition(index: Int, positionMs: Long, shuffle: Boolean, repeat: Int) = prefs.edit {
        putInt("index", index); putLong("position", positionMs); putBoolean("shuffle", shuffle); putInt("repeat", repeat)
    }

    fun loadQueue(): SavedQueue? {
        val refs = read(queueFile)?.let { runCatching { decodeRefs(JSONArray(it)) }.getOrNull() }.orEmpty()
        if (refs.isEmpty()) return null
        return SavedQueue(refs, prefs.getInt("index", 0), prefs.getLong("position", 0), prefs.getBoolean("shuffle", false), prefs.getInt("repeat", 0))
    }

    // --- yeni muzik takibi

    fun knownSongs(version: String): Set<Long>? =
        if (prefs.getString("knownVersion", null) != version) null
        else prefs.getString("known", null)?.split(',')?.mapNotNullTo(HashSet()) { it.toLongOrNull() }

    fun setKnownSongs(version: String, ids: Collection<Long>) = prefs.edit {
        putString("knownVersion", version); putString("known", ids.joinToString(","))
    }

    private fun read(f: AtomicFile): String? =
        runCatching { if (f.baseFile.exists()) f.readFully().decodeToString() else null }.getOrNull()

    private fun write(f: AtomicFile, text: String) {
        runCatching {
            val out = f.startWrite()
            try { out.write(text.toByteArray()); f.finishWrite(out) } catch (e: Exception) { f.failWrite(out); throw e }
        }.onFailure { EventLog.error("Kaydedilemedi: ${f.baseFile.name}", it) }
    }
}
