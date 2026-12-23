package com.cinemasub.livetranslate.asr

sealed interface AsrEvent {
    data class Partial(
        val text: String,
        val detectedLanguageCode: String = ""
    ) : AsrEvent

    data class Final(
        val text: String,
        val detectedLanguageCode: String = ""
    ) : AsrEvent

    data class Ready(val description: String) : AsrEvent
    data class Error(val message: String, val fatal: Boolean = false) : AsrEvent
}

interface AsrEngine {
    suspend fun start(onEvent: (AsrEvent) -> Unit): Result<Unit>
    fun feedPcm(bytes: ByteArray, length: Int, rmsLevel: Float)
    fun setPaused(paused: Boolean)
    fun stop()
}
