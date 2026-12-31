package com.talia.voice.data

import kotlinx.serialization.Serializable

/** Files under huggingface.co/TelegramMessenger/TinyASR (models/). */
object ModelCatalog {
    const val BASE_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/"

    data class EssentialFile(
        val id: String,
        val remoteName: String,
        val localName: String,
        val sizeLabel: String,
    )

    data class Pack(
        val id: String,
        val remoteName: String,
        val localName: String,
        val langs: List<String>,
        val display: String,
        val sizeLabel: String,
        val bundled: Boolean = false,
    )

    val VAD = EssentialFile("vad", "silero_vad.onnx.gz", "silero_vad.onnx", "~2 MB")
    val PARA = EssentialFile("para", "tinypar.tpar.gz", "tinypar.tpar", "0.7 MB")
    val LID = EssentialFile("lid", "tinylid.bin.gz", "tinylid.bin", "3.9 MB")

    val essentials = listOf(VAD, PARA, LID)

    /**
     * Files shipped inside the APK under assets/models/ — installed on first
     * launch, no network needed. Persian ASR pack + all essential components.
     */
    val bundledFiles: List<Triple<String, String, String>> = listOf(
        Triple("fa", "models/fa.tzf", "fa.tzf"),
        Triple("vad", "models/silero_vad.onnx", "silero_vad.onnx"),
        Triple("para", "models/tinypar.tpar", "tinypar.tpar"),
        Triple("lid", "models/tinylid.bin", "tinylid.bin"),
    )

    val bundledFileIds: Set<String> = bundledFiles.map { it.first }.toSet()

    val packs: List<Pack> = listOf(
        Pack("fa", "fa.tzf.gz", "fa.tzf", listOf("fa"), "فارسی", "38.2 MB", bundled = true),
        Pack("en-fa", "en-fa.tzf.gz", "en-fa.tzf", listOf("en", "fa"), "انگلیسی + فارسی", "30.1 MB"),
        Pack("en-ru-uk", "en-ru-uk.tzf.gz", "en-ru-uk.tzf", listOf("en", "ru", "uk"), "انگلیسی + روسی + اوکراینی", "33.4 MB"),
        Pack("ar", "ar.tzf.gz", "ar.tzf", listOf("ar"), "عربی (استاندارد + ۱۱ گویش)", "31.3 MB"),
        Pack("tr-az", "tr-az.tzf.gz", "tr-az.tzf", listOf("tr", "az"), "ترکی استانبولی + آذربایجانی", "31.3 MB"),
        Pack("en-es-it-pt", "en-es-it-pt.tzf.gz", "en-es-it-pt.tzf", listOf("en", "es", "it", "pt"), "انگلیسی + اسپانیایی + ایتالیایی + پرتغالی", "32.2 MB"),
        Pack("fr-de", "fr-de.tzf.gz", "fr-de.tzf", listOf("fr", "de"), "فرانسوی + آلمانی", "32.3 MB"),
        Pack("hi-mr-ur", "hi-mr-ur.tzf.gz", "hi-mr-ur.tzf", listOf("hi", "mr", "ur"), "هندی + مراتی + اردو", "31.8 MB"),
        Pack("zh", "zh.tzf.gz", "zh.tzf", listOf("zh-Hans", "zh-Hant"), "چینی (ساده و سنتی)", "37.2 MB"),
    )

    fun pack(id: String): Pack = packs.first { it.id == id }

    /** The installed-preferred pack that contains [lang]. */
    fun packForLang(lang: String, installed: Set<String> = emptySet()): Pack? {
        packs.firstOrNull { lang in it.langs && it.id in installed }?.let { return it }
        return packs.firstOrNull { lang in it.langs }
    }

    /** Persian display names for language codes. */
    val langNames: Map<String, String> = mapOf(
        "fa" to "فارسی",
        "en" to "انگلیسی",
        "ru" to "روسی",
        "uk" to "اوکراینی",
        "ar" to "عربی",
        "tr" to "ترکی",
        "az" to "آذربایجانی",
        "es" to "اسپانیایی",
        "it" to "ایتالیایی",
        "pt" to "پرتغالی",
        "fr" to "فرانسوی",
        "de" to "آلمانی",
        "hi" to "هندی",
        "mr" to "مراتی",
        "ur" to "اردو",
        "zh-Hans" to "چینی (ساده)",
        "zh-Hant" to "چینی (سنتی)",
    )

    fun langName(code: String): String = langNames[code] ?: code
}
