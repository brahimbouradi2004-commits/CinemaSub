package com.cinemasub.livetranslate.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.sqrt

class AudioPlaybackCaptureEngine(
    private val sampleRate: Int = 16000,
    private val chunkSizeBytes: Int = 3200 // 100 ms of PCM16 mono @ 16kHz
) {
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private val isPaused = AtomicBoolean(false)
    private val isRunning = AtomicBoolean(false)

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        mediaProjection: MediaProjection,
        onPcmChunk: (ByteArray, Int, Float) -> Unit,
        onAudioLevel: (Float) -> Unit,
        onSilenceDetected: (Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isRunning.getAndSet(true)) return
        isPaused.set(false)

        try {
            val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .excludeUid(Process.myUid())
                .build()

            val audioFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()

            val minBufBytes = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes <= 0) {
                isRunning.set(false)
                onError("تعذر تهيئة مسار الصوت الداخلي لهذا الجهاز")
                return
            }

            val bufferSize = maxOf(minBufBytes * 2, chunkSizeBytes * 4)

            val recorder = AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(bufferSize)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                isRunning.set(false)
                onError("فشل تشغيل مسجل الصوت الداخلي — تأكد من منح إذن التسجيل")
                return
            }

            audioRecord = recorder
            recorder.startRecording()

            captureJob = scope.launch(Dispatchers.IO) {
                val readBuffer = ByteArray(chunkSizeBytes)
                var consecutiveSilentMs = 0L
                var silenceReported = false

                try {
                    while (isActive && isRunning.get()) {
                        val read = recorder.read(readBuffer, 0, readBuffer.size)
                        if (read > 0) {
                            if (isPaused.get()) {
                                onAudioLevel(0f)
                                consecutiveSilentMs = 0L
                                if (silenceReported) {
                                    silenceReported = false
                                    onSilenceDetected(false)
                                }
                                continue
                            }

                            val rms = calculateNormalizedRms(readBuffer, read)
                            onAudioLevel(rms)

                            // Real DRM / silence detection: strictly zero energy means no audio
                            // or the playing app blocks AudioPlaybackCapture (ALLOW_CAPTURE_BY_NONE).
                            if (rms < 0.0002f) {
                                val chunkMs = (read / 2L) * 1000L / sampleRate
                                consecutiveSilentMs += chunkMs
                                if (consecutiveSilentMs >= 8000L && !silenceReported) {
                                    silenceReported = true
                                    onSilenceDetected(true)
                                }
                            } else {
                                consecutiveSilentMs = 0L
                                if (silenceReported) {
                                    silenceReported = false
                                    onSilenceDetected(false)
                                }
                            }

                            onPcmChunk(readBuffer, read, rms)
                        } else if (read < 0) {
                            if (read == AudioRecord.ERROR_DEAD_OBJECT) {
                                onError("توقف مسار الصوت الداخلي من النظام")
                                break
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (isRunning.get()) {
                        onError("خطأ أثناء التقاط الصوت: ${e.message ?: "غير معروف"}")
                    }
                }
            }
        } catch (se: SecurityException) {
            isRunning.set(false)
            onError("تم رفض صلاحية التقاط الصوت الداخلي من النظام (SecurityException)")
        } catch (e: Exception) {
            isRunning.set(false)
            onError("تعذر بدء التقاط الصوت الداخلي: ${e.message ?: "خطأ غير معروف"}")
        }
    }

    fun setPaused(paused: Boolean) {
        isPaused.set(paused)
    }

    fun stop() {
        isRunning.set(false)
        captureJob?.cancel()
        captureJob = null
        audioRecord?.let { rec ->
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (_: IllegalStateException) {
            }
            try {
                rec.release()
            } catch (_: Exception) {
            }
        }
        audioRecord = null
    }

    private fun calculateNormalizedRms(bytes: ByteArray, length: Int): Float {
        val sampleCount = length / 2
        if (sampleCount <= 0) return 0f
        var sumSquares = 0.0
        var i = 0
        while (i + 1 < length) {
            val sample = ((bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xFF)).toShort()
            val norm = sample / 32768.0
            sumSquares += norm * norm
            i += 2
        }
        val rms = sqrt(sumSquares / sampleCount).toFloat()
        // Boost softly for visual meter readability
        return min(1f, rms * 3.8f)
    }
}
