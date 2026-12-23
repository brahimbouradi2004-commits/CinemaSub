package com.cinemasub.livetranslate.model

import com.google.mlkit.nl.translate.TranslateLanguage

data class SupportedLanguage(
    val code: String,
    val arabicName: String,
    val nativeName: String,
    val mlKitCode: String,
    val deepgramCode: String,
    val voskModelId: String,
    val voskSizeMb: Int
) {
    val voskDownloadUrl: String
        get() = "https://alphacephei.com/vosk/models/$voskModelId.zip"

    companion object {
        val ALL: List<SupportedLanguage> = listOf(
            SupportedLanguage("en", "الإنجليزية", "English", TranslateLanguage.ENGLISH, "en", "vosk-model-small-en-us-0.15", 40),
            SupportedLanguage("fr", "الفرنسية", "Français", TranslateLanguage.FRENCH, "fr", "vosk-model-small-fr-0.22", 41),
            SupportedLanguage("es", "الإسبانية", "Español", TranslateLanguage.SPANISH, "es", "vosk-model-small-es-0.42", 39),
            SupportedLanguage("de", "الألمانية", "Deutsch", TranslateLanguage.GERMAN, "de", "vosk-model-small-de-0.15", 45),
            SupportedLanguage("tr", "التركية", "Türkçe", TranslateLanguage.TURKISH, "tr", "vosk-model-small-tr-0.3", 35),
            SupportedLanguage("ja", "اليابانية", "日本語", TranslateLanguage.JAPANESE, "ja", "vosk-model-small-ja-0.22", 48),
            SupportedLanguage("ko", "الكورية", "한국어", TranslateLanguage.KOREAN, "ko", "vosk-model-small-ko-0.22", 82),
            SupportedLanguage("ru", "الروسية", "Русский", TranslateLanguage.RUSSIAN, "ru", "vosk-model-small-ru-0.22", 45),
            SupportedLanguage("it", "الإيطالية", "Italiano", TranslateLanguage.ITALIAN, "it", "vosk-model-small-it-0.22", 48),
            SupportedLanguage("pt", "البرتغالية", "Português", TranslateLanguage.PORTUGUESE, "pt", "vosk-model-small-pt-0.3", 31),
            SupportedLanguage("hi", "الهندية", "हिन्दी", TranslateLanguage.HINDI, "hi", "vosk-model-small-hi-0.22", 42),
            SupportedLanguage("zh", "الصينية", "中文", TranslateLanguage.CHINESE, "zh", "vosk-model-small-cn-0.22", 42),
            SupportedLanguage("fa", "الفارسية", "فارسی", TranslateLanguage.PERSIAN, "fa", "vosk-model-small-fa-0.42", 53)
        )

        fun fromCode(code: String?): SupportedLanguage? {
            if (code.isNullOrBlank()) return null
            val normalized = code.lowercase().substringBefore('-').substringBefore('_')
            val mapped = if (normalized == "cn") "zh" else normalized
            return ALL.firstOrNull { it.code == mapped || it.mlKitCode == mapped }
        }
    }
}
