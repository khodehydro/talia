package com.talia.voice.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer

/**
 * Decodes any audio file Android can read (mp3, m4a, wav, ogg/flac…) into
 * raw s16le mono 16 kHz PCM for the tinyasr second pass.
 */
object AudioImport {

    fun decodeToPcm16k(context: Context, uri: Uri, outFile: File): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    track = i
                    fmt = f
                    break
                }
            }
            if (track < 0 || fmt == null) error("no audio track")
            extractor.selectTrack(track)
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!

            var inRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var inCh = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var resampler = Resampler()

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            var outSamples = 0L
            var eos = false
            val info = MediaCodec.BufferInfo()

            FileOutputStream(outFile).use { fo ->
                while (!eos) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val ib = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(ib, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }

                    while (true) {
                        val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                        if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) break
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val of = codec.outputFormat
                            inRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            inCh = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            continue
                        }
                        if (outIdx < 0) continue

                        val ob = codec.getOutputBuffer(outIdx)!!
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        val outFmt = codec.outputFormat
                        val enc = outFmt.getInteger(
                            MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT
                        )
                        val mono: ShortArray = if (enc == AudioFormat.ENCODING_PCM_FLOAT) {
                            val fb = ob.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                            val fl = FloatArray(fb.remaining())
                            fb.get(fl)
                            toMonoFloat(fl, inCh)
                        } else {
                            val sb: ShortBuffer = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            toMonoShort(sb, inCh)
                        }
                        val out = resampler.resample(mono, inRate)
                        if (out.isNotEmpty()) {
                            val bb = ByteBuffer.allocate(out.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                            for (s in out) bb.putShort(s)
                            fo.write(bb.array())
                            outSamples += out.size
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            eos = true
                            break
                        }
                    }
                }
            }
            return outSamples * 1000L / 16000
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun toMonoShort(sb: ShortBuffer, channels: Int): ShortArray {
        val total = sb.remaining()
        val frames = total / channels
        val all = ShortArray(total)
        sb.get(all)
        val out = ShortArray(frames)
        var i = 0
        while (i < frames) {
            var acc = 0
            var c = 0
            while (c < channels) {
                acc += all[i * channels + c].toInt()
                c++
            }
            out[i] = (acc / channels).toShort()
            i++
        }
        return out
    }

    private fun toMonoFloat(fl: FloatArray, channels: Int): ShortArray {
        val frames = fl.size / channels
        val out = ShortArray(frames)
        var i = 0
        while (i < frames) {
            var acc = 0f
            var c = 0
            while (c < channels) {
                acc += fl[i * channels + c]
                c++
            }
            out[i] = (acc / channels * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            i++
        }
        return out
    }

    /** Stateless linear resampler (one call per decoded buffer). */
    private class Resampler {
        fun resample(mono: ShortArray, inRate: Int): ShortArray {
            if (inRate == 16000 || mono.isEmpty()) return mono
            val ratio = inRate / 16000.0
            val framesOut = ((mono.size.toLong() * 16000 + inRate - 1) / inRate).toInt()
            val out = ShortArray(framesOut)
            var j = 0
            var pos = 0.0
            while (j < framesOut) {
                val i = pos.toInt()
                if (i + 1 >= mono.size) break
                val frac = pos - i
                val a = mono[i].toInt()
                val b = mono[i + 1].toInt()
                out[j] = (a + (b - a) * frac).toInt().toShort()
                j++
                pos += ratio
            }
            // zero-fill any tail that fell short (rare, last partial buffer)
            return out
        }
    }
}
