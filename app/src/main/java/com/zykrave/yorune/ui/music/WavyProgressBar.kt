package com.zykrave.yorune.ui.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val WAVE_SPEED_RAD_PER_SEC = 5.4f
private const val AMPLITUDE_TRANSITION_MS = 300
private const val REDUCED_MOTION_STATIC_AMPLITUDE = 0.55f
private const val ACCESSIBILITY_SEEK_STEP_MS = 10_000L

/**
 * Self-contained Now Playing wavy progress section with elapsed/total labels.
 *
 * Isolates high-frequency playback position reads and draw-phase wave animation
 * so the parent Now Playing screen never recomposes on progress ticks or animation frames.
 */
@Composable
fun WavyProgressSection(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    isVisible: Boolean,
    reducedMotion: Boolean,
    isLowPerformance: Boolean,
    onSeekCommit: (Long) -> Unit,
    modifier: Modifier = Modifier,
    trackColorOverride: Color? = null,
    labelColorOverride: Color? = null
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val triggerHaptic = rememberCreamInkHaptic()
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = trackColorOverride ?: colors.hairline
    val effectiveLowPerf = isLowPerformance || !extras.enableWaveEffects

    // Stop collecting 200ms playback ticks when Now Playing is hidden
    val activePositionFlow = remember(positionMsFlow, isVisible) {
        if (isVisible) positionMsFlow else MutableStateFlow(positionMsFlow.value)
    }
    val positionMsState = activePositionFlow.collectAsStateWithLifecycle()
    val isDraggingState = remember { mutableStateOf(false) }
    val dragFractionState = remember { mutableFloatStateOf(0f) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val safeDurationMs = durationMs.coerceAtLeast(0L)
    val latestDurationMs by rememberUpdatedState(safeDurationMs)
    val latestOnSeekCommit by rememberUpdatedState(onSeekCommit)

    val phaseState = remember { mutableFloatStateOf(0f) }
    val amplitudeAnimatable = remember {
        Animatable(
            when {
                effectiveLowPerf -> 0f
                reducedMotion -> REDUCED_MOTION_STATIC_AMPLITUDE
                isPlaying -> 1f
                else -> 0f
            }
        )
    }

    val allowWaveAnimation = isVisible && isLifecycleResumed && !reducedMotion && !effectiveLowPerf
    val amplitudeDurationMs = CreamInkMotion.scaledDurationMs(AMPLITUDE_TRANSITION_MS, extras.animationSpeed)

    // Ease wave amplitude up when playing and smoothly flatten to 0 when paused
    LaunchedEffect(isPlaying, isVisible, isLifecycleResumed, reducedMotion, effectiveLowPerf, amplitudeDurationMs) {
        when {
            effectiveLowPerf -> amplitudeAnimatable.snapTo(0f)
            reducedMotion -> amplitudeAnimatable.snapTo(REDUCED_MOTION_STATIC_AMPLITUDE)
            !isVisible || !isLifecycleResumed -> {
                amplitudeAnimatable.stop()
            }
            isPlaying -> {
                amplitudeAnimatable.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = amplitudeDurationMs,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            else -> {
                amplitudeAnimatable.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = amplitudeDurationMs,
                        easing = FastOutSlowInEasing
                    )
                )
            }
        }
    }

    // Advance wave phase continuously only while playing, visible, resumed, and animation allowed
    LaunchedEffect(isPlaying, allowWaveAnimation) {
        if (!isPlaying || !allowWaveAnimation) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val deltaSec = ((frameNanos - lastFrameNanos).coerceAtLeast(0L)) / 1_000_000_000f
                    val clampedDelta = deltaSec.coerceAtMost(0.05f)
                    phaseState.floatValue = (phaseState.floatValue + clampedDelta * WAVE_SPEED_RAD_PER_SEC) % TWO_PI
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val progressProvider: () -> Float = remember(positionMsState) {
        {
            if (isDraggingState.value) {
                dragFractionState.floatValue.coerceIn(0f, 1f)
            } else {
                val dur = latestDurationMs
                if (dur > 0L) (positionMsState.value.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            }
        }
    }

    val amplitudeProvider: () -> Float = remember(amplitudeAnimatable, reducedMotion, effectiveLowPerf) {
        {
            when {
                effectiveLowPerf -> 0f
                reducedMotion -> REDUCED_MOTION_STATIC_AMPLITUDE
                else -> amplitudeAnimatable.value
            }
        }
    }

    val density = LocalDensity.current
    var barWidthPx by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center
        ) {
            WavyProgressCanvas(
                progressProvider = progressProvider,
                phaseProvider = { if (reducedMotion || effectiveLowPerf) 0f else phaseState.floatValue },
                amplitudeProvider = amplitudeProvider,
                isDraggingProvider = { isDraggingState.value },
                isLowPerformance = effectiveLowPerf,
                waveStepDp = if (extras.maxArtworkPx >= 1024) 2.dp else 3.5.dp,
                accentColor = accent,
                trackColor = trackColor,
                positionMsState = positionMsState,
                durationMs = safeDurationMs,
                isDraggingState = isDraggingState,
                dragFractionState = dragFractionState,
                onBarWidthChanged = { barWidthPx = it },
                onSeekCommit = { targetMs ->
                    triggerHaptic()
                    latestOnSeekCommit(targetMs)
                }
            )

            // Floating dragged-time pill shown only while actively scrubbing
            DragTimeTooltip(
                isDraggingState = isDraggingState,
                dragFractionState = dragFractionState,
                durationMs = safeDurationMs,
                barWidthPx = barWidthPx,
                density = density,
                modifier = Modifier.align(Alignment.TopStart)
            )
        }

        ProgressTimeLabelsRow(
            positionMsState = positionMsState,
            isDraggingState = isDraggingState,
            dragFractionState = dragFractionState,
            durationMs = safeDurationMs,
            labelColorOverride = labelColorOverride
        )
    }
}

