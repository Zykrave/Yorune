package com.zykrave.yorune.ui.video

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

enum class VerticalIndicatorKind {
    VOLUME,
    BRIGHTNESS
}

data class VerticalLevelIndicatorState(
    val kind: VerticalIndicatorKind,
    val fraction: Float,
    val percent: Int,
    val isMuted: Boolean = false
)

/**
 * Single unified gesture arbiter for the video player surface:
 * - Completely disabled in Picture-in-Picture mode.
 * - When screenLocked is true, ignores all drags, double-taps, long-presses, and pinch zoom;
 *   only single tap is handled to reveal/hide the Unlock button.
 * - Excludes swipes starting within 32dp of any screen edge (preserves system back/nav gestures).
 * - Locks single-finger drags strictly to one axis after exceeding touch slop.
 * - Supports two-finger pinch-to-zoom, double-tap left/right, and hold-for-2x-speed long press.
 * - Adapts automatically to portrait and landscape using live PointerInputScope dimensions.
 */
fun Modifier.videoPlayerGestures(
    isInPipMode: Boolean,
    screenLocked: Boolean,
    pinchZoomEnabled: Boolean,
    longPressEnabled: Boolean,
    onSingleTap: () -> Unit,
    onDoubleTap: (isLeftHalf: Boolean) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onDragStart: (axis: LockedGestureAxis) -> Unit,
    onDragUpdate: (axis: LockedGestureAxis, cumulativeDx: Float, cumulativeDy: Float, widthPx: Float, heightPx: Float) -> Unit,
    onDragEnd: (axis: LockedGestureAxis) -> Unit,
    onPinchZoom: (zoomFactor: Float) -> Unit
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val edgeExclusionPx = with(LocalDensity.current) { VIDEO_EDGE_EXCLUSION_DP.dp.toPx() }

    val pipState by rememberUpdatedState(isInPipMode)
    val lockedState by rememberUpdatedState(screenLocked)
    val pinchState by rememberUpdatedState(pinchZoomEnabled)
    val longPressState by rememberUpdatedState(longPressEnabled)
    val singleTapCb by rememberUpdatedState(onSingleTap)
    val doubleTapCb by rememberUpdatedState(onDoubleTap)
    val longPressStartCb by rememberUpdatedState(onLongPressStart)
    val longPressEndCb by rememberUpdatedState(onLongPressEnd)
    val dragStartCb by rememberUpdatedState(onDragStart)
    val dragUpdateCb by rememberUpdatedState(onDragUpdate)
    val dragEndCb by rememberUpdatedState(onDragEnd)
    val pinchZoomCb by rememberUpdatedState(onPinchZoom)

    val tapTracker = remember {
        object {
            var lastTapTimeMs: Long = 0L
            var lastTapX: Float = 0f
            var lastTapY: Float = 0f
            var pendingSingleTapJob: Job? = null
        }
    }

    pointerInput(edgeExclusionPx) {
        val touchSlop = viewConfiguration.touchSlop
        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
        val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis
        val doubleTapSlop = touchSlop * 5f

        awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            if (pipState) {
                return@awaitEachGesture
            }

            val widthPx = size.width.toFloat().coerceAtLeast(1f)
            val heightPx = size.height.toFloat().coerceAtLeast(1f)
            val downPos = firstDown.position
            val downTimeMs = System.currentTimeMillis()
            val startsInEdge = isWithinEdgeExclusion(
                startX = downPos.x,
                startY = downPos.y,
                widthPx = widthPx,
                heightPx = heightPx,
                edgeExclusionPx = edgeExclusionPx
            )

            var lockedAxis: LockedGestureAxis? = null
            var isPinching = false
            var isLongPressing = false
            var movedPastSlop = false
            var prevPinchSpan = 0f

            while (true) {
                val event = if (!isLongPressing && !movedPastSlop && !isPinching && !lockedState && longPressState) {
                    val elapsed = System.currentTimeMillis() - downTimeMs
                    val remaining = (longPressTimeoutMs - elapsed).coerceAtLeast(1L)
                    withTimeoutOrNull(remaining) { awaitPointerEvent() }
                } else {
                    awaitPointerEvent()
                }

                if (event == null) {
                    // Long-press timeout elapsed while single finger stayed steady
                    if (!pipState && !lockedState && longPressState) {
                        tapTracker.pendingSingleTapJob?.cancel()
                        tapTracker.pendingSingleTapJob = null
                        tapTracker.lastTapTimeMs = 0L
                        isLongPressing = true
                        longPressStartCb()
                    }
                    continue
                }

                if (pipState) {
                    break
                }

                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    break
                }

                if (pressed.size >= 2) {
                    tapTracker.pendingSingleTapJob?.cancel()
                    tapTracker.pendingSingleTapJob = null
                    tapTracker.lastTapTimeMs = 0L

                    if (!lockedState && pinchState) {
                        if (isLongPressing) {
                            isLongPressing = false
                            longPressEndCb()
                        }
                        if (lockedAxis != null) {
                            dragEndCb(lockedAxis!!)
                            lockedAxis = null
                        }
                        val p0 = pressed[0].position
                        val p1 = pressed[1].position
                        val span = hypot(p1.x - p0.x, p1.y - p0.y)
                        if (!isPinching) {
                            isPinching = true
                            movedPastSlop = true
                            prevPinchSpan = span
                        } else if (prevPinchSpan > 1f && span > 1f) {
                            val zoom = span / prevPinchSpan
                            if (kotlin.math.abs(zoom - 1f) > 0.004f) {
                                pinchZoomCb(zoom)
                                prevPinchSpan = span
                            }
                        }
                        pressed.forEach { it.consume() }
                    } else {
                        movedPastSlop = true
                    }
                    continue
                }

                // Single pointer active
                val change = pressed[0]
                if (isPinching) {
                    change.consume()
                    continue
                }
                if (isLongPressing) {
                    change.consume()
                    continue
                }

                val totalDx = change.position.x - downPos.x
                val totalDy = change.position.y - downPos.y

                if (!movedPastSlop && hypot(totalDx, totalDy) > touchSlop) {
                    movedPastSlop = true
                    tapTracker.pendingSingleTapJob?.cancel()
                    tapTracker.pendingSingleTapJob = null
                    tapTracker.lastTapTimeMs = 0L
                }

                if (lockedState) {
                    continue
                }

                if (lockedAxis == null) {
                    if (!startsInEdge) {
                        val candidateAxis = lockGestureAxis(
                            cumulativeDx = totalDx,
                            cumulativeDy = totalDy,
                            startX = downPos.x,
                            widthPx = widthPx,
                            touchSlopPx = touchSlop
                        )
                        if (candidateAxis != null) {
                            lockedAxis = candidateAxis
                            dragStartCb(candidateAxis)
                            dragUpdateCb(candidateAxis, totalDx, totalDy, widthPx, heightPx)
                            change.consume()
                        }
                    }
                } else {
                    dragUpdateCb(lockedAxis!!, totalDx, totalDy, widthPx, heightPx)
                    change.consume()
                }
            }

            if (isLongPressing) {
                longPressEndCb()
            }
            if (lockedAxis != null) {
                dragEndCb(lockedAxis!!)
            }

            if (!pipState && !movedPastSlop && !isPinching && !isLongPressing) {
                val now = System.currentTimeMillis()
                if (lockedState) {
                    // Screen lock active: only single tap toggles the unlock button
                    singleTapCb()
                } else {
                    val isSecondTap = tapTracker.lastTapTimeMs > 0L &&
                        (now - tapTracker.lastTapTimeMs) <= doubleTapTimeoutMs &&
                        hypot(downPos.x - tapTracker.lastTapX, downPos.y - tapTracker.lastTapY) <= doubleTapSlop &&
                        ((downPos.x < widthPx / 2f) == (tapTracker.lastTapX < widthPx / 2f))

                    if (isSecondTap) {
                        tapTracker.pendingSingleTapJob?.cancel()
                        tapTracker.pendingSingleTapJob = null
                        tapTracker.lastTapTimeMs = 0L
                        doubleTapCb(downPos.x < widthPx / 2f)
                    } else {
                        tapTracker.lastTapTimeMs = now
                        tapTracker.lastTapX = downPos.x
                        tapTracker.lastTapY = downPos.y
                        tapTracker.pendingSingleTapJob?.cancel()
                        tapTracker.pendingSingleTapJob = scope.launch {
                            delay(doubleTapTimeoutMs)
                            tapTracker.lastTapTimeMs = 0L
                            if (!pipState) {
                                singleTapCb()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Vertical level indicator pill for Volume (right side) and Brightness (left side).
 * Uses Cream Ink solid translucent overlay tokens and graphicsLayer alpha fade (no blur).
 */
@Composable
fun VerticalGestureLevelIndicator(
    state: VerticalLevelIndicatorState?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor = colors.onOverlay.copy(alpha = 0.28f)

    val alpha by animateFloatAsState(
        targetValue = if (visible && state != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 120 else 220),
        label = "vertical_gesture_indicator_alpha"
    )

    if (state == null && alpha <= 0.01f) return
    val display = state ?: return

    val icon = when (display.kind) {
        VerticalIndicatorKind.VOLUME -> when {
            display.isMuted || display.percent <= 0 -> YoruneIcons.VolumeOff
            display.percent < 50 -> YoruneIcons.VolumeDown
            else -> YoruneIcons.VolumeUp
        }
        VerticalIndicatorKind.BRIGHTNESS -> when {
            display.percent < 35 -> YoruneIcons.BrightnessLow
            display.percent < 70 -> YoruneIcons.BrightnessMedium
            else -> YoruneIcons.BrightnessHigh
        }
    }

    val tag = if (display.kind == VerticalIndicatorKind.VOLUME) {
        "video_volume_indicator"
    } else {
        "video_brightness_indicator"
    }

    Box(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(extras.modalRadius))
            .background(colors.overlay)
            .padding(horizontal = 12.dp, vertical = 16.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (display.kind == VerticalIndicatorKind.VOLUME) {
                    if (display.isMuted) "Volume muted" else "Volume ${display.percent} percent"
                } else {
                    "Brightness ${display.percent} percent"
                },
                tint = if (display.isMuted) colors.onOverlay.copy(alpha = 0.65f) else colors.onOverlay,
                modifier = Modifier.size(20.dp)
            )

            Canvas(
                modifier = Modifier
                    .width(8.dp)
                    .height(124.dp)
            ) {
                val radius = CornerRadius(size.width / 2f, size.width / 2f)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = radius
                )
                val fillFraction = if (display.isMuted) 0f else display.fraction.coerceIn(0f, 1f)
                val fillHeight = (size.height * fillFraction).coerceIn(0f, size.height)
                if (fillHeight > 0.5f) {
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, size.height - fillHeight),
                        size = Size(size.width, fillHeight),
                        cornerRadius = radius
                    )
                }
            }

            Text(
                text = "${display.percent}%",
                color = colors.onOverlay,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
