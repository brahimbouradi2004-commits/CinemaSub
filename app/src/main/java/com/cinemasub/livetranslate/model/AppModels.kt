package com.cinemasub.livetranslate.model

enum class AsrMode(val arabicLabel: String) {
    OFFLINE_VOSK("محلي دون إنترنت (Vosk)"),
    ONLINE_DEEPGRAM("سحابي متدفق (Deepgram)")
}

enum class SmartTranslationProvider(val arabicLabel: String) {
    NONE("الترجمة المحلية فقط (ML Kit)"),
    GEMINI("Google Gemini (فهم السياق واللهجات)"),
    OPENAI_COMPATIBLE("API متوافق مع OpenAI / Groq / OpenRouter")
}

enum class SubtitleColorPreset(val argb: Long, val arabicLabel: String) {
    WHITE(0xFFFFFFFF, "أبيض سينمائي"),
    WARM_GOLD(0xFFFFD166, "ذهبي دافئ"),
    YELLOW(0xFFFFEA00, "أصفر كلاسيكي"),
    SOFT_CYAN(0xFF8BE9FD, "سماوي هادئ")
}

data class AppSettings(
    val asrMode: AsrMode = AsrMode.OFFLINE_VOSK,
    val autoDetectLanguage: Boolean = false,
    val selectedLanguageCode: String = "en",
    val smartTranslationProvider: SmartTranslationProvider = SmartTranslationProvider.NONE,
    val smartTranslationModel: String = "gemini-2.0-flash",
    val smartTranslationBaseUrl: String = "https://api.openai.com/v1",
    val smartTranslationSystemHint: String = "ترجمة حوار أفلام ومسلسلات",

    // Subtitle appearance
    val fontSizeSp: Float = 20f,
    val backgroundOpacity: Float = 0.68f,
    val verticalPositionFraction: Float = 0.12f, // 0.05 (bottom) .. 0.85 (top)
    val showOriginalText: Boolean = false,
    val maxLines: Int = 2,
    val subtitleColorArgb: Long = SubtitleColorPreset.WHITE.argb,
    val textShadowEnabled: Boolean = true,
    val autoClearSeconds: Float = 4.5f,
    val touchThroughLocked: Boolean = false,
    val showQuickBubble: Boolean = true,

    // API keys (stored separately in EncryptedSharedPreferences)
    val deepgramApiKey: String = "",
    val smartTranslationApiKey: String = ""
)

sealed interface SessionStatus {
    data object Idle : SessionStatus
    data class Starting(val message: String) : SessionStatus
    data object Listening : SessionStatus
    data object Paused : SessionStatus
    data class SilentOrBlocked(val message: String) : SessionStatus
    data class Error(val message: String) : SessionStatus
}

data class SubtitleDisplay(
    val arabicText: String = "",
    val originalText: String = "",
    val detectedLanguageCode: String = "",
    val isPartial: Boolean = false,
    val usedSmartAi: Boolean = false,
    val updatedAtMillis: Long = 0L
)

data class TranscriptEntry(
    val id: Long,
    val timestampMillis: Long,
    val languageCode: String,
    val originalText: String,
    val arabicText: String,
    val usedSmartAi: Boolean
)

data class DownloadState(
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val error: String? = null
)
