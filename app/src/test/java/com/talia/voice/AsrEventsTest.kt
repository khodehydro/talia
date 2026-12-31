package com.talia.voice

import com.talia.voice.engine.AsrEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrEventsTest {

    @Test
    fun `parses commit partial and eou events`() {
        val json = """
        [
          {"type":"commit","words":[{"text":"سلام،","start":0.5,"end":1.1}]},
          {"type":"partial","open":[{"text":"حالا","start":1.3,"end":1.6}],"tail":[{"text":"چط...","start":1.7,"end":1.9}]},
          {"type":"eou","at":3.1,"p":0.93}
        ]
        """.trimIndent()

        val events = AsrEvents.parse(json)
        assertEquals(3, events.size)
        val commit = events[0] as com.talia.voice.engine.AsrEvent.Commit
        assertEquals("سلام،", commit.words.single().text)
        val partial = events[1] as com.talia.voice.engine.AsrEvent.Partial
        assertEquals(2, partial.open.size + partial.tail.size)
        val eou = events[2] as com.talia.voice.engine.AsrEvent.Eou
        assertEquals(0.93f, eou.p, 1e-6f)
    }

    @Test
    fun `parses file words payload`() {
        val words = AsrEvents.parseWords("""[{"text":"درود","start":0.0,"end":0.4},{"text":"بر شما","start":0.5,"end":1.0}]""")
        assertEquals(2, words.size)
        assertEquals(0.4, words[0].end, 1e-9)
    }

    @Test
    fun `assembles text with paragraph markers`() {
        val words = listOf(
            com.talia.voice.engine.AsrWord("اول", 0.0, 0.5),
            com.talia.voice.engine.AsrWord("دوم", 0.6, 1.0),
            com.talia.voice.engine.AsrWord("\n\n", 1.0, 1.0),
            com.talia.voice.engine.AsrWord("سوم", 1.2, 1.8),
        )
        val text = AsrEvents.assembleText(words)
        assertEquals("اول دوم\n\nسوم", text)
    }

    @Test
    fun `broken json yields empty events`() {
        assertTrue(AsrEvents.parse("not json").isEmpty())
        assertTrue(AsrEvents.parseWords("nope").isEmpty())
    }
}
