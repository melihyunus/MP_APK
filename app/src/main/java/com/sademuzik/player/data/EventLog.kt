package com.sademuzik.player.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.edit
import com.sademuzik.player.R
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Kapanmanin sebebi beklenen bir sey mi? Calarken sessizce kapanmak da hatadir. */
fun isUnexpectedExit(reason: Int, wasPlaying: Boolean): Boolean = when (reason) {
    4, 5, 6, 7, 9 -> true               // cokme, yerel cokme, donma, acilamama, asiri kaynak
    8, 11, 15, 16 -> false              // izin degisti, kullanici degisti, uygulama guncellendi
    else -> wasPlaying
}

fun exitName(reason: Int): String = when (reason) {
    1 -> "kendi cikti"; 2 -> "sinyalle olduruldu"; 3 -> "bellek yetmedi"; 4 -> "COKTU"; 5 -> "COKTU (yerel)"
    6 -> "DONDU"; 7 -> "baslatilamadi"; 8 -> "izin degisti"; 9 -> "asiri kaynak kullanimi"
    10 -> "kullanici istegi / listeden silme"; 11 -> "kullanici durduruldu"; 12 -> "bagli surec oldu"
    13 -> "sistem kapatti"; 14 -> "dondurucu"; 15 -> "paket durumu degisti"; 16 -> "uygulama guncellendi"
    else -> "bilinmiyor"
}

/** Telefonda kalan olay gunlugu. En fazla ~1 MB; yalnizca kullanici paylasirsa disari cikar. */
object EventLog {
    private const val MAX = 512 * 1024L
    private lateinit var app: Context
    private lateinit var file: File
    private lateinit var old: File
    private lateinit var prefs: SharedPreferences
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "event-log") }
    private val clock = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT) // yalnizca writer kullanir

    fun init(context: Context) {
        app = context.applicationContext
        val dir = File(app.filesDir, "log").apply { mkdirs() }
        file = File(dir, "log.txt")
        old = File(dir, "log.old.txt")
        prefs = app.getSharedPreferences("log", Context.MODE_PRIVATE)

        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val now = System.currentTimeMillis()
                val text = "COKME (${thread.name})\n${Log.getStackTraceString(e).take(12_000)}"
                if (thread.name == "event-log") append(now, "HATA", text)
                else writer.submit { append(now, "HATA", text) }.get(1500, TimeUnit.MILLISECONDS)
            }
            next?.uncaughtException(thread, e)
        }

        val wasPlaying = prefs.getBoolean("playing", false)
        playing(false)
        writer.execute { runCatching { readExits(wasPlaying) } }
        info("Uygulama basladi")
    }

    fun info(text: String) = write("bilgi", text)

    fun error(text: String, e: Throwable? = null) {
        val causes = generateSequence(e) { it.cause }.take(4).joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message}" }
        write("HATA", if (causes.isEmpty()) text else "$text | $causes")
    }

    /** Surec olurse geride kalir; bir sonraki acilis "calarken mi kapandi" diye buna bakar. */
    fun playing(on: Boolean) = prefs.edit { putBoolean("playing", on) }

    private fun write(level: String, text: String) {
        val now = System.currentTimeMillis()
        if (level == "HATA") Log.w("SadeMuzik", text) else Log.i("SadeMuzik", text)
        writer.execute { append(now, level, text) }
    }

    private fun append(time: Long, level: String, text: String) {
        runCatching {
            if (file.length() > MAX) { old.delete(); file.renameTo(old) }
            file.appendText("${clock.format(Date(time))} [$level] $text\n")
        }
    }

    private fun readExits(wasPlaying: Boolean) {
        if (Build.VERSION.SDK_INT < 30) {
            if (wasPlaying) append(System.currentTimeMillis(), "HATA", "Onceki sefer muzik calarken kapandi")
            return
        }
        val seen = prefs.getLong("lastExit", 0)
        val exits = app.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 16).filter { it.timestamp > seen }.sortedBy { it.timestamp }
        exits.forEachIndexed { i, x ->
            val playing = wasPlaying && i == exits.lastIndex
            val level = if (isUnexpectedExit(x.reason, playing)) "HATA" else "bilgi"
            append(
                x.timestamp, level,
                "Kapanma: ${exitName(x.reason)}${if (playing) ", MUZIK CALARKEN" else ""} | onem=${x.importance} bellek=${x.rss / 1024}MB | ${x.description.orEmpty()}",
            )
            if (x.reason == ApplicationExitInfo.REASON_ANR) runCatching {
                x.traceInputStream?.bufferedReader()?.useLines { l -> append(x.timestamp, "HATA", l.take(80).joinToString("\n")) }
            }
        }
        exits.lastOrNull()?.let { prefs.edit { putLong("lastExit", it.timestamp) } }
    }

    private fun header(): String {
        val v = app.packageManager.getPackageInfo(app.packageName, 0).versionName
        val battery = app.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(app.packageName)
        return "Sade Muzik $v | ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) | " +
            "pil kisitlamasi: ${if (battery) "yok" else "var"} | muzik izni: ${if (Library.hasPermission(app)) "var" else "YOK"}\n"
    }

    /** Bekleyen satirlari da icerir; ana is parcaciginda cagirma. */
    fun read(): String = writer.submit<String> {
        header() + (if (old.exists()) old.readText() else "") + (if (file.exists()) file.readText() else "")
    }.get(5, TimeUnit.SECONDS)

    fun shareIntent(): Intent {
        info("Kullanici gunlugu paylasti")
        val out = File(app.cacheDir, "log").apply { mkdirs() }.resolve("sade-muzik-log.txt")
        out.writeText(read())
        val uri = FileProvider.getUriForFile(app, app.packageName + ".files", out)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, app.getString(R.string.share_log)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
