package com.talia.voice.engine

import com.talia.voice.data.ModelStore
import com.talia.voice.native.TaliaNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Owns the loaded tinyasr model handle and all blocking inference calls.
 * Streaming pushes run on a dedicated single thread (JNI per-object requirement);
 * second passes run on Dispatchers.Default (models serve several sessions safely).
 */
class RecognitionEngine(private val modelStore: ModelStore) {

    private val engineExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "talia-asr").apply { isDaemon = true }
    }
    val engineDispatcher = engineExecutor.asCoroutineDispatcher()

    private val modelMutex = Mutex()
    private val lidMutex = Mutex()

    @Volatile
    private var loadedPack: String? = null

    @Volatile
    private var modelHandle: Long = 0

    @Volatile
    private var lidHandle: Long = 0

    fun nativeAvailable(): Boolean = try {
        TaliaNative.version() > 0
    } catch (t: Throwable) {
        false
    }

    /**
     * Loads (or returns) the model handle for [packId]. Frees a previously
     * loaded pack first — one model at a time (~120 MB RAM each).
     */
    suspend fun modelHandle(packId: String): Long = modelMutex.withLock {
        if (loadedPack == packId && modelHandle != 0L) return modelHandle
        if (modelHandle != 0L) {
            TaliaNative.freeModel(modelHandle)
            modelHandle = 0
            loadedPack = null
        }
        withContext(Dispatchers.IO) { modelStore.ensureEssentials() }
        val h = withContext(Dispatchers.IO) {
            val para = modelStore.paraFile()
            TaliaNative.loadModel(
                asrPath = modelStore.packFile(packId).absolutePath,
                vadPath = modelStore.vadFile().absolutePath,
                paraPath = if (para.exists()) para.absolutePath else null,
            )
        }
        check(h != 0L) { "tinyasr load failed for $packId" }
        TaliaNative.setThreads(h, guessThreads())
        modelHandle = h
        loadedPack = packId
        h
    }

    private fun guessThreads(): Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)

    fun currentLangs(): List<String> {
        val h = modelHandle
        if (h == 0L) return emptyList()
        return runCatching {
            (0 until TaliaNative.langCount(h)).mapNotNull { TaliaNative.lang(h, it) }
        }.getOrDefault(emptyList())
    }

    /** Loads tinylid once (4 MB) for automatic spoken-language detection. */
    suspend fun lidHandle(): Long? = lidMutex.withLock {
        if (lidHandle != 0L) return lidHandle
        val file = modelStore.lidFile()
        val vad = modelStore.vadFile()
        if (!file.exists() || !vad.exists()) return null
        val h = withContext(Dispatchers.IO) {
            runCatching { TaliaNative.lidLoad(file.absolutePath) }.getOrDefault(0L)
        }
        if (h == 0L) return null
        withContext(Dispatchers.IO) {
            runCatching { TaliaNative.lidSetVad(h, vad.absolutePath) }
        }
        lidHandle = h
        h
    }

    /** Detects the spoken language among [candidates]; null when no speech / no tinylid. */
    suspend fun detectLang(pcm: FloatArray, candidates: String): String? {
        val h = lidHandle() ?: return null
        return withContext(engineDispatcher) {
            val json = TaliaNative.lidDetect(h, pcm, candidates) ?: return@withContext null
            AsrLangDetect.parse(json)
        }
    }

    fun shutdown() {
        runCatching {
            if (lidHandle != 0L) TaliaNative.lidFree(lidHandle)
            if (modelHandle != 0L) TaliaNative.freeModel(modelHandle)
        }
        lidHandle = 0
        modelHandle = 0
        loadedPack = null
        engineExecutor.shutdown()
    }

    // ---- second pass over a finished recording ----

    /**
     * Full-context beam pass over a finished PCM file.
     * [isWav] = RIFF/WAVE s16le mono 16k (mic recordings); otherwise raw s16le mono 16k.
     */
    suspend fun transcribeFile(
        audio: File,
        isWav: Boolean,
        lang: String,
        packId: String,
        beam: Int,
        onProgress: (Float) -> Unit,
    ): List<AsrWord> = withContext(Dispatchers.Default) {
        val model = modelHandle(packId)
        val f = TaliaNative.fileNew(model, lang, if (beam <= 1) 1 else 0)
        check(f != 0L) { "tinyasr file pass failed to start" }
        val words = mutableListOf<AsrWord>()
        try {
            openPcm(audio, isWav).use { reader ->
                val chunk = ShortArray(16000 * 10)
                while (true) {
                    val n = reader.read(chunk)
                    if (n <= 0) break
                    val floats = FloatArray(n) { chunk[it] / 32768f }
                    TaliaNative.filePush(f, floats)
                    drainFile(f, words)
                    onProgress(TaliaNative.fileProgress(f))
                }
            }
            TaliaNative.fileFinish(f)
            while (true) {
                val payload = TaliaNative.fileNext(f) ?: break
                words += AsrEvents.parseWords(payload)
            }
            onProgress(1f)
        } finally {
            TaliaNative.fileFree(f)
        }
        words
    }

    private fun drainFile(file: Long, into: MutableList<AsrWord>) {
        while (true) {
            val payload = TaliaNative.fileNext(file) ?: return
            into += AsrEvents.parseWords(payload)
        }
    }

    companion object {
        /** Opens s16le mono 16 kHz PCM; WAV header is skipped when [isWav]. */
        fun openPcm(file: File, isWav: Boolean): PcmReader = PcmReader.open(file, isWav)
    }
}

