package com.talia.voice.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.talia.voice.data.Recording
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Export helpers: TXT, Markdown, DOCX (minimal OOXML), PDF (Persian, Jalali
 * date, page numbers, watermark, optional cover image) and a ZIP package
 * (audio + transcripts + images). Files land in cacheDir/exports and are
 * shared through FileProvider.
 */
object Exporters {

    private fun exportsDir(context: Context) = File(context.cacheDir, "exports").apply { mkdirs() }

    private fun baseName(rec: Recording) =
        "${rec.id}-${rec.title.take(24).replace(Regex("[\\\\/:*?\"<>|]"), "_")}"

    private fun share(context: Context, file: File, mime: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(i, null))
    }

    private fun headerLines(rec: Recording): String =
        "${rec.title}\n${Fmt.date(rec.createdAt)} · ${Fmt.duration(rec.durationMs)} · ${ModelCatalogLangName(rec.lang)}"

    private fun ModelCatalogLangName(code: String): String =
        com.talia.voice.data.ModelCatalog.langName(code)

    // ---------------- TXT ----------------

    fun exportTxt(context: Context, rec: Recording): File {
        val f = File(exportsDir(context), baseName(rec) + ".txt")
        f.writeText(buildString {
            appendLine(rec.title)
            appendLine(Fmt.date(rec.createdAt))
            appendLine()
            appendLine(rec.text)
        })
        share(context, f, "text/plain")
        return f
    }

    // ---------------- Markdown ----------------

    fun exportMd(context: Context, rec: Recording): File {
        val f = File(exportsDir(context), baseName(rec) + ".md")
        f.writeText(buildString {
            appendLine("# ${rec.title}")
            appendLine()
            appendLine("> ${Fmt.date(rec.createdAt)} · ${Fmt.duration(rec.durationMs)} · ${ModelCatalogLangName(rec.lang)}")
            appendLine()
            appendLine(rec.text)
            if (rec.bookmarks.isNotEmpty()) {
                appendLine()
                appendLine("## نشانک‌ها")
                rec.bookmarks.sortedBy { it.timeMs }.forEach { b ->
                    appendLine("- ${Fmt.duration(b.timeMs)}${if (b.label.isNotBlank()) " — ${b.label}" else ""}")
                }
            }
            if (rec.tags.isNotEmpty()) {
                appendLine()
                appendLine(rec.tags.joinToString(" ") { "`#$it`" })
            }
        })
        share(context, f, "text/markdown")
        return f
    }

    // ---------------- DOCX (minimal OOXML, no dependencies) ----------------

    fun exportDocx(context: Context, rec: Recording): File {
        val f = File(exportsDir(context), baseName(rec) + ".docx")
        val esc: (String) -> String = { s ->
            s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        }
        fun para(text: String, bold: Boolean = false, size: Int = 24, rtl: Boolean = true): String = buildString {
            append("<w:p><w:pPr>")
            if (rtl) append("<w:bidi/><w:jc w:val=\"right\"/>")
            append("</w:pPr><w:r><w:rPr>")
            if (rtl) append("<w:rtl/>")
            if (bold) append("<w:b/>")
            append("<w:sz w:val=\"$size\"/></w:rPr><w:t xml:space=\"preserve\">")
            append(esc(text))
            append("</w:t></w:r></w:p>")
        }
        val body = buildString {
            append(para(rec.title, bold = true, size = 34))
            append(para(Fmt.date(rec.createdAt) + " · " + Fmt.duration(rec.durationMs), size = 18))
            rec.text.split("\n").forEach { line ->
                if (line.isNotBlank()) append(para(line))
            }
            if (rec.bookmarks.isNotEmpty()) {
                append(para("", size = 18))
                append(para("نشانک‌ها:", bold = true, size = 22))
                rec.bookmarks.sortedBy { it.timeMs }.forEach { b ->
                    append(para("- ${Fmt.duration(b.timeMs)} ${b.label}", size = 20))
                }
            }
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/></w:sectPr></w:body></w:document>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
        ZipOutputStream(FileOutputStream(f)).use { z ->
            z.putNextEntry(ZipEntry("[Content_Types].xml")); z.write(contentTypes.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("_rels/.rels")); z.write(rels.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("word/document.xml")); z.write(document.toByteArray(Charsets.UTF_8)); z.closeEntry()
        }
        share(context, f, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        return f
    }

    // ---------------- PDF ----------------

    fun exportPdf(context: Context, rec: Recording): File? {
        val W = 595f
        val H = 842f
        val M = 48f
        val doc = PdfDocument()

        // decode first image (cover) if present
        var cover: Bitmap? = null
        rec.images.firstOrNull()?.let { p ->
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(p, opts)
                var sample = 1
                var w = opts.outWidth
                while (w / sample > 900) sample *= 2
                cover = BitmapFactory.decodeFile(p, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }

        val titlePaint = paint(18f, bold = true)
        val subPaint = paint(13f, bold = true)
        val metaPaint = paint(10f).apply { color = Color.GRAY }
        val bodyPaint = paint(12f)
        val footerPaint = paint(9f).apply { color = Color.GRAY; textAlign = Paint.Align.CENTER }
        val wmPaint = paint(46f, bold = true).apply { color = Color.argb(18, 120, 120, 130) }
        val contentW = W - 2 * M

        // ---- wrap body text into lines ----
        data class L(val text: String, val paint: Paint, val gap: Float, val bullet: Boolean = false)
        val lines = mutableListOf<L>()
        lines.add(L(rec.title, titlePaint, 8f))
        lines.add(L("${Fmt.date(rec.createdAt)} · ${Fmt.duration(rec.durationMs)} · ${ModelCatalogLangName(rec.lang)}", metaPaint, 14f))
        rec.text.split("\n").forEach { raw ->
            if (raw.isBlank()) {
                lines.add(L("", bodyPaint, 8f))
                return@forEach
            }
            var rest = raw
            var prefix = ""
            when {
                rest.startsWith("- [x] ") || rest.startsWith("- [X] ") -> { prefix = "☑  "; rest = rest.substring(6) }
                rest.startsWith("- [ ] ") -> { prefix = "☐  "; rest = rest.substring(6) }
                rest.startsWith("- ") || rest.startsWith("* ") -> { prefix = "•  "; rest = rest.substring(2) }
            }
            val words = rest.split(" ")
            var cur = prefix
            words.forEach { w ->
                val trial = if (cur.isEmpty()) w else "$cur $w"
                if (bodyPaint.measureText(trial) > contentW - (if (prefix.isNotEmpty()) 20f else 0f) && cur.isNotBlank()) {
                    lines.add(L(cur, bodyPaint, 5f, prefix.isNotEmpty()))
                    cur = if (prefix.isNotEmpty()) "    $w" else w
                } else cur = trial
            }
            if (cur.isNotBlank()) lines.add(L(cur, bodyPaint, 6f, prefix.isNotEmpty()))
        }
        if (rec.bookmarks.isNotEmpty()) {
            lines.add(L("", bodyPaint, 10f))
            lines.add(L("نشانک‌ها", subPaint, 6f))
            rec.bookmarks.sortedBy { it.timeMs }.forEach { b ->
                lines.add(L("• ${Fmt.duration(b.timeMs)} ${b.label}", bodyPaint, 4f, true))
            }
        }

        val lineHeight = 19f
        val usableH = H - 2 * M - 24f
        // ---- paginate ----
        val pages = mutableListOf<MutableList<L>>()
        var page = mutableListOf<L>()
        val coverH = cover?.let { b ->
            val s = minOf((contentW / b.width), (240f / b.height))
            b.height * s + 16f
        } ?: 0f
        var y = M + coverH // page 1 reserves the cover strip
        var firstPage = true
        for (l in lines) {
            val lh = l.gap + lineHeight
            if (y + lh > usableH) {
                pages.add(page)
                page = mutableListOf()
                y = M
                firstPage = false
            }
            page.add(l)
            y += lh
        }
        if (page.isNotEmpty() || pages.isEmpty()) pages.add(page)

        // ---- render ----
        pages.forEachIndexed { pi, lines2 ->
            val p = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pi + 1).create())
            val c = p.canvas
            c.drawColor(Color.WHITE)
            // watermark
            c.save()
            c.rotate(-30f, W / 2, H / 2)
            c.drawText("تالیا", W / 2 - wmPaint.measureText("تالیا") / 2, H / 2, wmPaint)
            c.restore()
            var ly = M
            if (pi == 0) cover?.let { b ->
                val s = minOf((contentW / b.width), (240f / b.height))
                val dw = b.width * s
                val dh = b.height * s
                c.drawBitmap(b, null, android.graphics.RectF(M, ly, M + dw, ly + dh), null)
            }
            for (l in lines2) {
                if (l.text.isNotBlank()) {
                    val x = if (l.bullet) W - M - 20f else W - M
                    c.drawText(l.text, x, ly + l.paint.textSize, l.paint)
                }
                ly += l.gap + lineHeight
            }
            c.drawText(
                "صفحهٔ ${Fmt.fa((pi + 1).toString())} از ${Fmt.fa(pages.size.toString())}",
                W / 2, H - 22f, footerPaint
            )
            doc.finishPage(p)
        }

        val f = File(exportsDir(context), baseName(rec) + ".pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        cover?.recycle()
        share(context, f, "application/pdf")
        return f
    }

    private fun paint(size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = Color.BLACK
        textAlign = Paint.Align.RIGHT
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    // ---------------- ZIP package ----------------

    fun exportZip(context: Context, rec: Recording): File {
        val f = File(exportsDir(context), baseName(rec) + ".zip")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            fun entry(name: String, bytes: ByteArray) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
            entry(
                "transcript.txt",
                buildString {
                    appendLine(rec.title)
                    appendLine(Fmt.date(rec.createdAt))
                    appendLine()
                    appendLine(rec.text)
                }.toByteArray(Charsets.UTF_8)
            )
            entry("transcript.md", buildString {
                appendLine("# ${rec.title}")
                appendLine()
                appendLine(rec.text)
                if (rec.bookmarks.isNotEmpty()) {
                    appendLine()
                    rec.bookmarks.sortedBy { it.timeMs }.forEach { b ->
                        appendLine("- [${Fmt.duration(b.timeMs)}] ${b.label}")
                    }
                }
            }.toByteArray(Charsets.UTF_8))
            if (rec.words.isNotEmpty()) {
                entry("transcript.srt", Srt.build(rec.words).toByteArray(Charsets.UTF_8))
            }
            rec.audioPath?.let { p ->
                val src = File(p)
                if (src.exists()) {
                    val ext = src.extension.ifBlank { "wav" }
                    z.putNextEntry(ZipEntry("audio.$ext"))
                    src.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            rec.images.forEachIndexed { i, p ->
                val src = File(p)
                if (src.exists()) {
                    z.putNextEntry(ZipEntry("images/img-${i + 1}.jpg"))
                    src.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
        }
        share(context, f, "application/zip")
        return f
    }
}
