package com.talia.voice.util

import com.talia.voice.engine.AsrWord

/** SRT subtitle export from tinyasr word timestamps. */
object Srt {

    private const val MAX_CUE_SEC = 6.0
    private const val MAX_CUE_WORDS = 18
    private const val GAP_SEC = 1.2

    fun build(words: List<AsrWord>): String {
        val sb = StringBuilder()
        var index = 1
        var cue = mutableListOf<AsrWord>()

        fun flush() {
            if (cue.isEmpty()) return
            val first = cue.first()
            val last = cue.last()
            if (first.text.isNotBlank() && first.text != "\n") {
                sb.append(index++).append('\n')
                sb.append(ts(first.start)).append(" --> ").append(ts(last.end.coerceAtLeast(first.start))).append('\n')
                sb.append(cue.joinToString(" ") { it.text.trim() }.trim()).append('\n')
                sb.append('\n')
            }
            cue = mutableListOf()
        }

        var prevEnd = -1.0
        for (w in words) {
            if (w.text == "\n" || w.text == "\n\n") {
                flush()
                prevEnd = -1.0
                continue
            }
            if (prevEnd >= 0 && (w.start - prevEnd) > GAP_SEC) flush()
            val cueLen = if (cue.isEmpty()) 0.0 else w.end - cue.first().start
            if (cue.isNotEmpty() && (cueLen > MAX_CUE_SEC || cue.size >= MAX_CUE_WORDS)) flush()
            cue.add(w)
            prevEnd = w.end
        }
        flush()
        return sb.toString()
    }

    /** 00:01:23,456 */
    fun ts(seconds: Double): String {
        val total = (seconds * 1000).toLong().coerceAtLeast(0)
        val h = total / 3600000
        val m = (total % 3600000) / 60000
        val s = (total % 60000) / 1000
        val ms = total % 1000
        return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }
}
