package com.sademuzik.player.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/** Yol once gelir: medya veritabani yeniden kurulursa numaralar degisir, yol degismez. */
@Immutable
data class SongRef(val id: Long, val path: String)

@Immutable
data class Playlist(val id: String, val name: String, val songs: List<SongRef>)

const val FAVORITES = "favorites"

fun Song.ref() = SongRef(id, path)

class SongIndex(songs: List<Song>) {
    private val byPath = songs.associateBy { it.path }
    private val byId = songs.associateBy { it.id }
    fun find(ref: SongRef): Song? = byPath[ref.path] ?: byId[ref.id]
    fun find(id: Long): Song? = byId[id]
    fun resolve(refs: List<SongRef>): List<Song> = refs.mapNotNull(::find)
}

fun encodeRefs(refs: List<SongRef>): JSONArray =
    JSONArray().apply { refs.forEach { put(JSONObject().put("i", it.id).put("p", it.path)) } }

fun decodeRefs(a: JSONArray?): List<SongRef> =
    if (a == null) emptyList()
    else (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { SongRef(it.optLong("i", -1), it.optString("p")) } }

fun encodePlaylists(list: List<Playlist>): String = JSONArray().apply {
    list.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("songs", encodeRefs(it.songs))) }
}.toString()

/** Bozuk kayit uygulamayi durdurmaz; okunabilen listeler geri gelir. */
fun decodePlaylists(json: String): List<Playlist> {
    val a = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val id = o.optString("id").ifEmpty { return@mapNotNull null }
        Playlist(id, o.optString("name"), decodeRefs(o.optJSONArray("songs")))
    }
}
