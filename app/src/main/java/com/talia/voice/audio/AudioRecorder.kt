package com.talia.voice.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** Captures mono 16 kHz PCM from the mic and emits float chunks on its own thread. */
class AudioRecorder(private val sampleRate: Int = 16000) {

    fun interface Callback {
        fun onChunk(floats: FloatArray, rms: Float)
    }

    @Volatile
    private var record: AudioRecord? = null

    @Volatile
    private var running = false

    private var worker: Thread? = null

    val isRunning: Boolean get() = running

    @SuppressLint("MissingPermission")
    fun start(callback: Callback): Boolean {
        check(!running) { "already recording" }
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, sampleRate * 2),
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        record = rec
        running = true
        rec.startRecording()
        worker = thread(name = "talia-mic", isDaemon = false) {
            val buf = ShortArray(sampleRate / 10) // 100 ms
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                var sum = 0.0
                val floats = FloatArray(n)
                var i = 0
                while (i < n) {
                    val f = buf[i] / 32768f
                    floats[i] = f
                    sum += f.toDouble() * f
                    i++
                }
                val rms = sqrt(sum / n).toFloat().coerceIn(0f, 1f)
                callback.onChunk(floats, rms)
            }
        }
        return true
    }

    fun stop() {
        running = false
        worker?.join(1500)
        worker = null
        record?.let { r ->
            runCatching { r.stop() }
            r.release()
        }
        record = null
    }
}
