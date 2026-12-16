package com.zykrave.yorune.ui.music

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zykrave.yorune.playback.AudioSpectrumHolder
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.normalizeDynamicAccent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

enum class AmbientGlowShape {
    ROUNDED_RECT,
    CIRCLE
}

private const val WAVE_POINT_COUNT = 64
private const val TARGET_FRAME_NS = 33_333_333L // ~30 fps
private const val ATTACK_TAU_SEC = 0.060f
private const val DECAY_TAU_SEC = 0.350f
private const val TWO_PI = (2.0 * PI).toFloat()

/**
 * Draws a music-reactive ambient wave glow behind the artwork in SIDE_PEEK, VINYL_NIGHT,
 * and JAPANESE_POSTER layouts. Reads [AudioSpectrumHolder] and frame ticks strictly inside
 * the Canvas draw scope so parent layouts never recompose per frame.
 */
@Composable
fun AmbientWaveGlow(
    enabled: Boolean,
    isPlaying: Boolean,
    isVisible: Boolean,
    shape: AmbientGlowShape,
    cornerRadius: Dp,
    glowColor: Color,
    reducedMotion: Boolean,
    isLowPerformance: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled || !isVisible) return

    val extras = LocalYoruneExtras.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val adjustedColor = remember(glowColor, extras.isDark) {
        normalizeDynamicAccent(glowColor, extras.isDark)
    }

    val staticOnly = reducedMotion || isLowPerformance || !extras.enableComplexAnimations
    val frameTick = remember { mutableLongStateOf(0L) }

    val state = remember { AmbientWaveState() }

    LaunchedEffect(enabled, isPlaying, isVisible, isStarted, staticOnly) {
        if (!enabled || !isVisible || !isStarted || staticOnly) {
            state.clear()
            frameTick.longValue++
            return@LaunchedEffect
        }

        var lastNanos = 0L
        var lastDrawNanos = 0L
        while (true) {
            val frameNanos = withFrameNanos { it }
            if (lastNanos == 0L) {
                lastNanos = frameNanos
                lastDrawNanos = frameNanos
                continue
            }
            if (frameNanos - lastDrawNanos < TARGET_FRAME_NS) {
                continue
            }
            val dtSec = ((frameNanos - lastNanos).coerceIn(1_000_000L, 100_000_000L)) / 1_000_000_000f
            lastNanos = frameNanos
            lastDrawNanos = frameNanos

            val active = state.step(isPlaying = isPlaying, dtSec = dtSec)
            frameTick.longValue++
            if (!isPlaying && !active) {
                break
            }
        }
    }

    Canvas(modifier = modifier) {
        // Read frameTick inside draw scope so only this Canvas invalidates at ~30 fps.
        val tick = frameTick.longValue
        @Suppress("UNUSED_EXPRESSION")
        tick

        if (staticOnly) {
            drawStaticGlowRing(
                shape = shape,
                cornerRadiusPx = cornerRadius.toPx(),
                color = adjustedColor,
                isDark = extras.isDark
            )
            return@Canvas
        }

        if (!state.hasVisibleEnergy && !isPlaying) return@Canvas

        val shortSide = min(size.width, size.height)
        val maxSpikePx = shortSide * 0.18f
        val baseRingPx = if (isPlaying) 3.dp.toPx() else 0f
        val crPx = if (shape == AmbientGlowShape.CIRCLE) {
            shortSide / 2f
        } else {
            cornerRadius.toPx().coerceIn(0f, shortSide / 2f)
        }

        val fillAlphaMain = if (extras.isDark) 0.22f else 0.14f
        val strokeAlphaMain = if (extras.isDark) 0.56f else 0.42f

        // 2 fainter delayed echo ripples behind the primary wave
        drawSmoothWaveLayer(
            points = state.delayed2,
            scaleBoost = 1.045f,
            baseRingPx = baseRingPx * 1.4f,
            maxSpikePx = maxSpikePx * 1.08f,
            cornerRadiusPx = crPx,
            shape = shape,
            fillColor = adjustedColor.copy(alpha = fillAlphaMain * 0.35f),
            strokeColor = adjustedColor.copy(alpha = strokeAlphaMain * 0.28f),
            strokeWidthPx = 1.2.dp.toPx(),
            ptsX = state.ptsX,
            ptsY = state.ptsY,
            path = state.path
        )
        drawSmoothWaveLayer(
            points = state.delayed1,
            scaleBoost = 1.022f,
            baseRingPx = baseRingPx * 1.2f,
            maxSpikePx = maxSpikePx * 1.04f,
            cornerRadiusPx = crPx,
            shape = shape,
            fillColor = adjustedColor.copy(alpha = fillAlphaMain * 0.55f),
            strokeColor = adjustedColor.copy(alpha = strokeAlphaMain * 0.45f),
            strokeWidthPx = 1.4.dp.toPx(),
            ptsX = state.ptsX,
            ptsY = state.ptsY,
            path = state.path
        )
        drawSmoothWaveLayer(
            points = state.smoothed,
            scaleBoost = 1.0f,
            baseRingPx = baseRingPx,
            maxSpikePx = maxSpikePx,
            cornerRadiusPx = crPx,
            shape = shape,
            fillColor = adjustedColor.copy(alpha = fillAlphaMain),
            strokeColor = adjustedColor.copy(alpha = strokeAlphaMain),
            strokeWidthPx = 1.8.dp.toPx(),
            ptsX = state.ptsX,
            ptsY = state.ptsY,
            path = state.path
        )
    }
}

