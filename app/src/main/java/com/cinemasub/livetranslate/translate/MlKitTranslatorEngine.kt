package com.cinemasub.livetranslate.translate

import com.cinemasub.livetranslate.model.SupportedLanguage
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

class MlKitTranslatorEngine {

    private val languageIdentifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.55f)
            .build()
    )

    private val translators = ConcurrentHashMap<String, Translator>()
    private val readyLanguages = ConcurrentHashMap.newKeySet<String>()

    suspend fun identifyLanguage(text: String): String? {
        if (text.length < 6) return null
        return try {
            val code = languageIdentifier.identifyLanguage(text).await()
            if (code == "und") null else code.lowercase().substringBefore('-')
        } catch (_: Exception) {
            null
        }
    }

    suspend fun translateToArabic(text: String, sourceLangCode: String): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return Result.success("")

        val normalizedSrc = sourceLangCode.lowercase().substringBefore('-').substringBefore('_')
        if (normalizedSrc == "ar") return Result.success(cleaned)

        val mlKitSrc = SupportedLanguage.fromCode(normalizedSrc)?.mlKitCode
            ?: TranslateLanguage.fromLanguageTag(normalizedSrc)
            ?: return Result.failure(IllegalArgumentException("اللغة غير مدعومة حالياً: $sourceLangCode"))

        return try {
            val translator = translators.getOrPut(mlKitSrc) {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(mlKitSrc)
                    .setTargetLanguage(TranslateLanguage.ARABIC)
                    .build()
                Translation.getClient(options)
            }

            if (!readyLanguages.contains(mlKitSrc)) {
                val conditions = DownloadConditions.Builder().build()
                translator.downloadModelIfNeeded(conditions).await()
                readyLanguages.add(mlKitSrc)
            }

            val translated = translator.translate(cleaned).await()
            Result.success(translated.trim())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun close() {
        translators.values.forEach { runCatching { it.close() } }
        translators.clear()
        readyLanguages.clear()
        runCatching { languageIdentifier.close() }
    }
}
