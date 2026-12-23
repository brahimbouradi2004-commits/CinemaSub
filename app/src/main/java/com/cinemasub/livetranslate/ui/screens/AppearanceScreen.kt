package com.cinemasub.livetranslate.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.SubtitleColorPreset
import com.cinemasub.livetranslate.ui.components.CinemaCard
import com.cinemasub.livetranslate.ui.theme.CinemaColors
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(
    settings: AppSettings,
    isPreviewOverlayActive: Boolean,
    isCaptureRunning: Boolean,
    hasOverlayPermission: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onTogglePreviewOverlay: () -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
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
                    text = "مظهر الترجمة السينمائية",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "تُطبَّق التغييرات فوراً حتى أثناء مشاهدة الفيلم",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // Live Cinematic Preview Box
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF172338),
                                Color(0xFF0E1522),
                                Color(0xFF1F1612)
                            )
                        )
                    )
                    .border(1.dp, CinemaColors.Border, RoundedCornerShape(22.dp))
            ) {
                // Subtle cinematic vignette label
                Text(
                    text = "معاينة مباشرة فوق المشهد",
                    style = MaterialTheme.typography.labelSmall,
                    color = CinemaColors.TextMuted,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                )

                // Position subtitle vertically according to verticalPositionFraction
                val bottomPad = (settings.verticalPositionFraction * 120f).coerceIn(8f, 108f).dp
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp)
                        .padding(bottom = bottomPad)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Color(0xFF080B10).copy(alpha = settings.backgroundOpacity.coerceIn(0f, 0.95f))
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (settings.showOriginalText) {
                            Text(
                                text = "Wait… did you hear that sound outside?",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    shadow = if (settings.textShadowEnabled) {
                                        Shadow(Color.Black, Offset(0f, 2f), 4f)
                                    } else null
                                ),
                                color = Color(0xFFD4DCE8),
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                        }
                        Text(
                            text = if (settings.maxLines <= 1) {
                                "انتظر... هل سمعت ذلك الصوت في الخارج؟"
                            } else {
                                "انتظر لحظة...\nهل سمعت ذلك الصوت القادم من الخارج؟"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = settings.fontSizeSp.sp,
                                lineHeight = (settings.fontSizeSp * 1.32f).sp,
                                fontWeight = FontWeight.Bold,
                                shadow = if (settings.textShadowEnabled) {
                                    Shadow(Color.Black, Offset(0f, 2f), 6f)
                                } else null
                            ),
                            color = Color(settings.subtitleColorArgb),
                            textAlign = TextAlign.Center,
                            maxLines = settings.maxLines
                        )
                    }
                }
            }
        }

        // Real WindowManager Preview Button
        item {
            Button(
                onClick = {
                    if (hasOverlayPermission) onTogglePreviewOverlay() else onRequestOverlayPermission()
                },
                enabled = !isCaptureRunning,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPreviewOverlayActive) Color(0xFF3A161A) else CinemaColors.GoldDim,
                    contentColor = if (isPreviewOverlayActive) CinemaColors.Coral else CinemaColors.Gold
                ),
                border = BorderStroke(
                    1.dp,
                    if (isPreviewOverlayActive) CinemaColors.Coral else CinemaColors.Gold.copy(alpha = 0.6f)
                )
            ) {
                Icon(
                    if (isPreviewOverlayActive) Icons.Rounded.VisibilityOff
                    else if (hasOverlayPermission) Icons.Rounded.Visibility
                    else Icons.Rounded.Layers,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        isCaptureRunning -> "النافذة العائمة نشطة حالياً"
                        !hasOverlayPermission -> "امنح إذن الظهور فوق التطبيقات للاختبار"
                        isPreviewOverlayActive -> "إخفاء المعاينة العائمة"
                        else -> "اختبار النافذة العائمة فوق الشاشة"
                    }
                )
            }
        }

        // Font, Opacity, Position, Timeout Sliders
        item {
            CinemaCard {
                LabeledSlider(
                    title = "حجم الخط العربي",
                    valueLabel = "${settings.fontSizeSp.roundToInt()} sp",
                    value = settings.fontSizeSp,
                    valueRange = 14f..34f,
                    onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v) } }
                )
                Spacer(Modifier.height(10.dp))
                LabeledSlider(
                    title = "شفافية الخلفية الداكنة",
                    valueLabel = "${(settings.backgroundOpacity * 100).roundToInt()}%",
                    value = settings.backgroundOpacity,
                    valueRange = 0f..0.95f,
                    onValueChange = { v -> onUpdateSettings { it.copy(backgroundOpacity = v) } }
                )
                Spacer(Modifier.height(10.dp))
                LabeledSlider(
                    title = "موقع الترجمة العمودي",
                    valueLabel = "${(settings.verticalPositionFraction * 100).roundToInt()}% من الأسفل",
                    value = settings.verticalPositionFraction,
                    valueRange = 0.03f..0.82f,
                    onValueChange = { v -> onUpdateSettings { it.copy(verticalPositionFraction = v) } }
                )
                Spacer(Modifier.height(10.dp))
                LabeledSlider(
                    title = "إخفاء الترجمة بعد الصمت",
                    valueLabel = "${String.format(java.util.Locale.US, "%.1f", settings.autoClearSeconds)} ثانية",
                    value = settings.autoClearSeconds,
                    valueRange = 2f..10f,
                    onValueChange = { v -> onUpdateSettings { it.copy(autoClearSeconds = v) } }
                )
            }
        }

        // Color & Line Count
        item {
            CinemaCard {
                Text("لون خط الترجمة", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SubtitleColorPreset.entries.forEach { preset ->
                        val selected = settings.subtitleColorArgb == preset.argb
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) CinemaColors.SurfaceElevated else Color.Transparent
                                )
                                .border(
                                    1.dp,
                                    if (selected) Color(preset.argb) else CinemaColors.Border,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onUpdateSettings { it.copy(subtitleColorArgb = preset.argb) } }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.argb))
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = preset.arabicLabel.substringBefore(' '),
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaColors.TextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("عدد الأسطر المعروضة", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(1 to "سطر واحد", 2 to "سطران (سينمائي)").forEach { (count, label) ->
                        val selected = settings.maxLines == count
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateSettings { it.copy(maxLines = count) } },
                            label = { Text(label) },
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

        // Behavior Toggles
        item {
            CinemaCard {
                SettingToggleRow(
                    title = "إظهار النص الأصلي مع الترجمة",
                    subtitle = "يعرض السطر الأجنبي بخط أصغر فوق الترجمة العربية",
                    checked = settings.showOriginalText,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showOriginalText = v) } }
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "ظل ناعم خلف الحروف",
                    subtitle = "يزيد وضوح الخط العربي فوق المشاهد الساطعة",
                    checked = settings.textShadowEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(textShadowEnabled = v) } }
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "تمرير اللمس عبر الترجمة (قفل الموقع)",
                    subtitle = "يمنع تحريك الشريط بالخطأ أثناء الضغط على عناصر الفيديو",
                    checked = settings.touchThroughLocked,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(touchThroughLocked = v) } }
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "إظهار زر التحكم السريع العائم",
                    subtitle = "أيقونة صغيرة جانبية للإيقاف المؤقت والإخفاء والإغلاق",
                    checked = settings.showQuickBubble,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showQuickBubble = v) } }
                )
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun LabeledSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = CinemaColors.Gold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = CinemaColors.Gold,
                activeTrackColor = CinemaColors.Gold,
                inactiveTrackColor = CinemaColors.Border
            )
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CinemaColors.SurfaceElevated)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = CinemaColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CinemaColors.Background,
                checkedTrackColor = CinemaColors.Gold
            )
        )
    }
}
