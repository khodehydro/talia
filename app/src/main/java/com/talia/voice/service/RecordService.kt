package com.talia.voice.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.talia.voice.AppContainer
import com.talia.voice.R
import com.talia.voice.RecordingBus
import com.talia.voice.TaliaApp
import com.talia.voice.audio.AudioRecorder
import com.talia.voice.audio.WavWriter
import com.talia.voice.data.ModelCatalog
import com.talia.voice.data.Recording
import com.talia.voice.data.RecordingSource
import com.talia.voice.data.RecordingStatus
import com.talia.voice.engine.AsrEvents
import com.talia.voice.engine.StreamingTranscriber
import com.talia.voice.MainActivity
import com.talia.voice.util.Fmt
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground service that owns the mic + streaming session, so recording
 * survives leaving the app. On stop it saves the WAV and hands the
 * full-context second pass to the app scope.
 */
class RecordService : Service() {

    private val container: AppContainer by lazy { (application as TaliaApp).container }

    private var recorder: AudioRecorder? = null
    private var wav: WavWriter? = null
    private var transcriber: StreamingTranscriber? = null
    private var channel: Channel<FloatArray>? = null
    private var consumeJob: Job? = null
    private var audioFile: File? = null
    private var recordingId = 0L
    private var startedAt = 0L

    @Volatile
    private var paused = false
    private var accumulatedMs = 0L
    private var lastResumeAt = 0L

    @Volatile
    private var beam = 0

