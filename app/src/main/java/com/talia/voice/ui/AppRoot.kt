package com.talia.voice.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.LocalAppContainer
import com.talia.voice.RecordingBus
import com.talia.voice.R
import com.talia.voice.ui.library.LibraryScreen
import com.talia.voice.ui.models.ModelsScreen
import com.talia.voice.ui.record.RecordScreen

@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val phase by RecordingBus.phase.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            // the record screen is immersive (black, edge-to-edge) like the
            // reference design; the tab bar only shows on the other screens.
            if (tab != 0) {
                NavigationBar {
                    NavigationBarItem(
                        selected = false,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_record)) },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_library)) },
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Filled.CloudDownload, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_models)) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> RecordScreen(
                    onOpenLibrary = { tab = 1 },
                    onOpenModels = { tab = 2 },
                    phase = phase,
                )
                1 -> LibraryScreen()
                2 -> ModelsScreen()
            }
        }
    }
}
