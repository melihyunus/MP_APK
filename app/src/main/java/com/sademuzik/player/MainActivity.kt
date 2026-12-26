package com.sademuzik.player

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.sademuzik.player.data.Library
import com.sademuzik.player.ui.AppRoot
import com.sademuzik.player.ui.SadeTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent { SadeTheme { AppRoot(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.player.connect()
        Library.onForeground()
    }

    private fun handle(intent: Intent?) { intent?.getStringExtra(EXTRA_OPEN)?.let { vm.openRequest.value = it } }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_RECENT = "recent"
    }
}
