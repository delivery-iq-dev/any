package com.vybe.audio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.VisualizerConfig
import com.vybe.audio.core.model.VisualizerStyle
import kotlin.math.*

@Composable
fun VybeVisualizerCanvas(
    spectrum: FloatArray,
    waveform: FloatArray,
    config: VisualizerConfig,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = Color(config.colorHex).copy(alpha = config.opacity.coerceIn(0.2f, 1f))
    val glow = accent.copy(alpha = (config.opacity * 0.25f).coerceIn(0.05f, 0.35f))
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, config.rotationSpeed, config.animationSpeed) {
        if (isPlaying && config.rotationSpeed > 0f) {
            while (true) {
                withFrameNanos {
                    phase = (phase + 0.015f * config.rotationSpeed * config.animationSpeed) % 360f
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val bars = config.barCount.coerceIn(12, 48)
        val sens = config.sensitivity.coerceIn(0.3f, 3.0f)

        fun levelAt(i: Int): Float {
            val idx = (i * spectrum.size / bars).coerceIn(0, (spectrum.size - 1).coerceAtLeast(0))
            return (spectrum.getOrElse(idx) { 0f } * sens * config.heightScale).coerceIn(0.04f, 1f)
        }

        when (config.style) {
            VisualizerStyle.SPECTRUM_BARS, VisualizerStyle.FREQUENCY_ANALYZER -> {
                val step = w / bars
                val barW = (step * config.barWidthRatio).coerceAtLeast(2f)
                for (i in 0 until bars) {
                    val lv = levelAt(i)
                    val bh = lv * h * 0.85f
                    val x = i * step + (step - barW) / 2f
                    if (config.glowEnabled) {
                        drawRoundRect(glow, Offset(x - 2f, h - bh - 4f), Size(barW + 4f, bh + 6f), CornerRadius(barW, barW))
                    }
                    drawRoundRect(accent, Offset(x, h - bh), Size(barW, bh), CornerRadius(barW / 2f, barW / 2f))
                    if (config.reflectionEnabled) {
                        drawRoundRect(accent.copy(alpha = 0.22f), Offset(x, h - bh * 0.15f), Size(barW, bh * 0.15f), CornerRadius(barW / 2f, barW / 2f))
                    }
                }
            }
            VisualizerStyle.MIRROR_SPECTRUM -> {
                val step = w / bars
                val barW = (step * config.barWidthRatio).coerceAtLeast(2f)
                for (i in 0 until bars) {
                    val bh = levelAt(i) * h * 0.45f
                    val x = i * step + (step - barW) / 2f
                    drawRoundRect(accent, Offset(x, cy - bh), Size(barW, bh * 2f), CornerRadius(barW / 2f, barW / 2f))
                }
            }
            VisualizerStyle.CIRCULAR_SPECTRUM, VisualizerStyle.RADIAL_WAVE -> {
                val radius = min(w, h) * 0.26f
                rotate(phase, pivot = Offset(cx, cy)) {
                    for (i in 0 until bars) {
                        val angle = (i.toFloat() / bars) * 2.0 * PI
                        val lv = levelAt(i) * min(w, h) * 0.22f
                        val start = Offset(cx + cos(angle).toFloat() * radius, cy + sin(angle).toFloat() * radius)
                        val end = Offset(cx + cos(angle).toFloat() * (radius + lv), cy + sin(angle).toFloat() * (radius + lv))
                        drawLine(accent, start, end, strokeWidth = 4f, cap = StrokeCap.Round)
                    }
                }
            }
            VisualizerStyle.AUDIO_RINGS, VisualizerStyle.FREQUENCY_TUNNEL, VisualizerStyle.ARTWORK_REACTIVE -> {
                val baseR = min(w, h) * 0.14f
                for (r in 0 until 6) {
                    val lv = levelAt(r * 4)
                    val radius = baseR + r * (min(w, h) * 0.065f) + lv * 22f
                    drawCircle(accent.copy(alpha = (0.7f - r * 0.09f).coerceAtLeast(0.12f)), radius, Offset(cx, cy), style = Stroke(width = 2.5f + lv * 4f))
                }
            }
            VisualizerStyle.PARTICLES -> {
                val count = (bars * (0.8f + config.particleDensity * 1.4f)).toInt()
                for (i in 0 until count) {
                    val angle = i * 2.39996 + phase * 0.03
                    val lv = levelAt(i % bars)
                    val dist = (0.12f + lv * 0.36f) * min(w, h)
                    val px = cx + cos(angle).toFloat() * dist
                    val py = cy + sin(angle).toFloat() * dist
                    drawCircle(accent, radius = 2.5f + lv * 6f, center = Offset(px, py))
                }
            }
            VisualizerStyle.WAVEFORM, VisualizerStyle.OSCILLOSCOPE, VisualizerStyle.FLUID_WAVE -> {
                val path = Path()
                val pts = waveform.size.coerceAtLeast(2)
                for (i in 0 until pts) {
                    val x = (i.toFloat() / (pts - 1)) * w
                    val y = cy + (waveform.getOrElse(i) { 0f } * sens * h * 0.42f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, accent, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
fun VisualizerStudioSheet(
    config: VisualizerConfig,
    spectrum: FloatArray,
    waveform: FloatArray,
    isPlaying: Boolean,
    onUpdate: (VisualizerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VybeThemeAccess.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.obsidian, contentColor = colors.textPrimary) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Visualizer Studio", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            VybeSurfaceCard(elevated = true) {
                VybeVisualizerCanvas(spectrum, waveform, config, isPlaying, Modifier.fillMaxWidth().height(150.dp))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VisualizerStyle.entries) { style ->
                    VybePillButton(style.displayName, config.style == style, { onUpdate(config.copy(style = style)) })
                }
            }
            VybePrecisionSlider("Sensitivity", config.sensitivity, 0.3f..3.0f, { onUpdate(config.copy(sensitivity = it)) }, "${"%.1f".format(config.sensitivity)}x")
            VybePrecisionSlider("Bar Count", config.barCount.toFloat(), 12f..48f, { onUpdate(config.copy(barCount = it.toInt())) }, "${config.barCount}")
            VybePrecisionSlider("Height Scale", config.heightScale, 0.3f..1.2f, { onUpdate(config.copy(heightScale = it)) }, "${(config.heightScale * 100).toInt()}%")
            VybePrecisionSlider("Rotation Speed", config.rotationSpeed, 0f..1.5f, { onUpdate(config.copy(rotationSpeed = it)) }, "${"%.2f".format(config.rotationSpeed)}")
            VybePrecisionSlider("Opacity", config.opacity, 0.2f..1.0f, { onUpdate(config.copy(opacity = it)) }, "${(config.opacity * 100).toInt()}%")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VybePillButton("Glow", config.glowEnabled, { onUpdate(config.copy(glowEnabled = !config.glowEnabled)) }, Modifier.weight(1f))
                VybePillButton("Reflection", config.reflectionEnabled, { onUpdate(config.copy(reflectionEnabled = !config.reflectionEnabled)) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
