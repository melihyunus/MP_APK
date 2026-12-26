package com.sademuzik.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Kapak resimleri: bellek sinirli, kapagi olmayan sarki bir kez denenir. */
@OptIn(ExperimentalCoroutinesApi::class)
object Art {
    const val SMALL = 160
    const val LARGE = 900
    private val io = Dispatchers.IO.limitedParallelism(3)
    private val none = ConcurrentHashMap.newKeySet<Long>()
    private val cache = object : LruCache<Pair<Long, Int>, Bitmap>(32 * 1024) {
        override fun sizeOf(key: Pair<Long, Int>, value: Bitmap) = (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    fun cached(id: Long, size: Int): Bitmap? = cache.get(id to size)

    fun loadBlocking(context: Context, id: Long, size: Int): Bitmap? {
        cached(id, size)?.let { return it }
        if (id in none) return null
        return try {
            context.contentResolver.loadThumbnail(songUri(id), Size(size, size), null).also { cache.put(id to size, it) }
        } catch (_: Exception) {
            none.add(id); null
        } catch (_: OutOfMemoryError) {
            cache.evictAll(); null
        }
    }

    suspend fun load(context: Context, id: Long, size: Int): Bitmap? = withContext(io) { loadBlocking(context, id, size) }

    /** Kapagin en canli rengi; calar ekraninin arka planinda kullanilir. */
    suspend fun accent(bitmap: Bitmap): Int? = withContext(Dispatchers.Default) {
        runCatching {
            val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val small = Bitmap.createScaledBitmap(soft, 24, 24, true)
            val px = IntArray(24 * 24).also { small.getPixels(it, 0, 24, 0, 0, 24, 24) }
            val weight = FloatArray(12); val r = FloatArray(12); val g = FloatArray(12); val b = FloatArray(12)
            val hsv = FloatArray(3)
            for (p in px) {
                Color.colorToHSV(p, hsv)
                val i = (hsv[0] / 30f).toInt().coerceIn(0, 11)
                val w = hsv[1] * hsv[2] + 0.01f
                weight[i] += w; r[i] += w * Color.red(p); g[i] += w * Color.green(p); b[i] += w * Color.blue(p)
            }
            val i = weight.indices.maxBy { weight[it] }
            Color.rgb((r[i] / weight[i]).toInt(), (g[i] / weight[i]).toInt(), (b[i] / weight[i]).toInt())
        }.getOrNull()
    }
}
