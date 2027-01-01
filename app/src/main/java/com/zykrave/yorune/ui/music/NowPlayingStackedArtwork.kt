package com.zykrave.yorune.ui.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.playback.RepeatMode
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCardBorder
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

private const val MAX_NEIGHBOR_CARDS = 4
private const val SWIPE_COMMIT_FRACTION = 0.35f
private const val SWIPE_FLING_VELOCITY_PX = 700f
private const val STACK_SPRING_DAMPING = 0.8f
private const val STACK_SPRING_STIFFNESS = 320f

@Composable
fun NowPlayingStackedArtwork(
    queue: List<AudioTrackEntity>,
    currentIndex: Int,
    currentTrack: AudioTrackEntity?,
    repeatMode: RepeatMode,
    reducedMotion: Boolean,
    maxArtworkPx: Int,
    maxArtHeightDp: Dp,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    swipeToSkipEnabled: Boolean = true
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val effectiveQueue = remember(queue, currentTrack) {
        if (queue.isNotEmpty()) queue else listOfNotNull(currentTrack)
    }
    val safeIndex = if (effectiveQueue.isEmpty()) {
        0
    } else {
        currentIndex.coerceIn(0, effectiveQueue.lastIndex)
    }
    val queueSize = effectiveQueue.size
    val loops = repeatMode == RepeatMode.ALL && queueSize > 1
    val canGoPrevious = queueSize > 1 && (loops || safeIndex > 0)
    val canGoNext = queueSize > 1 && (loops || safeIndex < queueSize - 1)

    val latestCanPrev by rememberUpdatedState(canGoPrevious)
    val latestCanNext by rememberUpdatedState(canGoNext)
    val latestOnPrev by rememberUpdatedState(onSkipPrevious)
    val latestOnNext by rememberUpdatedState(onSkipNext)
    val latestSafeIndex by rememberUpdatedState(safeIndex)

    val stackPosition = remember { Animatable(safeIndex.toFloat()) }
    var lastHandledIndex by remember { mutableIntStateOf(safeIndex) }
    var isInternalTransition by remember { mutableStateOf(false) }

    val stackSpring = remember {
        spring<Float>(
            dampingRatio = STACK_SPRING_DAMPING,
            stiffness = STACK_SPRING_STIFFNESS
        )
    }

    LaunchedEffect(safeIndex, queueSize) {
        if (isInternalTransition) {
            isInternalTransition = false
            lastHandledIndex = safeIndex
            return@LaunchedEffect
        }
        val prevIdx = lastHandledIndex
        lastHandledIndex = safeIndex
        if (reducedMotion || queueSize <= 1) {
            stackPosition.snapTo(safeIndex.toFloat())
            return@LaunchedEffect
        }
        if (loops && prevIdx == queueSize - 1 && safeIndex == 0) {
            stackPosition.snapTo(-1f)
            stackPosition.animateTo(0f, stackSpring)
        } else if (loops && prevIdx == 0 && safeIndex == queueSize - 1) {
            stackPosition.snapTo(queueSize.toFloat())
            stackPosition.animateTo((queueSize - 1).toFloat(), stackSpring)
        } else if (stackPosition.value != safeIndex.toFloat()) {
            stackPosition.animateTo(safeIndex.toFloat(), stackSpring)
        }
    }

    val frontCardSize = (maxArtHeightDp - 110.dp).coerceIn(130.dp, 216.dp)
    val frontCardSizePx = with(density) { frontCardSize.toPx() }
    val peekStepPx = with(density) { 28.dp.toPx() }
    val dragStepPx = with(density) { 140.dp.toPx() }
    val cornerRadius = extras.cardRadius
    val decodePx = with(density) { frontCardSize.roundToPx() }.coerceIn(256, maxArtworkPx)

    val centerCardIndex by remember(queueSize) {
        derivedStateOf {
            if (queueSize <= 1) 0 else stackPosition.value.roundToInt()
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("now_playing_stacked_artwork")
                .pointerInput(queueSize, loops, reducedMotion, swipeToSkipEnabled) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!swipeToSkipEnabled || queueSize <= 1) return@awaitEachGesture

                        val downPos = down.position
                        var axisLockedVertical = false
                        var decided = false
                        val startPos = stackPosition.value
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, downPos)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                break
                            }
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val totalDx = change.position.x - downPos.x
                            val totalDy = change.position.y - downPos.y

                            if (!decided) {
                                val absX = abs(totalDx)
                                val absY = abs(totalDy)
                                if (absX > touchSlop || absY > touchSlop) {
                                    decided = true
                                    axisLockedVertical = absY > absX
                                    if (!axisLockedVertical) {
                                        return@awaitEachGesture
                                    }
                                }
                            }

                            if (axisLockedVertical) {
                                change.consume()
                                val deltaSteps = -totalDy / dragStepPx
                                val minPos = if (latestCanPrev) startPos - 1.15f else startPos - 0.18f
                                val maxPos = if (latestCanNext) startPos + 1.15f else startPos + 0.18f
                                val clamped = (startPos + deltaSteps).coerceIn(minPos, maxPos)
                                scope.launch {
                                    stackPosition.snapTo(clamped)
                                }
                            }
                        }

                        if (!axisLockedVertical) return@awaitEachGesture

                        val vy = velocityTracker.calculateVelocity().y
                        val baseIdx = latestSafeIndex
                        val deltaFromBase = stackPosition.value - baseIdx
                        val commitNext = latestCanNext &&
                            (deltaFromBase >= SWIPE_COMMIT_FRACTION || vy <= -SWIPE_FLING_VELOCITY_PX)
                        val commitPrev = latestCanPrev &&
                            (deltaFromBase <= -SWIPE_COMMIT_FRACTION || vy >= SWIPE_FLING_VELOCITY_PX)

                        scope.launch {
                            when {
                                commitNext -> {
                                    performCreamInkLightHaptic(view, extras.hapticFeedback)
                                    val targetRaw = (baseIdx + 1).toFloat()
                                    val wrappedTarget = if (loops && baseIdx == queueSize - 1) 0 else baseIdx + 1
                                    isInternalTransition = true
                                    latestOnNext()
                                    if (!reducedMotion) {
                                        stackPosition.animateTo(targetRaw, stackSpring)
                                    }
                                    if (wrappedTarget != baseIdx + 1) {
                                        stackPosition.snapTo(wrappedTarget.toFloat())
                                    }
                                }
                                commitPrev -> {
                                    performCreamInkLightHaptic(view, extras.hapticFeedback)
                                    val targetRaw = (baseIdx - 1).toFloat()
                                    val wrappedTarget = if (loops && baseIdx == 0) queueSize - 1 else baseIdx - 1
                                    isInternalTransition = true
                                    latestOnPrev()
                                    if (!reducedMotion) {
                                        stackPosition.animateTo(targetRaw, stackSpring)
                                    }
                                    if (wrappedTarget != baseIdx - 1) {
                                        stackPosition.snapTo(wrappedTarget.toFloat())
                                    }
                                }
                                else -> {
                                    stackPosition.animateTo(baseIdx.toFloat(), stackSpring)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val minSlot = centerCardIndex - MAX_NEIGHBOR_CARDS - 1
            val maxSlot = centerCardIndex + MAX_NEIGHBOR_CARDS + 1

            for (slotPos in minSlot..maxSlot) {
                val targetIndex = when {
                    queueSize == 0 -> -1
                    loops -> ((slotPos % queueSize) + queueSize) % queueSize
                    else -> slotPos
                }
                if (targetIndex !in effectiveQueue.indices) continue
                if (queueSize <= 1 && slotPos != 0) continue

                val track = effectiveQueue[targetIndex]
                val distFromCenterInt = abs(slotPos - centerCardIndex)
                if (distFromCenterInt > MAX_NEIGHBOR_CARDS + 1) continue

                val cardZ = 10f - distFromCenterInt

                key(slotPos, track.uri) {
                    val slotDecodePx = if (distFromCenterInt == 0) decodePx else minOf(192, decodePx)
                    Box(
                        modifier = Modifier
                            .zIndex(cardZ)
                            .size(frontCardSize)
                            .graphicsLayer {
                                val rel = slotPos - stackPosition.value
                                val absRel = abs(rel)
                                val cardAlpha = if (absRel > MAX_NEIGHBOR_CARDS + 0.5f) {
                                    0f
                                } else {
                                    alphaForDistance(absRel)
                                }
                                val scale = 0.92f.pow(absRel)
                                val edgeCompensation = (1f - scale) * (frontCardSizePx * 0.5f)
                                val yOffsetPx = sign(rel) * (edgeCompensation + absRel * peekStepPx)
                                translationY = yOffsetPx
                                scaleX = scale
                                scaleY = scale
                                alpha = cardAlpha
                            }
                            .then(
                                if (extras.enableShadows && distFromCenterInt <= 1) {
                                    Modifier.shadow(
                                        elevation = if (distFromCenterInt == 0) 10.dp else 4.dp,
                                        shape = RoundedCornerShape(cornerRadius),
                                        ambientColor = colors.shadowTint,
                                        spotColor = colors.shadowTint
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clip(RoundedCornerShape(cornerRadius))
                            .border(
                                width = 1.dp,
                                color = colors.outlineSubtle.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(cornerRadius)
                            )
                    ) {
                        MediaArtworkBox(
                            artworkUri = track.artworkUri,
                            contentDescription = track.title,
                            decodeSizePx = slotDecodePx,
                            cornerRadius = cornerRadius,
                            audioTrackUri = track.uri,
                            audioSizeBytes = track.sizeBytes,
                            audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Left / Right navigation arrows on the front card edges
            if (queueSize > 1) {
                Box(
                    modifier = Modifier
                        .zIndex(20f)
                        .size(frontCardSize)
                ) {
                    if (canGoPrevious) {
                        IconButton(
                            onClick = {
                                performCreamInkLightHaptic(view, extras.hapticFeedback)
                                onSkipPrevious()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 6.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                                .testTag("stacked_cards_prev_btn")
                        ) {
                            Icon(
                                imageVector = YoruneIcons.SkipPrevious,
                                contentDescription = "Previous track",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (canGoNext) {
                        IconButton(
                            onClick = {
                                performCreamInkLightHaptic(view, extras.hapticFeedback)
                                onSkipNext()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 6.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                                .testTag("stacked_cards_next_btn")
                        ) {
                            Icon(
                                imageVector = YoruneIcons.SkipNext,
                                contentDescription = "Next track",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = creamInkCardBorder(),
            modifier = Modifier.testTag("stacked_cards_counter_pill")
        ) {
            Text(
                text = if (queueSize <= 1) "1 / 1" else "${safeIndex + 1} / $queueSize",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

private fun alphaForDistance(absRel: Float): Float {
    val stops = floatArrayOf(1.0f, 0.75f, 0.55f, 0.35f, 0.20f, 0.0f)
    val clamped = absRel.coerceIn(0f, 5f)
    val lo = clamped.toInt().coerceIn(0, 4)
    val hi = (lo + 1).coerceIn(0, 5)
    val frac = clamped - lo
    return lerp(stops[lo], stops[hi], frac)
}
