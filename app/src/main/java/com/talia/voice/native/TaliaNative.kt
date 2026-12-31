package com.talia.voice.native

/**
 * Kotlin bindings for the tinyasr C API (libtalia.so).
 * Handles are opaque pointers; 0 means "not created".
 * Not thread-safe per object — callers must serialize access per handle.
 */
object TaliaNative {
    init {
        System.loadLibrary("talia")
    }

    /** Version of the tinyasr API this build speaks. */
    external fun version(): Int

    // ---- model ----

    /** Loads the recognizer (.tzf), Silero VAD (.onnx) and optional tinypar (.tpar) from disk. */
    external fun loadModel(asrPath: String, vadPath: String, paraPath: String?): Long
    external fun freeModel(handle: Long)
    external fun langCount(handle: Long): Int
    external fun lang(handle: Long, index: Int): String?
    external fun setThreads(handle: Long, threads: Int)

    // ---- live streaming session ----

    external fun sessionNew(model: Long, lang: String, beam: Int, lowCpu: Boolean): Long
    /** Pushes 16 kHz mono float PCM; returns a JSON array of events, or null. */
    external fun sessionPush(session: Long, pcm: FloatArray): String?
    external fun sessionFinish(session: Long): String?
    external fun sessionLang(session: Long): String?
    external fun sessionFree(session: Long)

    // ---- second pass over a finished recording ----

    external fun fileNew(model: Long, lang: String, beam: Int): Long
    external fun filePush(file: Long, pcm: FloatArray)
    external fun fileFinish(file: Long)
    /** JSON array of {"text","start","end"} words, or null when more audio is needed. */
    external fun fileNext(file: Long): String?
    external fun fileProgress(file: Long): Float
    external fun filePosition(file: Long): Float
    external fun fileLang(file: Long): String?
    external fun fileFree(file: Long)

    // ---- spoken language identification (tinylid) ----

    external fun lidLoad(path: String): Long
    external fun lidFree(handle: Long)
    external fun lidSetVad(handle: Long, vadPath: String)
    /** JSON {"lang":"..","p":..} or null when no speech. */
    external fun lidDetect(handle: Long, pcm: FloatArray, candidates: String): String?
}
