package com.talia.voice.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Animated ring of mic while recording. */
@Composable
fun MicButton(recording: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "ringScale",
    )
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "ringAlpha",
    )
    val color = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    Box(contentAlignment = Alignment.Center) {
        if (recording) {
            Box(
                Modifier
                    .size(96.dp)
                    .scale(ringScale)
                    .alpha(ringAlpha)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Box(
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(if (enabled) color else color.copy(alpha = 0.45f))
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

/** Simple level-history waveform. */
@Composable
fun Waveform(levels: List<Float>, active: Boolean, modifier: Modifier = Modifier) {
    val barColor = MaterialTheme.colorScheme.secondary
    val idleColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Canvas(modifier) {
        val n = 40
        val gap = 3.dp.toPx()
        val barW = (size.width - gap * (n - 1)) / n
        val maxH = size.height
        for (i in 0 until n) {
            val v = if (active && levels.isNotEmpty()) {
                levels.getOrElse(levels.size - 1 - i.coerceAtMost(levels.size - 1)) { 0.02f }
            } else {
                0.02f + 0.015f * (1 + kotlin.math.sin(i * 0.7f))
            }
            val h = (0.06f + v).coerceIn(0.06f, 1f) * maxH
            val x = size.width - barW - i * (barW + gap) // grow from the right (RTL-friendly)
            drawRoundRect(
                color = if (active) barColor else idleColor,
                topLeft = Offset(x, (maxH - h) / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}
