package com.zykrave.yorune.ui.music

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.playback.PlaybackUiState
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

internal const val PLAYER_SHEET_FLING_VELOCITY_DP = 600f
internal const val PLAYER_SHEET_SNAP_THRESHOLD_FRACTION = 0.20f
internal const val DIAGONAL_VERTICAL_BIAS = 1.25f

/**
 * Pure two-state snap target resolver (0f = collapsed mini-player, 1f = expanded Now Playing).
 * Always settles to strictly 0f or 1f so the sheet can never be left stuck halfway.
 *
 * Expanding from collapsed: upward fling > 600 dp/s OR dragged > 20% -> 1f; else 0f.
 * Collapsing from expanded: downward fling > 600 dp/s OR dragged > 20% -> 0f; else 1f.
 */
internal fun resolvePlayerSheetSnapTarget(
    progress: Float,
    velocityYPxPerSec: Float,
    flingVelocityThresholdPx: Float,
    startedExpanded: Boolean
): Float {
    val clamped = progress.coerceIn(0f, 1f)
    return if (!startedExpanded) {
        when {
            velocityYPxPerSec < -flingVelocityThresholdPx -> 1f
            velocityYPxPerSec > flingVelocityThresholdPx -> 0f
            clamped > PLAYER_SHEET_SNAP_THRESHOLD_FRACTION -> 1f
            else -> 0f
        }
    } else {
        when {
            velocityYPxPerSec > flingVelocityThresholdPx -> 0f
            velocityYPxPerSec < -flingVelocityThresholdPx -> 1f
            (1f - clamped) > PLAYER_SHEET_SNAP_THRESHOLD_FRACTION -> 0f
            else -> 1f
        }
    }
}

internal enum class MiniPlayerGestureAxis {
    UNDECIDED,
    HORIZONTAL,
    VERTICAL_EXPAND,
    VERTICAL_DISMISS
}

internal enum class ExpandedDragAxis {
    UNDECIDED,
    VERTICAL_COLLAPSE,
    PASS_THROUGH
}

/**
 * Locks the mini-player gesture axis once pointer travel exceeds touch slop.
 * Slightly diagonal upward swipes favor VERTICAL_EXPAND so natural thumb flicks open
 * Now Playing instead of accidentally skipping the track.
 */
internal fun classifyMiniPlayerGestureAxis(
    totalDx: Float,
    totalDy: Float,
    touchSlop: Float
): MiniPlayerGestureAxis {
    if (hypot(totalDx.toDouble(), totalDy.toDouble()) <= touchSlop.toDouble()) {
        return MiniPlayerGestureAxis.UNDECIDED
    }
    val absDx = abs(totalDx)
    val absDy = abs(totalDy)
    return when {
        totalDy < 0f && absDx <= absDy * DIAGONAL_VERTICAL_BIAS -> MiniPlayerGestureAxis.VERTICAL_EXPAND
        totalDy > 0f && absDy >= absDx -> MiniPlayerGestureAxis.VERTICAL_DISMISS
        else -> MiniPlayerGestureAxis.HORIZONTAL
    }
}

/**
 * Locks Now Playing drag axis after touch slop: downward vertical (including slightly diagonal)
 * swipes lock to VERTICAL_COLLAPSE while horizontal swipes pass through to the artwork pager.
 */
internal fun classifyExpandedDragAxis(
    totalDx: Float,
    totalDy: Float,
    touchSlop: Float,
    canStartCollapse: Boolean
): ExpandedDragAxis {
    if (hypot(totalDx.toDouble(), totalDy.toDouble()) <= touchSlop.toDouble()) {
        return ExpandedDragAxis.UNDECIDED
    }
    val absDx = abs(totalDx)
    val absDy = abs(totalDy)
    return if (totalDy > 0f && absDx <= absDy * DIAGONAL_VERTICAL_BIAS && canStartCollapse) {
        ExpandedDragAxis.VERTICAL_COLLAPSE
    } else {
        ExpandedDragAxis.PASS_THROUGH
    }
}

private class LayoutCoordsRef {
    var coords: LayoutCoordinates? = null
}

/**
 * State controller for the unified two-state Player Sheet (0f = collapsed mini-player,
 * 1f = expanded Now Playing). Uses Animatable with speed-scaled springs (dampingRatio 0.85,
 * stiffness Spring.StiffnessMediumLow) and Reduced Motion fades.
 */
