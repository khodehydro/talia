package com.talia.voice.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.talia.voice.LocalAppContainer
import com.talia.voice.R
import com.talia.voice.data.DownloadState
import com.talia.voice.data.ModelCatalog
import com.talia.voice.util.Fmt
import com.talia.voice.util.Share
import kotlinx.coroutines.launch

@Composable
fun ModelsScreen() {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    val installedPacks by container.modelStore.installedPacks.collectAsStateWithLifecycle()
    val installedEssentials by container.modelStore.installedEssentials.collectAsStateWithLifecycle()
    val downloads by container.modelStore.downloads.collectAsStateWithLifecycle()

    val themePref by container.prefs.theme.collectAsStateWithLifecycle(0)
    val fastDecode by container.prefs.fastDecode.collectAsStateWithLifecycle(false)
    val keepAudio by container.prefs.keepAudio.collectAsStateWithLifecycle(true)
    val langPref by container.prefs.langPref.collectAsStateWithLifecycle("auto")

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                stringResource(R.string.models_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
        }

        // ---- essentials ----
        item {
            SectionHeader(stringResource(R.string.models_essentials))
        }
        items(3) { i ->
            val e = listOf(ModelCatalog.VAD, ModelCatalog.PARA, ModelCatalog.LID)[i]
            val label = when (e.id) {
                "vad" -> stringResource(R.string.essential_vad)
                "para" -> stringResource(R.string.essential_para)
                else -> stringResource(R.string.essential_lid)
            }
            FileRow(
                title = label,
                subtitle = e.sizeLabel,
                installed = e.id in installedEssentials,
                state = downloads[e.id],
                onDownload = { container.modelStore.startDownload(e.id) },
                onDelete = { scope.launch { container.modelStore.delete(e.id) } },
                deletable = false,
                bundled = true,
            )
        }

        // ---- packs ----
        item {
            Column(Modifier.padding(top = 12.dp)) {
                SectionHeader(stringResource(R.string.models_packs))
                Text(
                    stringResource(R.string.models_packs_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(ModelCatalog.packs.size) { i ->
            val p = ModelCatalog.packs[i]
            FileRow(
                title = p.display,
                subtitle = p.langs.joinToString(" · ") { ModelCatalog.langName(it) } + " — " + p.sizeLabel,
                installed = p.id in installedPacks,
                state = downloads[p.id],
                onDownload = { container.modelStore.startDownload(p.id) },
                onDelete = { scope.launch { container.modelStore.delete(p.id) } },
                deletable = true,
                bundled = p.bundled,
            )
        }

        // ---- settings ----
        item {
            SectionHeader(stringResource(R.string.settings_title), topPadding = 16.dp)
        }
        item {
            SettingsCard {
                Text(stringResource(R.string.setting_theme), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = themePref == 0,
                        onClick = { scope.launch { container.prefs.setTheme(0) } },
                        label = { Text(stringResource(R.string.theme_system)) },
                    )
                    FilterChip(
                        selected = themePref == 1,
                        onClick = { scope.launch { container.prefs.setTheme(1) } },
                        label = { Text(stringResource(R.string.theme_dark)) },
                    )
                    FilterChip(
                        selected = themePref == 2,
                        onClick = { scope.launch { container.prefs.setTheme(2) } },
                        label = { Text(stringResource(R.string.theme_light)) },
                    )
                }
            }
        }
        item {
            SettingsCard {
                Text(stringResource(R.string.setting_decoding), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !fastDecode,
                        onClick = { scope.launch { container.prefs.setFastDecode(false) } },
                        label = { Text(stringResource(R.string.decode_accurate)) },
                    )
                    FilterChip(
                        selected = fastDecode,
                        onClick = { scope.launch { container.prefs.setFastDecode(true) } },
                        label = { Text(stringResource(R.string.decode_fast)) },
                    )
                }
            }
        }
        item {
            SettingsCard {
                SettingSwitch(
                    title = stringResource(R.string.setting_keep_audio),
                    desc = stringResource(R.string.keep_audio_desc),
                    checked = keepAudio,
                    onChange = { scope.launch { container.prefs.setKeepAudio(it) } },
                )
                Spacer(Modifier.height(12.dp))
                SettingSwitch(
                    title = stringResource(R.string.setting_auto_lang),
                    desc = stringResource(R.string.auto_lang_desc),
                    checked = langPref == "auto",
                    onChange = { scope.launch { container.prefs.setLangPref(if (it) "auto" else "fa") } },
                )
            }
        }

        // ---- about ----
        item {
            Card(
                Modifier.fillMaxWidth().padding(bottom = 24.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.about_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { Share.openUrl(ctx, "https://github.com/dkaraush/tinyasr") }) {
                        Text(stringResource(R.string.open_source_page))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String, topPadding: Int = 8) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = topPadding.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun SettingSwitch(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun FileRow(
    title: String,
    subtitle: String,
    installed: Boolean,
    state: DownloadState?,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    deletable: Boolean,
    bundled: Boolean = false,
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    state != null && state.error == null && !bundled -> {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    installed -> {
                        Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                        if (bundled) {
                            Text(
                                stringResource(R.string.bundled_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        if (deletable && !bundled) {
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    else -> {
                        Button(onClick = onDownload) { Text(stringResource(R.string.download)) }
                    }
                }
            }
            state?.let { st ->
                if (st.error != null && !bundled) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.download_failed) + " — " + st.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDownload) { Text(stringResource(R.string.action_retry)) }
                    }
                } else if (st.total > 0 && installed.not()) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { st.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        Fmt.bytes(st.bytes) + " / " + Fmt.bytes(st.total),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
