package com.sademuzik.player.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sademuzik.player.MainActivity
import com.sademuzik.player.R
import com.sademuzik.player.data.Art
import com.sademuzik.player.data.EventLog
import com.sademuzik.player.data.Library
import com.sademuzik.player.data.Song
import com.sademuzik.player.data.Store
import com.sademuzik.player.data.findNew
import com.sademuzik.player.data.sortedFor
import com.sademuzik.player.data.SortBy
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/** Telefona yeni sarki eklenince haber verir; uygulama kapaliyken de calisir. */
object NewMusic {
    private const val CHANNEL = "new_music"
    private const val NOTIFICATION = 42
    private const val WORK = "new-music"
    private const val EXTRA_IDS = "ids"
    private val lock = Mutex()

    fun watch(context: Context, again: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<NewMusicWorker>().setConstraints(
            Constraints.Builder()
                .addContentUriTrigger(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true)
                .setTriggerContentUpdateDelay(2, TimeUnit.SECONDS)
                .setTriggerContentMaxDelay(15, TimeUnit.SECONDS)
                .build()
        ).build()
        // Isci kendi icinden yeniden kurulurken KEEP yok sayilir, bu yuzden sona eklenir.
        val policy = if (again) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
    }

    suspend fun check(context: Context, songs: List<Song>) = lock.withLock {
        val version = MediaStore.getVersion(context)
        val fresh = findNew(Store.knownSongs(version), songs)
        Store.setKnownSongs(version, songs.map { it.id })
        if (fresh.isNotEmpty()) EventLog.info("Yeni muzik: ${fresh.size}")
        if (fresh.isNotEmpty()) notify(context, fresh, songs)
    }

    private fun notify(context: Context, fresh: List<Song>, all: List<Song>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_new), NotificationManager.IMPORTANCE_DEFAULT)
        )
        // Onceki bildirim hala duruyorsa ustune yazmak yerine birlestir.
        val earlier = nm.activeNotifications.find { it.id == NOTIFICATION }
            ?.notification?.extras?.getLongArray(EXTRA_IDS)?.toSet().orEmpty()
        val ids = earlier + fresh.map { it.id }
        val list = all.filter { it.id in ids }.sortedFor(SortBy.NEWEST)
        val names = list.map { if (it.artist.isEmpty()) it.title else "${it.title} · ${it.artist}" }

        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_RECENT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(0xFFE8432E.toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .addExtras(android.os.Bundle().apply { putLongArray(EXTRA_IDS, ids.toLongArray()) })
        if (list.size == 1) {
            b.setContentTitle(context.getString(R.string.new_one)).setContentText(names[0])
            Art.loadBlocking(context, list[0].id, Art.SMALL)?.let(b::setLargeIcon)
        } else {
            b.setContentTitle(context.resources.getQuantityString(R.plurals.new_many, list.size, list.size))
                .setContentText(names.take(3).joinToString(", "))
                .setStyle(NotificationCompat.InboxStyle().also { s -> names.take(6).forEach(s::addLine) })
        }
        nm.notify(NOTIFICATION, b.build())
    }
}

class NewMusicWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            if (Library.hasPermission(applicationContext)) NewMusic.check(applicationContext, Library.query(applicationContext))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            EventLog.error("Yeni muzik kontrolu basarisiz", e)
        }
        NewMusic.watch(applicationContext, again = true)
        return Result.success()
    }
}
