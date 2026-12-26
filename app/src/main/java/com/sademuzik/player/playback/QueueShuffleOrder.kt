package com.sademuzik.player.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * Karisik sira. ExoPlayer'in varsayilanindan farki: "siradaki olarak cal" ile eklenen sarki
 * gercekten bir sonraki olur, sona eklenen sona gider ve baslangic sarkisi hep ilk siradadir.
 */
@OptIn(UnstableApi::class)
class QueueShuffleOrder(private val order: IntArray, private val random: Random = Random.Default) : ShuffleOrder {
    private val place = IntArray(order.size).also { p -> order.forEachIndexed { i, v -> p[v] = i } }

    override fun getLength() = order.size
    override fun getNextIndex(index: Int) = order.getOrElse(place[index] + 1) { C.INDEX_UNSET }
    override fun getPreviousIndex(index: Int) = order.getOrElse(place[index] - 1) { C.INDEX_UNSET }
    override fun getFirstIndex() = order.firstOrNull() ?: C.INDEX_UNSET
    override fun getLastIndex() = order.lastOrNull() ?: C.INDEX_UNSET

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        if (order.isEmpty()) return startingAt(C.INDEX_UNSET, insertionCount, random)
        val shifted = order.map { if (it >= insertionIndex) it + insertionCount else it }
        val added = List(insertionCount) { insertionIndex + it }
        val toEnd = insertionIndex == 0 || (insertionIndex >= order.size && !appendIsNext)
        val at = if (toEnd) order.size else place[insertionIndex - 1] + 1
        return QueueShuffleOrder((shifted.take(at) + added + shifted.drop(at)).toIntArray(), random)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val n = indexToExclusive - indexFrom
        return QueueShuffleOrder(
            order.filter { it !in indexFrom until indexToExclusive }.map { if (it >= indexToExclusive) it - n else it }.toIntArray(),
            random,
        )
    }

    override fun cloneAndSet(insertionCount: Int, startIndex: Int): ShuffleOrder = startingAt(startIndex, insertionCount, random)

    override fun cloneAndClear(): ShuffleOrder = QueueShuffleOrder(IntArray(0), random)

    companion object {
        /** Listedeki son sarki calarken "siradaki olarak cal" da "sona ekle" de ayni yere ekler; farki bu soyler. */
        @Volatile var appendIsNext = false

        fun startingAt(first: Int, size: Int, random: Random = Random.Default): QueueShuffleOrder {
            val rest = (0 until size).filter { it != first }.shuffled(random)
            return QueueShuffleOrder((if (first in 0 until size) listOf(first) + rest else rest).toIntArray(), random)
        }
    }
}