    private val stopping = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording(save = true)
            ACTION_CANCEL -> stopRecording(save = false)
            ACTION_PAUSE -> togglePause(true)
            ACTION_RESUME -> togglePause(false)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (RecordingBus.phase.value != RecordingBus.Phase.Idle) stopRecording(save = false)
        super.onDestroy()
    }

    // ---------------- start ----------------

    private fun startRecording() {
        if (RecordingBus.phase.value != RecordingBus.Phase.Idle) return
        stopping.set(false)
        RecordingBus.reset()
        RecordingBus.phase.value = RecordingBus.Phase.Preparing

        startForegroundCompat()

        recordingId = System.currentTimeMillis()
        val dir = File(filesDir, "recordings").apply { mkdirs() }
        val f = File(dir, "rec-$recordingId.wav")
        audioFile = f
        val w = WavWriter(f)
        wav = w
        val ch = Channel<FloatArray>(Channel.UNLIMITED)
        channel = ch
        startedAt = System.currentTimeMillis()
        paused = false
        accumulatedMs = 0L
        lastResumeAt = startedAt

        val rec = AudioRecorder()
        recorder = rec
        val started = runCatching {
            rec.start { floats, rms ->
                if (!paused) {
                    w.write(floats)
                    RecordingBus.level.value = rms
                    RecordingBus.elapsedMs.value = accumulatedMs + (System.currentTimeMillis() - lastResumeAt)
                    ch.trySend(floats)
                }
            }
        }.getOrDefault(false)
        if (!started) {
            RecordingBus.error.value = "microphone"
            stopRecording(save = false)
            return
        }

        RecordingBus.phase.value = RecordingBus.Phase.Recording
        consumeJob = container.appScope.launch { consumeLoop(ch) }
    }

    private fun togglePause(p: Boolean) {
        if (RecordingBus.phase.value != RecordingBus.Phase.Recording) return
        if (p == paused) return
        if (p) {
            accumulatedMs += System.currentTimeMillis() - lastResumeAt
            paused = true
            RecordingBus.paused.value = true
            RecordingBus.level.value = 0f
        } else {
            paused = false
            lastResumeAt = System.currentTimeMillis()
            RecordingBus.paused.value = false
        }
    }

    private suspend fun consumeLoop(ch: Channel<FloatArray>) {
        try {
            val prefs = container.prefs
            val pref = prefs.langPref.first()
            val fast = prefs.fastDecode.first()
            beam = if (fast) 1 else 0
            val installed = container.modelStore.installedPacks.value

            var auto = pref == "auto"
            var langCode = if (auto) "fa" else pref
            var packId = if (auto) "fa" else (ModelCatalog.packForLang(pref, installed)?.id ?: "fa")
            if (!auto) {
                startTranscriber(packId, langCode)
            }

            val buffer = ArrayList<FloatArray>()
            var buffered = 0
            for (chunk in ch) {
                if (auto) {
                    buffer.add(chunk)
                    buffered += chunk.size
                    if (buffered >= 48000) { // 3 seconds of speech buffer
                        val audio = FloatArray(buffered)
                        var k = 0
                        for (c in buffer) {
                            c.copyInto(audio, k)
                            k += c.size
                        }
                        langCode = container.engine
                            .detectLang(audio, container.modelStore.installedLangs().joinToString(","))
                            ?: "fa"
                        packId = ModelCatalog.packForLang(langCode, installed)?.id ?: "fa"
                        RecordingBus.detectedLang.value = langCode
                        startTranscriber(packId, langCode)
                        for (c in buffer) transcriber?.push(c)
                        buffer.clear()
                        buffered = 0
                        auto = false
                    }
                } else {
                    transcriber?.push(chunk)
                    RecordingBus.committedWords.value = transcriber?.committed ?: emptyList()
                    RecordingBus.partialText.value =
                        AsrEvents.assembleText(transcriber?.partial ?: emptyList())
                }
                RecordingBus.phase.value = RecordingBus.Phase.Recording
            }
        } catch (t: Throwable) {
            RecordingBus.error.value = t.message ?: "error"
        }
    }

    private suspend fun startTranscriber(packId: String, lang: String) {
        val t = StreamingTranscriber(container.engine, packId, lang, beam)
        t.start()
        transcriber = t
    }

    // ---------------- stop ----------------

    private fun stopRecording(save: Boolean) {
        if (!stopping.compareAndSet(false, true)) return
        if (RecordingBus.phase.value == RecordingBus.Phase.Idle) return

        if (paused) {
            paused = false
            RecordingBus.paused.value = false
        }
        accumulatedMs += System.currentTimeMillis() - lastResumeAt

        runCatching { recorder?.stop() }
        recorder = null

        val f = audioFile
        val w = wav
        val duration = w?.durationMs ?: 0L
        runCatching { w?.close() }
        wav = null

        runCatching { channel?.close() }

        // drain the streaming pipeline
        runBlocking {
            runCatching { withTimeoutOrNull(20_000) { consumeJob?.join() } }
        }
        val words = runBlocking {
            runCatching { transcriber?.finish() }.getOrNull().orEmpty()
        }
        transcriber?.close()
        transcriber = null

        RecordingBus.phase.value = RecordingBus.Phase.Finalizing
        RecordingBus.partialText.value = ""
        RecordingBus.level.value = 0f

        stopForegroundCompat()
        stopSelf()

        if (!save) {
            f?.delete()
            RecordingBus.reset()
            return
        }

        if (f != null && duration > 250) {
            val created = startedAt
            val rec = Recording(
                id = recordingId,
                title = Fmt.date(created).let { getString(R.string.recording_noun) + " — " + it },
                createdAt = created,
                durationMs = duration,
                lang = RecordingBus.detectedLang.value ?: "fa",
                source = RecordingSource.MIC,
                audioPath = f.absolutePath,
                audioSize = f.length(),
                text = AsrEvents.assembleText(words),
                words = words,
                status = RecordingStatus.TRANSCRIBING,
            )
            runBlocking { runCatching { container.recordingStore.upsert(rec) } }
            container.appScope.launch { secondPass(rec, f) }
        } else {
            RecordingBus.phase.value = RecordingBus.Phase.Idle
        }
    }

    private suspend fun secondPass(rec: Recording, f: File) {
        val store = container.recordingStore
        try {
            RecordingBus.transcribeProgress.update { it + (rec.id to 0f) }
            val fast = container.prefs.fastDecode.first()
            val keepAudio = container.prefs.keepAudio.first()
            val packId = ModelCatalog.packForLang(rec.lang, container.modelStore.installedPacks.value)?.id ?: "fa"
            val words = container.engine.transcribeFile(
                audio = f,
                isWav = true,
                lang = rec.lang,
                packId = packId,
                beam = if (fast) 1 else 4,
            ) { p ->
                RecordingBus.transcribeProgress.update { it + (rec.id to p) }
            }
            val text = AsrEvents.assembleText(words)
            var updated = rec.copy(
                text = if (text.isBlank()) rec.text else text,
                words = words.ifEmpty { rec.words },
                status = RecordingStatus.DONE,
            )
            if (!keepAudio) {
                runCatching { f.delete() }
                updated = updated.copy(audioPath = null, audioSize = 0)
            }
            store.upsert(updated)
        } catch (t: Throwable) {
            store.upsert(rec.copy(status = RecordingStatus.FAILED, error = t.message ?: "error"))
        } finally {
            RecordingBus.transcribeProgress.update { it - rec.id }
            RecordingBus.phase.value = RecordingBus.Phase.Idle
        }
    }

    // ---------------- notification ----------------

    private fun startForegroundCompat() {
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, RecordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notif: Notification = NotificationCompat.Builder(this, AppContainer.NOTIF_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(getString(R.string.notif_recording))
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 2,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                )
            )
            .addAction(R.drawable.ic_stat_stop, getString(R.string.notif_stop), stopIntent)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(this, NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    companion object {
        const val ACTION_START = "com.talia.voice.action.START"
        const val ACTION_STOP = "com.talia.voice.action.STOP"
        const val ACTION_CANCEL = "com.talia.voice.action.CANCEL"
        const val ACTION_PAUSE = "com.talia.voice.action.PAUSE"
        const val ACTION_RESUME = "com.talia.voice.action.RESUME"
        private const val NOTIF_ID = 42
    }
}
