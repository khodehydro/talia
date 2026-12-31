package com.talia.voice.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A recognized word with timestamps (seconds). */
@Serializable
data class AsrWord(
    val text: String,
    val start: Double = 0.0,
    val end: Double = 0.0,
)

sealed interface AsrEvent {
    data class Commit(val words: List<AsrWord>) : AsrEvent
    data class Replace(val words: List<AsrWord>) : AsrEvent
    data class Partial(val open: List<AsrWord>, val tail: List<AsrWord>) : AsrEvent
    data class Eou(val at: Double, val p: Float) : AsrEvent
}

object AsrEvents {
    private val json = Json { ignoreUnknownKeys = true }

    private fun JsonObject.words(key: String): List<AsrWord> =
        (this[key] as? JsonArray)?.mapNotNull { w ->
            (w as? JsonObject)?.let {
                AsrWord(
                    text = it["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    start = it["start"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    end = it["end"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                )
            }
        } ?: emptyList()

    /** Parses the JSON array returned by tinyasr_session_push / finish. */
    fun parse(payload: String): List<AsrEvent> = runCatching {
        val arr = json.parseToJsonElement(payload).jsonArray
        arr.mapNotNull { el ->
            val o = el.jsonObject
            when (o["type"]?.jsonPrimitive?.contentOrNull) {
                "commit" -> AsrEvent.Commit(o.words("words"))
                "replace" -> AsrEvent.Replace(o.words("words"))
                "partial" -> AsrEvent.Partial(o.words("open"), o.words("tail"))
                "eou" -> AsrEvent.Eou(
                    at = o["at"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    p = o["p"]?.jsonPrimitive?.floatOrNull ?: 0f,
                )
                else -> null
            }
        }
    }.getOrDefault(emptyList())

    /** Parses the JSON array of words returned by tinyasr_file_next. */
    fun parseWords(payload: String): List<AsrWord> = runCatching {
        json.decodeFromJsonElement<List<AsrWord>>(json.parseToJsonElement(payload).jsonArray)
    }.getOrDefault(emptyList())

    /** Joins words into display text; "\n"/"\n\n" word texts are paragraph markers. */
    fun assembleText(words: List<AsrWord>): String {
        val sb = StringBuilder()
        for (w in words) {
            when (w.text) {
                "\n" -> sb.append('\n')
                "\n\n" -> sb.append("\n\n")
                else -> {
                    if (sb.isNotEmpty() && sb.last() != '\n') sb.append(' ')
                    sb.append(w.text)
                }
            }
        }
        return sb.toString().trim().removeSuffix("\n").trim()
    }
}
