package com.cinemasub.livetranslate.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.cinemasub.livetranslate.CinemaSubApp
import com.cinemasub.livetranslate.MainActivity
import com.cinemasub.livetranslate.R
import com.cinemasub.livetranslate.asr.AsrEngine
import com.cinemasub.livetranslate.asr.AsrEvent
import com.cinemasub.livetranslate.asr.DeepgramAsrEngine
import com.cinemasub.livetranslate.asr.VoskAsrEngine
import com.cinemasub.livetranslate.audio.AudioPlaybackCaptureEngine
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.AsrMode
import com.cinemasub.livetranslate.model.SessionStatus
import com.cinemasub.livetranslate.overlay.OverlayManager
import com.cinemasub.livetranslate.translate.TranslationPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SubtitleCaptureService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var app: CinemaSubApp
    private lateinit var overlayManager: OverlayManager
    private lateinit var audioEngine: AudioPlaybackCaptureEngine
    private lateinit var translationPipeline: TranslationPipeline

    private var mediaProjection: MediaProjection? = null
    private var asrEngine: AsrEngine? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var latestSettings = AppSettings()
    private var isPaused = false
    private var isCapturing = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopSessionAndSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as CinemaSubApp
        audioEngine = AudioPlaybackCaptureEngine()
        createNotificationChannel()

        overlayManager = OverlayManager(
            context = this,
            onTogglePause = { togglePause() },
            onToggleSubtitleVisible = {
                app.sessionState.setSubtitleVisible(!app.sessionState.subtitleVisible.value)
            },
            onToggleTouchLock = {
                serviceScope.launch {
                    app.settingsRepository.update { it.copy(touchThroughLocked = !it.touchThroughLocked) }
                }
            },
            onOpenApp = {
                val launch = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(launch)
            },
            onStopSession = { stopSessionAndSelf() },
            onVerticalPositionChanged = { fraction ->
                serviceScope.launch {
                    app.settingsRepository.update { it.copy(verticalPositionFraction = fraction) }
                }
            }
        )

        translationPipeline = TranslationPipeline(
            httpClient = app.httpClient,
            scope = serviceScope,
            sessionState = app.sessionState,
            settingsProvider = { latestSettings }
        )

        // React to live settings updates (font size, opacity, color, lock, bubble)
        serviceScope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                latestSettings = settings
                overlayManager.updateSettings(settings)
            }
        }

        serviceScope.launch {
            app.sessionState.subtitle.collectLatest { sub ->
                overlayManager.updateSubtitle(sub)
            }
        }

        serviceScope.launch {
            app.sessionState.status.collectLatest { status ->
                overlayManager.updateStatus(status)
                if (isCapturing) {
                    updateNotification(status)
                }
            }
        }

        serviceScope.launch {
            app.sessionState.subtitleVisible.collectLatest { visible ->
                overlayManager.updateSubtitleVisible(visible)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    app.sessionState.setStatus(SessionStatus.Error("تم إلغاء إذن التقاط الصوت الداخلي"))
                    stopSelf()
                    return START_NOT_STICKY
                }
                startCaptureSession(resultCode, resultData)
            }
            ACTION_PAUSE -> setPaused(true)
            ACTION_RESUME -> setPaused(false)
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_STOP -> stopSessionAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun startCaptureSession(resultCode: Int, resultData: Intent) {
        if (isCapturing) return
        isCapturing = true
        isPaused = false
        app.sessionState.setPreviewOverlayActive(false)
        app.sessionState.setSubtitleVisible(true)
        app.sessionState.setStatus(SessionStatus.Starting("جارٍ تهيئة التقاط الصوت..."))

        // CRITICAL for Android 14/15: startForeground(MEDIA_PROJECTION) MUST run BEFORE getMediaProjection()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(SessionStatus.Starting("جارٍ التشغيل...")),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        acquireWakeLock()

        serviceScope.launch {
            latestSettings = app.settingsRepository.getCurrentSettings()
            overlayManager.show(latestSettings, previewOnly = false)

            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = try {
                mpManager.getMediaProjection(resultCode, resultData)
            } catch (e: Exception) {
                failAndStop("تعذر الحصول على تصريح الصوت الداخلي: ${e.message}")
                return@launch
            }

            if (projection == null) {
                failAndStop("تصريح MediaProjection غير متاح")
                return@launch
            }

            mediaProjection = projection
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

            // Initialize chosen streaming ASR engine
            val engine: AsrEngine = when (latestSettings.asrMode) {
                AsrMode.OFFLINE_VOSK -> {
                    val lang = latestSettings.selectedLanguageCode
                    val modelDir = app.modelManager.getVoskModelDir(lang)
                    VoskAsrEngine(modelDir = modelDir, languageCode = lang)
                }
                AsrMode.ONLINE_DEEPGRAM -> {
                    DeepgramAsrEngine(
                        httpClient = app.httpClient,
                        scope = serviceScope,
                        apiKey = latestSettings.deepgramApiKey,
                        autoDetectLanguage = latestSettings.autoDetectLanguage,
                        languageCode = latestSettings.selectedLanguageCode
                    )
                }
            }
            asrEngine = engine

            app.sessionState.setStatus(SessionStatus.Starting("جارٍ تحميل محرك التعرف على الكلام..."))

            val startResult = engine.start { event ->
                when (event) {
                    is AsrEvent.Ready -> {
                        if (!isPaused) {
                            app.sessionState.setStatus(SessionStatus.Listening)
                        }
                    }
                    is AsrEvent.Partial, is AsrEvent.Final -> {
                        translationPipeline.onAsrEvent(event)
                    }
                    is AsrEvent.Error -> {
                        if (event.fatal) {
                            app.sessionState.setStatus(SessionStatus.Error(event.message))
                            serviceScope.launch {
                                kotlinx.coroutines.delay(2500L)
                                stopSessionAndSelf()
                            }
                        } else {
                            app.sessionState.setStatus(SessionStatus.Starting(event.message))
                        }
                    }
                }
            }

            if (startResult.isFailure) {
                val msg = startResult.exceptionOrNull()?.message ?: "تعذر تشغيل محرك التعرف على الكلام"
                failAndStop(msg)
                return@launch
            }

            audioEngine.start(
                scope = serviceScope,
                mediaProjection = projection,
                onPcmChunk = { bytes, length, rms ->
                    asrEngine?.feedPcm(bytes, length, rms)
                },
                onAudioLevel = { level ->
                    app.sessionState.setAudioLevel(level)
                },
                onSilenceDetected = { silent ->
                    if (!isPaused && isCapturing) {
                        if (silent) {
                            app.sessionState.setStatus(
                                SessionStatus.SilentOrBlocked(
                                    "لا يصل صوت داخلي — تأكد من تشغيل الفيديو وأن التطبيق لا يمنع التقاط الصوت"
                                )
                            )
                        } else {
                            app.sessionState.setStatus(SessionStatus.Listening)
                        }
                    }
                },
                onError = { msg ->
                    failAndStop(msg)
                }
            )
        }
    }

    private fun togglePause() {
        setPaused(!isPaused)
    }

    private fun setPaused(pause: Boolean) {
        if (!isCapturing) return
        isPaused = pause
        audioEngine.setPaused(pause)
        asrEngine?.setPaused(pause)
        if (pause) {
            app.sessionState.setStatus(SessionStatus.Paused)
            app.sessionState.setAudioLevel(0f)
        } else {
            app.sessionState.setStatus(SessionStatus.Listening)
        }
    }

    private fun failAndStop(message: String) {
        app.sessionState.setStatus(SessionStatus.Error(message))
        cleanupResources()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopSessionAndSelf() {
        cleanupResources()
        app.sessionState.setStatus(SessionStatus.Idle)
        app.sessionState.clearSubtitle()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupResources() {
        if (!isCapturing) return
        isCapturing = false
        audioEngine.stop()
        asrEngine?.stop()
        asrEngine = null
        translationPipeline.clearContext()
        overlayManager.hide()

        mediaProjection?.let { proj ->
            runCatching { proj.unregisterCallback(projectionCallback) }
            runCatching { proj.stop() }
        }
        mediaProjection = null
        releaseWakeLock()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock == null) {
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "CinemaSub::AudioCaptureWakeLock"
            ).apply { setReferenceCounted(false) }
        }
        wakeLock?.acquire(4 * 60 * 60 * 1000L) // safety cap: 4 hours
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) runCatching { it.release() }
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(status: SessionStatus): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseResumeAction = if (status is SessionStatus.Paused) {
            NotificationCompat.Action(
                android.R.drawable.ic_media_play,
                getString(R.string.action_resume),
                serviceActionPendingIntent(ACTION_RESUME, 1)
            )
        } else {
            NotificationCompat.Action(
                android.R.drawable.ic_media_pause,
                getString(R.string.action_pause),
                serviceActionPendingIntent(ACTION_PAUSE, 2)
            )
        }

        val stopAction = NotificationCompat.Action(
            android.R.drawable.ic_menu_close_clear_cancel,
            getString(R.string.action_stop),
            serviceActionPendingIntent(ACTION_STOP, 3)
        )

        val lang = app.sessionState.detectedLanguage.value.ifBlank { latestSettings.selectedLanguageCode }.uppercase()
        val contentText = when (status) {
            is SessionStatus.Listening -> "جارٍ الترجمة الفورية • $lang ← AR"
            is SessionStatus.Paused -> "الترجمة متوقفة مؤقتاً"
            is SessionStatus.Starting -> status.message
            is SessionStatus.SilentOrBlocked -> "صمت أو تطبيق يمنع التقاط الصوت"
            is SessionStatus.Error -> status.message
            is SessionStatus.Idle -> "جاهز"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_sub)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(pauseResumeAction)
            .addAction(stopAction)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification(status: SessionStatus) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, SubtitleCaptureService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cleanupResources()
        translationPipeline.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "cinemasub_capture_channel"
        const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.cinemasub.livetranslate.START"
        const val ACTION_PAUSE = "com.cinemasub.livetranslate.PAUSE"
        const val ACTION_RESUME = "com.cinemasub.livetranslate.RESUME"
        const val ACTION_TOGGLE_PAUSE = "com.cinemasub.livetranslate.TOGGLE_PAUSE"
        const val ACTION_STOP = "com.cinemasub.livetranslate.STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun createStartIntent(context: Context, resultCode: Int, resultData: Intent): Intent {
            return Intent(context, SubtitleCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, SubtitleCaptureService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }
}
