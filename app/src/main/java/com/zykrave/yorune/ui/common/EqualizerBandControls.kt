package com.zykrave.yorune.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.playback.EqualizerState
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.yoruneSliderColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared Cream Ink 10-band Equalizer UI:
 * - Live smooth Catmull-Rom frequency response curve card
 * - Horizontal row of vertical center-zero faders with tap + drag support
 *
 * Used identically in both Settings (EqualizerAudioSubScreen) and the Now Playing EQ sheet.
 */
@Composable
fun EqualizerResponseCurveAndFaders(
    eqState: EqualizerState,
    onBandLevelChange: (index: Int, levelDb: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val accent = MaterialTheme.colorScheme.primary
    val interactive = eqState.isSupported && eqState.enabled
    val minDb = eqState.minDb
    val maxDb = eqState.maxDb.takeIf { it > minDb } ?: (minDb + 1f)
    val rangeDb = maxDb - minDb
    val bands = eqState.bandFrequenciesHz
    val levels = List(bands.size) { idx ->
        eqState.bandLevelsDb.getOrElse(idx) { 0f }.coerceIn(minDb, maxDb)
    }

    val curveAlpha by animateFloatAsState(
        targetValue = if (interactive) 1f else 0.38f,
        animationSpec = tween(durationMillis = if (extras.reducedMotion) 0 else 220),
        label = "eq_curve_alpha"
    )
    val containerShape = RoundedCornerShape(extras.smallRadius)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Frequency Response Curve Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .clip(containerShape)
                .background(colors.surface)
                .border(1.dp, colors.outlineSubtle, containerShape)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            // Subtle dB reference labels along the left edge
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatAxisDb(maxDb),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText.copy(alpha = 0.72f)
                )
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText.copy(alpha = 0.72f)
                )
                Text(
                    text = formatAxisDb(minDb),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText.copy(alpha = 0.72f)
                )
            }

            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 26.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .graphicsLayer { alpha = curveAlpha }
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        val gridColor = colors.outlineSubtle.copy(alpha = 0.65f)
                        val centerGridColor = colors.outlineSubtle
                        val dotCoreColor = colors.cardSurface
                        val linePath = Path()
                        val fillPath = Path()
                        val strokeStyle = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                        val gridStrokePx = 1.dp.toPx()
                        val centerGridStrokePx = 1.25.dp.toPx()
                        val outerDotR = 3.75.dp.toPx()
                        val innerDotR = 1.75.dp.toPx()
                        val fillBrush = Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.24f),
                                accent.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = h
                        )
                        val xs = FloatArray(levels.size)
                        val ys = FloatArray(levels.size)

                        onDrawBehind {
                            if (w <= 0f || h <= 0f) return@onDrawBehind
                            val zeroFraction = ((0f - minDb) / rangeDb).coerceIn(0f, 1f)
                            val zeroY = h * (1f - zeroFraction)

                            drawLine(gridColor, Offset(0f, 0f), Offset(w, 0f), gridStrokePx)
                            drawLine(centerGridColor, Offset(0f, zeroY), Offset(w, zeroY), centerGridStrokePx)
                            drawLine(gridColor, Offset(0f, h), Offset(w, h), gridStrokePx)

                            val count = levels.size
                            if (count == 0) return@onDrawBehind

                            for (idx in 0 until count) {
                                xs[idx] = if (count == 1) w / 2f else (idx.toFloat() / (count - 1)) * w
                                val frac = ((levels[idx] - minDb) / rangeDb).coerceIn(0f, 1f)
                                ys[idx] = h * (1f - frac)
                            }

                            linePath.rewind()
                            linePath.moveTo(xs[0], ys[0])
                            for (i in 0 until count - 1) {
                                val i0 = (i - 1).coerceAtLeast(0)
                                val i3 = (i + 2).coerceAtMost(count - 1)
                                val cp1x = xs[i] + (xs[i + 1] - xs[i0]) / 6f
                                val cp1y = (ys[i] + (ys[i + 1] - ys[i0]) / 6f).coerceIn(0f, h)
                                val cp2x = xs[i + 1] - (xs[i3] - xs[i]) / 6f
                                val cp2y = (ys[i + 1] - (ys[i3] - ys[i]) / 6f).coerceIn(0f, h)
                                linePath.cubicTo(cp1x, cp1y, cp2x, cp2y, xs[i + 1], ys[i + 1])
                            }

                            fillPath.rewind()
                            fillPath.addPath(linePath)
                            fillPath.lineTo(xs[count - 1], h)
                            fillPath.lineTo(xs[0], h)
                            fillPath.close()

                            drawPath(path = fillPath, brush = fillBrush)
                            drawPath(path = linePath, color = accent, style = strokeStyle)

                            for (idx in 0 until count) {
                                val pt = Offset(xs[idx], ys[idx])
                                drawCircle(color = accent, radius = outerDotR, center = pt)
                                drawCircle(color = dotCoreColor, radius = innerDotR, center = pt)
                            }
                        }
                    }
            )
        }

        // 2. Vertical 10-Band Faders
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (interactive) 1f else 0.45f },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            bands.forEachIndexed { idx, freqHz ->
                val level = levels[idx]
                VerticalEqFader(
                    freqLabel = formatCompactFreq(freqHz),
                    levelDb = level,
                    minDb = minDb,
                    maxDb = maxDb,
                    enabled = interactive,
                    accent = accent,
                    trackColor = colors.outlineSubtle,
                    thumbCoreColor = colors.cardSurface,
                    valueColor = if (abs(level) >= 0.05f && interactive) accent else colors.mutedText,
                    labelColor = colors.onSurface,
                    onLevelChange = { newVal -> onBandLevelChange(idx, newVal) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VerticalEqFader(
    freqLabel: String,
    levelDb: Float,
    minDb: Float,
    maxDb: Float,
    enabled: Boolean,
    accent: Color,
    trackColor: Color,
    thumbCoreColor: Color,
    valueColor: Color,
    labelColor: Color,
    onLevelChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnChange by rememberUpdatedState(onLevelChange)
    val latestEnabled by rememberUpdatedState(enabled)
    val rangeDb = (maxDb - minDb).coerceAtLeast(1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = formatCompactDb(levelDb),
            style = MaterialTheme.typography.labelSmall,
            color = valueColor,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .pointerInput(minDb, maxDb) {
                    detectTapGestures { offset ->
                        if (!latestEnabled) return@detectTapGestures
                        val padY = 10.dp.toPx()
                        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val frac = (1f - ((offset.y - padY) / usableH)).coerceIn(0f, 1f)
                        val newDb = (minDb + frac * rangeDb).coerceIn(minDb, maxDb)
                        latestOnChange(newDb)
                    }
                }
                .pointerInput(minDb, maxDb) {
                    detectVerticalDragGestures { change, _ ->
                        if (!latestEnabled) return@detectVerticalDragGestures
                        change.consume()
                        val padY = 10.dp.toPx()
                        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val frac = (1f - ((change.position.y - padY) / usableH)).coerceIn(0f, 1f)
                        val newDb = (minDb + frac * rangeDb).coerceIn(minDb, maxDb)
                        latestOnChange(newDb)
                    }
                }
        ) {
            val padY = 10.dp.toPx()
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
            val centerX = size.width / 2f
            val trackW = 4.dp.toPx()
            val corner = CornerRadius(trackW / 2f, trackW / 2f)

            // Full track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(centerX - trackW / 2f, padY),
                size = Size(trackW, usableH),
                cornerRadius = corner
            )

            // Center 0 dB tick mark
            val zeroFrac = ((0f - minDb) / rangeDb).coerceIn(0f, 1f)
            val zeroY = padY + usableH * (1f - zeroFrac)
            drawLine(
                color = trackColor.copy(alpha = 0.9f),
                start = Offset(centerX - 6.dp.toPx(), zeroY),
                end = Offset(centerX + 6.dp.toPx(), zeroY),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Active fill from 0 dB centerline to thumb
            val valueFrac = ((levelDb - minDb) / rangeDb).coerceIn(0f, 1f)
            val thumbY = padY + usableH * (1f - valueFrac)
            val fillTop = minOf(zeroY, thumbY)
            val fillHeight = abs(thumbY - zeroY)
            if (fillHeight > 0.5f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(centerX - trackW / 2f, fillTop),
                    size = Size(trackW, fillHeight),
                    cornerRadius = corner
                )
            }

            // Thumb
            drawCircle(
                color = accent,
                radius = 7.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
            drawCircle(
                color = thumbCoreColor,
                radius = 2.5.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Shared side-by-side compact Bass Boost & Treble Boost cards styled with Cream Ink tokens.
 */
@Composable
fun EqualizerToneCards(
    eqState: EqualizerState,
    onBassBoostChange: (Int) -> Unit,
    onTrebleBoostChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!eqState.bassSupported && !eqState.trebleSupported) return

    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val cardShape = RoundedCornerShape(extras.smallRadius)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (eqState.bassSupported) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(cardShape)
                    .background(colors.surface)
                    .border(1.dp, colors.outlineSubtle, cardShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bass",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "${eqState.bassBoostStrength / 10}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (eqState.enabled && eqState.bassBoostStrength > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            colors.mutedText
                        },
                        maxLines = 1
                    )
                }
                Slider(
                    value = eqState.bassBoostStrength.toFloat(),
                    enabled = eqState.enabled,
                    onValueChange = { onBassBoostChange(it.roundToInt()) },
                    valueRange = 0f..1000f,
                    colors = yoruneSliderColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (eqState.trebleSupported) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(cardShape)
                    .background(colors.surface)
                    .border(1.dp, colors.outlineSubtle, cardShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Treble",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "%+.1f".format(eqState.trebleBoostDb),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (eqState.enabled && abs(eqState.trebleBoostDb) >= 0.05f) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            colors.mutedText
                        },
                        maxLines = 1
                    )
                }
                Slider(
                    value = eqState.trebleBoostDb,
                    enabled = eqState.enabled,
                    onValueChange = onTrebleBoostChange,
                    valueRange = -6f..6f,
                    colors = yoruneSliderColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun formatCompactFreq(hz: Int): String =
    if (hz >= 1000) "${hz / 1000}k" else "$hz"

private fun formatCompactDb(db: Float): String {
    val rounded = db.roundToInt()
    return when {
        rounded > 0 -> "+$rounded"
        rounded < 0 -> "$rounded"
        else -> "0"
    }
}

private fun formatAxisDb(db: Float): String {
    val rounded = db.roundToInt()
    return if (rounded > 0) "+$rounded" else "$rounded"
}
