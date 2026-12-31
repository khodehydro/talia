package com.talia.voice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.view.WindowCompat
import com.talia.voice.ui.AppRoot
import com.talia.voice.ui.theme.TaliaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // the studio design is black everywhere → white system-bar icons app-wide
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val container = (application as TaliaApp).container
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                TaliaTheme(dark = true) {
                    AppRoot()
                }
            }
        }
    }
}