object AsrLangDetect {
    fun parse(json: String): String? = runCatching {
        Json.parseToJsonElement(json).jsonObject["lang"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()
}

/** Sequential reader of little-endian s16 PCM. */
class PcmReader private constructor(
    private val input: InputStream,
    private val limit: Long,
) : java.io.Closeable {
    private var readBytes = 0L
    private val buf = ByteArray(1 shl 16)

    fun read(dest: ShortArray): Int {
        val maxShorts = minOf(dest.size.toLong(), (limit - readBytes) / 2).toInt()
        if (maxShorts <= 0) return -1
        val wantBytes = maxShorts * 2
        var filled = 0
        while (filled < wantBytes) {
            val r = input.read(buf, filled, wantBytes - filled)
            if (r < 0) break
            filled += r
        }
        if (filled < 2) return -1
        readBytes += filled
        val shorts = filled / 2
        var i = 0
        while (i < shorts) {
            val lo = buf[i * 2].toInt() and 0xFF
            val hi = buf[i * 2 + 1].toInt() and 0xFF
            dest[i] = ((hi shl 8) or lo).toShort()
            i++
        }
        return shorts
    }

    override fun close() {
        input.close()
    }

        companion object {
            fun open(file: File, isWav: Boolean): PcmReader {
                val raw = BufferedInputStream(FileInputStream(file), 1 shl 16)
                return if (isWav) {
                    PcmReader(raw, skipWavHeader(raw))
                } else {
                    PcmReader(raw, file.length())
                }
            }

            /** Scans RIFF chunks until "data"; returns the PCM byte length. */
            private fun skipWavHeader(input: InputStream): Long {
                val id = ByteArray(4)
                val hdr = ByteArray(4)
                check(input.read(id, 0, 12) == 12) { "bad wav header" }
                while (true) {
                    val r1 = input.read(id, 0, 4)
                    val r2 = input.read(hdr, 0, 4)
                    if (r1 < 4 || r2 < 4) error("wav: no data chunk")
                    val size = (hdr[0].toInt() and 0xFF) or
                        ((hdr[1].toInt() and 0xFF) shl 8) or
                        ((hdr[2].toInt() and 0xFF) shl 16) or
                        ((hdr[3].toInt() and 0xFF) shl 24)
                    val name = String(id, 0, 4, Charsets.US_ASCII)
                    if (name == "data") return size.toLong()
                    var skipped = 0L
                    while (skipped < size) {
                        val r = input.skip(size - skipped)
                        if (r <= 0) break
                        skipped += r
                    }
                    if (size % 2 == 1) input.read(hdr, 0, 1)
                }
            }
        }
}
