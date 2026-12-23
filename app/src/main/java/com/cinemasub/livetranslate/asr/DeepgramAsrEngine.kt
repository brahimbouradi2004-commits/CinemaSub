package com.cinemasub.livetranslate.asr

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class DeepgramAsrEngine(
    private val httpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val apiKey: String,
    private val autoDetectLanguage: Boolean,
    private val languageCode: String
) : AsrEngine {

    private val json = Json { ignoreUnknownKeys = true }
    private var webSocket: WebSocket? = null
    private var keepAliveJob: Job? = null
    private var callback: ((AsrEvent) -> Unit)? = null

    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val socketReady = AtomicBoolean(false)
    private val reconnectAttempts = AtomicInteger(0)

    private var lastAudioSentAt = 0L
    private var lastFinalSegment = StringBuilder()

    override suspend fun start(onEvent: (AsrEvent) -> Unit): Result<Unit> {
        callback = onEvent
        if (apiKey.isBlank()) {
            val msg = "أدخل مفتاح Deepgram API في تبويب النماذج لاستخدام البث السحابي"
            onEvent(AsrEvent.Error(msg, fatal = true))
            return Result.failure(IllegalArgumentException(msg))
        }
        running.set(true)
        paused.set(false)
        reconnectAttempts.set(0)
        connectWebSocket()
        startKeepAliveLoop()
        return Result.success(Unit)
    }

    private fun buildWebSocketUrl(): String {
        val base = StringBuilder("wss://api.deepgram.com/v1/listen")
            .append("?model=nova-2")
            .append("&encoding=linear16")
            .append("&sample_rate=16000")
            .append("&channels=1")
            .append("&interim_results=true")
            .append("&punctuate=true")
            .append("&smart_format=true")
            .append("&endpointing=350")
            .append("&utterance_end_ms=1100")

        if (autoDetectLanguage) {
            base.append("&detect_language=true")
        } else {
            base.append("&language=").append(languageCode.ifBlank { "en" })
        }
        return base.toString()
    }

    private fun connectWebSocket() {
        if (!running.get()) return
        val request = Request.Builder()
            .url(buildWebSocketUrl())
            .addHeader("Authorization", "Token $apiKey")
            .build()

        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                socketReady.set(true)
                reconnectAttempts.set(0)
                lastAudioSentAt = System.currentTimeMillis()
                callback?.invoke(
                    AsrEvent.Ready(
                        if (autoDetectLanguage) "البث السحابي متصل (كشف تلقائي للغة)"
                        else "البث السحابي متصل ($languageCode)"
                    )
                )
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                socketReady.set(false)
                if (!running.get()) return

                val code = response?.code
                if (code == 401 || code == 403) {
                    running.set(false)
                    callback?.invoke(
                        AsrEvent.Error("مفتاح Deepgram API غير صالح أو مرفوض ($code)", fatal = true)
                    )
                    return
                }

                val attempt = reconnectAttempts.incrementAndGet()
                if (attempt <= 5) {
                    callback?.invoke(AsrEvent.Error("انقطع الاتصال السحابي، جارٍ إعادة المحاولة ($attempt/5)..."))
                    scope.launch(Dispatchers.IO) {
                        delay((1000L * attempt).coerceAtMost(5000L))
                        if (running.get()) connectWebSocket()
                    }
                } else {
                    running.set(false)
                    callback?.invoke(
                        AsrEvent.Error("تعذر الاتصال بـ Deepgram: ${t.message ?: "تحقق من الإنترنت"}", fatal = true)
                    )
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                socketReady.set(false)
            }
        })
    }

    private fun handleServerMessage(rawJson: String) {
        try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val type = root["type"]?.jsonPrimitive?.content ?: ""

            if (type == "UtteranceEnd") {
                val flushed = lastFinalSegment.toString().trim()
                lastFinalSegment.setLength(0)
                if (flushed.isNotBlank()) {
                    callback?.invoke(AsrEvent.Final(flushed))
                }
                return
            }

            val channelObj = root["channel"]?.jsonObject ?: return
            val detectedLang = channelObj["detected_language"]?.jsonPrimitive?.content ?: ""
            val alternatives = channelObj["alternatives"]?.jsonArray ?: return
            if (alternatives.isEmpty()) return

            val transcript = alternatives[0].jsonObject["transcript"]?.jsonPrimitive?.content?.trim().orEmpty()
            val isFinal = root["is_final"]?.jsonPrimitive?.booleanOrNull ?: false
            val speechFinal = root["speech_final"]?.jsonPrimitive?.booleanOrNull ?: false

            if (transcript.isBlank()) {
                if (speechFinal && lastFinalSegment.isNotEmpty()) {
                    val flushed = lastFinalSegment.toString().trim()
                    lastFinalSegment.setLength(0)
                    callback?.invoke(AsrEvent.Final(flushed, detectedLang))
                }
                return
            }

            if (isFinal) {
                if (lastFinalSegment.isNotEmpty()) lastFinalSegment.append(' ')
                lastFinalSegment.append(transcript)

                if (speechFinal || lastFinalSegment.length >= 90) {
                    val flushed = lastFinalSegment.toString().trim()
                    lastFinalSegment.setLength(0)
                    callback?.invoke(AsrEvent.Final(flushed, detectedLang))
                } else {
                    // Emit rolling partial immediately so translation stays real-time
                    callback?.invoke(AsrEvent.Partial(lastFinalSegment.toString(), detectedLang))
                }
            } else {
                val combined = if (lastFinalSegment.isNotEmpty()) {
                    "${lastFinalSegment} $transcript"
                } else {
                    transcript
                }
                callback?.invoke(AsrEvent.Partial(combined, detectedLang))
            }
        } catch (_: Exception) {
        }
    }

    override fun feedPcm(bytes: ByteArray, length: Int, rmsLevel: Float) {
        if (!running.get() || paused.get() || !socketReady.get() || length <= 0) return
        val ws = webSocket ?: return
        // Lightweight VAD gating: skip pure digital zero silence to save bandwidth & credits
        if (rmsLevel < 0.0005f) return

        val byteString = bytes.toByteString(0, length)
        if (ws.send(byteString)) {
            lastAudioSentAt = System.currentTimeMillis()
        }
    }

    override fun setPaused(paused: Boolean) {
        this.paused.set(paused)
    }

    private fun startKeepAliveLoop() {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch(Dispatchers.IO) {
            while (isActive && running.get()) {
                delay(4000L)
                if (socketReady.get() && (paused.get() || System.currentTimeMillis() - lastAudioSentAt > 4500L)) {
                    webSocket?.send("""{"type":"KeepAlive"}""")
                }
            }
        }
    }

    override fun stop() {
        running.set(false)
        socketReady.set(false)
        keepAliveJob?.cancel()
        keepAliveJob = null
        lastFinalSegment.setLength(0)
        runCatching {
            webSocket?.send("""{"type":"CloseStream"}""")
            webSocket?.close(1000, "Stopped by user")
        }
        webSocket = null
        callback = null
    }
}
