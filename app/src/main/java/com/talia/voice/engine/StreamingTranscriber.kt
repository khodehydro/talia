package com.talia.voice.engine

import com.talia.voice.native.TaliaNative

/**
 * Live streaming recognition over one tinyasr session.
 * All calls must be serialized (engine dispatcher guarantees this).
 */
class StreamingTranscriber(
    private val engine: RecognitionEngine,
    private val packId: String,
    val lang: String,
    private val beam: Int,
) {
    private var session = 0L
    val committed = mutableListOf<AsrWord>()

    @Volatile
    var partial: List<AsrWord> = emptyList()
        private set

    suspend fun start() {
        val model = engine.modelHandle(packId)
        session = TaliaNative.sessionNew(model, lang, if (beam <= 1) 1 else 0, false)
        check(session != 0L) { "session start failed" }
    }

    suspend fun push(pcm: FloatArray) {
        if (session == 0L) return
        val payload = TaliaNative.sessionPush(session, pcm) ?: return
        apply(AsrEvents.parse(payload))
    }

    /** Ends the session and returns the final committed words. */
    suspend fun finish(): List<AsrWord> {
        if (session != 0L) {
            runCatching {
                TaliaNative.sessionFinish(session)?.let { apply(AsrEvents.parse(it)) }
            }
            runCatching { TaliaNative.sessionFree(session) }
            session = 0
        }
        return committed.toList()
    }

    fun close() {
        if (session != 0L) {
            runCatching { TaliaNative.sessionFree(session) }
            session = 0
        }
    }

    private fun apply(events: List<AsrEvent>) {
        for (ev in events) {
            when (ev) {
                is AsrEvent.Commit -> committed += ev.words
                is AsrEvent.Replace -> {
                    committed.clear()
                    committed += ev.words
                }
                is AsrEvent.Partial -> partial = ev.open + ev.tail
                is AsrEvent.Eou -> Unit
            }
        }
    }
}