private class AmbientWaveState {
    val rawBands = FloatArray(AudioSpectrumHolder.BAND_COUNT)
    val targets = FloatArray(WAVE_POINT_COUNT)
    val smoothed = FloatArray(WAVE_POINT_COUNT)
    val delayed1 = FloatArray(WAVE_POINT_COUNT)
    val delayed2 = FloatArray(WAVE_POINT_COUNT)
    val ptsX = FloatArray(WAVE_POINT_COUNT)
    val ptsY = FloatArray(WAVE_POINT_COUNT)
    val path = Path()

    @Volatile
    var hasVisibleEnergy: Boolean = false

    fun clear() {
        targets.fill(0f)
        smoothed.fill(0f)
        delayed1.fill(0f)
        delayed2.fill(0f)
        hasVisibleEnergy = false
    }

    fun step(isPlaying: Boolean, dtSec: Float): Boolean {
        if (isPlaying) {
            val rms = AudioSpectrumHolder.readInto(rawBands)
            val half = WAVE_POINT_COUNT / 2
            val bandMax = (AudioSpectrumHolder.BAND_COUNT - 1).toFloat()

            // Symmetric mirror around bottom-center (idx 0 = bottom, idx half = top)
            for (i in 0..half) {
                val frac = i.toFloat() / half.toFloat()
                val bandPos = frac * bandMax
                val b0 = bandPos.toInt().coerceIn(0, AudioSpectrumHolder.BAND_COUNT - 1)
                val b1 = (b0 + 1).coerceIn(0, AudioSpectrumHolder.BAND_COUNT - 1)
                val t = bandPos - b0
                val amp = (rawBands[b0] * (1f - t) + rawBands[b1] * t) * 0.82f + rms * 0.18f
                targets[i] = amp.coerceIn(0f, 1f)
                if (i in 1 until half) {
                    targets[WAVE_POINT_COUNT - i] = targets[i]
                }
            }
        } else {
            targets.fill(0f)
        }

        val attackAlpha = 1f - kotlin.math.exp(-dtSec / ATTACK_TAU_SEC)
        val decayAlpha = 1f - kotlin.math.exp(-dtSec / DECAY_TAU_SEC)
        val echo1Alpha = 1f - kotlin.math.exp(-dtSec / 0.14f)
        val echo2Alpha = 1f - kotlin.math.exp(-dtSec / 0.24f)

        var maxEnergy = 0f
        for (i in 0 until WAVE_POINT_COUNT) {
            val prev = smoothed[i]
            val target = targets[i]
            val k = if (target > prev) attackAlpha else decayAlpha
            val next = prev + (target - prev) * k
            smoothed[i] = next
            delayed1[i] = delayed1[i] + (next - delayed1[i]) * echo1Alpha
            delayed2[i] = delayed2[i] + (delayed1[i] - delayed2[i]) * echo2Alpha
            if (next > maxEnergy) maxEnergy = next
            if (delayed2[i] > maxEnergy) maxEnergy = delayed2[i]
        }

        // Light neighbor smoothing without blunting spikes
        for (i in 0 until WAVE_POINT_COUNT) {
            val prevIdx = (i - 1 + WAVE_POINT_COUNT) % WAVE_POINT_COUNT
            val nextIdx = (i + 1) % WAVE_POINT_COUNT
            smoothed[i] = smoothed[i] * 0.76f + (smoothed[prevIdx] + smoothed[nextIdx]) * 0.12f
        }

        val active = maxEnergy > 0.002f
        hasVisibleEnergy = active
        return active
    }
}

