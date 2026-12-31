package com.talia.voice.ui.record

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.LocalAppContainer
import com.talia.voice.R
import com.talia.voice.RecordingBus
import com.talia.voice.data.ModelCatalog
import com.talia.voice.engine.AsrEvents
import com.talia.voice.service.RecordService
import com.talia.voice.ui.components.MicButton
import com.talia.voice.ui.components.Waveform
import com.talia.voice.util.Fmt
import kotlinx.coroutines.launch

@Composable
fun RecordScreen(onGoToModels: () -> Unit, phase: RecordingBus.Phase) {
    val container = LocalAppContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val level by RecordingBus.level.collectAsStateWithLifecycle()
    val elapsed by RecordingBus.elapsedMs.collectAsStateWithLifecycle()
    val committedWords by RecordingBus.committedWords.collectAsStateWithLifecycle()
    val partialText by RecordingBus.partialText.collectAsStateWithLifecycle()
    val detected by RecordingBus.detectedLang.collectAsStateWithLifecycle()
    val error by RecordingBus.error.collectAsStateWithLifecycle()
    val installed by container.modelStore.installedPacks.collectAsStateWithLifecycle()
    val langPref by container.prefs.langPref.collectAsStateWithLifecycle("auto")

    val recording = phase == RecordingBus.Phase.Recording || phase == RecordingBus.Phase.Preparing

    // level history for the waveform
    val levels = remember { mutableStateListOf<Float>() }
    LaunchedEffect(level) {
        if (recording) {
            levels.add(level)
            while (levels.size > 40) levels.removeAt(0)
        }
    }

    val committedText = remember(committedWords) { AsrEvents.assembleText(committedWords) }
    val transcriptScroll = rememberScrollState()
    LaunchedEffect(committedText, partialText) {
        if (committedText.isNotEmpty() || partialText.isNotEmpty()) {
            transcriptScroll.animateScrollTo(transcriptScroll.maxValue)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp)
    ) {
        // ---- language chips ----
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = langPref == "auto",
                onClick = { scope.launch { container.prefs.setLangPref("auto") } },
                label = { Text(stringResource(R.string.lang_auto)) },
            )
            ModelCatalog.packs
                .filter { it.id in installed }
                .flatMap { p -> p.langs.map { it to p } }
                .distinctBy { it.first }
                .forEach { (lang, _) ->
                    FilterChip(
                        selected = langPref == lang,
                        onClick = { scope.launch { container.prefs.setLangPref(lang) } },
                        label = { Text(ModelCatalog.langName(lang)) },
                    )
                }
        }

        // ---- no model banner ----
        if (installed.isEmpty() && phase == RecordingBus.Phase.Idle) {
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudDownload, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.need_model),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onGoToModels) { Text(stringResource(R.string.go_to_models)) }
                    }
                }
            }
        }

        // ---- center: hint or waveform ----
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (recording) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        Fmt.duration(elapsed),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    if (detected != null && langPref == "auto") {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.lang_detected, ModelCatalog.langName(detected!!)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Waveform(
                        levels = levels.toList(),
                        active = phase == RecordingBus.Phase.Recording,
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                    )
                }
            } else if (phase == RecordingBus.Phase.Idle && installed.isNotEmpty()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.record_hint),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.record_caption),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (phase == RecordingBus.Phase.Finalizing) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.finalizing), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // ---- live transcript ----
        val hasTranscript = committedText.isNotEmpty() || partialText.isNotEmpty()
        if (hasTranscript || phase == RecordingBus.Phase.Finalizing) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.live_transcript),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .height(160.dp)
                            .verticalScroll(transcriptScroll)
                    ) {
                        Text(
                            committedText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (partialText.isNotBlank()) {
                            Text(
                                partialText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // ---- error ----
        error?.let { msg ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.error_generic, msg),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(4000)
                RecordingBus.error.value = null
            }
            Spacer(Modifier.height(8.dp))
        }

        // ---- mic button ----
        Box(Modifier.fillMaxWidth().padding(bottom = 20.dp), contentAlignment = Alignment.Center) {
            MicButton(recording = recording, enabled = phase != RecordingBus.Phase.Finalizing) {
                if (!granted) {
                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    return@MicButton
                }
                if (recording) {
                    ctx.startService(
                        Intent(ctx, RecordService::class.java).setAction(RecordService.ACTION_STOP)
                    )
                } else {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    ContextCompat.startForegroundService(
                        ctx,
                        Intent(ctx, RecordService::class.java).setAction(RecordService.ACTION_START)
                    )
                }
            }
        }
    }
}
