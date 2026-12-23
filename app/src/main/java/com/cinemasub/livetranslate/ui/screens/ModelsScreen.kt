package com.cinemasub.livetranslate.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.AsrMode
import com.cinemasub.livetranslate.model.DownloadState
import com.cinemasub.livetranslate.model.SmartTranslationProvider
import com.cinemasub.livetranslate.model.SupportedLanguage
import com.cinemasub.livetranslate.translate.SmartContextTranslator
import com.cinemasub.livetranslate.ui.components.CinemaCard
import com.cinemasub.livetranslate.ui.components.StatusPill
import com.cinemasub.livetranslate.ui.theme.CinemaColors
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@Composable
fun ModelsScreen(
    settings: AppSettings,
    httpClient: OkHttpClient,
    installedVoskCodes: Set<String>,
    installedMlKitCodes: Set<String>,
    voskDownloads: Map<String, DownloadState>,
    mlKitDownloads: Map<String, DownloadState>,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDownloadVosk: (SupportedLanguage) -> Unit,
    onCancelVoskDownload: (String) -> Unit,
    onDeleteVosk: (String) -> Unit,
    onDownloadMlKit: (SupportedLanguage) -> Unit,
    onDeleteMlKit: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var showDeepgramKey by remember { mutableStateOf(false) }
    var showSmartKey by remember { mutableStateOf(false) }
    var testingSmart by remember { mutableStateOf(false) }
    var smartTestResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaColors.Background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "النماذج والمحركات",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "تحكم في محرك التعرف على الكلام، والترجمة الذكية، والنماذج المحلية دون إنترنت",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // ASR Engine Selection
        item {
            CinemaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = CinemaColors.Gold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "محرك تحويل الكلام إلى نص (Streaming ASR)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(Modifier.height(10.dp))

                AsrModeOption(
                    selected = settings.asrMode == AsrMode.OFFLINE_VOSK,
                    icon = Icons.Rounded.OfflineBolt,
                    title = "الوضع المحلي دون إنترنت (Vosk)",
                    subtitle = "يعمل محلياً ومجاناً دون أي مفتاح API. نزّل نموذج اللغة المطلوبة أدناه.",
                    onClick = { onUpdateSettings { it.copy(asrMode = AsrMode.OFFLINE_VOSK) } }
                )
                Spacer(Modifier.height(8.dp))
                AsrModeOption(
                    selected = settings.asrMode == AsrMode.ONLINE_DEEPGRAM,
                    icon = Icons.Rounded.Cloud,
                    title = "البث السحابي المتدفق (Deepgram Nova-2)",
                    subtitle = "دقة أعلى جداً في الأفلام واللهجات + كشف تلقائي للغة عبر WebSocket.",
                    onClick = {
                        onUpdateSettings {
                            it.copy(asrMode = AsrMode.ONLINE_DEEPGRAM, autoDetectLanguage = true)
                        }
                    }
                )

                if (settings.asrMode == AsrMode.ONLINE_DEEPGRAM) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = settings.deepgramApiKey,
                        onValueChange = { key -> onUpdateSettings { it.copy(deepgramApiKey = key) } },
                        label = { Text("مفتاح Deepgram API (يُحفظ مشفّراً على جهازك)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showDeepgramKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showDeepgramKey = !showDeepgramKey }) {
                                Icon(
                                    if (showDeepgramKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = CinemaColors.TextSecondary
                                )
                            }
                        },
                        colors = textFieldColors()
                    )
                }
            }
        }

        // Smart Context & Idiom Translation (AI optional)
        item {
            CinemaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = CinemaColors.Cyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "الترجمة الذكية للسياق واللهجات (اختياري)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "تظهر الترجمة المحلية (ML Kit) فوراً أثناء الكلام دون انتظار، ثم تُصقَل الجملة المكتملة تلقائياً بصياغة عربية سينمائية طبيعية عند تفعيل مزود ذكي.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))

                SmartTranslationProvider.entries.forEach { provider ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (settings.smartTranslationProvider == provider) {
                                    CinemaColors.CyanDim
                                } else {
                                    CinemaColors.SurfaceElevated
                                }
                            )
                            .clickable {
                                smartTestResult = null
                                val defaultModel = when (provider) {
                                    SmartTranslationProvider.GEMINI -> "gemini-2.0-flash"
                                    SmartTranslationProvider.OPENAI_COMPATIBLE -> "gpt-4o-mini"
                                    SmartTranslationProvider.NONE -> settings.smartTranslationModel
                                }
                                onUpdateSettings {
                                    it.copy(
                                        smartTranslationProvider = provider,
                                        smartTranslationModel = defaultModel
                                    )
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.smartTranslationProvider == provider,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = CinemaColors.Cyan)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = provider.arabicLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = CinemaColors.TextPrimary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }

                if (settings.smartTranslationProvider != SmartTranslationProvider.NONE) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.smartTranslationApiKey,
                        onValueChange = { key ->
                            smartTestResult = null
                            onUpdateSettings { it.copy(smartTranslationApiKey = key) }
                        },
                        label = { Text("مفتاح API (يُحفظ مشفّراً على الجهاز)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showSmartKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showSmartKey = !showSmartKey }) {
                                Icon(
                                    if (showSmartKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = CinemaColors.TextSecondary
                                )
                            }
                        },
                        colors = textFieldColors()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = settings.smartTranslationModel,
                        onValueChange = { m -> onUpdateSettings { it.copy(smartTranslationModel = m) } },
                        label = { Text("اسم النموذج") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors()
                    )
                    if (settings.smartTranslationProvider == SmartTranslationProvider.OPENAI_COMPATIBLE) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = settings.smartTranslationBaseUrl,
                            onValueChange = { u -> onUpdateSettings { it.copy(smartTranslationBaseUrl = u) } },
                            label = { Text("رابط Base URL (مثال: https://api.groq.com/openai/v1)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = textFieldColors()
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (testingSmart) return@Button
                            testingSmart = true
                            smartTestResult = null
                            scope.launch {
                                val tester = SmartContextTranslator(httpClient)
                                val res = tester.testConnection(
                                    provider = settings.smartTranslationProvider,
                                    apiKey = settings.smartTranslationApiKey,
                                    model = settings.smartTranslationModel,
                                    baseUrl = settings.smartTranslationBaseUrl
                                )
                                testingSmart = false
                                smartTestResult = res.fold(
                                    onSuccess = { true to "نجح الاتصال! ترجمة تجريبية: «$it»" },
                                    onFailure = { false to "فشل الاختبار: ${it.message ?: "تحقق من المفتاح والإنترنت"}" }
                                )
                            }
                        },
                        enabled = settings.smartTranslationApiKey.isNotBlank() && !testingSmart,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinemaColors.Cyan,
                            contentColor = Color(0xFF041A24)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (testingSmart) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF041A24)
                            )
                        } else {
                            Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("اختبار الاتصال الفعلي")
                    }

                    smartTestResult?.let { (ok, msg) ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) CinemaColors.Emerald else CinemaColors.Coral
                        )
                    }
                }
            }
        }

        // Offline Model Manager Header
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = "النماذج المحلية دون إنترنت (13 لغة)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "نزّل نموذج الكلام (Vosk) وحزمة الترجمة إلى العربية (ML Kit) لأي لغة لتشغيلها دون اتصال",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        items(SupportedLanguage.ALL, key = { it.code }) { lang ->
            val voskInstalled = installedVoskCodes.contains(lang.code)
            val mlKitInstalled = installedMlKitCodes.contains(lang.mlKitCode)
            val voskDl = voskDownloads[lang.code]
            val mlKitDl = mlKitDownloads[lang.mlKitCode]
            val isSelected = settings.selectedLanguageCode == lang.code

            CinemaCard(
                borderColor = if (isSelected) CinemaColors.Gold.copy(alpha = 0.55f) else CinemaColors.Border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${lang.arabicName} — ${lang.nativeName}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            if (isSelected) {
                                Spacer(Modifier.width(8.dp))
                                StatusPill(label = "مختارة", color = CinemaColors.Gold)
                            }
                        }
                        Text(
                            text = "حجم نموذج الكلام Vosk: ~${lang.voskSizeMb} م.ب",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!isSelected) {
                        OutlinedButton(
                            onClick = { onUpdateSettings { it.copy(selectedLanguageCode = lang.code) } },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, CinemaColors.Border)
                        ) {
                            Text("اختيار", style = MaterialTheme.typography.labelSmall, color = CinemaColors.TextPrimary)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Vosk ASR Model Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CinemaColors.SurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "التعرف على الكلام (Vosk)",
                            style = MaterialTheme.typography.labelLarge,
                            color = CinemaColors.TextPrimary
                        )
                        when {
                            voskDl?.isDownloading == true -> {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { voskDl.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CinemaColors.Gold,
                                    trackColor = CinemaColors.Border
                                )
                                Text(
                                    text = voskDl.statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CinemaColors.Gold
                                )
                            }
                            voskDl?.error != null -> {
                                Text(
                                    text = voskDl.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CinemaColors.Coral
                                )
                            }
                            voskInstalled -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = CinemaColors.Emerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("جاهز دون إنترنت", style = MaterialTheme.typography.bodySmall, color = CinemaColors.Emerald)
                                }
                            }
                            else -> {
                                Text("غير منزّل", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    when {
                        voskDl?.isDownloading == true -> {
                            IconButton(onClick = { onCancelVoskDownload(lang.code) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "إلغاء", tint = CinemaColors.Coral)
                            }
                        }
                        voskInstalled -> {
                            IconButton(onClick = { onDeleteVosk(lang.code) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = CinemaColors.Coral)
                            }
                        }
                        else -> {
                            IconButton(onClick = { onDownloadVosk(lang) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "تنزيل", tint = CinemaColors.Gold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                // ML Kit Arabic Translation Pack Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CinemaColors.SurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "حزمة الترجمة إلى العربية (ML Kit)",
                            style = MaterialTheme.typography.labelLarge,
                            color = CinemaColors.TextPrimary
                        )
                        when {
                            mlKitDl?.isDownloading == true -> {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CinemaColors.Cyan,
                                    trackColor = CinemaColors.Border
                                )
                                Text(
                                    text = mlKitDl.statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CinemaColors.Cyan
                                )
                            }
                            mlKitDl?.error != null -> {
                                Text(
                                    text = mlKitDl.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CinemaColors.Coral
                                )
                            }
                            mlKitInstalled -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = CinemaColors.Emerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("جاهزة دون إنترنت", style = MaterialTheme.typography.bodySmall, color = CinemaColors.Emerald)
                                }
                            }
                            else -> {
                                Text("تُنزَّل تلقائياً أو اضغط للتنزيل الآن", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    when {
                        mlKitDl?.isDownloading == true -> {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(18.dp),
                                strokeWidth = 2.dp,
                                color = CinemaColors.Cyan
                            )
                        }
                        mlKitInstalled -> {
                            IconButton(onClick = { onDeleteMlKit(lang.mlKitCode) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = CinemaColors.Coral)
                            }
                        }
                        else -> {
                            IconButton(onClick = { onDownloadMlKit(lang) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "تنزيل", tint = CinemaColors.Cyan)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun AsrModeOption(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CinemaColors.GoldDim else CinemaColors.SurfaceElevated,
        border = BorderStroke(1.dp, if (selected) CinemaColors.Gold else CinemaColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) CinemaColors.Gold else CinemaColors.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) CinemaColors.Gold else CinemaColors.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = CinemaColors.TextSecondary
                )
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(selectedColor = CinemaColors.Gold)
            )
        }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CinemaColors.Cyan,
    unfocusedBorderColor = CinemaColors.Border,
    focusedLabelColor = CinemaColors.Cyan,
    unfocusedLabelColor = CinemaColors.TextMuted,
    focusedTextColor = CinemaColors.TextPrimary,
    unfocusedTextColor = CinemaColors.TextPrimary,
    cursorColor = CinemaColors.Cyan
)
