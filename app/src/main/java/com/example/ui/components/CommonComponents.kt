package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SpatialAudioOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UsageStats
import com.example.ui.theme.AuraLime
import com.example.ui.theme.AuraNeonLime
import com.example.ui.theme.BorderGrey
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlin.math.sin

@Composable
fun AuraCard(
    modifier: Modifier = Modifier,
    borderColor: Color = BorderGrey,
    containerColor: Color = CardSlate,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun SectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accentColor: Color = AuraNeonLime,
    badgeText: String? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun DspSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accentColor.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = BorderGrey
            )
        )
    }
}

@Composable
fun EqualizerVisualizer(isActive: Boolean, volume: Float) {
    val barCount = 22
    val animProgresses = remember { List(barCount) { Animatable(0.08f) } }

    LaunchedEffect(isActive, volume) {
        if (isActive) {
            val tick = System.currentTimeMillis() * 0.015
            animProgresses.forEachIndexed { index, animatable ->
                val volFactor = 0.22f + 0.78f * volume.coerceIn(0f, 1f)
                val wave = (sin(index * 0.45 + tick) * 0.5 + 0.5).toFloat()
                val target = (wave * volFactor).coerceIn(0.12f, 1f)
                launch {
                    animatable.animateTo(
                        targetValue = target,
                        animationSpec = tween(110, easing = LinearEasing)
                    )
                }
            }
        } else {
            animProgresses.forEachIndexed { index, animatable ->
                val idleHeight = 0.08f + (sin(index * 0.5).toFloat() * 0.03f + 0.03f)
                launch {
                    animatable.animateTo(idleHeight, tween(280))
                }
            }
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
    ) {
        val width = size.width
        val height = size.height
        val barWidth = width / (barCount * 1.55f)
        val space = barWidth * 0.55f

        var xOffset = 0f
        animProgresses.forEach { anim ->
            val barHeight = (height * anim.value).coerceAtLeast(4.dp.toPx())
            val brush = Brush.verticalGradient(
                colors = if (isActive) {
                    listOf(CyberCyan, AuraNeonLime, AuraLime)
                } else {
                    listOf(BorderGrey, BorderGrey.copy(alpha = 0.4f))
                }
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(xOffset, height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            xOffset += barWidth + space
        }
    }
}

@Composable
fun UsageAnalyticsChart(stats: List<UsageStats>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(top = 8.dp)
        ) {
            val width = size.width
            val height = size.height
            val paddingLeft = 16f
            val paddingBottom = 16f
            val contentWidth = width - paddingLeft
            val contentHeight = height - paddingBottom

            drawLine(
                color = BorderGrey,
                start = Offset(paddingLeft, 0f),
                end = Offset(paddingLeft, contentHeight),
                strokeWidth = 2f
            )
            drawLine(
                color = BorderGrey,
                start = Offset(paddingLeft, contentHeight),
                end = Offset(width, contentHeight),
                strokeWidth = 2f
            )

            if (stats.isEmpty()) return@Canvas

            val recent = stats.takeLast(7)
            val maxDuration = recent.maxOfOrNull { it.durationSeconds }?.toFloat()?.coerceAtLeast(60f) ?: 1000f
            val numBars = recent.size
            val barWidth = (contentWidth / (numBars * 1.75f)).coerceAtMost(36.dp.toPx())
            val space = (contentWidth - (barWidth * numBars)) / (numBars + 1)

            var xOffset = paddingLeft + space

            recent.forEach { usage ->
                val ratio = (usage.durationSeconds.toFloat() / maxDuration).coerceIn(0.06f, 1f)
                val barHeight = contentHeight * ratio

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(CyberCyan, AuraNeonLime)
                    ),
                    topLeft = Offset(xOffset, contentHeight - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                xOffset += barWidth + space
            }
        }

        if (stats.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                stats.takeLast(7).forEach { usage ->
                    Text(
                        text = usage.dayOfWeek.take(3),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}

fun getPresetIcon(iconName: String): ImageVector {
    return when (iconName.lowercase()) {
        "robot" -> Icons.Rounded.SmartToy
        "helium" -> Icons.Rounded.Bolt
        "demon" -> Icons.Rounded.Whatshot
        "radio" -> Icons.Rounded.Radio
        "reverb" -> Icons.Rounded.SpatialAudioOff
        "anime" -> Icons.Rounded.Mood
        "plugin" -> Icons.Rounded.GraphicEq
        "custom" -> Icons.Rounded.AutoAwesome
        else -> Icons.Rounded.Tune
    }
}
