package com.talia.voice.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Persian-friendly formatting helpers. */
object Fmt {

    private val faDigits = mapOf(
        '0' to '۰', '1' to '۱', '2' to '۲', '3' to '۳', '4' to '۴',
        '5' to '۵', '6' to '۶', '7' to '۷', '8' to '۸', '9' to '۹',
    )

    fun fa(s: String): String = buildString { s.forEach { append(faDigits[it] ?: it) } }

    /** 03:25 or 1:02:07 (in Persian digits). */
    fun duration(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            fa(String.format(Locale.US, "%d:%02d:%02d", h, m, s))
        } else {
            fa(String.format(Locale.US, "%02d:%02d", m, s))
        }
    }

    fun date(ts: Long): String = fa(
        SimpleDateFormat("EEEE d MMMM y ساعت HH:mm", Locale("fa")).format(Date(ts))
    )

    fun dateShort(ts: Long): String = fa(
        SimpleDateFormat("EEEE d MMMM", Locale("fa")).format(Date(ts))
    )

    fun timeShort(ts: Long): String = fa(
        SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))
    )

    fun bytes(b: Long): String {
        val mb = b / (1024.0 * 1024.0)
        return if (mb >= 1) fa(String.format(Locale.US, "%.1f MB", mb)) else fa(String.format(Locale.US, "%.0f KB", b / 1024.0))
    }

    fun title(base: String, id: Long, ts: Long): String =
        "$base ${fa(id.toString())} — ${fa(SimpleDateFormat("d MMMM", Locale("fa")).format(Date(ts)))}"
}
