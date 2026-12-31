package com.talia.voice.audio

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes 16 kHz mono s16le WAV files (44-byte header patched on close). */
class WavWriter(
    val file: File,
    private val sampleRate: Int = 16000,
    private val channels: Int = 1,
) : Closeable {

    private val raf = RandomAccessFile(file, "rw")
    private var dataBytes = 0

    init {
        raf.setLength(0)
        writeHeader(0)
    }

    fun write(floats: FloatArray) {
        val bb = ByteBuffer.allocate(floats.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (f in floats) {
            val s = (f * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            bb.putShort(s)
        }
        raf.write(bb.array())
        dataBytes += floats.size * 2
    }

    override fun close() {
        runCatching {
            raf.seek(0)
            writeHeader(dataBytes)
            raf.close()
        }
    }

    val durationMs: Long get() = dataBytes / (2 * channels) * 1000L / sampleRate

    private fun writeHeader(dataLen: Int) {
        val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray())
        bb.putInt(36 + dataLen)
        bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray())
        bb.putInt(16)
        bb.putShort(1.toShort())        // PCM
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(sampleRate * channels * 2)
        bb.putShort((channels * 2).toShort())
        bb.putShort(16.toShort())       // bits per sample
        bb.put("data".toByteArray())
        bb.putInt(dataLen)
        raf.write(bb.array())
    }
}
