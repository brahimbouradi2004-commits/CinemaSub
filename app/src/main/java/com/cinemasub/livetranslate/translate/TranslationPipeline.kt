package com.cinemasub.livetranslate.translate

import com.cinemasub.livetranslate.asr.AsrEvent
import com.cinemasub.livetranslate.data.SessionStateHolder
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.SmartTranslationProvider
import com.cinemasub.livetranslate.model.SubtitleDisplay
import com.cinemasub.livetranslate.model.SupportedLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class TranslationPipeline(
    httpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val sessionState: SessionStateHolder,
    private val settingsProvider: () -> AppSettings
) {
    private val mlKit = MlKitTranslatorEngine()
    private val smartTranslator = SmartContextTranslator(httpClient)

    private var partialJob: Job? = null
    private var clearJob: Job? = null
    private var lastPartialSource = ""
    private var lastPartialSubmittedAt = 0L
    private var lastDetectedCode = ""

    fun onAsrEvent(event: AsrEvent) {
        when (event) {
            is AsrEvent.Partial -> handlePartial(event.text, event.detectedLanguageCode)
            is AsrEvent.Final -> handleFinal(event.text, event.detectedLanguageCode)
            is AsrEvent.Ready -> Unit
            is AsrEvent.Error -> Unit
        }
    }

    private fun handlePartial(rawText: String, langHint: String) {
        val cleaned = SubtitleFormatter.cleanText(rawText)
        if (cleaned.isEmpty() || cleaned == lastPartialSource) return
        lastPartialSource = cleaned

        val now = System.currentTimeMillis()
        // Low-latency throttle (~240ms) so subtitles stream smoothly without spamming the translator
        val waitMs = (240L - (now - lastPartialSubmittedAt)).coerceAtLeast(0L)
        partialJob?.cancel()
        partialJob = scope.launch(Dispatchers.IO) {
            if (waitMs > 0) delay(waitMs)
            lastPartialSubmittedAt = System.currentTimeMillis()
            val settings = settingsProvider()
            val lang = resolveLanguage(cleaned, langHint, settings)
            if (lang.isNotBlank()) lastDetectedCode = lang

            val translated = translateFast(cleaned, lang)
            val displayText = if (translated.isNotBlank()) {
                SubtitleFormatter.formatForOverlay(translated, settings.maxLines, isPartial = true)
            } else {
                ""
            }

            if (displayText.isNotBlank()) {
                sessionState.updateSubtitle(
                    SubtitleDisplay(
                        arabicText = displayText,
                        originalText = cleaned,
                        detectedLanguageCode = lang,
                        isPartial = true,
                        usedSmartAi = false,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                scheduleAutoClear(settings.autoClearSeconds)
            }
        }
    }

    private fun handleFinal(rawText: String, langHint: String) {
        val cleaned = SubtitleFormatter.cleanText(rawText)
        if (cleaned.isEmpty()) return
        lastPartialSource = ""
        partialJob?.cancel()

        scope.launch(Dispatchers.IO) {
            val settings = settingsProvider()
            val lang = resolveLanguage(cleaned, langHint, settings)
            if (lang.isNotBlank()) lastDetectedCode = lang

            // 1) Immediately show fast on-device ML Kit Arabic translation (zero waiting!)
            val fastArabic = translateFast(cleaned, lang)
            if (fastArabic.isNotBlank()) {
                sessionState.updateSubtitle(
                    SubtitleDisplay(
                        arabicText = SubtitleFormatter.formatForOverlay(
                            fastArabic,
                            settings.maxLines,
                            isPartial = false
                        ),
                        originalText = cleaned,
                        detectedLanguageCode = lang,
                        isPartial = false,
                        usedSmartAi = false,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                scheduleAutoClear(settings.autoClearSeconds)
            }

            // 2) If Smart Context AI Translation is configured, refine into natural idiomatic Arabic
            val smartEnabled = settings.smartTranslationProvider != SmartTranslationProvider.NONE &&
                settings.smartTranslationApiKey.isNotBlank() &&
                lang != "ar"

            if (smartEnabled) {
                val smartResult = smartTranslator.translateWithContext(
                    provider = settings.smartTranslationProvider,
                    apiKey = settings.smartTranslationApiKey,
                    model = settings.smartTranslationModel,
                    baseUrl = settings.smartTranslationBaseUrl,
                    styleHint = settings.smartTranslationSystemHint,
                    sourceText = cleaned,
                    sourceLang = lang
                )
                val refined = smartResult.getOrNull()
                if (!refined.isNullOrBlank()) {
                    // Only overwrite if user hasn't already moved far into a brand-new sentence
                    val latestOriginal = sessionState.subtitle.value.originalText
                    if (latestOriginal == cleaned || latestOriginal.isBlank()) {
                        sessionState.updateSubtitle(
                            SubtitleDisplay(
                                arabicText = SubtitleFormatter.formatForOverlay(
                                    refined,
                                    settings.maxLines,
                                    isPartial = false
                                ),
                                originalText = cleaned,
                                detectedLanguageCode = lang,
                                isPartial = false,
                                usedSmartAi = true,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        )
                        scheduleAutoClear(settings.autoClearSeconds)
                    }
                    sessionState.appendTranscript(
                        languageCode = lang,
                        originalText = cleaned,
                        arabicText = refined,
                        usedSmartAi = true
                    )
                    return@launch
                }
            }

            if (fastArabic.isNotBlank()) {
                smartTranslator.recordContext(cleaned, fastArabic)
                sessionState.appendTranscript(
                    languageCode = lang,
                    originalText = cleaned,
                    arabicText = fastArabic,
                    usedSmartAi = false
                )
            }
        }
    }

    private suspend fun resolveLanguage(
        text: String,
        langHint: String,
        settings: AppSettings
    ): String {
        if (langHint.isNotBlank()) {
            val normalized = SupportedLanguage.fromCode(langHint)?.code ?: langHint.lowercase().substringBefore('-')
            return normalized
        }
        if (settings.autoDetectLanguage) {
            val identified = mlKit.identifyLanguage(text)
            if (!identified.isNullOrBlank()) {
                return SupportedLanguage.fromCode(identified)?.code ?: identified
            }
            if (lastDetectedCode.isNotBlank()) return lastDetectedCode
        }
        return settings.selectedLanguageCode
    }

    private suspend fun translateFast(text: String, sourceLang: String): String {
        if (sourceLang == "ar") return text
        return mlKit.translateToArabic(text, sourceLang).getOrElse { "" }
    }

    private fun scheduleAutoClear(seconds: Float) {
        clearJob?.cancel()
        val delayMs = (seconds * 1000L).toLong().coerceIn(2000L, 12000L)
        clearJob = scope.launch {
            delay(delayMs)
            sessionState.clearSubtitle()
        }
    }

    fun clearContext() {
        partialJob?.cancel()
        clearJob?.cancel()
        lastPartialSource = ""
        smartTranslator.clearContext()
    }

    fun close() {
        clearContext()
        mlKit.close()
    }
}
