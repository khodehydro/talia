package com.talia.voice.data

import android.content.Context
import com.talia.voice.engine.AsrWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object RecordingStatus {
    const val TRANSCRIBING = "transcribing"
    const val DONE = "done"
    const val FAILED = "failed"
}

object RecordingSource {
    const val MIC = "mic"
    const val IMPORT = "import"
}

@Serializable
data class Bookmark(
    val timeMs: Long,
    val label: String = "",
)

@Serializable
data class Recording(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val durationMs: Long = 0,
    val lang: String = "fa",
    val source: String = RecordingSource.MIC,
    val audioPath: String? = null,
    val audioSize: Long = 0,
    val text: String = "",
    val words: List<AsrWord> = emptyList(),
    val status: String = RecordingStatus.DONE,
    val error: String? = null,
    // rich-organization fields (added later, all optional for old JSON files)
    val folder: String? = null,
    val tags: List<String> = emptyList(),
    val images: List<String> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val editedAt: Long = 0,
)

/** JSON-file backed repository of recordings (metadata + transcripts). */
class RecordingStore(context: Context) {

    private val file = File(context.filesDir, "recordings.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _recordings = MutableStateFlow<List<Recording>>(emptyList())
    val recordings: StateFlow<List<Recording>> = _recordings

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val list = if (file.exists()) {
                runCatching { json.decodeFromString<List<Recording>>(file.readText()) }.getOrDefault(emptyList())
            } else emptyList()
            _recordings.value = list.sortedByDescending { it.createdAt }
        }
    }

    suspend fun nextId(): Long = mutex.withLock {
        (_recordings.value.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    suspend fun upsert(recording: Recording) {
        mutex.withLock {
            val list = _recordings.value.toMutableList()
            val idx = list.indexOfFirst { it.id == recording.id }
            if (idx >= 0) list[idx] = recording else list.add(recording)
            list.sortByDescending { it.createdAt }
            persistLocked(list)
            _recordings.value = list
        }
    }

    suspend fun delete(id: Long): Recording? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val list = _recordings.value.toMutableList()
            val rec = list.firstOrNull { it.id == id }
            list.removeAll { it.id == id }
            persistLocked(list)
            _recordings.value = list
            rec
        }
    }

    private fun persistLocked(list: List<Recording>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(list))
        if (!tmp.renameTo(file)) {
            file.writeText(json.encodeToString(list))
            tmp.delete()
        }
    }
}
