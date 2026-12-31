package com.talia.voice.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.LocalAppContainer
import com.talia.voice.R
import com.talia.voice.RecordingBus
import com.talia.voice.data.ModelCatalog
import com.talia.voice.data.Recording
import com.talia.voice.data.RecordingStatus
import com.talia.voice.util.Fmt
import kotlinx.coroutines.launch

private val CardBg = Color(0xFF141418)
private val ChipBg = Color(0xFF1F1F24)
private val TextBright = Color(0xFFF2F2F7)
private val TextDim = Color(0xFF98989F)
private val TextFaint = Color(0xFF6B6B70)
private val Red = Color(0xFFFF453A)

@Composable
fun LibraryScreen() {
    val container = LocalAppContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val recordings by container.recordingStore.recordings.collectAsStateWithLifecycle()
    val progress by RecordingBus.transcribeProgress.collectAsStateWithLifecycle()
    val importing by container.importing.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var folderFilter by remember { mutableStateOf<String?>(null) }
    var detailId by remember { mutableStateOf<Long?>(null) }
    var deleteTarget by remember { mutableStateOf<Recording?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) container.importAudio(uri)
    }

    val folders = remember(recordings) { recordings.mapNotNull { it.folder }.distinct() }
    val filtered = remember(recordings, query, folderFilter) {
        recordings
            .filter { folderFilter == null || it.folder == folderFilter }
            .filter {
                query.isBlank() || it.title.contains(query, true) || it.text.contains(query, true) ||
                    it.tags.any { t -> t.contains(query, true) }
            }
    }

    Scaffold(
        containerColor = Color.Black,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { importLauncher.launch("audio/*") },
                containerColor = ChipBg,
                contentColor = TextBright,
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.import_audio))
            }
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tab_library),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextBright,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    Fmt.fa(recordings.size.toString()) + " " + stringResource(R.string.items_count),
                    color = TextFaint,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_hint), color = TextFaint) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = TextFaint) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ChipBg,
                    unfocusedContainerColor = ChipBg,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = TextBright,
                    focusedTextColor = TextBright,
                    unfocusedTextColor = TextBright,
                ),
            )
            if (folders.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FolderChip(
                        label = stringResource(R.string.all_folders),
                        selected = folderFilter == null,
                        onClick = { folderFilter = null },
                    )
                    folders.forEach { f ->
                        FolderChip(
                            label = f,
                            selected = folderFilter == f,
                            onClick = { folderFilter = if (folderFilter == f) null else f },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (importing) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = TextDim)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.importing), style = MaterialTheme.typography.bodySmall, color = TextDim)
                }
            }

            if (filtered.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.LibraryMusic, null,
                            tint = TextFaint.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(
                                if (recordings.isEmpty()) R.string.library_empty
                                else R.string.no_results
                            ),
                            color = TextDim,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (recordings.isEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.library_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextFaint,
                            )
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.id }) { rec ->
                        RecordingCard(
                            rec = rec,
                            progress = progress[rec.id],
                            onOpen = { detailId = rec.id },
                            onDelete = { deleteTarget = rec },
                        )
                    }
                    item { Spacer(Modifier.height(90.dp)) }
                }
            }
        }
    }

    detailId?.let { id ->
        recordings.firstOrNull { it.id == id }?.let { rec ->
            RecordingDetail(rec = rec, onDismiss = { detailId = null })
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = CardBg,
            titleContentColor = TextBright,
            textContentColor = TextDim,
            title = { Text(stringResource(R.string.delete_confirm)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        container.recordingStore.delete(target.id)?.let { r ->
                            r.audioPath?.let { p -> java.io.File(p).delete() }
                            r.images.forEach { java.io.File(it).delete() }
                        }
                        Toast.makeText(ctx, R.string.deleted, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.delete_btn), color = Red) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel), color = TextBright)
                }
            },
        )
    }
}

@Composable
private fun FolderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = ChipBg,
            labelColor = TextDim,
            selectedContainerColor = TextBright,
            selectedLabelColor = Color.Black,
        ),
        border = null,
    )
}

@Composable
private fun RecordingCard(
    rec: Recording,
    progress: Float?,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // play bubble
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ChipBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (rec.status == RecordingStatus.TRANSCRIBING) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow,
                        null,
                        tint = TextBright,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        rec.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            Fmt.duration(rec.durationMs),
                            color = TextDim,
                            fontSize = 12.sp,
                        )
                        Text("·", color = TextFaint, fontSize = 12.sp)
                        Text(
                            Fmt.dateShort(rec.createdAt),
                            color = TextFaint,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                        rec.folder?.let { f ->
                            Text("·", color = TextFaint, fontSize = 12.sp)
                            Icon(Icons.Filled.Folder, null, tint = TextFaint, modifier = Modifier.size(13.dp))
                            Text(f, color = TextFaint, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = null, tint = TextDim)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_copy)) },
                            onClick = {
                                menuOpen = false
                                com.talia.voice.util.Share.copy(ctx, rec.text.ifBlank { rec.title })
                                Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share_text)) },
                            onClick = {
                                menuOpen = false
                                com.talia.voice.util.Share.shareText(ctx, rec.text, rec.title)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_export_srt)) },
                            leadingIcon = { Icon(Icons.Filled.Subtitles, null) },
                            onClick = {
                                menuOpen = false
                                com.talia.voice.util.Share.exportSrt(ctx, rec)
                            },
                        )
                        rec.audioPath?.let { p ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_share_audio)) },
                                leadingIcon = { Icon(Icons.Filled.MusicNote, null) },
                                onClick = {
                                    menuOpen = false
                                    com.talia.voice.util.Share.shareAudio(ctx, java.io.File(p))
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = Red) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            // transcript preview
            if (rec.text.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    rec.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextDim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (rec.status) {
                    RecordingStatus.TRANSCRIBING -> {
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.weight(1f),
                                color = TextBright,
                                trackColor = ChipBg,
                            )
                        } else {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = TextDim)
                        }
                        Text(stringResource(R.string.status_transcribing), fontSize = 12.sp, color = TextDim)
                    }
                    RecordingStatus.FAILED -> {
                        Text(
                            stringResource(R.string.status_failed),
                            fontSize = 12.sp,
                            color = Red,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    else -> {
                        if (rec.tags.isNotEmpty()) {
                            Text(
                                rec.tags.joinToString("  ") { "#$it" },
                                fontSize = 12.sp,
                                color = TextFaint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Text(
                                ModelCatalog.langName(rec.lang),
                                fontSize = 12.sp,
                                color = TextFaint,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rec.images.isNotEmpty()) {
                            Text(
                                Fmt.fa(rec.images.size.toString()) + " 🖼",
                                fontSize = 12.sp,
                                color = TextFaint,
                            )
                        }
                    }
                }
            }
        }
    }
}
