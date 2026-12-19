package com.zykrave.yorune.ui.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun NowPlayingArcSeekBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isVisible: Boolean,
    reducedMotion: Boolean,
    pillWidth: Dp,
    pillHeight: Dp,
    onSeekCommit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val density = LocalDensity.current
    val view = LocalView.current

    val activePositionFlow = remember(positionMsFlow, isVisible) {
        if (isVisible) positionMsFlow else MutableStateFlow(positionMsFlow.value)
    }
    val positionMs by activePositionFlow.collectAsStateWithLifecycle()
    val safeDurationMs = durationMs.coerceAtLeast(0L)
    val latestDurationMs by rememberUpdatedState(safeDurationMs)
    val latestOnSeekCommit by rememberUpdatedState(onSeekCommit)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val playbackFraction = if (safeDurationMs > 0L) {
        (positionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animatedFraction by animateFloatAsState(
        targetValue = if (isDragging) dragFraction else playbackFraction,
        animationSpec = if (isDragging || reducedMotion) {
            snap()
        } else {
            tween(durationMillis = 190, easing = LinearEasing)
        },
        label = "arc_seek_fraction"
    )
    val knobScale by animateFloatAsState(
        targetValue = if (isDragging) 1.2f else 1f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 140),
        label = "arc_knob_scale"
    )

    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val playedColor = MaterialTheme.colorScheme.onSurface
    val knobFillColor = MaterialTheme.colorScheme.surface
    val knobBorderColor = MaterialTheme.colorScheme.onSurface
    val timeTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    val pillRadius = pillWidth / 2f
    val arcGap = 14.dp
    val arcRadius = pillRadius + arcGap
    val totalHeight = pillHeight + arcGap + 30.dp

    val displayTimeMs = if (isDragging) {
        (dragFraction * safeDurationMs).roundToLongSafe()
    } else {
        positionMs.coerceAtLeast(0L)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .testTag("now_playing_arc_seek_bar")
    ) {
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val centerX = boxWidthPx / 2f
        val circleCenterY = with(density) { (pillHeight - pillRadius).toPx() }
        val arcRadiusPx = with(density) { arcRadius.toPx() }
        val touchHalfBandPx = with(density) { 20.dp.toPx() }
        val topTolerancePx = with(density) { 16.dp.toPx() }
        val strokePx = with(density) { 3.dp.toPx() }
        val knobRadiusPx = with(density) { 7.dp.toPx() }
        val knobBorderPx = with(density) { 2.dp.toPx() }

        val showTotalDuration = (maxWidth - (arcRadius * 2)) >= 96.dp && safeDurationMs > 0L

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .pointerInput(safeDurationMs, centerX, circleCenterY, arcRadiusPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (latestDurationMs <= 0L) return@awaitEachGesture

                        val downPos = down.position
                        val dist = hypot(downPos.x - centerX, downPos.y - circleCenterY)
                        val onArc = abs(dist - arcRadiusPx) <= touchHalfBandPx &&
                            downPos.y >= circleCenterY - topTolerancePx
                        if (!onArc) return@awaitEachGesture

                        down.consume()
                        isDragging = true
                        dragFraction = touchPointToArcFraction(downPos.x, downPos.y, centerX, circleCenterY)
                        performCreamInkLightHaptic(view, extras.hapticFeedback)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            dragFraction = touchPointToArcFraction(
                                change.position.x,
                                change.position.y,
                                centerX,
                                circleCenterY
                            )
                        }

                        val commitMs = (dragFraction * latestDurationMs).roundToLongSafe()
                        isDragging = false
                        latestOnSeekCommit(commitMs)
                    }
                }
        ) {
            val topLeft = Offset(centerX - arcRadiusPx, circleCenterY - arcRadiusPx)
            val arcSize = Size(arcRadiusPx * 2f, arcRadiusPx * 2f)

            // Full track arc (180° left -> 90° bottom -> 0° right)
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = -180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Played arc
            if (animatedFraction > 0f) {
                drawArc(
                    color = playedColor,
                    startAngle = 180f,
                    sweepAngle = -180f * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Knob
            val angleRad = PI * (1.0 - animatedFraction.toDouble())
            val knobCenter = Offset(
                x = centerX + (arcRadiusPx * cos(angleRad)).toFloat(),
                y = circleCenterY + (arcRadiusPx * sin(angleRad)).toFloat()
            )
            val scaledRadius = knobRadiusPx * knobScale
            drawCircle(
                color = knobFillColor,
                radius = scaledRadius,
                center = knobCenter
            )
            drawCircle(
                color = knobBorderColor,
                radius = scaledRadius,
                center = knobCenter,
                style = Stroke(width = knobBorderPx)
            )
        }

        // Current / preview time centered under the bottom of the arc
        Text(
            text = formatDuration(displayTimeMs),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (isDragging) playedColor else timeTextColor,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset {
                    IntOffset(
                        x = 0,
                        y = (circleCenterY + arcRadiusPx + with(density) { 8.dp.toPx() }).roundToInt()
                    )
                }
                .testTag("now_playing_arc_time")
        )

        if (showTotalDuration) {
            Text(
                text = formatDuration(safeDurationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = timeTextColor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = (centerX + arcRadiusPx + with(density) { 8.dp.toPx() }).roundToInt(),
                            y = (circleCenterY - with(density) { 8.dp.toPx() }).roundToInt()
                        )
                    }
            )
        }
    }
}

private fun touchPointToArcFraction(x: Float, y: Float, centerX: Float, centerY: Float): Float {
    val dx = x - centerX
    val dy = y - centerY
    if (dy < 0f) {
        return if (dx < 0f) 0f else 1f
    }
    val angle = atan2(dy.toDouble(), dx.toDouble())
    return (1.0 - angle / PI).toFloat().coerceIn(0f, 1f)
}

private fun Float.roundToLongSafe(): Long = toDouble().roundToInt().toLong().coerceAtLeast(0L)
