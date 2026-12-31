package com.talia.voice

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.talia.voice.data.ModelCatalog
import com.talia.voice.data.ModelStore
import com.talia.voice.data.Prefs
import com.talia.voice.data.RecordingStore
import com.talia.voice.engine.AsrWord
import com.talia.voice.engine.RecognitionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TaliaApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        container = AppContainer(this)
        container.appScope.launch {
            // install the bundled Persian model + essentials from APK assets (offline)
            container.modelStore.installBundled()
            container.recordingStore.load()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                AppContainer.NOTIF_CHANNEL,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = getString(R.string.notif_channel_desc) }
            nm.createNotificationChannel(ch)
        }
    }
}

/** Simple manual DI container. */
class AppContainer(private val app: TaliaApp) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = Prefs(app)
    val modelStore = ModelStore(app, appScope)
    val recordingStore = RecordingStore(app)
    val engine = RecognitionEngine(modelStore)

    val importing = MutableStateFlow(false)

    /**
     * Imports an audio file (mp3/m4a/wav/ogg…), decodes it to 16 kHz mono PCM
     * and runs the full-context second pass.
     */
    fun importAudio(uri: android.net.Uri) {
        appScope.launch {
            importing.value = true
            var raw: java.io.File? = null
            var id = -1L
            try {
                id = recordingStore.nextId()
                val recDir = java.io.File(app.filesDir, "recordings").apply { mkdirs() }
                val orig = java.io.File(recDir, "import-$id")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    orig.outputStream().use { input.copyTo(it) }
                } ?: error("cannot read uri")

                raw = java.io.File(app.cacheDir, "import-$id.pcm16k")
                val durationMs = com.talia.voice.audio.AudioImport.decodeToPcm16k(app, uri, raw)

                val keepAudio = prefs.keepAudio.first()
                val fast = prefs.fastDecode.first()
                val installed = modelStore.installedPacks.value

                // language: explicit pref, else auto-detect from the first 30 s
                var lang = prefs.langPref.first()
                if (lang == "auto") {
                    val sample = readFirstSeconds(raw, 30)
                    lang = engine.detectLang(sample, modelStore.installedLangs().joinToString(",")) ?: "fa"
                }
                val packId = ModelCatalog.packForLang(lang, installed)?.id ?: "fa"

                var rec = com.talia.voice.data.Recording(
                    id = id,
                    title = com.talia.voice.util.Fmt.date(System.currentTimeMillis())
                        .let { app.getString(R.string.imported_noun) + " — " + it },
                    createdAt = System.currentTimeMillis(),
                    durationMs = durationMs,
                    lang = lang,
                    source = com.talia.voice.data.RecordingSource.IMPORT,
                    audioPath = if (keepAudio) orig.absolutePath else null,
                    audioSize = orig.length(),
                    status = com.talia.voice.data.RecordingStatus.TRANSCRIBING,
                )
                recordingStore.upsert(rec)

                RecordingBus.transcribeProgress.update { it + (id to 0f) }
                val words = engine.transcribeFile(
                    audio = raw,
                    isWav = false,
                    lang = lang,
                    packId = packId,
                    beam = if (fast) 1 else 4,
                ) { p -> RecordingBus.transcribeProgress.update { it + (id to p) } }
                val text = com.talia.voice.engine.AsrEvents.assembleText(words)
                rec = rec.copy(
                    text = text,
                    words = words,
                    status = com.talia.voice.data.RecordingStatus.DONE,
                )
                recordingStore.upsert(rec)
                raw.delete()
                if (!keepAudio) orig.delete()
            } catch (t: Throwable) {
                RecordingBus.error.value = t.message ?: "import error"
            } finally {
                raw?.delete()
                if (id > 0) {
                    RecordingBus.transcribeProgress.update { it - id }
                }
                importing.value = false
            }
        }
    }

    private suspend fun readFirstSeconds(file: java.io.File, seconds: Int): FloatArray {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val shorts = ShortArray(seconds * 16000)
            var filled = 0
            com.talia.voice.engine.RecognitionEngine.openPcm(file, false).use { r ->
                filled = r.read(shorts)
                if (filled < 0) filled = 0
            }
            FloatArray(filled) { shorts[it] / 32768f }
        }
    }

    companion object {
        const val NOTIF_CHANNEL = "recording"
    }
}

/** Live state of recording & transcription, shared between service and UI. */
object RecordingBus {

    enum class Phase { Idle, Preparing, Recording, Finalizing }

    val phase = MutableStateFlow(Phase.Idle)
    val level = MutableStateFlow(0f)
    val elapsedMs = MutableStateFlow(0L)
    val paused = MutableStateFlow(false)
    val committedWords = MutableStateFlow<List<AsrWord>>(emptyList())
    val partialText = MutableStateFlow("")
    val detectedLang = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)

    /** recording id → 0..1 second-pass progress */
    val transcribeProgress = MutableStateFlow<Map<Long, Float>>(emptyMap())

    fun reset() {
        phase.value = Phase.Idle
        level.value = 0f
        elapsedMs.value = 0L
        paused.value = false
        committedWords.value = emptyList()
        partialText.value = ""
        detectedLang.value = null
        error.value = null
    }
}