@Stable
class PlayerSheetState(
    private val scope: CoroutineScope,
    initialExpanded: Boolean = false
) {
    private val progressAnimatable = Animatable(if (initialExpanded) 1f else 0f)
    private var activeJob: Job? = null
    private var dragTargetProgress: Float = if (initialExpanded) 1f else 0f

    var isDragging by mutableStateOf(false)
        private set

    val progress: Float
        get() = progressAnimatable.value

    val isExpanded: Boolean
        get() = progressAnimatable.value >= 0.99f && !isDragging

    val isExpandedOrAnimating: Boolean
        get() = progressAnimatable.value > 0.01f || progressAnimatable.targetValue > 0.5f || isDragging

    fun beginDrag(): Float {
        activeJob?.cancel()
        isDragging = true
        val start = progressAnimatable.value.coerceIn(0f, 1f)
        dragTargetProgress = start
        activeJob = scope.launch {
            progressAnimatable.stop()
        }
        return start
    }

    fun dragTo(targetProgress: Float) {
        val clamped = targetProgress.coerceIn(0f, 1f)
        dragTargetProgress = clamped
        activeJob?.cancel()
        activeJob = scope.launch {
            progressAnimatable.snapTo(clamped)
        }
    }

    fun dragByDeltaY(deltaY: Float, dragRangePx: Float) {
        if (dragRangePx <= 1f) return
        val next = (dragTargetProgress - (deltaY / dragRangePx)).coerceIn(0f, 1f)
        dragTargetProgress = next
        activeJob?.cancel()
        activeJob = scope.launch {
            progressAnimatable.snapTo(next)
        }
    }

    fun snapProgress(target: Float) {
        val clamped = target.coerceIn(0f, 1f)
        activeJob?.cancel()
        dragTargetProgress = clamped
        activeJob = scope.launch {
            progressAnimatable.snapTo(clamped)
        }
    }

    fun expand(reducedMotion: Boolean, animationSpeed: Float) {
        activeJob?.cancel()
        isDragging = false
        dragTargetProgress = 1f
        activeJob = scope.launch {
            progressAnimatable.animateTo(
                targetValue = 1f,
                animationSpec = sheetSpec(reducedMotion, animationSpeed)
            )
        }
    }

    fun collapse(reducedMotion: Boolean, animationSpeed: Float) {
        activeJob?.cancel()
        isDragging = false
        dragTargetProgress = 0f
        activeJob = scope.launch {
            progressAnimatable.animateTo(
                targetValue = 0f,
                animationSpec = sheetSpec(reducedMotion, animationSpeed)
            )
        }
    }

    fun collapseImmediate() {
        activeJob?.cancel()
        isDragging = false
        dragTargetProgress = 0f
        activeJob = scope.launch {
            progressAnimatable.snapTo(0f)
        }
    }

    fun settleFromDrag(
        velocityY: Float,
        dragRangePx: Float,
        flingVelocityThresholdPx: Float,
        startedExpanded: Boolean,
        reducedMotion: Boolean,
        animationSpeed: Float,
        onSnapCommit: () -> Unit = {}
    ) {
        activeJob?.cancel()
        val current = if (isDragging) dragTargetProgress else progressAnimatable.value
        isDragging = false
        val target = resolvePlayerSheetSnapTarget(
            progress = current,
            velocityYPxPerSec = velocityY,
            flingVelocityThresholdPx = flingVelocityThresholdPx,
            startedExpanded = startedExpanded
        )
        val committed = (!startedExpanded && target >= 0.99f) || (startedExpanded && target <= 0.01f)
        if (committed) {
            onSnapCommit()
        }
        dragTargetProgress = target
        val rawVelocity = if (reducedMotion || dragRangePx <= 1f) {
            0f
        } else {
            -velocityY / dragRangePx
        }
        val initialVelocity = if (target >= 0.5f) {
            rawVelocity.coerceIn(0f, 5f)
        } else {
            rawVelocity.coerceIn(-5f, 0f)
        }
        activeJob = scope.launch {
            if (abs(progressAnimatable.value - current) > 0.0005f) {
                progressAnimatable.snapTo(current)
            }
            progressAnimatable.animateTo(
                targetValue = target,
                animationSpec = sheetSpec(reducedMotion, animationSpeed),
                initialVelocity = initialVelocity
            )
        }
    }

    companion object {
        fun sheetSpec(reducedMotion: Boolean, animationSpeed: Float): AnimationSpec<Float> {
            return if (reducedMotion) {
                CreamInkMotion.fadeTween(animationSpeed = animationSpeed, baseMs = 240)
            } else {
                CreamInkMotion.sheetSpring(
                    animationSpeed = animationSpeed,
                    visibilityThreshold = 0.002f
                )
            }
        }

        fun contentSpringSpec(reducedMotion: Boolean, animationSpeed: Float): AnimationSpec<Float> {
            val speed = CreamInkMotion.clampedSpeed(animationSpeed)
            return if (reducedMotion) {
                CreamInkMotion.fadeTween(animationSpeed = animationSpeed, baseMs = 200)
            } else {
                spring(
                    dampingRatio = CreamInkMotion.SPRING_DAMPING,
                    stiffness = Spring.StiffnessMedium * (speed * speed)
                )
            }
        }
    }
}

