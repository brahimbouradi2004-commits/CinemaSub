package com.cinemasub.livetranslate.asr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class VoskAsrEngine(
    private val modelDir: File,
    private val languageCode: String,
    private val sampleRate: Float = 16000f
) : AsrEngine {

    private val json = Json { ignoreUnknownKeys = true }
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var callback: ((AsrEvent) -> Unit)? = null

    private val active = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private var lastPartialText = ""
    private val lock = Any()

    override suspend fun start(onEvent: (AsrEvent) -> Unit): Result<Unit> =
        withContext(Dispatchers.IO) {
            callback = onEvent
            if (!modelDir.isDirectory || !File(modelDir, "am").isDirectory) {
                val msg = "نموذج الكلام المحلي غير منزّل لهذه اللغة — نزّله من تبويب النماذج"
                onEvent(AsrEvent.Error(msg, fatal = true))
                return@withContext Result.failure(IllegalStateException(msg))
            }

            try {
                val loadedModel = Model(modelDir.absolutePath)
                val loadedRecognizer = Recognizer(loadedModel, sampleRate)
                loadedRecognizer.setMaxAlternatives(0)
                loadedRecognizer.setWords(false)

                synchronized(lock) {
                    model = loadedModel
                    recognizer = loadedRecognizer
                    lastPartialText = ""
                    active.set(true)
                    paused.set(false)
                }

                onEvent(AsrEvent.Ready("محرك Vosk المحلي جاهز ($languageCode)"))
                Result.success(Unit)
            } catch (e: Throwable) {
                val msg = "تعذر تحميل نموذج Vosk: ${e.message ?: "خطأ ذاكرة أو ملف تالف"}"
                onEvent(AsrEvent.Error(msg, fatal = true))
                Result.failure(e)
            }
        }

    override fun feedPcm(bytes: ByteArray, length: Int, rmsLevel: Float) {
        if (!active.get() || paused.get() || length <= 0) return

        val chunk = if (length == bytes.size) bytes else bytes.copyOf(length)

        synchronized(lock) {
            val rec = recognizer ?: return
            if (!active.get()) return

            try {
                val isFinal = rec.acceptWaveForm(chunk, chunk.size)
                if (isFinal) {
                    val text = extractField(rec.result, "text")
                    lastPartialText = ""
                    if (text.isNotBlank()) {
                        callback?.invoke(AsrEvent.Final(text, languageCode))
                    }
                } else {
                    val partial = extractField(rec.partialResult, "partial")
                    if (partial.isNotBlank() && partial != lastPartialText) {
                        lastPartialText = partial
                        callback?.invoke(AsrEvent.Partial(partial, languageCode))
                    }
                }
            } catch (e: Exception) {
                callback?.invoke(AsrEvent.Error("خطأ في التعرف على الكلام: ${e.message}"))
            }
        }
    }

    override fun setPaused(paused: Boolean) {
        val wasPaused = this.paused.getAndSet(paused)
        if (!paused && wasPaused) {
            synchronized(lock) {
                runCatching { recognizer?.reset() }
                lastPartialText = ""
            }
        }
    }

    override fun stop() {
        active.set(false)
        synchronized(lock) {
            runCatching { recognizer?.close() }
            recognizer = null
            runCatching { model?.close() }
            model = null
            lastPartialText = ""
        }
        callback = null
    }

    private fun extractField(jsonText: String?, key: String): String {
        if (jsonText.isNullOrBlank()) return ""
        return try {
            val elem = json.parseToJsonElement(jsonText).jsonObject[key]?.jsonPrimitive?.content
            elem?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}
