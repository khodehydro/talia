package com.talia.voice.ui.library

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.talia.voice.LocalAppContainer
import com.talia.voice.R
import com.talia.voice.data.Bookmark
import com.talia.voice.data.ModelCatalog
import com.talia.voice.data.Recording
import com.talia.voice.engine.AsrWord
import com.talia.voice.util.Exporters
import com.talia.voice.util.Fmt
import com.talia.voice.util.MarkdownLite
import com.talia.voice.util.Share
import kotlinx.coroutines.launch

private val CardBg = Color(0xFF141418)
private val ChipBg = Color(0xFF1F1F24)
private val TextBright = Color(0xFFF2F2F7)
private val TextDim = Color(0xFF98989F)
private val TextFaint = Color(0xFF6B6B70)
private val Red = Color(0xFFFF453A)
private val HighlightBg = Color(0x55FFD54F)

private val speeds = listOf(1f, 1.5f, 2f, 0.5f)

private fun speedLabel(s: Float) = when (s) {
    1.5f -> "۱٫۵x"
    2f -> "۲x"
    0.5f -> "۰٫۵x"
    else -> "۱x"
}

private fun folderSuggestions() = listOf(
    "جلسات", "ایده‌ها", "درس", "شخصی", "کار",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordingDetail(rec: Recording, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var editing by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var folderDialog by remember { mutableStateOf(false) }
    var tagDialog by remember { mutableStateOf(false) }
    var viewerImage by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val dir = java.io.File(
                    java.io.File(ctx.filesDir, "recordings"), "images-${rec.id}"
                ).apply { mkdirs() }
                val added = mutableListOf<String>()
                uris.forEachIndexed { i, u ->
                    runCatching {
                        val f = java.io.File(dir, "img-${System.currentTimeMillis()}-$i.jpg")
                        ctx.contentResolver.openInputStream(u)?.use { input ->
                            f.outputStream().use { input.copyTo(it) }
                        } ?: return@runCatching
                        added.add(f.absolutePath)
                    }
                }
                if (added.isNotEmpty()) {
                    container.recordingStore.upsert(rec.copy(images = rec.images + added))
                }
            }
        }
    }

    fun upsert(r: Recording) = scope.launch { container.recordingStore.upsert(r) }

    // ---------------- player state ----------------
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var speedIdx by remember { mutableIntStateOf(0) }

    DisposableEffect(rec.audioPath) {
        val p = MediaPlayer()
        var ok = false
        if (rec.audioPath != null) {
            ok = runCatching {
                p.setDataSource(rec.audioPath)
                p.prepare()
            }.isSuccess
        }
        if (ok) {
            prepared = true
            player = p
            p.setOnCompletionListener {
                playing = false
                posMs = p.duration.toLong()
            }
        } else {
            p.release()
        }
        onDispose {
            runCatching { p.release() }
            player = null
            prepared = false
            playing = false
        }
    }

    LaunchedEffect(playing) {
        while (playing) {
            val p = player ?: break
            if (!dragging) posMs = runCatching { p.currentPosition.toLong() }.getOrDefault(0)
            kotlinx.coroutines.delay(100)
        }
    }

    fun seekTo(ms: Long) {
        posMs = ms
        player?.let { runCatching { it.seekTo(ms.toInt()) } }
    }

    fun togglePlay() {
        val p = player ?: return
        runCatching {
            if (p.isPlaying) {
                p.pause()
                playing = false
            } else {
                if (posMs >= p.duration) p.seekTo(0)
                p.playbackParams = p.playbackParams.setSpeed(speeds[speedIdx])
                p.start()
                playing = true
            }
        }
    }

    fun cycleSpeed() {
        speedIdx = (speedIdx + 1) % speeds.size
        player?.let { p ->
            runCatching { p.playbackParams = p.playbackParams.setSpeed(speeds[speedIdx]) }
        }
    }

    // ---------------- word sync ----------------
    val syncEnabled = rec.words.isNotEmpty() && rec.editedAt == 0L
    val posSec = posMs / 1000.0
    val activeIdx = remember(posMs, rec.words) {
        if (!syncEnabled) -1 else {
            val inWord = rec.words.indexOfFirst { posSec >= it.start && posSec < it.end }
            inWord.takeIf { it >= 0 } ?: rec.words.indexOfLast { it.start <= posSec }
        }
    }
    val paragraphs = remember(rec.words, syncEnabled) {
        buildList {
            var cur = mutableListOf<Pair<Int, AsrWord>>()
            rec.words.forEachIndexed { i, w ->
                if (w.text == "\n" || w.text == "\n\n") {
                    if (cur.isNotEmpty()) add(cur)
                    cur = mutableListOf()
                } else cur.add(i to w)
            }
            if (cur.isNotEmpty()) add(cur)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                // ---------- header ----------
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, null, tint = TextBright)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            rec.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${Fmt.dateShort(rec.createdAt)} · ${Fmt.duration(rec.durationMs)} · ${ModelCatalog.langName(rec.lang)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextFaint,
                        )
                    }
                    IconButton(onClick = { editing = true }) {
                        Icon(Icons.Filled.Edit, null, tint = TextDim)
                    }
                    Box {
                        IconButton(onClick = { exportMenu = true }) {
                            Icon(Icons.Filled.MoreHoriz, null, tint = TextDim)
                        }
                        DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_copy)) }, onClick = {
                                exportMenu = false
                                Share.copy(ctx, rec.text)
                                Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_txt)) }, onClick = {
                                exportMenu = false
                                Exporters.exportTxt(ctx, rec)
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_md)) }, onClick = {
                                exportMenu = false
                                Exporters.exportMd(ctx, rec)
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_docx)) }, onClick = {
                                exportMenu = false
                                Exporters.exportDocx(ctx, rec)
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_pdf)) }, onClick = {
                                exportMenu = false
                                runCatching { Exporters.exportPdf(ctx, rec) }
                                    .onFailure {
                                        Toast.makeText(ctx, R.string.export_failed, Toast.LENGTH_SHORT).show()
                                    }
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_export_srt)) }, onClick = {
                                exportMenu = false
                                Share.exportSrt(ctx, rec)
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_zip)) }, onClick = {
                                exportMenu = false
                                Exporters.exportZip(ctx, rec)
                            })
                        }
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // ---------- images ----------
                    if (rec.images.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(rec.images) { path ->
                                ImageThumb(path = path, onClick = { viewerImage = path })
                            }
                            item {
                                Box(
                                    Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ChipBg)
                                        .clickable {
                                            imagePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Add, null, tint = TextDim)
                                }
                            }
                        }
                    }

                    // ---------- player ----------
                    if (rec.audioPath != null) {
                        Spacer(Modifier.height(10.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(CardBg)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Slider(
                                value = posMs.toFloat(),
                                onValueChange = {
                                    dragging = true
                                    posMs = it.toLong()
                                },
                                onValueChangeFinished = {
                                    seekTo(posMs)
                                    dragging = false
                                },
                                valueRange = 0f..(rec.durationMs.coerceAtLeast(1).toFloat()),
                                colors = SliderDefaults.colors(
                                    thumbColor = TextBright,
                                    activeTrackColor = TextDim,
                                    inactiveTrackColor = ChipBg,
                                ),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(TextBright)
                                        .clickable(enabled = prepared) { togglePlay() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!prepared) {
                                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = TextDim)
                                    } else {
                                        Icon(
                                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    Fmt.duration(posMs) + " / " + Fmt.duration(rec.durationMs),
                                    color = TextDim,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                // bookmark
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ChipBg)
                                        .clickable {
                                            upsert(
                                                rec.copy(
                                                    bookmarks = rec.bookmarks + Bookmark(timeMs = posMs)
                                                )
                                            )
                                            Toast.makeText(ctx, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.BookmarkAdd, null, tint = TextBright, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.add_bookmark), color = TextBright, fontSize = 12.sp)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                // speed
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ChipBg)
                                        .clickable { cycleSpeed() }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text(speedLabel(speeds[speedIdx]), color = TextBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            // bookmarks chips
                            if (rec.bookmarks.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    rec.bookmarks.sortedBy { it.timeMs }.forEach { b ->
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ChipBg)
                                                .clickable { seekTo(b.timeMs) }
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    Fmt.duration(b.timeMs),
                                                    color = TextBright,
                                                    fontSize = 11.sp,
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Filled.Close, null,
                                                    tint = TextFaint,
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clickable {
                                                            upsert(
                                                                rec.copy(bookmarks = rec.bookmarks - b)
                                                            )
                                                        },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---------- folder & tags ----------
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ChipBg)
                                .clickable { folderDialog = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Folder, null, tint = TextDim, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    rec.folder ?: stringResource(R.string.no_folder),
                                    color = if (rec.folder == null) TextFaint else TextBright,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ChipBg)
                                .clickable { tagDialog = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Sell, null, tint = TextDim, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.add_tag), color = TextDim, fontSize = 12.sp)
                            }
                        }
                        rec.tags.forEach { t ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color(0xFF2C2C30), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("#$t", color = TextBright, fontSize = 12.sp)
                                    Spacer(Modifier.width(5.dp))
                                    Icon(
                                        Icons.Filled.Close, null, tint = TextFaint,
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clickable { upsert(rec.copy(tags = rec.tags - t)) },
                                    )
                                }
                            }
                        }
                    }

                    // ---------- transcript ----------
                    Spacer(Modifier.height(12.dp))
                    if (syncEnabled) {
                        Text(
                            stringResource(R.string.sync_hint),
                            color = TextFaint,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        Column {
                            paragraphs.forEach { p ->
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    p.forEach { (gi, w) ->
                                        val active = gi == activeIdx
                                        Text(
                                            w.text,
                                            color = if (active) TextBright else TextBright.copy(alpha = 0.78f),
                                            fontSize = 16.sp,
                                            lineHeight = 27.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.clickable { seekTo((w.start * 1000).toLong()) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    } else {
                        MarkdownLite.render(
                            rec.text.ifBlank { stringResource(R.string.empty_transcript) },
                            MarkdownLite.Palette(
                                base = TextBright,
                                dim = TextDim,
                                highlightBg = HighlightBg,
                                accent = TextBright,
                            ),
                        ).let { rendered ->
                            Text(
                                rendered,
                                fontSize = 16.sp,
                                lineHeight = 27.sp,
                                color = TextBright,
                            )
                        }
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }

    // ---------- image viewer ----------
    viewerImage?.let { path ->
        Dialog(onDismissRequest = { viewerImage = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(color = Color.Black) {
                Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(20.dp))
                    val bmp = remember(path) {
                        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                    }
                    if (bmp != null) {
                        androidx.compose.foundation.Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    } else {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.empty_transcript), color = TextDim)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val r = viewerImage
                                viewerImage = null
                                if (r != null) {
                                    java.io.File(r).delete()
                                    upsert(rec.copy(images = rec.images - r))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White),
                        ) { Text(stringResource(R.string.delete_btn)) }
                        TextButton(onClick = { viewerImage = null }) {
                            Text(stringResource(R.string.dismiss), color = TextBright)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    // ---------- folder dialog ----------
    if (folderDialog) {
        AlertDialog(
            onDismissRequest = { folderDialog = false },
            containerColor = CardBg,
            titleContentColor = TextBright,
            title = { Text(stringResource(R.string.folder)) },
            text = {
                Column {
                    folderSuggestions().forEach { f ->
                        Text(
                            f,
                            color = if (rec.folder == f) TextBright else TextDim,
                            fontWeight = if (rec.folder == f) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    upsert(rec.copy(folder = f))
                                    folderDialog = false
                                }
                                .padding(12.dp),
                        )
                    }
                    Text(
                        stringResource(R.string.no_folder),
                        color = if (rec.folder == null) TextBright else TextDim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                upsert(rec.copy(folder = null))
                                folderDialog = false
                            }
                            .padding(12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { folderDialog = false }) {
                    Text(stringResource(R.string.dismiss), color = TextBright)
                }
            },
        )
    }

    // ---------- tag dialog ----------
    if (tagDialog) {
        var tagText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { tagDialog = false },
            containerColor = CardBg,
            titleContentColor = TextBright,
            textContentColor = TextDim,
            title = { Text(stringResource(R.string.add_tag)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = tagText,
                        onValueChange = { tagText = it },
                        placeholder = { Text(stringResource(R.string.new_tag_hint), color = TextFaint) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ChipBg,
                            unfocusedContainerColor = ChipBg,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = TextBright,
                            focusedTextColor = TextBright,
                            unfocusedTextColor = TextBright,
                        ),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.tags_hint),
                        fontSize = 11.sp,
                        color = TextFaint,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val tags = tagText.split(Regex("[,،\\s]+")).map { it.trim().removePrefix("#") }
                        .filter { it.isNotBlank() }.distinct()
                    if (tags.isNotEmpty()) {
                        upsert(rec.copy(tags = (rec.tags + tags).distinct()))
                    }
                    tagDialog = false
                }) { Text(stringResource(R.string.save), color = TextBright) }
            },
            dismissButton = {
                TextButton(onClick = { tagDialog = false }) {
                    Text(stringResource(R.string.cancel), color = TextDim)
                }
            },
        )
    }

    // ---------- editor ----------
    if (editing) {
        EditorDialog(
            initial = TextFieldValue(rec.text),
            onCancel = { editing = false },
            onSave = { v ->
                editing = false
                upsert(
                    rec.copy(
                        text = v.text,
                        editedAt = if (v.text != rec.text) System.currentTimeMillis() else rec.editedAt,
                    )
                )
                Toast.makeText(ctx, R.string.saved_short, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun ImageThumb(path: String, onClick: () -> Unit) {
    val bmp = remember(path) {
        runCatching {
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })
        }.getOrNull()
    }
    if (bmp != null) {
        androidx.compose.foundation.Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick),
        )
    } else {
        Box(
            Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ChipBg)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text("🖼", color = TextDim)
        }
    }
}

@Composable
private fun EditorDialog(initial: TextFieldValue, onCancel: () -> Unit, onSave: (TextFieldValue) -> Unit) {
    var value by remember { mutableStateOf(initial) }

    fun wrap(marker: String) {
        val (t, r) = MarkdownLite.wrapSelection(value.text, value.selection.min, value.selection.max, marker)
        value = TextFieldValue(t, r)
    }
    fun prefix(p: String) {
        val (t, r) = MarkdownLite.insertPrefix(value.text, value.selection.min, p)
        value = TextFieldValue(t, r)
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.Close, null, tint = TextBright)
                    }
                    Text(
                        stringResource(R.string.edit_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextBright,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onSave(value) }) {
                        Text(stringResource(R.string.save), color = TextBright, fontWeight = FontWeight.SemiBold)
                    }
                }
                // markdown toolbar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToolChip(Icons.Filled.FormatBold, stringResource(R.string.tool_bold)) { wrap("**") }
                    ToolChip(Icons.Filled.FormatItalic, stringResource(R.string.tool_italic)) { wrap("*") }
                    ToolChip(Icons.Filled.Highlight, stringResource(R.string.tool_highlight)) { wrap("==") }
                    ToolChip(null, stringResource(R.string.tool_check)) { prefix("- [ ] ") }
                    ToolChip(Icons.Filled.FormatListBulleted, stringResource(R.string.tool_bullet)) { prefix("- ") }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CardBg,
                        unfocusedContainerColor = CardBg,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        cursorColor = TextBright,
                        focusedTextColor = TextBright,
                        unfocusedTextColor = TextBright,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextBright),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.editor_hint),
                    fontSize = 11.sp,
                    color = TextFaint,
                )
            }
        }
    }
}

@Composable
private fun ToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let {
                Icon(it, null, tint = TextBright, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(label, color = TextBright, fontSize = 12.sp)
        }
    }
}
