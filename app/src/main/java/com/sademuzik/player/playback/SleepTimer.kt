package com.sademuzik.player.playback

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface Sleep {
    data object Off : Sleep
    data object EndOfSong : Sleep
    data class At(val elapsedRealtime: Long) : Sleep
}

object SleepTimer {
    val state = MutableStateFlow<Sleep>(Sleep.Off)
    fun minutes(m: Int) { state.value = Sleep.At(SystemClock.elapsedRealtime() + m * 60_000L) }
}
