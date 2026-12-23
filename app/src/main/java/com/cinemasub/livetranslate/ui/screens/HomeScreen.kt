package com.cinemasub.livetranslate.ui.screens

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.AsrMode
import com.cinemasub.livetranslate.model.SessionStatus
import com.cinemasub.livetranslate.model.SubtitleDisplay
import com.cinemasub.livetranslate.model.SupportedLanguage
import com.cinemasub.livetranslate.ui.components.AudioMeterBars
import com.cinemasub.livetranslate.ui.components.CinemaCard
import com.cinemasub.livetranslate.ui.components.ReadinessRow
import com.cinemasub.livetranslate.ui.components.StatusPill
import com.cinemasub.livetranslate.ui.theme.CinemaColors

@Composable
fun HomeScreen(
    settings: AppSettings,
    status: SessionStatus,
    subtitle: SubtitleDisplay,
    audioLevel: Float,
    detectedLanguage: String,
    transcriptCount: Int,
    hasOverlayPermission: Boolean,
    hasAudioPermission: Boolean,
    hasNotificationPermission: Boolean,
    isSelectedModelReady: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onNavigateToModels: () -> Unit,
    onStartCapture: () -> Unit,
    onTogglePause: () -> Unit,
    onStopCapture: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onToggleAutoDetect: (Boolean) -> Unit,
    onOpenTranscript: () -> Unit
) {
    val isRunning = status !is SessionStatus.Idle && status !is SessionStatus.Error
    val isPaused = status is SessionStatus.Paused
    val isListening = status is SessionStatus.Listening

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val heroBorderColor by animateColorAsState(
        targetValue = when (status) {
            is SessionStatus.Listening -> CinemaColors.Cyan.copy(alpha = 0.55f)
            is SessionStatus.Paused -> CinemaColors.Gold.copy(alpha = 0.55f)
            is SessionStatus.SilentOrBlocked -> CinemaColors.Amber.copy(alpha = 0.65f)
            is SessionStatus.Error -> CinemaColors.Coral.copy(alpha = 0.65f)
            else -> CinemaColors.Border
        },
        label = "heroBorder"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaColors.Background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1F2A3E), Color(0xFF101620))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = CinemaColors.Gold,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سينما ترجم",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "ترجمة فورية للصوت الداخلي إلى العربية",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedButton(
                    onClick = onOpenTranscript,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CinemaColors.Border)
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = CinemaColors.Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (transcriptCount > 0) "السجل ($transcriptCount)" else "السجل",
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaColors.TextPrimary
                    )
                }
            }
        }

        // Main Hero Control Card
        item {
            CinemaCard(
                borderColor = heroBorderColor,
                backgroundColor = CinemaColors.Surface
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val (statusLabel, statusColor) = when (status) {
                        is SessionStatus.Idle -> "جاهز للتشغيل" to CinemaColors.TextSecondary
                        is SessionStatus.Starting -> status.message to CinemaColors.Cyan
                        is SessionStatus.Listening -> "جارٍ الاستماع والترجمة الفورية" to CinemaColors.Emerald
                        is SessionStatus.Paused -> "متوقف مؤقتاً" to CinemaColors.Gold
                        is SessionStatus.SilentOrBlocked -> "لا يصل صوت داخلي" to CinemaColors.Amber
                        is SessionStatus.Error -> "تعذر التشغيل" to CinemaColors.Coral
                    }
                    StatusPill(label = statusLabel, color = statusColor)

                    Spacer(Modifier.height(18.dp))

                    // Big central Start / Stop circular button
                    Box(contentAlignment = Alignment.Center) {
                        if (isListening) {
                            Box(
                                modifier = Modifier
                                    .size(150.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(CinemaColors.Cyan.copy(alpha = 0.10f))
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(126.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (isRunning) onStopCapture() else onStartCapture()
                                },
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = BorderStroke(
                                2.dp,
                                if (isRunning) CinemaColors.Coral else CinemaColors.Gold
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            if (isRunning) {
                                                listOf(Color(0xFF47161B), Color(0xFF1D0C10))
                                            } else {
                                                listOf(Color(0xFF4A3410), Color(0xFF1B1409))
                                            }
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = if (isRunning) CinemaColors.Coral else CinemaColors.Gold,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = if (isRunning) "إيقاف" else "ابدأ الآن",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isRunning) CinemaColors.Coral else CinemaColors.Gold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    AudioMeterBars(
                        level = if (isListening) audioLevel else 0f,
                        isActive = isListening,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )

                    Spacer(Modifier.height(8.dp))

                    val activeLangDisplay = SupportedLanguage.fromCode(
                        detectedLanguage.ifBlank { settings.selectedLanguageCode }
                    )?.arabicName ?: settings.selectedLanguageCode.uppercase()

                    Text(
                        text = if (isRunning) {
                            "اللغة: $activeLangDisplay ← العربية • المحرك: ${settings.asrMode.arabicLabel}"
                        } else {
                            "شغّل الفيديو في YouTube أو المتصفح أو VLC بعد الضغط على «ابدأ الآن»"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = CinemaColors.TextSecondary
                    )

                    if (status is SessionStatus.Error) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaColors.Coral,
                            textAlign = TextAlign.Center
                        )
                    } else if (status is SessionStatus.SilentOrBlocked) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaColors.Amber,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (isRunning) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onTogglePause,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CinemaColors.SurfaceElevated,
                                    contentColor = CinemaColors.Gold
                                )
                            ) {
                                Icon(
                                    if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isPaused) "استئناف" else "إيقاف مؤقت")
                            }
                            Button(
                                onClick = onStopCapture,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF3A161A),
                                    contentColor = CinemaColors.Coral
                                )
                            ) {
                                Icon(
                                    Icons.Rounded.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("إغلاق الترجمة")
                            }
                        }
                    }

                    // Latest live subtitle line preview
                    if (subtitle.arabicText.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF06090F))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (settings.showOriginalText && subtitle.originalText.isNotBlank()) {
                                Text(
                                    text = subtitle.originalText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CinemaColors.TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(3.dp))
                            }
                            Text(
                                text = subtitle.arabicText,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    lineHeight = 24.sp
                                ),
                                color = Color(settings.subtitleColorArgb),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Source Language Selector Card
        item {
            CinemaCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = CinemaColors.Gold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "لغة الفيلم أو الفيديو",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CinemaColors.SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CinemaColors.Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "اكتشاف اللغة تلقائياً",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (settings.asrMode == AsrMode.ONLINE_DEEPGRAM) {
                                "يكتشف لغة الصوت مباشرة أثناء البث السحابي"
                            } else {
                                "للوضع المحلي اختر لغة النموذج المنزّل؛ الكشف التلقائي يعمل مع Deepgram أو للتحقق من النص"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.autoDetectLanguage,
                        onCheckedChange = onToggleAutoDetect,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CinemaColors.Background,
                            checkedTrackColor = CinemaColors.Cyan
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SupportedLanguage.ALL, key = { it.code }) { lang ->
                        val selected = settings.selectedLanguageCode == lang.code
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLanguage(lang.code) },
                            label = {
                                Text(
                                    text = "${lang.arabicName} (${lang.code.uppercase()})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaColors.GoldDim,
                                selectedLabelColor = CinemaColors.Gold,
                                containerColor = CinemaColors.SurfaceElevated,
                                labelColor = CinemaColors.TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CinemaColors.Border,
                                selectedBorderColor = CinemaColors.Gold
                            )
                        )
                    }
                }
            }
        }

        // Real Permissions & Readiness Checklist
        item {
            CinemaCard {
                Text(
                    text = "جاهزية النظام والصلاحيات",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReadinessRow(
                        icon = Icons.Rounded.Layers,
                        title = "الظهور فوق التطبيقات الأخرى",
                        subtitle = if (hasOverlayPermission) "مفعّل لعرض الترجمة العائمة" else "مطلوب لعرض شريط الترجمة فوق الفيديو",
                        ready = hasOverlayPermission,
                        actionLabel = "تفعيل",
                        onAction = onRequestOverlayPermission
                    )
                    ReadinessRow(
                        icon = Icons.Rounded.Mic,
                        title = "صلاحية AudioRecord (الصوت الداخلي)",
                        subtitle = if (hasAudioPermission) "مفعّل — يُستخدم للصوت الداخلي فقط" else "يشترطه أندرويد لإنشاء مسار AudioPlaybackCapture",
                        ready = hasAudioPermission,
                        actionLabel = "منح",
                        onAction = onRequestAudioPermission
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ReadinessRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "إشعارات التحكم في الخلفية",
                            subtitle = if (hasNotificationPermission) "مفعّلة للتحكم من شريط الإشعارات" else "لإظهار أزرار الإيقاف المؤقت والإغلاق",
                            ready = hasNotificationPermission,
                            actionLabel = "تفعيل",
                            onAction = onRequestNotificationPermission
                        )
                    }
                    val engineReadyTitle = if (settings.asrMode == AsrMode.OFFLINE_VOSK) {
                        "نموذج الكلام المحلي (${settings.selectedLanguageCode.uppercase()})"
                    } else {
                        "مفتاح Deepgram للبث السحابي"
                    }
                    ReadinessRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = engineReadyTitle,
                        subtitle = if (isSelectedModelReady) {
                            "جاهز للتشغيل الفوري"
                        } else if (settings.asrMode == AsrMode.OFFLINE_VOSK) {
                            "غير منزّل بعد — اضغط لتنزيله مرة واحدة"
                        } else {
                            "أضف مفتاح Deepgram API في تبويب النماذج"
                        },
                        ready = isSelectedModelReady,
                        actionLabel = "إعداد",
                        onAction = onNavigateToModels
                    )
                }
            }
        }

        // Honest Android AudioPlaybackCapture / DRM Compatibility Disclosure
        item {
            CinemaCard(
                borderColor = CinemaColors.Amber.copy(alpha = 0.35f),
                backgroundColor = Color(0xFF13141B)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = CinemaColors.Amber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "قيود أندرويد والتطبيقات المتوافقة",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CinemaColors.Amber
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "يستخدم التطبيق واجهة Android الرسمية AudioPlaybackCapture لالتقاط الصوت الداخلي مباشرة دون ميكروفون.\n" +
                        "• يعمل مع: YouTube، المتصفحات (Chrome وغيرها)، VLC، MX Player، ومعظم مشغلات الفيديو والتطبيقات التي تسمح بالتقاط الصوت.\n" +
                        "• لا يمكن التقاط الصوت من التطبيقات المحمية بنظام DRM أو التي تعطل الالتقاط على مستوى النظام (مثل Netflix وDisney+ وPrime Video). عند تشغيلها سيظهر تنبيه صمت بدلاً من عرض نتائج وهمية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CinemaColors.TextSecondary,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = CinemaColors.Cyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "يعمل التطبيق في الخلفية عبر Foreground Service مع زر عائم وإشعار للتحكم السريع.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CinemaColors.Cyan
                    )
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}
