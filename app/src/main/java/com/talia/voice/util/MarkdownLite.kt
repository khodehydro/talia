package com.talia.voice.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color

/**
 * Minimal Markdown for notes: **bold**, *italic*, ==highlight==,
 * "- [ ] "/"- [x] " checklists and "- " bullets. Rendered to an
 * AnnotatedString; the editor inserts the same markers.
 */
object MarkdownLite {

    data class Palette(val base: Color, val dim: Color, val highlightBg: Color, val accent: Color)

    private val inline = Regex("""\*\*(.+?)\*\*|\*(.+?)\*|==(.+?)==""")

    fun render(text: String, p: Palette): AnnotatedString {
        val sb = AnnotatedString.Builder()
        val lines = text.split("\n")
        lines.forEachIndexed { li, line ->
            if (li > 0) sb.append("\n")
            var rest = line
            when {
                rest.startsWith("- [x] ") || rest.startsWith("- [X] ") -> {
                    pushCheck(sb, "☑ ", p)
                    rest = rest.substring(6)
                }
                rest.startsWith("- [ ] ") -> {
                    pushCheck(sb, "☐ ", p)
                    rest = rest.substring(6)
                }
                rest.startsWith("- ") || rest.startsWith("* ") -> {
                    pushCheck(sb, "•  ", p)
                    rest = rest.substring(2)
                }
            }
            renderInline(sb, rest, p)
        }
        return sb.toAnnotatedString()
    }

    private fun pushCheck(sb: AnnotatedString.Builder, marker: String, p: Palette) {
        sb.pushStyle(SpanStyle(color = p.accent, fontWeight = FontWeight.Bold))
        sb.append(marker)
        sb.pop()
    }

    private fun renderInline(sb: AnnotatedString.Builder, s: String, p: Palette) {
        var idx = 0
        for (m in inline.findAll(s)) {
            if (m.range.first > idx) appendPlain(sb, s.substring(idx, m.range.first), p)
            val inner = m.groupValues.let { g ->
                listOfNotNull(
                    g.getOrNull(1)?.takeIf { it.isNotEmpty() },
                    g.getOrNull(2)?.takeIf { it.isNotEmpty() },
                    g.getOrNull(3)?.takeIf { it.isNotEmpty() },
                ).firstOrNull() ?: ""
            }
            when {
                m.value.startsWith("**") -> {
                    sb.pushStyle(SpanStyle(color = p.base, fontWeight = FontWeight.Bold))
                }
                m.value.startsWith("==") -> {
                    sb.pushStyle(SpanStyle(color = p.base, background = p.highlightBg, fontWeight = FontWeight.Medium))
                }
                else -> {
                    sb.pushStyle(SpanStyle(color = p.base, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
                }
            }
            sb.append(inner)
            sb.pop()
            idx = m.range.last + 1
        }
        if (idx < s.length) appendPlain(sb, s.substring(idx), p)
    }

    private fun appendPlain(sb: AnnotatedString.Builder, s: String, p: Palette) {
        sb.pushStyle(SpanStyle(color = p.base))
        sb.append(s)
        sb.pop()
    }

    /** Wrap helpers used by the editor toolbar. */
    fun wrapSelection(text: String, start: Int, end: Int, marker: String): Pair<String, androidx.compose.ui.text.TextRange> {
        return if (start == end) {
            val t = text.substring(0, start) + marker + marker + text.substring(start)
            t to androidx.compose.ui.text.TextRange(start + marker.length)
        } else {
            val sel = text.substring(start, end)
            val t = text.substring(0, start) + marker + sel + marker + text.substring(end)
            t to androidx.compose.ui.text.TextRange(start + marker.length, end + marker.length)
        }
    }

    fun insertPrefix(text: String, cursor: Int, prefix: String): Pair<String, androidx.compose.ui.text.TextRange> {
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val t = text.substring(0, lineStart) + prefix + text.substring(lineStart)
        return t to androidx.compose.ui.text.TextRange(cursor + prefix.length)
    }
}
