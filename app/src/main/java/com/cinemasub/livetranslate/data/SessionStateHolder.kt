package com.cinemasub.livetranslate.data

import com.cinemasub.livetranslate.model.SessionStatus
import com.cinemasub.livetranslate.model.SubtitleDisplay
import com.cinemasub.livetranslate.model.TranscriptEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

class SessionStateHolder {
    private val entryIdGen = AtomicLong(1L)

    private val _status = MutableStateFlow<SessionStatus>(SessionStatus.Idle)
    val status: StateFlow<SessionStatus> = _status.asStateFlow()

    private val _subtitle = MutableStateFlow(SubtitleDisplay())
    val subtitle: StateFlow<SubtitleDisplay> = _subtitle.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _detectedLanguage = MutableStateFlow("")
    val detectedLanguage: StateFlow<String> = _detectedLanguage.asStateFlow()

    private val _subtitleVisible = MutableStateFlow(true)
    val subtitleVisible: StateFlow<Boolean> = _subtitleVisible.asStateFlow()

    private val _isPreviewOverlayActive = MutableStateFlow(false)
    val isPreviewOverlayActive: StateFlow<Boolean> = _isPreviewOverlayActive.asStateFlow()

    private val _transcriptHistory = MutableStateFlow<List<TranscriptEntry>>(emptyList())
    val transcriptHistory: StateFlow<List<TranscriptEntry>> = _transcriptHistory.asStateFlow()

    fun setStatus(newStatus: SessionStatus) {
        _status.value = newStatus
        if (newStatus is SessionStatus.Idle) {
            _audioLevel.value = 0f
        }
    }

    fun setAudioLevel(level: Float) {
        _audioLevel.value = level.coerceIn(0f, 1f)
    }

    fun setDetectedLanguage(code: String) {
        if (code.isNotBlank()) {
            _detectedLanguage.value = code.lowercase().substringBefore('-').substringBefore('_')
        }
    }

    fun setSubtitleVisible(visible: Boolean) {
        _subtitleVisible.value = visible
    }

    fun setPreviewOverlayActive(active: Boolean) {
        _isPreviewOverlayActive.value = active
    }

    fun updateSubtitle(display: SubtitleDisplay) {
        _subtitle.value = display
        if (display.detectedLanguageCode.isNotBlank()) {
            setDetectedLanguage(display.detectedLanguageCode)
        }
    }

    fun clearSubtitle() {
        _subtitle.value = SubtitleDisplay()
    }

    fun appendTranscript(
        languageCode: String,
        originalText: String,
        arabicText: String,
        usedSmartAi: Boolean
    ) {
        if (arabicText.isBlank()) return
        val entry = TranscriptEntry(
            id = entryIdGen.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            languageCode = languageCode,
            originalText = originalText,
            arabicText = arabicText,
            usedSmartAi = usedSmartAi
        )
        _transcriptHistory.update { list ->
            (listOf(entry) + list).take(60)
        }
    }

    fun clearTranscript() {
        _transcriptHistory.value = emptyList()
    }
}
