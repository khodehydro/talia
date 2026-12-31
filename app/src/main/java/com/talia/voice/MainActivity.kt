package com.talia.voice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.ui.AppRoot
import com.talia.voice.ui.theme.TaliaTheme

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as TaliaApp).container
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                val themePref by container.prefs.theme.collectAsStateWithLifecycle(0)
                // the studio design is black-first: dark unless "روشن" is picked
                val dark = themePref != 2
                TaliaTheme(dark = dark) {
                    AppRoot()
                }
            }
        }
    }
}
