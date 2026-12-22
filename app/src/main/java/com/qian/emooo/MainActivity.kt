package com.qian.emooo

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.qian.emooo.data.AppStore
import com.qian.emooo.ui.App
import com.qian.emooo.ui.theme.EmoooTheme
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.utils.mochiEnableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        mochiEnableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            EmoooTheme {
                val app = LocalContext.current.applicationContext as Application
                val store = remember { AppStore(app) }
                ProvideMochiOverscroll { App(store) }
            }
        }
    }
}
