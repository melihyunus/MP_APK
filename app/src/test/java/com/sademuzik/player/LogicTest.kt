package com.sademuzik.player

import com.sademuzik.player.data.*
import com.sademuzik.player.playback.QueueShuffleOrder
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class LogicTest {
    private fun song(id: Long, title: String = "t$id", artist: String = "", path: String = "/m/$id.mp3", added: Long = id, ms: Long = 1000) =
        Song(id, title, artist, "", ms, path, added)

    private fun walk(o: androidx.media3.exoplayer.source.ShuffleOrder): List<Int> =
        generateSequence(o.firstIndex.takeIf { it >= 0 }) { i -> o.getNextIndex(i).takeIf { it >= 0 } }.toList()

    @Test fun splitsArtistFromFileName() {
        assertEquals("Sarı Gelin" to "Sezen Aksu", cleanTags("Sezen Aksu - Sarı Gelin", "<unknown>", "x.mp3"))
        assertEquals("A - B" to "Real", cleanTags("A - B", "Real", "x.mp3"))
        assertEquals("Song" to "Band", cleanTags("y2mate.com - Band - Song", null, "x.mp3"))
        assertEquals("Song" to "Band", cleanTags("[SPOTDOWNLOADER.COM] Song", "Band", "x.mp3"))
        assertEquals("my file" to "", cleanTags(null, null, "my_file.mp3"))
        assertEquals("semi-charmed" to "", cleanTags("semi-charmed", "", "x.mp3"))
        assertEquals("Kino - Song".substringAfter(" - ") to "Kino", cleanTags("???????. (??)", "????", "Kino - Song.mp3"))
        assertEquals("Why???" to "", cleanTags("Why???", "", "x.mp3"))
        assertEquals("Mr. Brightside" to "", cleanTags("Mr. Brightside", "", "x.mp3"))
    }

    @Test fun cleansDownloadedNames() {
        fun c(t: String) = cleanTags(t, "<unknown>", "x.mp3")
        assertEquals("I Disappear" to "Metallica", c("y2mate.com - Metallica  I Disappear Official Music Video_192kbps"))
        assertEquals("Sen Beni Unutamazsın" to "Emre Aydın", c("y2mate.com - Emre Aydın  Sen Beni Unutamazsın"))
        assertEquals("Humanity Electronic NCS" to "Max Brhon", c("y2mate.com - Max Brhon  Humanity  Electronic  NCS"))
        assertEquals("The Monsters Within" to "Left 4 Dead 2 Soundtrack", c("y2mate.com - Left 4 Dead 2 Soundtrack  The Monsters Within_192kbps-1"))
        assertEquals("closer Ringtone" to "n u a g e s", c("y2matecom  n u a g e s  closer Ringtone"))
        assertEquals("Official Girl" to "", c("Official Girl"))
        assertEquals("Summer 99" to "", c("Summer 99"))
        assertEquals("Bir Şarkı" to "Gerçek", cleanTags("Bir  Şarkı (Official Video)", "Gerçek", "x.mp3"))
    }

    @Test fun knowsWhichExitsAreProblems() {
        assertTrue(isUnexpectedExit(4, false)); assertTrue(isUnexpectedExit(6, false))   // cokme, donma
        assertTrue(isUnexpectedExit(13, true)); assertFalse(isUnexpectedExit(13, false)) // sistem kapatti: calarken / bosta
        assertTrue(isUnexpectedExit(10, true)); assertFalse(isUnexpectedExit(16, true))  // listeden silme / guncelleme
    }

    @Test fun searchIgnoresTurkishLettersAndOrder() {
        val l = listOf(song(1, "Işığı Söndür", "ŞEBNEM"), song(2, "İstanbul"))
        assertEquals(listOf(1L), l.search("sebnem isigi").map { it.id })
        assertEquals(listOf(2L), l.search("ISTANBUL").map { it.id })
        assertEquals(2, l.search("  ").size)
    }

    @Test fun sorts() {
        val l = listOf(song(1, "Zeynep", "b"), song(2, "Çiçek"), song(3, "Dag", "a"), song(4, "Cam"))
        assertEquals(listOf(4L, 2L, 3L, 1L), l.sortedFor(SortBy.NAME, Locale.forLanguageTag("tr")).map { it.id })
        assertEquals(listOf(4L, 3L, 2L, 1L), l.sortedFor(SortBy.NEWEST).map { it.id })
        assertEquals(listOf(3L, 1L), l.sortedFor(SortBy.ARTIST).map { it.id }.take(2))
    }

    @Test fun formatsTime() {
        assertEquals("0:00", formatTime(-5)); assertEquals("3:05", formatTime(185_999)); assertEquals("1:00:01", formatTime(3_601_000))
    }

    @Test fun firstRunIsNotNewMusic() {
        assertTrue(findNew(null, listOf(song(1))).isEmpty())
        assertEquals(listOf(2L), findNew(setOf(1L, 9L), listOf(song(1), song(2))).map { it.id })
    }

    @Test fun playlistsSurviveRoundTripAndCorruption() {
        val p = listOf(Playlist("a", "Yol \"müziği\"", listOf(SongRef(1, "/m/ş.mp3"))))
        assertEquals(p, decodePlaylists(encodePlaylists(p)))
        assertTrue(decodePlaylists("{bozuk").isEmpty())
        assertEquals(1, decodePlaylists("""[5,{"name":"x"},{"id":"k","name":"n"}]""").size)
    }

    @Test fun refsPreferPathOverReusedId() {
        val idx = SongIndex(listOf(song(1, path = "/new"), song(7, path = "/old")))
        assertEquals(7L, idx.find(SongRef(1, "/old"))!!.id)
        assertEquals(1L, idx.find(SongRef(1, "/renamed"))!!.id)
        assertNull(idx.find(SongRef(99, "/gone")))
    }

    @Test fun shuffleStartsAtChosenSongAndPlaysAll() {
        val w = walk(QueueShuffleOrder.startingAt(4, 10))
        assertEquals(4, w.first()); assertEquals((0..9).toSet(), w.toSet()); assertEquals(10, w.size)
    }

    @Test fun shufflePlayNextAndAppend() {
        val o = QueueShuffleOrder(intArrayOf(2, 0, 3, 1))
        assertEquals(listOf(2, 3, 0, 4, 1), walk(o.cloneAndInsert(3, 1)))   // calan 2 -> hemen arkasina
        assertEquals(listOf(2, 0, 3, 1, 4, 5), walk(o.cloneAndInsert(4, 2)))
        QueueShuffleOrder.appendIsNext = true
        assertEquals(listOf(2, 0, 3, 4, 1), walk(o.cloneAndInsert(4, 1)))  // son siradaki 3 calarken
        QueueShuffleOrder.appendIsNext = false
        assertEquals(listOf(1, 2, 0), walk(o.cloneAndRemove(0, 1)))
        assertEquals(0, o.cloneAndClear().length)
        assertEquals(5, walk(o.cloneAndClear().cloneAndInsert(0, 5)).size)
    }
}