@Composable
private fun WavyProgressCanvas(
    progressProvider: () -> Float,
    phaseProvider: () -> Float,
    amplitudeProvider: () -> Float,
    isDraggingProvider: () -> Boolean,
    isLowPerformance: Boolean,
    waveStepDp: androidx.compose.ui.unit.Dp,
    accentColor: Color,
    trackColor: Color,
    positionMsState: State<Long>,
    durationMs: Long,
    isDraggingState: androidx.compose.runtime.MutableState<Boolean>,
    dragFractionState: androidx.compose.runtime.MutableFloatState,
    onBarWidthChanged: (Int) -> Unit,
    onSeekCommit: (Long) -> Unit
) {
    val latestDuration by rememberUpdatedState(durationMs)
    val latestOnSeekCommit by rememberUpdatedState(onSeekCommit)

    val a11yFractionState = remember(positionMsState, durationMs) {
        derivedStateOf {
            if (isDraggingState.value) {
                dragFractionState.floatValue.coerceIn(0f, 1f)
            } else if (durationMs > 0L) {
                (positionMsState.value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
    }
    val a11yElapsedSecState = remember(positionMsState, durationMs) {
        derivedStateOf {
            val ms = if (isDraggingState.value) {
                (dragFractionState.floatValue * durationMs).toLong()
            } else {
                positionMsState.value
            }
            (ms / 1000L).coerceAtLeast(0L)
        }
    }

    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { onBarWidthChanged(it.width) }
            .testTag("wavy_progress_bar")
            .semantics(mergeDescendants = true) {
                val fraction = a11yFractionState.value
                val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
                val elapsedLabel = formatDuration(a11yElapsedSecState.value * 1000L)
                val totalLabel = formatDuration(durationMs)
                contentDescription = "Playback progress, $elapsedLabel of $totalLabel"
                stateDescription = "$pct percent"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = fraction,
                    range = 0f..1f
                )
                setProgress { target ->
                    if (latestDuration <= 0L) return@setProgress false
                    val clamped = target.coerceIn(0f, 1f)
                    latestOnSeekCommit((clamped * latestDuration).toLong())
                    true
                }
                customActions = listOf(
                    CustomAccessibilityAction("Seek backward 10 seconds") {
                        if (latestDuration <= 0L) return@CustomAccessibilityAction false
                        val target = (positionMsState.value - ACCESSIBILITY_SEEK_STEP_MS)
                            .coerceIn(0L, latestDuration)
                        latestOnSeekCommit(target)
                        true
                    },
                    CustomAccessibilityAction("Seek forward 10 seconds") {
                        if (latestDuration <= 0L) return@CustomAccessibilityAction false
                        val target = (positionMsState.value + ACCESSIBILITY_SEEK_STEP_MS)
                            .coerceIn(0L, latestDuration)
                        latestOnSeekCommit(target)
                        true
                    }
                )
            }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val totalWidth = size.width.toFloat().coerceAtLeast(1f)
                    val horizontalInset = 6.dp.toPx()
                    val trackWidth = (totalWidth - horizontalInset * 2f).coerceAtLeast(1f)

                    fun xToFraction(x: Float): Float =
                        ((x - horizontalInset) / trackWidth).coerceIn(0f, 1f)

                    val startX = down.position.x
                    val startY = down.position.y
                    var dragging = false
                    var cancelled = false
                    var lastFraction = xToFraction(startX)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break

                        if (!change.pressed) {
                            if (dragging) {
                                change.consume()
                                isDraggingState.value = false
                                val dur = latestDuration
                                if (dur > 0L) {
                                    latestOnSeekCommit((lastFraction * dur).toLong())
                                }
                            } else if (!cancelled) {
                                // Immediate tap-to-seek
                                val dur = latestDuration
                                if (dur > 0L) {
                                    latestOnSeekCommit((xToFraction(change.position.x) * dur).toLong())
                                }
                            }
                            break
                        }

                        if (change.isConsumed) {
                            cancelled = true
                            if (dragging) isDraggingState.value = false
                            break
                        }

                        val dx = change.position.x - startX
                        val dy = change.position.y - startY

                        if (!dragging) {
                            if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                                if (abs(dx) >= abs(dy)) {
                                    dragging = true
                                    isDraggingState.value = true
                                    lastFraction = xToFraction(change.position.x)
                                    dragFractionState.floatValue = lastFraction
                                    change.consume()
                                } else {
                                    // Vertical drag belongs to parent scroll/sheet
                                    cancelled = true
                                    break
                                }
                            }
                        } else {
                            lastFraction = xToFraction(change.position.x)
                            dragFractionState.floatValue = lastFraction
                            change.consume()
                        }
                    }
                }
            }
            .drawWithCache {
                val wavePath = Path()
                val strokeWidthPx = 3.2.dp.toPx()
                val flatTrackWidthPx = 3.dp.toPx()
                val lowPerfBarHeightPx = 6.dp.toPx()
                val horizontalInsetPx = 6.dp.toPx()
                val wavelengthPx = 24.dp.toPx()
                val maxAmplitudePx = 3.6.dp.toPx()
                val thumbGapPx = 4.5.dp.toPx()
                val waveStroke = Stroke(
                    width = strokeWidthPx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val stepPx = waveStepDp.toPx().coerceAtLeast(2f)

                onDrawBehind {
                    val width = size.width
                    val centerY = size.height / 2f
                    val startX = horizontalInsetPx
                    val endX = (width - horizontalInsetPx).coerceAtLeast(startX + 1f)
                    val trackSpan = (endX - startX).coerceAtLeast(1f)

                    val progress = progressProvider().coerceIn(0f, 1f)
                    val thumbX = startX + trackSpan * progress
                    val dragging = isDraggingProvider()

                    val thumbWidth = (if (dragging) 6.dp else 4.8.dp).toPx()
                    val thumbHeight = (if (dragging) 20.dp else 15.dp).toPx()

                    if (isLowPerformance) {
                        // Plain rounded bar in Low performance mode
                        val top = centerY - lowPerfBarHeightPx / 2f
                        val radius = CornerRadius(lowPerfBarHeightPx / 2f, lowPerfBarHeightPx / 2f)
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(startX, top),
                            size = Size(trackSpan, lowPerfBarHeightPx),
                            cornerRadius = radius
                        )
                        val playedW = (thumbX - startX).coerceAtLeast(0f)
                        if (playedW > 0.5f) {
                            drawRoundRect(
                                color = accentColor,
                                topLeft = Offset(startX, top),
                                size = Size(playedW, lowPerfBarHeightPx),
                                cornerRadius = radius
                            )
                        }
                    } else {
                        // Remaining unplayed track: crisp flat line
                        val remainingStart = (thumbX + thumbGapPx).coerceAtMost(endX)
                        if (endX - remainingStart > 1f) {
                            drawLine(
                                color = trackColor,
                                start = Offset(remainingStart, centerY),
                                end = Offset(endX, centerY),
                                strokeWidth = flatTrackWidthPx,
                                cap = StrokeCap.Round
                            )
                        }

                        // Played segment: smooth animated sine wave (or flat line when amplitude == 0)
                        val playedEnd = (thumbX - thumbGapPx).coerceAtLeast(startX)
                        val playedSpan = playedEnd - startX
                        if (playedSpan > 1f) {
                            val ampFactor = amplitudeProvider().coerceIn(0f, 1f)
                            val ampPx = maxAmplitudePx * ampFactor
                            if (ampPx <= 0.15f) {
                                drawLine(
                                    color = accentColor,
                                    start = Offset(startX, centerY),
                                    end = Offset(playedEnd, centerY),
                                    strokeWidth = strokeWidthPx,
                                    cap = StrokeCap.Round
                                )
                            } else {
                                val phase = phaseProvider()
                                val angularFreq = TWO_PI / wavelengthPx
                                val taperPx = 10.dp.toPx()

                                wavePath.rewind()
                                var x = startX
                                var first = true
                                while (x <= playedEnd) {
                                    val distStart = x - startX
                                    val distEnd = playedEnd - x
                                    val edgeTaper = (minOf(distStart, distEnd) / taperPx).coerceIn(0f, 1f)
                                    val y = centerY + sin((x - startX) * angularFreq - phase) * ampPx * edgeTaper
                                    if (first) {
                                        wavePath.moveTo(x, y)
                                        first = false
                                    } else {
                                        wavePath.lineTo(x, y)
                                    }
                                    x += stepPx
                                }
                                // Ensure exact clean join at playedEnd
                                wavePath.lineTo(playedEnd, centerY)
                                drawPath(
                                    path = wavePath,
                                    color = accentColor,
                                    style = waveStroke
                                )
                            }
                        }
                    }

                    // Rounded vertical handle thumb at current position
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(thumbX - thumbWidth / 2f, centerY - thumbHeight / 2f),
                        size = Size(thumbWidth, thumbHeight),
                        cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
                    )
                }
            }
    )
}

