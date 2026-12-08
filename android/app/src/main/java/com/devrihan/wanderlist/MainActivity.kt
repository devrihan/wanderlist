package com.devrihan.wanderlist

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.devrihan.wanderlist.notify.Notify
import com.devrihan.wanderlist.ui.SharedText
import com.devrihan.wanderlist.ui.WanderlistRoot
import kotlinx.coroutines.flow.MutableStateFlow

/** Things that arrive from outside the UI: shares, notification taps, resume. */
object AppEvents {
    /** Text shared to Wanderlist from another app, until the UI takes it. */
    val shared = MutableStateFlow<SharedText?>(null)
    /** A weekend notification was tapped (timestamp), until the UI takes it. */
    val openWeekend = MutableStateFlow<Long?>(null)
    /** Increments every time the app comes back to the foreground. */
    val resumed = MutableStateFlow(0L)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        applySystemBars(dark = false)
        handle(intent)
        setContent { WanderlistRoot(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        AppEvents.resumed.value = System.currentTimeMillis()
    }

    /** Light icons on dark backgrounds and the other way round; bars stay transparent. */
    fun applySystemBars(dark: Boolean) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    private fun handle(intent: Intent?) {
        if (intent == null) return
        if (intent.getStringExtra(Notify.EXTRA_TAB) == "weekend") {
            intent.removeExtra(Notify.EXTRA_TAB)
            AppEvents.openWeekend.value = System.currentTimeMillis()
        }
        textOf(intent)?.let { AppEvents.shared.value = SharedText(it, System.currentTimeMillis()) }
    }

    /** "Share → Wanderlist" from Instagram, Maps, Zomato… */
    private fun textOf(intent: Intent): String? {
        if (intent.action != Intent.ACTION_SEND) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        if (text.isNullOrBlank()) return null
        // Consume it so a config change or resume doesn't deliver the same share twice.
        intent.action = Intent.ACTION_MAIN
        return if (subject != null && !text.contains(subject)) "$subject\n$text" else text
    }
}
