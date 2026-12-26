package com.sademuzik.player.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

@Immutable
data class Song(
    val id: Long,
    val title: String,
    /** Bilinmiyorsa bos. */
    val artist: String,
    val album: String,
    val durationMs: Long,
    val path: String,
    val dateAdded: Long,
) {
    val searchKey: String = normalize("$title $artist $album")
}

fun songUri(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

enum class SortBy { NAME, NEWEST, ARTIST, DURATION }

private val marks = Regex("\\p{Mn}+")

/** Aramada buyuk/kucuk harf ve Turkce karakter farkini yok sayar. */
fun normalize(s: String): String =
    marks.replace(Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD), "").replace('ı', 'i')

fun List<Song>.search(query: String): List<Song> {
    val words = normalize(query).split(' ').filter { it.isNotBlank() }
    return if (words.isEmpty()) this else filter { s -> words.all { it in s.searchKey } }
}

fun List<Song>.sortedFor(by: SortBy, locale: Locale = Locale.getDefault()): List<Song> {
    val collator = Collator.getInstance(locale)
    val byTitle = compareBy<Pair<Song, java.text.CollationKey>> { it.second }
    val keyed = map { it to collator.getCollationKey(it.title) }
    return when (by) {
        SortBy.NAME -> keyed.sortedWith(byTitle).map { it.first }
        SortBy.NEWEST -> sortedWith(compareByDescending<Song> { it.dateAdded }.thenByDescending { it.id })
        SortBy.DURATION -> sortedBy { it.durationMs }
        SortBy.ARTIST -> {
            val artistKeys = map { it.artist }.distinct().associateWith { collator.getCollationKey(it) }
            keyed.sortedWith(
                compareBy<Pair<Song, java.text.CollationKey>> { it.first.artist.isEmpty() }
                    .thenBy { artistKeys.getValue(it.first.artist) }
                    .then(byTitle)
            ).map { it.first }
        }
    }
}

private val sitePrefix =
    Regex("^\\s*[\\[(]?\\s*(www\\.)?[\\w-]+\\.(com|net|org|is|cc|io|mx|nu|app)\\s*[])]?\\s*[-–_]?\\s*", RegexOption.IGNORE_CASE)

private val y2mate = Regex("^\\s*y2mate(com)?\\s*[-–]?\\s+", RegexOption.IGNORE_CASE)
private val quality = Regex("\\s*[\\[(]?\\b\\d{2,3}\\s?kbps[])]?(\\s*-?\\s*\\(?\\d{1,2}\\)?)?\\s*$", RegexOption.IGNORE_CASE)
private val official = Regex("\\s*[\\[(]?\\s*\\bofficial\\s+((music|lyrics?|hd|4k)\\s+)*(video|audio|visualizer)\\s*[])]?\\s*$", RegexOption.IGNORE_CASE)
private val dash = Regex("\\s+[-–—]\\s+")
private val gap = Regex("\\s{2,}")

/** Yanlis kodlanmis etiket: "???????". Gercek soru isaretleri ("Why???") etkilenmez. */
private fun isGarbled(s: String): Boolean {
    val bad = s.count { it == '?' || it == '\uFFFD' }
    return bad >= 3 && bad * 2 > s.count { !it.isWhitespace() }
}

/** Etiketi olmayan dosyalarda "Sanatci - Sarki" adini ikiye ayirir; indirme sitesi oneklerini temizler. */
fun cleanTags(rawTitle: String?, rawArtist: String?, fileName: String): Pair<String, String> {
    val base = fileName.substringBeforeLast('.').ifBlank { fileName }
    var title = rawTitle?.trim().orEmpty().takeUnless(::isGarbled).orEmpty().ifEmpty { base }.replace('_', ' ')
    title = title.replaceFirst(sitePrefix, "").replaceFirst(y2mate, "").replace(quality, "").replace(official, "").trim().ifEmpty { base }
    val artist = rawArtist?.trim().orEmpty().takeUnless { it.equals("<unknown>", ignoreCase = true) || isGarbled(it) }.orEmpty()
    if (artist.isEmpty()) {
        // Indirme siteleri "Sanatci - Sarki"daki tireyi silip cift bosluk birakiyor.
        val parts = title.split(if (dash.containsMatchIn(title)) dash else gap, limit = 2)
        if (parts.size == 2 && parts.all { it.isNotBlank() }) return tidy(parts[1]) to tidy(parts[0])
    }
    return tidy(title) to artist
}

private fun tidy(s: String) = s.trim().replace(gap, " ")

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, s / 60 % 60, s % 60)
    else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

/** known == null ilk calistirmadir: mevcut arsiv "yeni" sayilmaz. */
fun findNew(known: Set<Long>?, current: List<Song>): List<Song> =
    if (known == null) emptyList() else current.filter { it.id !in known }
