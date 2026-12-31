package com.talia.voice.ui.record

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.LocalAppContainer
import com.talia.voice.R
import com.talia.voice.RecordingBus
import com.talia.voice.data.ModelCatalog
import com.talia.voice.engine.AsrEvents
import com.talia.voice.service.RecordService
import com.talia.voice.util.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RecBg = Color(0xFF000000)
private val RecChip = Color(0xFF1C1C1E)
private val RecTextBright = Color(0xFFF2F2F7)
private val RecTextDim = Color(0xFF98989F)
private val RecTextFaint = Color(0xFF6B6B70)
private val RecRed = Color(0xFFFF453A)
private val RecAccents = listOf(
    Color(0xFF6FB7FF), // blue
    Color(0xFFC39BFF), // violet
    Color(0xFFFF7DB1), // pink
    Color(0xFFFFB066), // amber
)

/**
 * The immersive recording screen: pure black, glowing ring, transcript with
 * keyword highlights — mirrors the reference design.
 */
@Composable
fun RecordScreen(
    onOpenLibrary: () -> Unit,
    onOpenModels: () -> Unit,
    phase: RecordingBus.Phase,
) {
    val container = LocalAppContainer.current
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // the record screen is always black → force light (white) system bar
    // icons while it is visible, restore the theme default on leave
    DisposableEffect(Unit) {
        val controller = ctx.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            val dark = (view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            controller?.isAppearanceLightStatusBars = !dark
            controller?.isAppearanceLightNavigationBars = !dark
        }
    }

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
    val paused by RecordingBus.paused.collectAsStateWithLifecycle()
    val committedWords by RecordingBus.committedWords.collectAsStateWithLifecycle()
    val partialText by RecordingBus.partialText.collectAsStateWithLifecycle()
    val detected by RecordingBus.detectedLang.collectAsStateWithLifecycle()
    val error by RecordingBus.error.collectAsStateWithLifecycle()
    val installed by container.modelStore.installedPacks.collectAsStateWithLifecycle()
    val langPref by container.prefs.langPref.collectAsStateWithLifecycle("auto")
    val recordings by container.recordingStore.recordings.collectAsStateWithLifecycle()

    val recording = phase == RecordingBus.Phase.Recording || phase == RecordingBus.Phase.Preparing
    val busy = phase == RecordingBus.Phase.Finalizing

    val committedText = remember(committedWords) { AsrEvents.assembleText(committedWords) }
    val hasTranscript = committedText.isNotBlank() || partialText.isNotBlank()

    var confirmCancel by remember { mutableStateOf(false) }
    var langMenuOpen by remember { mutableStateOf(false) }

    val transcriptScroll = rememberScrollState()
    LaunchedEffect(committedText, partialText) {
        if (hasTranscript) transcriptScroll.animateScrollTo(transcriptScroll.maxValue)
    }

    LaunchedEffect(error) {
        if (error != null) {
            delay(4000)
            RecordingBus.error.value = null
        }
    }

    fun serviceAction(action: String) {
        ctx.startService(Intent(ctx, RecordService::class.java).setAction(action))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(RecBg)
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        // ---------- top bar ----------
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (recording) {
                CircleIconButton(Icons.Filled.Close) { confirmCancel = true }
            } else {
                Spacer(Modifier.width(44.dp))
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    Fmt.dateShort(System.currentTimeMillis()),
                    color = RecTextBright,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (recording) stringResource(R.string.voice_note)
                    else if (busy) stringResource(R.string.finalizing)
                    else stringResource(R.string.ready_idle),
                    color = RecTextDim,
                    fontSize = 12.sp,
                )
            }
            Box {
                CircleIconButton(Icons.Filled.MoreHoriz) { langMenuOpen = true }
                DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lang_auto)) },
                        leadingIcon = {
                            if (langPref == "auto") Icon(Icons.Filled.PlayArrow, null)
                        },
                        onClick = {
                            langMenuOpen = false
                            scope.launch { container.prefs.setLangPref("auto") }
                        },
                    )
                    ModelCatalog.packs
                        .filter { it.id in installed }
                        .flatMap { p -> p.langs.map { it to p } }
                        .distinctBy { it.first }
                        .forEach { (lang, _) ->
                            DropdownMenuItem(
                                text = { Text(ModelCatalog.langName(lang)) },
                                leadingIcon = { if (langPref == lang) Icon(Icons.Filled.PlayArrow, null) },
                                onClick = {
                                    langMenuOpen = false
                                    scope.launch { container.prefs.setLangPref(lang) }
                                },
                            )
                        }
                }
            }
        }

        // ---------- recent-recordings fan ----------
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(148.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val recents = recordings.take(4)
            if (recents.isEmpty()) {
                Text(
                    if (installed.isEmpty()) stringResource(R.string.need_model)
                    else stringResource(R.string.library_empty),
                    color = RecTextFaint,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                )
                if (installed.isEmpty()) {
                    Text(
                        stringResource(R.string.go_to_models),
                        color = RecAccents[0],
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .clickable(onClick = onOpenModels)
                            .padding(6.dp),
                    )
                }
            } else {
                val n = recents.size
                recents.forEachIndexed { i, rec ->
                    val t = i - (n - 1) / 2f
                    FanCard(
                        label = Fmt.duration(rec.durationMs),
                        rotation = t * 14f,
                        offsetX = (t * 88).dp,
                        offsetY = (kotlin.math.abs(t) * 24).dp,
                        onClick = onOpenLibrary,
                    )
                }
            }
        }

        // ---------- location/time caption ----------
        Spacer(Modifier.height(6.dp))
        val captionLang = detected ?: if (langPref == "auto") "fa" else langPref
        Text(
            "◎  " + ModelCatalog.langName(captionLang) + "  ·  " + Fmt.timeShort(System.currentTimeMillis()),
            color = RecTextFaint,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )

        // ---------- glowing ring ----------
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val transition = rememberInfiniteTransition(label = "ring")
            val breathe by transition.animateFloat(
                initialValue = 0.97f,
                targetValue = if (recording) 1.05f else 1.0f,
                animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
                label = "breathe",
            )
            val spin by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing)),
                label = "spin",
            )
            val ringScale = if (recording) breathe * (1f + level * 0.4f) else breathe * 0.94f
            val ringAlpha = when {
                recording -> 1f
                busy -> 0.5f
                else -> 0.4f
            }
            // soft halo behind the ring
            Image(
                painter = painterResource(R.drawable.glow_ring),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(300.dp)
                    .scale(ringScale * 1.18f)
                    .rotate(spin * 0.5f)
                    .alpha(ringAlpha * 0.35f),
            )
            Image(
                painter = painterResource(R.drawable.glow_ring),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(240.dp)
                    .scale(ringScale)
                    .rotate(spin)
                    .alpha(ringAlpha),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            ) {
                if (installed.isEmpty()) {
                    Text(
                        stringResource(R.string.record_hint),
                        color = RecTextFaint,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // ---------- live transcript ----------
        if (hasTranscript) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .verticalScroll(transcriptScroll),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    colorized(committedText, dim = false, startIndex = 0),
                    fontSize = 16.sp,
                    lineHeight = 26.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                if (partialText.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        colorized(partialText, dim = true, startIndex = committedText.split(" ").size),
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        } else if (recording || busy) {
            Box(Modifier.fillMaxWidth().height(168.dp), contentAlignment = Alignment.Center) {
                if (busy) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = RecTextDim, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.finalizing), color = RecTextDim, fontSize = 12.sp)
                    }
                }
            }
        }

        // ---------- duration ----------
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            if (recording || busy) {
                Box(
                    Modifier.size(8.dp).clip(CircleShape).background(if (paused) RecTextDim else RecRed)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    Fmt.duration(elapsed),
                    color = RecTextBright,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // ---------- error line ----------
        error?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.error_generic, msg),
                color = RecRed,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 24.dp),
            )
        }

        // ---------- bottom controls ----------
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // pause / resume
            ControlButton(
                icon = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                enabled = phase == RecordingBus.Phase.Recording,
            ) {
                serviceAction(if (paused) RecordService.ACTION_RESUME else RecordService.ACTION_PAUSE)
            }

            // main record button
            Box(
                Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .background(Color.Transparent)
                    .clickable(enabled = !busy) {
                        if (!granted) {
                            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            return@clickable
                        }
                        if (recording) {
                            if (android.os.Build.VERSION.SDK_INT >= 33) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            serviceAction(RecordService.ACTION_STOP)
                        } else if (phase == RecordingBus.Phase.Idle) {
                            if (android.os.Build.VERSION.SDK_INT >= 33) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            ContextCompat.startForegroundService(
                                ctx,
                                Intent(ctx, RecordService::class.java).setAction(RecordService.ACTION_START)
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(RecRed)
                        .alpha(if (phase == RecordingBus.Phase.Idle || recording) 1f else 0.35f)
                )
            }

            // library with badge
            Box {
                ControlButton(icon = Icons.Filled.PhotoLibrary, enabled = true, onClick = onOpenLibrary)
                if (recordings.isNotEmpty()) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(RecRed),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            Fmt.fa(recordings.size.coerceAtMost(99).toString()),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    // ---------- cancel dialog ----------
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            containerColor = RecChip,
            titleContentColor = RecTextBright,
            textContentColor = RecTextDim,
            title = { Text(stringResource(R.string.cancel_confirm)) },
            text = { Text(stringResource(R.string.cancel_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    serviceAction(RecordService.ACTION_CANCEL)
                }) { Text(stringResource(R.string.discard), color = RecRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) {
                    Text(stringResource(R.string.cancel), color = RecTextBright)
                }
            },
        )
    }
}

@Composable
private fun CircleIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(RecChip)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = RecTextBright, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(RecChip)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = RecTextBright, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun FanCard(
    label: String,
    rotation: Float,
    offsetX: androidx.compose.ui.unit.Dp,
    offsetY: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .offset(x = offsetX, y = offsetY)
            .rotate(rotation)
            .size(width = 108.dp, height = 92.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(RecChip)
            .border(1.dp, Color(0xFF2C2C30), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // mini waveform
        val barHeights = listOf(10f, 22f, 34f, 20f, 30f, 14f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            barHeights.forEachIndexed { i, h ->
                Box(
                    Modifier
                        .size(width = 4.dp, height = h.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(RecAccents[i % RecAccents.size].copy(alpha = 0.85f))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = RecTextDim, fontSize = 11.sp)
    }
}

/** Colors keywords (long words / numbers) like the reference design. */
private fun colorized(text: String, dim: Boolean, startIndex: Int): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val base = if (dim) RecTextDim else RecTextBright
    val builder = AnnotatedString.Builder()
    var accent = if (startIndex < 0) 0 else startIndex
    text.split("\n").forEachIndexed { li, line ->
        if (li > 0) builder.append("\n")
        line.split(" ").forEachIndexed { wi, word ->
            if (wi > 0) builder.append(" ")
            if (word.isEmpty()) return@forEachIndexed
            val isKeyword = word.length >= 5 || word.any { it.isDigit() }
            if (isKeyword) {
                builder.pushStyle(
                    SpanStyle(
                        color = RecAccents[Math.abs(accent++) % RecAccents.size],
                        fontWeight = FontWeight.SemiBold,
                    )
                )
            } else {
                builder.pushStyle(SpanStyle(color = base, fontWeight = if (dim) FontWeight.Normal else FontWeight.Medium))
            }
            builder.append(word)
            builder.pop()
        }
    }
    return builder.toAnnotatedString()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
