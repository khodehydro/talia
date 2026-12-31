package com.talia.voice

import com.talia.voice.audio.WavWriter
import com.talia.voice.engine.RecognitionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WavIOTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `wav round trip`() {
        val f = tmp.newFile("test.wav")
        val floats = floatArrayOf(0.1f, -0.2f, 0.5f, -0.5f, 0f, 0.999f)
        WavWriter(f).use { it.write(floats) }
        assertTrue(f.length() > 44)

        RecognitionEngine.openPcm(f, isWav = true).use { r ->
            val dest = ShortArray(64)
            val n = r.read(dest)
            assertEquals(floats.size, n)
            for (i in 0 until n) {
                val expect = (floats[i] * 32767f).toInt()
                assertEquals(expect, dest[i].toInt(), 2)
            }
            assertEquals(-1, r.read(dest))
        }
    }

    @Test
    fun `duration computed from bytes`() {
        val f = tmp.newFile("d.wav")
        WavWriter(f).use { w ->
            w.write(FloatArray(16000)) // 1 second
            assertEquals(1000L, w.durationMs)
        }
    }
}