@Composable
fun rememberPlayerSheetState(initialExpanded: Boolean = false): PlayerSheetState {
    val scope = rememberCoroutineScope()
    return remember(scope) { PlayerSheetState(scope = scope, initialExpanded = initialExpanded) }
}

private fun rubberBandOffset(distancePx: Float, maxOffsetPx: Float): Float {
    if (distancePx <= 0f || maxOffsetPx <= 0f) return 0f
    return maxOffsetPx * (1f - exp(-distancePx / (maxOffsetPx * 2.4f)))
}

/**
 * Unified draggable Player Sheet that seamlessly bridges the collapsed Mini-Player and the
 * expanded Now Playing experience with axis-locked gestures, horizontal track swipes,
 * swipe-down mini-player dismissal with Undo, predictive back, and Reduced Motion support.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ExpandablePlayerSheet(
    sheetState: PlayerSheetState,
    viewModel: YoruneViewModel,
    playbackState: PlaybackUiState,
    liquidFillEnabled: Boolean,
    reducedMotion: Boolean,
    animationSpeed: Float,
    containerWidth: Dp,
    containerHeight: Dp,
    collapsedWidth: Dp,
    collapsedStartOffset: Dp,
    collapsedBottomOffset: Dp,
    onDismissMiniPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    collapsedNavBarShiftPxProvider: () -> Float = { 0f },
    flowStyle: com.zykrave.yorune.data.local.MiniPlayerFlowStyle = com.zykrave.yorune.data.local.MiniPlayerFlowStyle.LIQUID_WAVE
) {
    val track = playbackState.currentTrack ?: return
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val triggerHaptic = rememberCreamInkHaptic()

    val collapsedHeight = MINI_PLAYER_HEIGHT
    val collapsedTopY = (containerHeight - collapsedBottomOffset - collapsedHeight).coerceAtLeast(0.dp)
    val collapsedStartPx = with(density) { collapsedStartOffset.roundToPx() }
    val collapsedTopPx = with(density) { collapsedTopY.toPx() }
    val sheetCornerShape = remember(extras.modalRadius) { RoundedCornerShape(extras.modalRadius) }
    val playerMotionOn = extras.motionPlayerOn
    val dynamicSheetShape = remember(playerMotionOn, extras.modalRadius) {
        if (!playerMotionOn) {
            sheetCornerShape
        } else {
            object : Shape {
                override fun createOutline(
                    size: Size,
                    layoutDirection: LayoutDirection,
                    density: Density
                ): Outline {
                    val p = sheetState.progress.coerceIn(0f, 1f)
                    val startRadiusPx = with(density) { extras.modalRadius.toPx() }
                    val endRadiusPx = with(density) { 12.dp.toPx() }
                    val radiusPx = if (p <= 0.6f) {
                        startRadiusPx
                    } else {
                        val t = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
                        startRadiusPx + (endRadiusPx - startRadiusPx) * t
                    }
                    return Outline.Rounded(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = size.height,
                            topLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                            topRightCornerRadius = CornerRadius(radiusPx, radiusPx),
                            bottomLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                            bottomRightCornerRadius = CornerRadius(radiusPx, radiusPx)
                        )
                    )
                }
            }
        }
    }

    // Coarse derived visibility gates so high-frequency progress ticks never recompose sheet children
    val isBackEnabled by remember(sheetState) { derivedStateOf { sheetState.isExpandedOrAnimating } }
    val isScrimVisible by remember(sheetState) { derivedStateOf { sheetState.progress > 0.005f } }
    val isMiniVisible by remember(sheetState) { derivedStateOf { sheetState.progress < 0.995f || sheetState.isDragging } }
    val isNowPlayingMounted by remember(sheetState) { derivedStateOf { sheetState.progress > 0.005f || sheetState.isDragging } }
    val isNowPlayingVisible by remember(sheetState) { derivedStateOf { sheetState.progress > 0.05f } }
    val isExpandedForStatusBar by remember(sheetState) { derivedStateOf { sheetState.progress > 0.5f } }
    val isMiniClickable by remember(sheetState) { derivedStateOf { sheetState.progress < 0.25f && !sheetState.isDragging } }

    val minDragRangePx = with(density) { 180.dp.toPx() }
    val dragRangePx = with(density) {
        (containerHeight - collapsedHeight - collapsedBottomOffset)
            .coerceAtLeast(180.dp)
            .toPx()
    }
    val dismissThresholdPx = with(density) { 48.dp.toPx() }
    val maxDismissPx = with(density) { 128.dp.toPx() }
    val dismissFlingVelocityPx = with(density) { 700.dp.toPx() }
    val sheetFlingVelocityPx = with(density) { PLAYER_SHEET_FLING_VELOCITY_DP.dp.toPx() }
    val horizontalFlingVelocityPx = with(density) { 620.dp.toPx() }
    val minFlingTravelPx = with(density) { 14.dp.toPx() }
    val maxRubberPx = with(density) { 34.dp.toPx() }
    val slideOutDistancePx = with(density) { (collapsedWidth * 0.55f).coerceAtLeast(140.dp).toPx() }
    val horizontalThresholdPx = with(density) { (collapsedWidth * 0.25f).coerceIn(60.dp, 104.dp).toPx() }

    // Mini-player swipe-down dismissal & horizontal swipe animation states
    val dismissOffsetY = remember { Animatable(0f) }
    val horizontalContentOffsetX = remember { Animatable(0f) }
    val horizontalContentAlpha = remember { Animatable(1f) }
    var isHorizontalTransitioning by remember { mutableStateOf(false) }

    // Reset mini-player transient drag states whenever the track changes
    LaunchedEffect(track.uri) {
        dismissOffsetY.snapTo(0f)
    }

    val latestPlayback by rememberUpdatedState(playbackState)
    val latestReducedMotion by rememberUpdatedState(reducedMotion)
    val latestAnimationSpeed by rememberUpdatedState(animationSpeed)
    val latestOnDismiss by rememberUpdatedState(onDismissMiniPlayer)
    val latestDragRangePx by rememberUpdatedState(dragRangePx)
    val latestNavShiftProvider by rememberUpdatedState(collapsedNavBarShiftPxProvider)
    val latestTriggerHaptic by rememberUpdatedState(triggerHaptic)

    // System predictive back gesture collapses the sheet first when expanded
    PredictiveBackHandler(enabled = isBackEnabled) { backEvents ->
        var receivedProgress = false
        try {
            backEvents.collect { event ->
                receivedProgress = true
                if (!latestReducedMotion) {
                    sheetState.snapProgress((1f - event.progress * 0.55f).coerceIn(0f, 1f))
                }
            }
            sheetState.collapse(
                reducedMotion = latestReducedMotion,
                animationSpeed = latestAnimationSpeed
            )
        } catch (_: CancellationException) {
            if (receivedProgress || sheetState.progress < 0.99f) {
                sheetState.expand(
                    reducedMotion = latestReducedMotion,
                    animationSpeed = latestAnimationSpeed
                )
            }
        }
    }

    // Live LayoutCoordinates ref (zero recompositions) so pointer positions map to exact window
    // coordinates even while the sheet slides vertically underneath the finger.
    val miniCoordsRef = remember { LayoutCoordsRef() }

    // Axis-locked gesture handler on the collapsed mini-player
    val miniGestureModifier = Modifier
        .onGloballyPositioned { coords ->
            miniCoordsRef.coords = coords
        }
        .pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            fun toWindowOffset(localPos: Offset): Offset {
                val coords = miniCoordsRef.coords
                return if (coords != null && coords.isAttached) {
                    coords.localToWindow(localPos)
                } else {
                    localPos
                }
            }

            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial
                )
                if (sheetState.progress > 0.35f || isHorizontalTransitioning) return@awaitEachGesture

                val downWindow = toWindowOffset(down.position)
                val activeDragRangePx = (latestDragRangePx + latestNavShiftProvider()).coerceAtLeast(minDragRangePx)
                var axis = MiniPlayerGestureAxis.UNDECIDED
                var dragStartProgress = 0f
                var lastHorizontalX = 0f
                var lastDismissDown = 0f
                var settled = false
                val velocityTracker = VelocityTracker().apply {
                    addPosition(down.uptimeMillis, downWindow)
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break

                        change.historical.forEach { historical ->
                            velocityTracker.addPosition(historical.uptimeMillis, toWindowOffset(historical.position))
                        }
                        val windowPos = toWindowOffset(change.position)
                        velocityTracker.addPosition(change.uptimeMillis, windowPos)

                        val totalDx = windowPos.x - downWindow.x
                        val totalDy = windowPos.y - downWindow.y

                        if (axis == MiniPlayerGestureAxis.UNDECIDED) {
                            val resolved = classifyMiniPlayerGestureAxis(
                                totalDx = totalDx,
                                totalDy = totalDy,
                                touchSlop = touchSlop
                            )
                            if (resolved != MiniPlayerGestureAxis.UNDECIDED) {
                                axis = resolved
                                if (axis == MiniPlayerGestureAxis.VERTICAL_EXPAND) {
                                    dragStartProgress = sheetState.beginDrag()
                                }
                            }
                        }

                        if (axis != MiniPlayerGestureAxis.UNDECIDED) {
                            change.consume()
                            when (axis) {
                                MiniPlayerGestureAxis.HORIZONTAL -> {
                                    val hasNext = latestPlayback.nextTrack != null
                                    val hasPrev = latestPlayback.previousTrack != null
                                    val mappedX = if (totalDx < 0f) {
                                        if (hasNext) {
                                            totalDx.coerceIn(-slideOutDistancePx, 0f)
                                        } else {
                                            -rubberBandOffset(abs(totalDx), maxRubberPx)
                                        }
                                    } else {
                                        if (hasPrev) {
                                            totalDx.coerceIn(0f, slideOutDistancePx)
                                        } else {
                                            rubberBandOffset(abs(totalDx), maxRubberPx)
                                        }
                                    }
                                    lastHorizontalX = mappedX
                                    scope.launch { horizontalContentOffsetX.snapTo(mappedX) }
                                }

                                MiniPlayerGestureAxis.VERTICAL_EXPAND -> {
                                    val targetProgress = (dragStartProgress - (totalDy / activeDragRangePx))
                                        .coerceIn(0f, 1f)
                                    sheetState.dragTo(targetProgress)
                                }

                                MiniPlayerGestureAxis.VERTICAL_DISMISS -> {
                                    val downPx = totalDy.coerceIn(0f, maxDismissPx)
                                    lastDismissDown = downPx
                                    scope.launch { dismissOffsetY.snapTo(downPx) }
                                }

                                MiniPlayerGestureAxis.UNDECIDED -> Unit
                            }
                        }

                        if (!change.pressed) {
                            break
                        }
                    }

                    val velocity = velocityTracker.calculateVelocity()
                    val speed = latestAnimationSpeed.coerceIn(0.4f, 2.0f)
                    val reduced = latestReducedMotion

                    when (axis) {
                        MiniPlayerGestureAxis.UNDECIDED -> Unit

                        MiniPlayerGestureAxis.VERTICAL_EXPAND -> {
                            settled = true
                            sheetState.settleFromDrag(
                                velocityY = velocity.y,
                                dragRangePx = activeDragRangePx,
                                flingVelocityThresholdPx = sheetFlingVelocityPx,
                                startedExpanded = false,
                                reducedMotion = reduced,
                                animationSpeed = speed,
                                onSnapCommit = { latestTriggerHaptic() }
                            )
                        }

                        MiniPlayerGestureAxis.VERTICAL_DISMISS -> {
                            settled = true
                            val currentDown = lastDismissDown
                            val shouldDismiss = currentDown >= dismissThresholdPx ||
                                (velocity.y >= dismissFlingVelocityPx && currentDown >= minFlingTravelPx)
                            scope.launch {
                                if (shouldDismiss) {
                                    dismissOffsetY.animateTo(
                                        targetValue = maxDismissPx,
                                        animationSpec = tween(
                                            durationMillis = (150f / speed).toInt().coerceIn(70, 260),
                                            easing = FastOutSlowInEasing
                                        )
                                    )
                                    latestOnDismiss()
                                    dismissOffsetY.snapTo(0f)
                                } else {
                                    dismissOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = PlayerSheetState.contentSpringSpec(reduced, speed)
                                    )
                                }
                            }
                        }

                        MiniPlayerGestureAxis.HORIZONTAL -> {
                            settled = true
                            val currentX = lastHorizontalX
                            val hasNext = latestPlayback.nextTrack != null
                            val hasPrev = latestPlayback.previousTrack != null
                            val swipedLeftNext = hasNext && (
                                currentX <= -horizontalThresholdPx ||
                                    (velocity.x <= -horizontalFlingVelocityPx && currentX <= -minFlingTravelPx)
                                )
                            val swipedRightPrev = hasPrev && (
                                currentX >= horizontalThresholdPx ||
                                    (velocity.x >= horizontalFlingVelocityPx && currentX >= minFlingTravelPx)
                                )

                            scope.launch {
                                if (swipedLeftNext || swipedRightPrev) {
                                    isHorizontalTransitioning = true
                                    try {
                                        val outDuration = (130f / speed).toInt().coerceIn(60, 240)
                                        if (reduced) {
                                            horizontalContentAlpha.animateTo(0f, tween(outDuration))
                                            horizontalContentOffsetX.snapTo(0f)
                                            if (swipedLeftNext) {
                                                viewModel.playback.skipToNextTrack()
                                            } else {
                                                viewModel.playback.skipToPreviousTrack()
                                            }
                                            horizontalContentAlpha.animateTo(1f, tween(outDuration))
                                        } else {
                                            val exitTarget = if (swipedLeftNext) -slideOutDistancePx else slideOutDistancePx
                                            val enterStart = if (swipedLeftNext) slideOutDistancePx * 0.65f else -slideOutDistancePx * 0.65f
                                            launch {
                                                horizontalContentAlpha.animateTo(0f, tween(outDuration))
                                            }
                                            horizontalContentOffsetX.animateTo(
                                                targetValue = exitTarget,
                                                animationSpec = tween(outDuration, easing = FastOutSlowInEasing)
                                            )
                                            if (swipedLeftNext) {
                                                viewModel.playback.skipToNextTrack()
                                            } else {
                                                viewModel.playback.skipToPreviousTrack()
                                            }
                                            horizontalContentOffsetX.snapTo(enterStart)
                                            launch {
                                                horizontalContentAlpha.animateTo(
                                                    targetValue = 1f,
                                                    animationSpec = tween((170f / speed).toInt().coerceIn(80, 300))
                                                )
                                            }
                                            horizontalContentOffsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = PlayerSheetState.contentSpringSpec(false, speed)
                                            )
                                        }
                                    } finally {
                                        horizontalContentAlpha.snapTo(1f)
                                        horizontalContentOffsetX.snapTo(0f)
                                        isHorizontalTransitioning = false
                                    }
                                } else {
                                    horizontalContentOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = PlayerSheetState.contentSpringSpec(reduced, speed)
                                    )
                                }
                            }
                        }
                    }
                } finally {
                    if (!settled && axis == MiniPlayerGestureAxis.VERTICAL_EXPAND) {
                        val velocity = velocityTracker.calculateVelocity()
                        sheetState.settleFromDrag(
                            velocityY = velocity.y,
                            dragRangePx = activeDragRangePx,
                            flingVelocityThresholdPx = sheetFlingVelocityPx,
                            startedExpanded = false,
                            reducedMotion = latestReducedMotion,
                            animationSpeed = latestAnimationSpeed.coerceIn(0.4f, 2.0f),
                            onSnapCommit = { latestTriggerHaptic() }
                        )
                    } else if (!settled && axis == MiniPlayerGestureAxis.VERTICAL_DISMISS) {
                        scope.launch {
                            dismissOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = PlayerSheetState.contentSpringSpec(
                                    latestReducedMotion,
                                    latestAnimationSpeed.coerceIn(0.4f, 2.0f)
                                )
                            )
                        }
                    } else if (!settled && axis == MiniPlayerGestureAxis.HORIZONTAL) {
                        scope.launch {
                            horizontalContentOffsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = PlayerSheetState.contentSpringSpec(
                                    latestReducedMotion,
                                    latestAnimationSpeed.coerceIn(0.4f, 2.0f)
                                )
                            )
                        }
                    }
                }
            }
        }

    // Helper factory for axis-locked vertical collapse drag modifiers on Now Playing header & artwork
    @Composable
    fun rememberCollapseDragModifier(
        key: String,
        canStartCollapse: () -> Boolean
    ): Modifier {
        val latestCanStart by rememberUpdatedState(canStartCollapse)
        val zoneCoordsRef = remember(key) { LayoutCoordsRef() }
        return Modifier
            .onGloballyPositioned { coords ->
                zoneCoordsRef.coords = coords
            }
            .pointerInput(key) {
                val touchSlop = viewConfiguration.touchSlop
                fun toWindowOffset(localPos: Offset): Offset {
                    val coords = zoneCoordsRef.coords
                    return if (coords != null && coords.isAttached) {
                        coords.localToWindow(localPos)
                    } else {
                        localPos
                    }
                }

                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    val downWindow = toWindowOffset(down.position)
                    val activeDragRangePx = (latestDragRangePx + latestNavShiftProvider()).coerceAtLeast(minDragRangePx)
                    var axis = ExpandedDragAxis.UNDECIDED
                    var dragStartProgress = 1f
                    var settled = false
                    val velocityTracker = VelocityTracker().apply {
                        addPosition(down.uptimeMillis, downWindow)
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            // If an ancestor collapse zone (e.g. hero artwork wrapping overlaid header)
                            // already claimed this gesture, yield cleanly so deltas never double-apply.
                            if (axis == ExpandedDragAxis.UNDECIDED && change.isConsumed) {
                                axis = ExpandedDragAxis.PASS_THROUGH
                                break
                            }

                            change.historical.forEach { historical ->
                                velocityTracker.addPosition(historical.uptimeMillis, toWindowOffset(historical.position))
                            }
                            val windowPos = toWindowOffset(change.position)
                            velocityTracker.addPosition(change.uptimeMillis, windowPos)

                            val totalDx = windowPos.x - downWindow.x
                            val totalDy = windowPos.y - downWindow.y

                            if (axis == ExpandedDragAxis.UNDECIDED) {
                                val resolved = classifyExpandedDragAxis(
                                    totalDx = totalDx,
                                    totalDy = totalDy,
                                    touchSlop = touchSlop,
                                    canStartCollapse = latestCanStart()
                                )
                                if (resolved != ExpandedDragAxis.UNDECIDED) {
                                    axis = resolved
                                    if (axis == ExpandedDragAxis.VERTICAL_COLLAPSE) {
                                        dragStartProgress = sheetState.beginDrag()
                                    }
                                }
                            }

                            if (axis == ExpandedDragAxis.VERTICAL_COLLAPSE) {
                                change.consume()
                                val targetProgress = (dragStartProgress - (totalDy / activeDragRangePx))
                                    .coerceIn(0f, 1f)
                                sheetState.dragTo(targetProgress)
                            }

                            if (!change.pressed) {
                                break
                            }
                        }

                        if (axis == ExpandedDragAxis.VERTICAL_COLLAPSE) {
                            settled = true
                            val velocity = velocityTracker.calculateVelocity()
                            sheetState.settleFromDrag(
                                velocityY = velocity.y,
                                dragRangePx = activeDragRangePx,
                                flingVelocityThresholdPx = sheetFlingVelocityPx,
                                startedExpanded = true,
                                reducedMotion = latestReducedMotion,
                                animationSpeed = latestAnimationSpeed.coerceIn(0.4f, 2.0f),
                                onSnapCommit = { latestTriggerHaptic() }
                            )
                        }
                    } finally {
                        if (!settled && axis == ExpandedDragAxis.VERTICAL_COLLAPSE) {
                            val velocity = velocityTracker.calculateVelocity()
                            sheetState.settleFromDrag(
                                velocityY = velocity.y,
                                dragRangePx = activeDragRangePx,
                                flingVelocityThresholdPx = sheetFlingVelocityPx,
                                startedExpanded = true,
                                reducedMotion = latestReducedMotion,
                                animationSpeed = latestAnimationSpeed.coerceIn(0.4f, 2.0f),
                                onSnapCommit = { latestTriggerHaptic() }
                            )
                        }
                    }
                }
            }
    }

    // NestedScrollConnection for Now Playing scrollable body & lyrics list:
    // lets inner lists scroll first, then drags the sheet down once at top and snaps cleanly.
    val lyricsNestedScrollConnection = remember(sheetState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput &&
                    (sheetState.isDragging || sheetState.progress < 0.999f) &&
                    available.y < 0f
                ) {
                    val activeRange = (latestDragRangePx + latestNavShiftProvider()).coerceAtLeast(minDragRangePx)
                    sheetState.dragByDeltaY(available.y, activeRange)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    if (!sheetState.isDragging) {
                        sheetState.beginDrag()
                    }
                    val activeRange = (latestDragRangePx + latestNavShiftProvider()).coerceAtLeast(minDragRangePx)
                    sheetState.dragByDeltaY(available.y, activeRange)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (sheetState.isDragging || sheetState.progress < 0.995f) {
                    val activeRange = (latestDragRangePx + latestNavShiftProvider()).coerceAtLeast(minDragRangePx)
                    sheetState.settleFromDrag(
                        velocityY = available.y,
                        dragRangePx = activeRange,
                        flingVelocityThresholdPx = sheetFlingVelocityPx,
                        startedExpanded = true,
                        reducedMotion = latestReducedMotion,
                        animationSpeed = latestAnimationSpeed.coerceIn(0.4f, 2.0f),
                        onSnapCommit = { latestTriggerHaptic() }
                    )
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("expandable_player_sheet")
    ) {
        // Backdrop scrim behind the rising sheet (draw/layer phase only)
        if (isScrimVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (0.55f * sheetState.progress.coerceIn(0f, 1f))
                    }
                    .background(colors.scrim)
            )
        }

        // Expanded Now Playing layer: fixed full-screen layout animated purely in graphicsLayer
        // (zero layout thrash during drag/expand/collapse; simple fade in Reduced Motion)
        if (isNowPlayingMounted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = sheetState.progress.coerceIn(0f, 1f)
                        if (reducedMotion) {
                            alpha = p
                        } else {
                            translationY = (1f - p) * collapsedTopPx
                            val scale = 0.94f + 0.06f * p
                            scaleX = scale
                            scaleY = scale
                            alpha = ((p - 0.04f) / 0.34f).coerceIn(0f, 1f)
                            shape = if (p < 0.99f) dynamicSheetShape else RectangleShape
                            clip = p < 0.99f
                        }
                    }
            ) {
                NowPlayingScreen(
                    viewModel = viewModel,
                    isVisible = isNowPlayingVisible,
                    isExpandedForStatusBar = isExpandedForStatusBar,
                    onCollapse = {
                        sheetState.collapse(
                            reducedMotion = reducedMotion,
                            animationSpeed = animationSpeed
                        )
                    },
                    handleBack = false,
                    headerDragModifierProvider = { canStart ->
                        rememberCollapseDragModifier("np_header", canStart)
                    },
                    artworkDragModifierProvider = { canStart ->
                        rememberCollapseDragModifier("np_artwork", canStart)
                    },
                    lyricsNestedScrollConnection = lyricsNestedScrollConnection,
                    sheetProgress = { sheetState.progress.coerceIn(0f, 1f) }
                )
            }
        }

        // Collapsed Mini-Player layer: fixed dimensions animated purely via lambda offset + graphicsLayer
        if (isMiniVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        val p = sheetState.progress.coerceIn(0f, 1f)
                        val navShiftY = (1f - p) * collapsedNavBarShiftPxProvider()
                        val dismissY = if (p <= 0.01f) dismissOffsetY.value else 0f
                        val riseY = if (reducedMotion) 0f else -p * collapsedTopPx * 0.25f
                        IntOffset(
                            x = collapsedStartPx,
                            y = (collapsedTopPx + dismissY + navShiftY + riseY).roundToInt()
                        )
                    }
                    .width(collapsedWidth)
                    .height(collapsedHeight)
                    .graphicsLayer {
                        val p = sheetState.progress.coerceIn(0f, 1f)
                        val dismissFrac = (dismissOffsetY.value / maxDismissPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val dismissAlpha = (1f - dismissFrac * 0.85f).coerceIn(0.15f, 1f)
                        val baseAlpha = if (reducedMotion) {
                            (1f - p).coerceIn(0f, 1f)
                        } else {
                            (1f - (p / 0.32f)).coerceIn(0f, 1f)
                        }
                        alpha = if (p <= 0.01f) baseAlpha * dismissAlpha else baseAlpha
                        if (playerMotionOn) {
                            val fadeFraction = (p / 0.32f).coerceIn(0f, 1f)
                            val miniScale = 1f - 0.03f * fadeFraction
                            transformOrigin = TransformOrigin.Center
                            scaleX = miniScale
                            scaleY = miniScale
                        }
                    }
                    .then(miniGestureModifier)
            ) {
                MiniPlayerBar(
                    playbackState = playbackState,
                    positionMsFlow = viewModel.playbackPositionMs,
                    liquidFillEnabled = liquidFillEnabled,
                    reducedMotion = reducedMotion,
                    onExpand = {
                        sheetState.expand(
                            reducedMotion = reducedMotion,
                            animationSpeed = animationSpeed
                        )
                    },
                    onSkipPrevious = { viewModel.playback.skipPrevious() },
                    onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                    onSkipNext = { viewModel.playback.skipNext() },
                    onDismiss = onDismissMiniPlayer,
                    contentOffsetXProvider = { if (reducedMotion) 0f else horizontalContentOffsetX.value },
                    contentAlphaProvider = { horizontalContentAlpha.value },
                    clickableEnabled = isMiniClickable,
                    drawCardChrome = true,
                    isVisible = isMiniVisible,
                    flowStyle = flowStyle
                )
            }
        }
    }
}