@Composable
private fun DragTimeTooltip(
    isDraggingState: State<Boolean>,
    dragFractionState: State<Float>,
    durationMs: Long,
    barWidthPx: Int,
    density: androidx.compose.ui.unit.Density,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val dragging = isDraggingState.value
    val label by remember(durationMs) {
        derivedStateOf {
            formatDuration((dragFractionState.value.coerceIn(0f, 1f) * durationMs).toLong())
        }
    }
    var pillWidthPx by remember { mutableIntStateOf(0) }

    AnimatedVisibility(
        visible = dragging,
        enter = fadeIn(CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 130)),
        exit = fadeOut(CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 150)),
        modifier = modifier.offset {
            val insetPx = with(density) { 6.dp.roundToPx() }
            val usableWidth = (barWidthPx - insetPx * 2).coerceAtLeast(1)
            val centerX = insetPx + (usableWidth * dragFractionState.value.coerceIn(0f, 1f)).roundToInt()
            val maxOffset = (barWidthPx - pillWidthPx).coerceAtLeast(0)
            val x = (centerX - pillWidthPx / 2).coerceIn(0, maxOffset)
            val y = with(density) { (-24).dp.roundToPx() }
            IntOffset(x, y)
        }
    ) {
        Box(
            modifier = Modifier
                .onSizeChanged { pillWidthPx = it.width }
                .clip(RoundedCornerShape(extras.smallRadius))
                .background(colors.toastSurface)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onToastSurface
            )
        }
    }
}

@Composable
private fun ProgressTimeLabelsRow(
    positionMsState: State<Long>,
    isDraggingState: State<Boolean>,
    dragFractionState: State<Float>,
    durationMs: Long,
    labelColorOverride: Color? = null
) {
    val elapsedLabel by remember(positionMsState, durationMs) {
        derivedStateOf {
            val ms = if (isDraggingState.value) {
                (dragFractionState.value.coerceIn(0f, 1f) * durationMs).toLong()
            } else {
                positionMsState.value
            }
            formatDuration(ms)
        }
    }
    val totalLabel = remember(durationMs) { formatDuration(durationMs) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val baseLabelColor = labelColorOverride ?: MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            text = elapsedLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (isDraggingState.value) {
                MaterialTheme.colorScheme.primary
            } else {
                baseLabelColor
            },
            modifier = Modifier.testTag("now_playing_elapsed_time")
        )
        Text(
            text = totalLabel,
            style = MaterialTheme.typography.labelMedium,
            color = baseLabelColor,
            modifier = Modifier.testTag("now_playing_total_time")
        )
    }
}
