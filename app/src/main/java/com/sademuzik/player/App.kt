package com.sademuzik.player

import android.app.Application
import com.sademuzik.player.data.EventLog
import com.sademuzik.player.data.Library
import com.sademuzik.player.data.Store
import com.sademuzik.player.notify.NewMusic

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        EventLog.init(this)
        Store.init(this)
        Library.init(this)
        NewMusic.watch(this)
    }
}
