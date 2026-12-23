package com.cinemasub.livetranslate

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.AsrMode
import com.cinemasub.livetranslate.model.SessionStatus
import com.cinemasub.livetranslate.overlay.OverlayManager
import com.cinemasub.livetranslate.service.SubtitleCaptureService
import com.cinemasub.livetranslate.ui.components.TranscriptBottomSheet
import com.cinemasub.livetranslate.ui.screens.AppearanceScreen
import com.cinemasub.livetranslate.ui.screens.HomeScreen
import com.cinemasub.livetranslate.ui.screens.ModelsScreen
import com.cinemasub.livetranslate.ui.theme.CinemaColors
import com.cinemasub.livetranslate.ui.theme.CinemaSubTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Rounded.Home),
    MODELS("النماذج", Icons.Rounded.DownloadForOffline),
    APPEARANCE("المظهر", Icons.Rounded.Tune)
}

class MainActivity : ComponentActivity() {

    private lateinit var app: CinemaSubApp
    private lateinit var previewOverlay: OverlayManager
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var hasOverlayPermState by mutableStateOf(false)
    private var hasAudioPermState by mutableStateOf(false)
    private var hasNotifPermState by mutableStateOf(false)
    private var pendingStartAfterPerms = false

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermState = granted
        if (!granted) {
            Toast.makeText(this, "إذن AudioRecord مطلوب لالتقاط الصوت الداخلي", Toast.LENGTH_LONG).show()
            pendingStartAfterPerms = false
        } else if (pendingStartAfterPerms) {
            continueStartFlow()
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermState = granted
        if (pendingStartAfterPerms) continueStartFlow()
    }

    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermState = Settings.canDrawOverlays(this)
        if (hasOverlayPermState && pendingStartAfterPerms) {
            continueStartFlow()
        } else if (!hasOverlayPermState) {
            pendingStartAfterPerms = false
        }
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            hidePreviewOverlay()
            val intent = SubtitleCaptureService.createStartIntent(this, result.resultCode, result.data!!)
            ContextCompat.startForegroundService(this, intent)
        } else {
            Toast.makeText(this, "تم إلغاء إذن التقاط الصوت الداخلي", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as CinemaSubApp
        refreshPermissions()

        previewOverlay = OverlayManager(
            context = this,
            onTogglePause = {},
            onToggleSubtitleVisible = {},
            onToggleTouchLock = {},
            onOpenApp = {},
            onStopSession = { hidePreviewOverlay() },
            onVerticalPositionChanged = { fraction ->
                activityScope.launch {
                    app.settingsRepository.update { it.copy(verticalPositionFraction = fraction) }
                }
            }
        )

        activityScope.launch {
            app.modelManager.refreshInstalledMlKitModels()
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                if (app.sessionState.isPreviewOverlayActive.value) {
                    previewOverlay.updateSettings(settings)
                }
            }
        }

        setContent {
            CinemaSubTheme {
                val scope = rememberCoroutineScope()
                var currentTab by remember { mutableStateOf(AppTab.HOME) }
                var showTranscriptSheet by remember { mutableStateOf(false) }

                val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
                val status by app.sessionState.status.collectAsStateWithLifecycle()
                val subtitle by app.sessionState.subtitle.collectAsStateWithLifecycle()
                val audioLevel by app.sessionState.audioLevel.collectAsStateWithLifecycle()
                val detectedLang by app.sessionState.detectedLanguage.collectAsStateWithLifecycle()
                val transcript by app.sessionState.transcriptHistory.collectAsStateWithLifecycle()
                val isPreviewActive by app.sessionState.isPreviewOverlayActive.collectAsStateWithLifecycle()

                val installedVosk by app.modelManager.installedVoskCodes.collectAsStateWithLifecycle()
                val installedMlKit by app.modelManager.installedMlKitCodes.collectAsStateWithLifecycle()
                val voskDownloads by app.modelManager.voskDownloads.collectAsStateWithLifecycle()
                val mlKitDownloads by app.modelManager.mlKitDownloads.collectAsStateWithLifecycle()

                val isSelectedModelReady = when (settings.asrMode) {
                    AsrMode.OFFLINE_VOSK -> installedVosk.contains(settings.selectedLanguageCode)
                    AsrMode.ONLINE_DEEPGRAM -> settings.deepgramApiKey.isNotBlank()
                }
                val isCaptureRunning = status !is SessionStatus.Idle && status !is SessionStatus.Error

                LaunchedEffect(isCaptureRunning) {
                    if (isCaptureRunning) hidePreviewOverlay()
                }

                Scaffold(
                    containerColor = CinemaColors.Background,
                    bottomBar = {
                        NavigationBar(
                            containerColor = CinemaColors.Surface,
                            contentColor = CinemaColors.TextPrimary
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CinemaColors.Gold,
                                        selectedTextColor = CinemaColors.Gold,
                                        indicatorColor = CinemaColors.GoldDim,
                                        unselectedIconColor = CinemaColors.TextMuted,
                                        unselectedTextColor = CinemaColors.TextMuted
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CinemaColors.Background)
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            AppTab.HOME -> HomeScreen(
                                settings = settings,
                                status = status,
                                subtitle = subtitle,
                                audioLevel = audioLevel,
                                detectedLanguage = detectedLang,
                                transcriptCount = transcript.size,
                                hasOverlayPermission = hasOverlayPermState,
                                hasAudioPermission = hasAudioPermState,
                                hasNotificationPermission = hasNotifPermState,
                                isSelectedModelReady = isSelectedModelReady,
                                onRequestOverlayPermission = { requestOverlayPermission() },
                                onRequestAudioPermission = { audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onNavigateToModels = { currentTab = AppTab.MODELS },
                                onStartCapture = {
                                    if (!isSelectedModelReady) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            if (settings.asrMode == AsrMode.OFFLINE_VOSK) {
                                                "نزّل نموذج اللغة أولاً من تبويب النماذج"
                                            } else {
                                                "أدخل مفتاح Deepgram API في تبويب النماذج"
                                            },
                                            Toast.LENGTH_LONG
                                        ).show()
                                        currentTab = AppTab.MODELS
                                    } else {
                                        pendingStartAfterPerms = true
                                        continueStartFlow()
                                    }
                                },
                                onTogglePause = {
                                    SubtitleCaptureService.sendAction(
                                        this@MainActivity,
                                        SubtitleCaptureService.ACTION_TOGGLE_PAUSE
                                    )
                                },
                                onStopCapture = {
                                    SubtitleCaptureService.sendAction(
                                        this@MainActivity,
                                        SubtitleCaptureService.ACTION_STOP
                                    )
                                },
                                onSelectLanguage = { code ->
                                    scope.launch {
                                        app.settingsRepository.update { it.copy(selectedLanguageCode = code) }
                                    }
                                },
                                onToggleAutoDetect = { enabled ->
                                    scope.launch {
                                        app.settingsRepository.update { it.copy(autoDetectLanguage = enabled) }
                                    }
                                },
                                onOpenTranscript = { showTranscriptSheet = true }
                            )

                            AppTab.MODELS -> ModelsScreen(
                                settings = settings,
                                httpClient = app.httpClient,
                                installedVoskCodes = installedVosk,
                                installedMlKitCodes = installedMlKit,
                                voskDownloads = voskDownloads,
                                mlKitDownloads = mlKitDownloads,
                                onUpdateSettings = { transform ->
                                    scope.launch { app.settingsRepository.update(transform) }
                                },
                                onDownloadVosk = { lang ->
                                    scope.launch { app.modelManager.downloadVoskModel(lang) }
                                },
                                onCancelVoskDownload = { code ->
                                    app.modelManager.cancelVoskDownload(code)
                                },
                                onDeleteVosk = { code ->
                                    scope.launch { app.modelManager.deleteVoskModel(code) }
                                },
                                onDownloadMlKit = { lang ->
                                    scope.launch { app.modelManager.downloadMlKitPairWithArabic(lang.mlKitCode) }
                                },
                                onDeleteMlKit = { mlCode ->
                                    scope.launch { app.modelManager.deleteMlKitModel(mlCode) }
                                }
                            )

                            AppTab.APPEARANCE -> AppearanceScreen(
                                settings = settings,
                                isPreviewOverlayActive = isPreviewActive,
                                isCaptureRunning = isCaptureRunning,
                                hasOverlayPermission = hasOverlayPermState,
                                onUpdateSettings = { transform ->
                                    scope.launch { app.settingsRepository.update(transform) }
                                },
                                onTogglePreviewOverlay = {
                                    if (isPreviewActive) {
                                        hidePreviewOverlay()
                                    } else {
                                        previewOverlay.show(settings, previewOnly = true)
                                        app.sessionState.setPreviewOverlayActive(true)
                                    }
                                },
                                onRequestOverlayPermission = { requestOverlayPermission() }
                            )
                        }
                    }
                }

                if (showTranscriptSheet) {
                    TranscriptBottomSheet(
                        entries = transcript,
                        onCopyAll = {
                            val text = transcript.reversed().joinToString("\n\n") { entry ->
                                if (entry.originalText.isNotBlank()) {
                                    "${entry.arabicText}\n(${entry.originalText})"
                                } else {
                                    entry.arabicText
                                }
                            }
                            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("CinemaSub Transcript", text))
                            Toast.makeText(this@MainActivity, "تم نسخ السجل بالكامل", Toast.LENGTH_SHORT).show()
                        },
                        onClear = { app.sessionState.clearTranscript() },
                        onDismiss = { showTranscriptSheet = false }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        app.modelManager.refreshInstalledVoskModels()
    }

    override fun onDestroy() {
        hidePreviewOverlay()
        activityScope.cancel()
        super.onDestroy()
    }

    private fun refreshPermissions() {
        hasOverlayPermState = Settings.canDrawOverlays(this)
        hasAudioPermState = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasNotifPermState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        overlayPermLauncher.launch(intent)
    }

    private fun continueStartFlow() {
        refreshPermissions()
        if (!hasOverlayPermState) {
            Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات لعرض الترجمة العائمة", Toast.LENGTH_SHORT).show()
            requestOverlayPermission()
            return
        }
        if (!hasAudioPermState) {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermState) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        pendingStartAfterPerms = false
        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpManager.createScreenCaptureIntent())
    }

    private fun hidePreviewOverlay() {
        if (::previewOverlay.isInitialized) {
            previewOverlay.hide()
        }
        if (::app.isInitialized) {
            app.sessionState.setPreviewOverlayActive(false)
        }
    }
}
