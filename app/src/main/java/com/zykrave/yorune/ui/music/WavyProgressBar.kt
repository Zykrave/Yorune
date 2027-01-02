package com.zykrave.yorune.ui.music

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.graphics.toArgb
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
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val WAVE_SPEED_RAD_PER_SEC = 5.4f
private const val PHASE_SPEED_RAMP_MS = 280
private const val PAUSED_IDLE_AMPLITUDE = 0.15f
private const val AMPLITUDE_SPRING_DAMPING = 0.78f
private const val AMPLITUDE_SPRING_STIFFNESS = 220f
private const val PROGRESS_BLEND_RATE = 10f
private const val PAUSED_SETTLE_RATE = 14f
private const val LARGE_JUMP_SNAP_MS = 1200f
private const val SEEK_HOLD_MS = 260L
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
    labelColorOverride: Color? = null,
    progressBarStyle: com.zykrave.yorune.data.local.ProgressBarStyle = com.zykrave.yorune.data.local.ProgressBarStyle.WAVY,
    trackSeedKey: String = ""
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val triggerHaptic = rememberCreamInkHaptic()
    val accent = MaterialTheme.colorScheme.primary
    val isDarkTheme = extras.isDark
    val secondaryWaveColor = remember(accent, isDarkTheme) {
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(accent.toArgb(), hsl)
        // Rotate hue for a crisp complementary secondary wave that stays legible across Light/Dark/AMOLED
        hsl[0] = (hsl[0] + 150f) % 360f
        hsl[1] = hsl[1].coerceIn(0.42f, 0.78f)
        hsl[2] = if (isDarkTheme) hsl[2].coerceIn(0.62f, 0.76f) else hsl[2].coerceIn(0.38f, 0.52f)
        Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
    }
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

    val allowEnhancedWave = !reducedMotion && !effectiveLowPerf
    val allowWaveAnimation = allowEnhancedWave && isVisible && isLifecycleResumed
    val speed = CreamInkMotion.clampedSpeed(extras.animationSpeed)

    val phaseState = remember { mutableFloatStateOf(0f) }
    val phaseSpeedAnimatable = remember {
        Animatable(if (allowEnhancedWave && isPlaying) 1f else 0f)
    }
    val amplitudeAnimatable = remember {
        Animatable(
            when {
                effectiveLowPerf -> 0f
                reducedMotion -> REDUCED_MOTION_STATIC_AMPLITUDE
                isPlaying -> 1f
                else -> PAUSED_IDLE_AMPLITUDE
            }
        )
    }
    val displayedPositionMsState = remember { mutableFloatStateOf(positionMsState.value.toFloat()) }
    var seekHoldUntilUptimeMs by remember { mutableStateOf(0L) }

    // Soft spring wave amplitude: full height when playing, calm gentle ripple when paused
    LaunchedEffect(isPlaying, allowWaveAnimation, reducedMotion, effectiveLowPerf, speed) {
        when {
            effectiveLowPerf -> amplitudeAnimatable.snapTo(0f)
            reducedMotion -> amplitudeAnimatable.snapTo(REDUCED_MOTION_STATIC_AMPLITUDE)
            !allowWaveAnimation -> amplitudeAnimatable.stop()
            else -> {
                amplitudeAnimatable.animateTo(
                    targetValue = if (isPlaying) 1f else PAUSED_IDLE_AMPLITUDE,
                    animationSpec = spring(
                        dampingRatio = AMPLITUDE_SPRING_DAMPING,
                        stiffness = AMPLITUDE_SPRING_STIFFNESS * speed * speed
                    )
                )
            }
        }
    }

    // Smooth phase velocity ramp when toggling play/pause so wave motion eases instead of snapping
    LaunchedEffect(isPlaying, allowWaveAnimation, allowEnhancedWave, speed) {
        when {
            !allowEnhancedWave -> phaseSpeedAnimatable.snapTo(0f)
            !allowWaveAnimation -> phaseSpeedAnimatable.stop()
            else -> {
                phaseSpeedAnimatable.animateTo(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(
                        durationMillis = CreamInkMotion.scaledDurationMs(PHASE_SPEED_RAMP_MS, speed),
                        easing = FastOutSlowInEasing
                    )
                )
            }
        }
    }

    // Re-sync displayed progress immediately when becoming visible/resumed or falling back
    LaunchedEffect(allowWaveAnimation, allowEnhancedWave) {
        if (!allowEnhancedWave || allowWaveAnimation) {
            displayedPositionMsState.floatValue = positionMsState.value.toFloat()
        }
    }

    // Frame-clock progress extrapolation + continuous phase advance (paused when hidden/backgrounded/settled)
    LaunchedEffect(allowWaveAnimation, isPlaying) {
        if (!allowWaveAnimation) return@LaunchedEffect
        if (isPlaying) {
            var lastFrameNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastFrameNanos != 0L) {
                        val deltaSec = ((frameNanos - lastFrameNanos).coerceAtLeast(0L) / 1_000_000_000f)
                            .coerceAtMost(0.05f)
                        val pSpeed = phaseSpeedAnimatable.value
                        if (pSpeed > 0.002f) {
                            phaseState.floatValue = (phaseState.floatValue + deltaSec * WAVE_SPEED_RAD_PER_SEC * pSpeed) % TWO_PI
                        }
                        val dur = latestDurationMs.toFloat()
                        val rawMs = positionMsState.value.toFloat()
                        if (isDraggingState.value) {
                            displayedPositionMsState.floatValue = dragFractionState.floatValue.coerceIn(0f, 1f) * dur
                        } else if (dur > 0f) {
                            val extrapolated = (displayedPositionMsState.floatValue + deltaSec * 1000f).coerceIn(0f, dur)
                            if (SystemClock.uptimeMillis() < seekHoldUntilUptimeMs) {
                                displayedPositionMsState.floatValue = extrapolated
                            } else {
                                val diff = rawMs - extrapolated
                                displayedPositionMsState.floatValue = if (abs(diff) > LARGE_JUMP_SNAP_MS) {
                                    rawMs.coerceIn(0f, dur)
                                } else {
                                    val blend = 1f - exp(-deltaSec * PROGRESS_BLEND_RATE)
                                    (extrapolated + diff * blend).coerceIn(0f, dur)
                                }
                            }
                        } else {
                            displayedPositionMsState.floatValue = 0f
                        }
                    }
                    lastFrameNanos = frameNanos
                }
            }
        } else {
            while (true) {
                var lastFrameNanos = 0L
                var settled = false
                while (!settled) {
                    withFrameNanos { frameNanos ->
                        if (lastFrameNanos != 0L) {
                            val deltaSec = ((frameNanos - lastFrameNanos).coerceAtLeast(0L) / 1_000_000_000f)
                                .coerceAtMost(0.05f)
                            val pSpeed = phaseSpeedAnimatable.value
                            if (pSpeed > 0.002f) {
                                phaseState.floatValue = (phaseState.floatValue + deltaSec * WAVE_SPEED_RAD_PER_SEC * pSpeed) % TWO_PI
                            }
                            val dur = latestDurationMs.toFloat()
                            val rawMs = positionMsState.value.toFloat()
                            if (isDraggingState.value) {
                                displayedPositionMsState.floatValue = dragFractionState.floatValue.coerceIn(0f, 1f) * dur
                            } else if (dur > 0f) {
                                if (SystemClock.uptimeMillis() >= seekHoldUntilUptimeMs) {
                                    val diff = rawMs - displayedPositionMsState.floatValue
                                    if (abs(diff) > LARGE_JUMP_SNAP_MS) {
                                        displayedPositionMsState.floatValue = rawMs.coerceIn(0f, dur)
                                    } else if (abs(diff) > 0.5f) {
                                        val blend = 1f - exp(-deltaSec * PAUSED_SETTLE_RATE)
                                        displayedPositionMsState.floatValue = (displayedPositionMsState.floatValue + diff * blend).coerceIn(0f, dur)
                                    } else {
                                        displayedPositionMsState.floatValue = rawMs.coerceIn(0f, dur)
                                    }
                                }
                            } else {
                                displayedPositionMsState.floatValue = 0f
                            }
                            val posSettled = (SystemClock.uptimeMillis() >= seekHoldUntilUptimeMs &&
                                (abs(rawMs - displayedPositionMsState.floatValue) <= 0.5f || dur <= 0f))
                            settled = pSpeed <= 0.002f && posSettled && !isDraggingState.value
                        }
                        lastFrameNanos = frameNanos
                    }
                }
                val settledPos = positionMsState.value
                snapshotFlow { positionMsState.value }.first { it != settledPos }
            }
        }
    }

    val progressProvider: () -> Float = remember(positionMsState, allowEnhancedWave) {
        {
            if (isDraggingState.value) {
                dragFractionState.floatValue.coerceIn(0f, 1f)
            } else {
                val dur = latestDurationMs
                val posMs = if (allowEnhancedWave) displayedPositionMsState.floatValue else positionMsState.value.toFloat()
                if (dur > 0L) (posMs / dur.toFloat()).coerceIn(0f, 1f) else 0f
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
                smoothCurves = allowEnhancedWave,
                waveStepDp = if (allowEnhancedWave) 2.dp else if (extras.maxArtworkPx >= 1024) 2.dp else 3.5.dp,
                accentColor = accent,
                secondaryWaveColor = secondaryWaveColor,
                thumbCoreColor = if (trackColorOverride != null) Color(0xFF080A12) else colors.background,
                trackColor = trackColor,
                positionMsState = positionMsState,
                durationMs = safeDurationMs,
                isDraggingState = isDraggingState,
                dragFractionState = dragFractionState,
                progressBarStyle = progressBarStyle,
                trackSeedKey = trackSeedKey,
                onBarWidthChanged = { barWidthPx = it },
                onSeekCommit = { targetMs ->
                    triggerHaptic()
                    displayedPositionMsState.floatValue = targetMs.toFloat()
                    seekHoldUntilUptimeMs = SystemClock.uptimeMillis() + SEEK_HOLD_MS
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
    smoothCurves: Boolean,
    waveStepDp: androidx.compose.ui.unit.Dp,
    accentColor: Color,
    secondaryWaveColor: Color,
    thumbCoreColor: Color,
    trackColor: Color,
    positionMsState: State<Long>,
    durationMs: Long,
    isDraggingState: androidx.compose.runtime.MutableState<Boolean>,
    dragFractionState: androidx.compose.runtime.MutableFloatState,
    progressBarStyle: com.zykrave.yorune.data.local.ProgressBarStyle,
    trackSeedKey: String,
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
                val glowStrokeOuter = Stroke(
                    width = 11.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val glowStrokeInner = Stroke(
                    width = 6.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val glowColorOuter = accentColor.copy(alpha = 0.14f)
                val glowColorInner = accentColor.copy(alpha = 0.28f)
                val ringStroke = Stroke(width = 2.6.dp.toPx())
                val stepPx = waveStepDp.toPx().coerceAtLeast(2f)
                val barW = 3.dp.toPx()
                val barGap = 3.dp.toPx()
                val barPitch = barW + barGap
                val minBarH = 4.dp.toPx()
                val maxBarH = 18.dp.toPx()
                val barCorner = CornerRadius(barW / 2f, barW / 2f)
                val cachedSeedHash = trackSeedKey.hashCode()
                val cachedSpan = (size.width - horizontalInsetPx * 2f).coerceAtLeast(1f)
                val cachedBarCount = (cachedSpan / barPitch).toInt().coerceAtLeast(8)
                val cachedBarHeights = FloatArray(cachedBarCount) { i ->
                    kotlin.math.abs(
                        sin((i + 1) * 1.37f + (cachedSeedHash % 97) * 0.41f) * 0.65f +
                            sin((i + 3) * 0.53f + (cachedSeedHash % 53) * 0.73f) * 0.35f
                    ).coerceIn(0.15f, 1f)
                }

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
                    if (progressBarStyle == com.zykrave.yorune.data.local.ProgressBarStyle.WAVEFORM_BARS) {
                        val phase = phaseProvider()
                        val ampFactor = amplitudeProvider().coerceIn(0f, 1f)
                        val count = minOf(cachedBarCount, (trackSpan / barPitch).toInt().coerceAtLeast(8))

                        for (i in 0 until count) {
                            val x = startX + i * barPitch
                            val hVal = cachedBarHeights[i]
                            val breathe = if (ampFactor > 0.05f) {
                                1f + 0.14f * ampFactor * sin(phase + i * 0.45f)
                            } else {
                                1f
                            }
                            val barH = (minBarH + (maxBarH - minBarH) * hVal * breathe).coerceIn(minBarH, maxBarH * 1.15f)
                            val barColor = if (x + barW * 0.5f <= thumbX) accentColor else trackColor
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(x, centerY - barH / 2f),
                                size = Size(barW, barH),
                                cornerRadius = barCorner
                            )
                        }
                    } else {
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
                                val taperPx = if (smoothCurves) 12.dp.toPx() else 10.dp.toPx()

                                // Counter-phased complementary secondary wave (integer -1f phase multiplier avoids 2π wrap jump)
                                if (progressBarStyle == com.zykrave.yorune.data.local.ProgressBarStyle.DOUBLE_WAVE) {
                                    wavePath.rewind()
                                    val phase2 = -phase + 1.8f
                                    val amp2 = ampPx * 0.85f
                                    wavePath.moveTo(startX, centerY)
                                    var prevX2 = startX
                                    var prevY2 = centerY
                                    var x2 = startX + stepPx
                                    while (x2 < playedEnd) {
                                        val distStart = x2 - startX
                                        val distEnd = playedEnd - x2
                                        val u = (minOf(distStart, distEnd) / taperPx).coerceIn(0f, 1f)
                                        val edgeTaper = u * u * (3f - 2f * u)
                                        val y2 = centerY + sin((x2 - startX) * angularFreq * 1.15f - phase2) * amp2 * edgeTaper
                                        val midX2 = (prevX2 + x2) * 0.5f
                                        val midY2 = (prevY2 + y2) * 0.5f
                                        wavePath.quadraticTo(prevX2, prevY2, midX2, midY2)
                                        prevX2 = x2
                                        prevY2 = y2
                                        x2 += stepPx
                                    }
                                    wavePath.quadraticTo(prevX2, prevY2, playedEnd, centerY)
                                    drawPath(
                                        path = wavePath,
                                        color = secondaryWaveColor.copy(alpha = 0.72f),
                                        style = waveStroke
                                    )
                                }

                                wavePath.rewind()
                                if (smoothCurves) {
                                    wavePath.moveTo(startX, centerY)
                                    var prevX = startX
                                    var prevY = centerY
                                    var x = startX + stepPx
                                    while (x < playedEnd) {
                                        val distStart = x - startX
                                        val distEnd = playedEnd - x
                                        val u = (minOf(distStart, distEnd) / taperPx).coerceIn(0f, 1f)
                                        val edgeTaper = u * u * (3f - 2f * u)
                                        val y = centerY + sin((x - startX) * angularFreq - phase) * ampPx * edgeTaper
                                        val midX = (prevX + x) * 0.5f
                                        val midY = (prevY + y) * 0.5f
                                        wavePath.quadraticTo(prevX, prevY, midX, midY)
                                        prevX = x
                                        prevY = y
                                        x += stepPx
                                    }
                                    wavePath.quadraticTo(prevX, prevY, playedEnd, centerY)
                                } else {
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
                                }
                                if (progressBarStyle == com.zykrave.yorune.data.local.ProgressBarStyle.GLOWING_WAVE) {
                                    // Subtle layered glow halo behind the wave (zero blur filters)
                                    drawPath(path = wavePath, color = glowColorOuter, style = glowStrokeOuter)
                                    drawPath(path = wavePath, color = glowColorInner, style = glowStrokeInner)
                                }
                                drawPath(
                                    path = wavePath,
                                    color = accentColor,
                                    style = waveStroke
                                )
                            }
                        }
                    }
                    }

                    // Thumb: hollow circular ring for GLOWING_WAVE, vertical capsule for all other styles
                    if (progressBarStyle == com.zykrave.yorune.data.local.ProgressBarStyle.GLOWING_WAVE) {
                        val ringRadius = (if (dragging) 8.5.dp else 6.8.dp).toPx()
                        val center = Offset(thumbX, centerY)
                        drawCircle(color = glowColorInner, radius = ringRadius + 3.dp.toPx(), center = center)
                        drawCircle(color = thumbCoreColor, radius = ringRadius, center = center)
                        drawCircle(color = accentColor, radius = ringRadius, center = center, style = ringStroke)
                    } else {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(thumbX - thumbWidth / 2f, centerY - thumbHeight / 2f),
                            size = Size(thumbWidth, thumbHeight),
                            cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
                        )
                    }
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
