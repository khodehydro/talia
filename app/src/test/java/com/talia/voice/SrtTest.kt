package com.talia.voice

import com.talia.voice.engine.AsrWord
import com.talia.voice.util.Srt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SrtTest {

    private fun word(t: String, s: Double, e: Double) = AsrWord(t, s, e)

    @Test
    fun `formats srt timestamps`() {
        assertEquals("00:00:01,500", Srt.ts(1.5))
        assertEquals("01:02:03,004", Srt.ts(3723.004))
    }

    @Test
    fun `splits cues on paragraph markers and gaps`() {
        val words = listOf(
            word("سلام", 0.0, 0.5),
            word("دنیا", 0.6, 1.0),
            word("\n\n", 1.0, 1.0),
            word("خداحافظ", 5.0, 5.8),
        )
        val srt = Srt.build(words)
        // two cues: [سلام دنیا] and [خداحافظ]
        val cues = srt.trim().split("\n\n")
        assertEquals(2, cues.size)
        assertTrue(cues[0].contains("سلام دنیا"))
        assertTrue(cues[1].contains("خداحافظ"))
        assertTrue(cues[0].contains("00:00:00,000 --> 00:00:01,000"))
    }

    @Test
    fun `splits long cues`() {
        val words = (0 until 40).map {
            word("کلمه$it", it * 0.4, it * 0.4 + 0.3)
        }
        val srt = Srt.build(words)
        val cues = srt.trim().split("\n\n")
        // MAX_CUE_WORDS = 18 → at least 3 cues
        assertTrue(cues.size >= 3)
    }
}