private fun DrawScope.drawStaticGlowRing(
    shape: AmbientGlowShape,
    cornerRadiusPx: Float,
    color: Color,
    isDark: Boolean
) {
    val expand = 4.dp.toPx()
    val strokeAlpha = if (isDark) 0.28f else 0.22f
    if (shape == AmbientGlowShape.CIRCLE) {
        drawCircle(
            color = color.copy(alpha = strokeAlpha),
            radius = (min(size.width, size.height) / 2f) + expand,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = 2.dp.toPx())
        )
    } else {
        drawRoundRect(
            color = color.copy(alpha = strokeAlpha),
            topLeft = Offset(-expand, -expand),
            size = Size(size.width + expand * 2f, size.height + expand * 2f),
            cornerRadius = CornerRadius(cornerRadiusPx + expand, cornerRadiusPx + expand),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

private fun DrawScope.drawSmoothWaveLayer(
    points: FloatArray,
    scaleBoost: Float,
    baseRingPx: Float,
    maxSpikePx: Float,
    cornerRadiusPx: Float,
    shape: AmbientGlowShape,
    fillColor: Color,
    strokeColor: Color,
    strokeWidthPx: Float,
    ptsX: FloatArray,
    ptsY: FloatArray,
    path: Path
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val halfW = (size.width / 2f) * scaleBoost
    val halfH = (size.height / 2f) * scaleBoost

    for (i in 0 until WAVE_POINT_COUNT) {
        // Angle 0 at bottom center (PI/2), sweeping symmetrically
        val theta = (PI / 2.0).toFloat() + (i.toFloat() / WAVE_POINT_COUNT) * TWO_PI
        val dirX = cos(theta)
        val dirY = sin(theta)
        val disp = baseRingPx + points[i] * maxSpikePx

        if (shape == AmbientGlowShape.CIRCLE) {
            val r = min(halfW, halfH) + disp
            ptsX[i] = cx + dirX * r
            ptsY[i] = cy + dirY * r
        } else {
            val innerW = (halfW - cornerRadiusPx).coerceAtLeast(1f)
            val innerH = (halfH - cornerRadiusPx).coerceAtLeast(1f)
            val absX = abs(dirX)
            val absY = abs(dirY)
            // Intersect ray with rounded-rect outer boundary using exact normal push
            val tBox = min(
                if (absX > 1e-4f) halfW / absX else Float.MAX_VALUE,
                if (absY > 1e-4f) halfH / absY else Float.MAX_VALUE
            )
            var bx = dirX * tBox
            var by = dirY * tBox
            var nx = dirX
            var ny = dirY

            if (abs(bx) > innerW && abs(by) > innerH) {
                val cornerCx = if (bx >= 0f) innerW else -innerW
                val cornerCy = if (by >= 0f) innerH else -innerH
                val dx = bx - cornerCx
                val dy = by - cornerCy
                val len = hypot(dx, dy).coerceAtLeast(1e-4f)
                nx = dx / len
                ny = dy / len
                bx = cornerCx + nx * cornerRadiusPx
                by = cornerCy + ny * cornerRadiusPx
            } else if (abs(bx) >= abs(by) * (halfW / halfH.coerceAtLeast(1f))) {
                nx = if (bx >= 0f) 1f else -1f
                ny = 0f
            } else {
                nx = 0f
                ny = if (by >= 0f) 1f else -1f
            }

            ptsX[i] = cx + bx + nx * disp
            ptsY[i] = cy + by + ny * disp
        }
    }

    path.reset()
    val lastX = (ptsX[WAVE_POINT_COUNT - 1] + ptsX[0]) * 0.5f
    val lastY = (ptsY[WAVE_POINT_COUNT - 1] + ptsY[0]) * 0.5f
    path.moveTo(lastX, lastY)
    for (i in 0 until WAVE_POINT_COUNT) {
        val nextIdx = (i + 1) % WAVE_POINT_COUNT
        val midX = (ptsX[i] + ptsX[nextIdx]) * 0.5f
        val midY = (ptsY[i] + ptsY[nextIdx]) * 0.5f
        path.quadraticTo(ptsX[i], ptsY[i], midX, midY)
    }
    path.close()

    drawPath(path = path, color = fillColor)
    drawPath(path = path, color = strokeColor, style = Stroke(width = strokeWidthPx))
}
