package com.talia.voice.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

data class DownloadState(
    val progress: Float = 0f,
    val bytes: Long = 0,
    val total: Long = 0,
    val error: String? = null,
)

/**
 * Manages on-device tinyasr model files: downloads, gzip-decompress, install/delete.
 * Files live in filesDir/models/. Downloads stream through GZIP so memory stays flat.
 */
class ModelStore(context: Context, private val scope: CoroutineScope) {

    val dir: File = File(context.filesDir, "models").apply { mkdirs() }

    private val appContext = context.applicationContext

    private val jobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads

    private val _installedPacks = MutableStateFlow<Set<String>>(emptySet())
    val installedPacks: StateFlow<Set<String>> = _installedPacks

    private val _installedEssentials = MutableStateFlow<Set<String>>(emptySet())
    val installedEssentials: StateFlow<Set<String>> = _installedEssentials

    private val fileMutex = Mutex()

    init {
        rescan()
    }

    fun rescan() {
        val files = dir.listFiles()?.mapTo(mutableSetOf()) { it.name } ?: emptySet()
        _installedPacks.value = ModelCatalog.packs.filter { it.localName in files }.map { it.id }.toSet()
        _installedEssentials.value = ModelCatalog.essentials.filter { it.localName in files }.map { it.id }.toSet()
    }

    fun isDownloading(fileId: String): Boolean = jobs[fileId]?.isActive == true

    fun packFile(packId: String): File = File(dir, ModelCatalog.pack(packId).localName)
    fun vadFile(): File = File(dir, ModelCatalog.VAD.localName)
    fun paraFile(): File = File(dir, ModelCatalog.PARA.localName)
    fun lidFile(): File = File(dir, ModelCatalog.LID.localName)

    /** Union of language codes of installed packs — used as tinylid candidates. */
    fun installedLangs(): List<String> =
        ModelCatalog.packs.filter { it.id in _installedPacks.value }.flatMap { it.langs }.distinct()

    fun startDownload(fileId: String) {
        if (jobs[fileId]?.isActive == true) return
        if (fileId in ModelCatalog.bundledFileIds) {
            // bundled inside the APK — restore from assets instead of downloading
            jobs[fileId] = scope.launch { installBundled() }
            return
        }
        jobs[fileId] = scope.launch(Dispatchers.IO) { doDownload(fileId) }
    }

    /**
     * Installs the files bundled in the APK (Persian pack + VAD/tinypar/tinylid)
     * into filesDir/models. Safe to call repeatedly; runs offline.
     */
    suspend fun installBundled() = withContext(Dispatchers.IO) {
        var changed = false
        for ((_, asset, local) in ModelCatalog.bundledFiles) {
            val dst = File(dir, local)
            if (dst.exists()) continue
            try {
                appContext.assets.open(asset).use { input ->
                    val tmp = File(dir, "$local.part")
                    tmp.outputStream().use { input.copyTo(it) }
                    if (!tmp.renameTo(dst)) {
                        tmp.copyTo(dst, overwrite = true)
                        tmp.delete()
                    }
                }
                changed = true
            } catch (_: Exception) {
                File(dir, "$local.part").delete()
            }
        }
        if (changed) rescan()
    }

    suspend fun await(fileId: String) {
        jobs[fileId]?.join()
    }

    /** VAD + paragraph model are required by the engine; restore from the APK assets first, download if still missing. */
    suspend fun ensureEssentials() {
        installBundled()
        for (f in listOf(ModelCatalog.VAD, ModelCatalog.PARA)) {
            if (File(dir, f.localName).exists()) continue
            startDownload(f.id)
        }
        await(ModelCatalog.VAD.id)
        await(ModelCatalog.PARA.id)
    }

    suspend fun delete(fileId: String) = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val name = when (fileId) {
                ModelCatalog.VAD.id -> ModelCatalog.VAD.localName
                ModelCatalog.PARA.id -> ModelCatalog.PARA.localName
                ModelCatalog.LID.id -> ModelCatalog.LID.localName
                else -> ModelCatalog.packs.firstOrNull { it.id == fileId }?.localName ?: return@withLock
            }
            File(dir, name).delete()
        }
        rescan()
    }

    private suspend fun doDownload(fileId: String) = withContext(Dispatchers.IO) {
        val info = when (fileId) {
            ModelCatalog.VAD.id -> Triple(ModelCatalog.VAD.remoteName, ModelCatalog.VAD.localName, ModelCatalog.VAD)
            ModelCatalog.PARA.id -> Triple(ModelCatalog.PARA.remoteName, ModelCatalog.PARA.localName, ModelCatalog.PARA)
            ModelCatalog.LID.id -> Triple(ModelCatalog.LID.remoteName, ModelCatalog.LID.localName, ModelCatalog.LID)
            else -> {
                val p = ModelCatalog.packs.firstOrNull { it.id == fileId }
                    ?: return@withContext
                Triple(p.remoteName, p.localName, p)
            }
        }
        val (remote, local, _) = info
        _downloads.update { it + (fileId to DownloadState()) }
        try {
            fileMutex.withLock { downloadAndUnpack(fileId, remote, local) }
        } catch (t: Throwable) {
            _downloads.update {
                it + (fileId to (it[fileId]?.copy(error = t.message ?: "error") ?: DownloadState(error = t.message)))
            }
        } finally {
            jobs.remove(fileId)
        }
    }

    private fun downloadAndUnpack(fileId: String, remoteName: String, localName: String) {
        val conn = URL(ModelCatalog.BASE_URL + remoteName).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 20000
            conn.readTimeout = 45000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "talia-android/1.0")
            conn.connect()
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            val tmp = File(dir, "$localName.part")
            var copied = 0L
            var lastReport = 0L
            GZIPInputStream(BufferedInputStream(conn.inputStream, 1 shl 16)).use { gz ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val r = gz.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        copied += r
                        if (total > 0 && copied - lastReport >= (1 shl 19)) {
                            lastReport = copied
                            val st = DownloadState(progress = copied.toFloat() / total, bytes = copied, total = total)
                            _downloads.update { it + (fileId to st) }
                        }
                    }
                }
            }
            val dst = File(dir, localName)
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
            _downloads.update { it - fileId }
            rescan()
        } finally {
            conn.disconnect()
        }
    }
}
