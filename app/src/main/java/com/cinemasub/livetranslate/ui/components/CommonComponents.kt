package com.cinemasub.livetranslate.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemasub.livetranslate.model.SupportedLanguage
import com.cinemasub.livetranslate.model.TranscriptEntry
import com.cinemasub.livetranslate.ui.theme.CinemaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CinemaCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CinemaColors.Border,
    backgroundColor: Color = CinemaColors.Surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
fun AudioMeterBars(
    level: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val barCount = 16
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val centerDistance = kotlin.math.abs(i - (barCount - 1) / 2f) / (barCount / 2f)
            val weight = (1f - centerDistance * 0.65f).coerceAtLeast(0.25f)
            val targetHeight = if (isActive) {
                (6f + level * 26f * weight + ((i % 3) * 1.5f * level)).coerceIn(6f, 34f)
            } else {
                6f
            }
            val animated by animateFloatAsState(targetValue = targetHeight, label = "bar$i")
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(animated.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        when {
                            !isActive -> CinemaColors.Border
                            level > 0.45f -> CinemaColors.Gold
                            else -> CinemaColors.Cyan
                        }
                    )
            )
        }
    }
}

@Composable
fun ReadinessRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ready: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CinemaColors.SurfaceElevated)
            .clickable(enabled = !ready, onClick = onAction)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (ready) CinemaColors.Emerald else CinemaColors.Amber,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CinemaColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = CinemaColors.TextPrimary
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (ready) CinemaColors.TextMuted else CinemaColors.Amber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!ready) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = CinemaColors.Gold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptBottomSheet(
    entries: List<TranscriptEntry>,
    onCopyAll: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CinemaColors.Surface,
        contentColor = CinemaColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "سجل الحوارات المترجمة",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                if (entries.isNotEmpty()) {
                    IconButton(onClick = onCopyAll) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "نسخ الكل",
                            tint = CinemaColors.Cyan
                        )
                    }
                    IconButton(onClick = onClear) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = "مسح السجل",
                            tint = CinemaColors.Coral
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "لا توجد حوارات مسجّلة في هذه الجلسة بعد",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.id }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CinemaColors.SurfaceElevated)
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val langName = SupportedLanguage.fromCode(item.languageCode)?.code?.uppercase()
                                    ?: item.languageCode.uppercase()
                                Text(
                                    text = "$langName ← AR" + if (item.usedSmartAi) " • AI" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.usedSmartAi) CinemaColors.Cyan else CinemaColors.Gold
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = timeFmt.format(Date(item.timestampMillis)),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = item.arabicText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = CinemaColors.TextPrimary
                            )
                            if (item.originalText.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.originalText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CinemaColors.TextSecondary
                                )
                            }
                        }
                        HorizontalDivider(color = Color.Transparent, modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}
