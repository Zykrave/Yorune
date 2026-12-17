package com.zykrave.yorune.ui.theme

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zykrave.yorune.ui.common.MediaArtworkBox
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Centralized Cream Ink motion choreography:
 * - Spring transitions (~0.85 damping) for screens, sheets, and shared-element bounds.
 * - 200-300 ms fade tweens scaled by the user's animation-speed setting.
 * - Simple fades only when Reduced Motion is enabled.
 */
object CreamInkMotion {
    const val SPRING_DAMPING: Float = 0.85f
    const val DEFAULT_FADE_MS: Int = 240
    const val PARALLAX_FACTOR: Float = 0.5f

    fun clampedSpeed(animationSpeed: Float): Float = animationSpeed.coerceIn(0.25f, 2.0f)

    fun scaledDurationMs(baseMs: Int, animationSpeed: Float): Int {
        val speed = clampedSpeed(animationSpeed)
        return (baseMs / speed).roundToInt().coerceIn(90, 600)
    }

    fun <T> screenSpring(animationSpeed: Float, visibilityThreshold: T? = null): SpringSpec<T> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = SPRING_DAMPING,
            stiffness = Spring.StiffnessMediumLow * speed * speed,
            visibilityThreshold = visibilityThreshold
        )
    }

    fun <T> sheetSpring(animationSpeed: Float, visibilityThreshold: T? = null): SpringSpec<T> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = SPRING_DAMPING,
            stiffness = Spring.StiffnessMediumLow * speed * speed,
            visibilityThreshold = visibilityThreshold
        )
    }

    fun <T> movementSpring(animationSpeed: Float, visibilityThreshold: T? = null): SpringSpec<T> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = SPRING_DAMPING,
            stiffness = Spring.StiffnessMedium * speed * speed,
            visibilityThreshold = visibilityThreshold
        )
    }

    val spinEasing: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val flipEasing: Easing = FastOutSlowInEasing

    fun pressSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.80f,
            stiffness = 800f * speed * speed
        )
    }

    fun releaseSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.55f,
            stiffness = 320f * speed * speed
        )
    }

    fun wiggleSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.25f,
            stiffness = 250f * speed * speed
        )
    }

    fun gearSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.50f,
            stiffness = 120f * speed * speed
        )
    }

    fun tiltSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.45f,
            stiffness = 300f * speed * speed
        )
    }

    fun bounceSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.40f,
            stiffness = 400f * speed * speed
        )
    }

    fun nudgeSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.50f,
            stiffness = 350f * speed * speed
        )
    }

    fun navHopSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.45f,
            stiffness = 360f * speed * speed
        )
    }

    fun playPauseSpring(animationSpeed: Float): SpringSpec<Float> {
        val speed = clampedSpeed(animationSpeed)
        return spring(
            dampingRatio = 0.72f,
            stiffness = 440f * speed * speed
        )
    }

    val burstEasing: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> fadeTween(animationSpeed: Float, baseMs: Int = DEFAULT_FADE_MS): TweenSpec<T> {
        return tween(durationMillis = scaledDurationMs(baseMs, animationSpeed))
    }

    fun overlayEnter(
        animationSpeed: Float,
        reducedMotion: Boolean,
        slideUpFraction: Float = 0.04f
    ): EnterTransition {
        val fade = fadeIn(animationSpec = fadeTween(animationSpeed, baseMs = 240))
        if (reducedMotion || slideUpFraction <= 0f) return fade
        return fade + slideInVertically(
            animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
            initialOffsetY = { (it * slideUpFraction).roundToInt() }
        )
    }

    fun overlayExit(
        animationSpeed: Float,
        reducedMotion: Boolean,
        slideDownFraction: Float = 0.03f
    ): ExitTransition {
        val fade = fadeOut(animationSpec = fadeTween(animationSpeed, baseMs = 200))
        if (reducedMotion || slideDownFraction <= 0f) return fade
        return fade + slideOutVertically(
            animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
            targetOffsetY = { (it * slideDownFraction).roundToInt() }
        )
    }

    fun tabTransform(animationSpeed: Float): ContentTransform {
        return fadeIn(animationSpec = fadeTween(animationSpeed, baseMs = 200)) togetherWith
            fadeOut(animationSpec = fadeTween(animationSpeed, baseMs = 180))
    }

    @OptIn(ExperimentalSharedTransitionApi::class)
    fun boundsTransform(animationSpeed: Float, reducedMotion: Boolean): BoundsTransform {
        return BoundsTransform { _: Rect, _: Rect ->
            if (reducedMotion) {
                fadeTween(animationSpeed, baseMs = 220)
            } else {
                screenSpring(animationSpeed, visibilityThreshold = Rect.VisibilityThreshold)
            }
        }
    }

    fun drillInTransform(
        isForward: Boolean,
        animationSpeed: Float,
        reducedMotion: Boolean
    ): ContentTransform {
        val enterFade = fadeIn(animationSpec = fadeTween(animationSpeed, baseMs = 240))
        val exitFade = fadeOut(animationSpec = fadeTween(animationSpeed, baseMs = 200))
        if (reducedMotion) {
            return enterFade togetherWith exitFade
        }
        val sign = if (isForward) 1 else -1
        return (enterFade + slideInHorizontally(
            animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
            initialOffsetX = { (it * 0.09f * sign).roundToInt() }
        )) togetherWith (exitFade + slideOutHorizontally(
            animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
            targetOffsetX = { (-it * 0.05f * sign).roundToInt() }
        ))
    }

    fun overlayEnterEnhanced(animationSpeed: Float): EnterTransition {
        return fadeIn(animationSpec = fadeTween(animationSpeed, baseMs = 220)) +
            scaleIn(
                initialScale = 0.94f,
                transformOrigin = TransformOrigin.Center,
                animationSpec = screenSpring(animationSpeed)
            ) +
            slideInVertically(
                animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
                initialOffsetY = { (it * 0.05f).roundToInt() }
            )
    }

    fun overlayExitEnhanced(animationSpeed: Float): ExitTransition {
        val exitMs = scaledDurationMs(160, animationSpeed)
        return fadeOut(animationSpec = tween(durationMillis = exitMs)) +
            scaleOut(
                targetScale = 0.97f,
                transformOrigin = TransformOrigin.Center,
                animationSpec = tween(durationMillis = exitMs, easing = FastOutSlowInEasing)
            )
    }

    fun tabTransformEnhanced(directionSign: Int, animationSpeed: Float): ContentTransform {
        val delayMs = (60 / clampedSpeed(animationSpeed)).roundToInt().coerceIn(20, 150)
        val enterFade = fadeIn(
            animationSpec = tween(
                durationMillis = scaledDurationMs(220, animationSpeed),
                delayMillis = delayMs
            )
        )
        val enterScale = scaleIn(
            initialScale = 0.96f,
            transformOrigin = TransformOrigin.Center,
            animationSpec = screenSpring(animationSpeed)
        )
        val enter = if (directionSign == 0) {
            enterFade + enterScale
        } else {
            enterFade + enterScale + slideInHorizontally(
                animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
                initialOffsetX = { (it * 0.06f * directionSign).roundToInt() }
            )
        }
        val exit = fadeOut(animationSpec = fadeTween(animationSpeed, baseMs = 120))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = null
        )
    }

    fun drillInTransformEnhanced(
        isForward: Boolean,
        animationSpeed: Float
    ): ContentTransform {
        val sign = if (isForward) 1 else -1
        val enterScaleStart = if (isForward) 0.97f else 0.98f
        val exitScaleEnd = if (isForward) 0.98f else 0.97f
        val enter = fadeIn(animationSpec = fadeTween(animationSpeed, baseMs = 240)) +
            scaleIn(
                initialScale = enterScaleStart,
                transformOrigin = TransformOrigin.Center,
                animationSpec = screenSpring(animationSpeed)
            ) +
            slideInHorizontally(
                animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
                initialOffsetX = { (it * 0.12f * sign).roundToInt() }
            )
        val exit = fadeOut(animationSpec = fadeTween(animationSpeed, baseMs = 180)) +
            scaleOut(
                targetScale = exitScaleEnd,
                transformOrigin = TransformOrigin.Center,
                animationSpec = screenSpring(animationSpeed)
            ) +
            slideOutHorizontally(
                animationSpec = screenSpring(animationSpeed, visibilityThreshold = IntOffset.VisibilityThreshold),
                targetOffsetX = { (-it * 0.06f * sign).roundToInt() }
            )
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = null
        )
    }

    fun drillInTransformSoft(animationSpeed: Float): ContentTransform {
        val enterFade = fadeIn(animationSpec = fadeTween(animationSpeed, baseMs = 260))
        val exitFade = fadeOut(animationSpec = fadeTween(animationSpeed, baseMs = 220))
        return ContentTransform(
            targetContentEnter = enterFade,
            initialContentExit = exitFade,
            sizeTransform = null
        )
    }
}

/**
 * Staggered player reveal driven strictly in [graphicsLayer] from [progress] inside `[start, end]`,
 * causing zero recompositions per frame and returning exact identity at progress >= end.
 */
fun Modifier.yorunePlayerReveal(
    progress: () -> Float,
    start: Float,
    end: Float,
    rise: Dp = 16.dp,
    startScale: Float = 1f
): Modifier = graphicsLayer {
    val span = (end - start).coerceAtLeast(0.0001f)
    val raw = ((progress() - start) / span).coerceIn(0f, 1f)
    if (raw >= 1f) {
        alpha = 1f
        translationY = 0f
        scaleX = 1f
        scaleY = 1f
    } else {
        val local = FastOutSlowInEasing.transform(raw)
        alpha = local
        translationY = (1f - local) * rise.toPx()
        val scale = startScale + (1f - startScale) * local
        scaleX = scale
        scaleY = scale
    }
}

internal enum class YoruneItemEntranceMode {
    NONE,
    FIRST_OPEN,
    SCROLL
}

/**
 * Coordinates two-level Lazy item entrances (first open staggered reveal and scroll-in reveals)
 * for a single list. [initialDone] survives tab switches and rotation via [rememberSaveable],
 * while [seenKeys] prevents re-animating already presented items on refreshes.
 */
@Stable
class YoruneItemEntranceState internal constructor(
    private val initialDoneState: MutableState<Boolean>,
    internal var isScrolling: () -> Boolean
) {
    private val seenKeys = HashSet<Any>()
    private val scrollStartTimesMs = ArrayDeque<Long>()
    internal val firstItemSeenFlow = MutableStateFlow(false)

    var initialDone: Boolean
        get() = initialDoneState.value
        internal set(value) {
            initialDoneState.value = value
        }

    internal fun decideModeForNewItem(
        itemKey: Any,
        index: Int,
        firstOpenEnabled: Boolean,
        scrollEnabled: Boolean
    ): YoruneItemEntranceMode {
        firstItemSeenFlow.value = true
        if (!seenKeys.add(itemKey)) return YoruneItemEntranceMode.NONE
        if (firstOpenEnabled && !initialDone && index in 0 until 14) {
            return YoruneItemEntranceMode.FIRST_OPEN
        }
        if (scrollEnabled && initialDone && isScrolling()) {
            val now = SystemClock.uptimeMillis()
            while (scrollStartTimesMs.isNotEmpty() && now - scrollStartTimesMs.first() > 150L) {
                scrollStartTimesMs.removeFirst()
            }
            if (scrollStartTimesMs.size < 8) {
                scrollStartTimesMs.addLast(now)
                return YoruneItemEntranceMode.SCROLL
            }
        }
        return YoruneItemEntranceMode.NONE
    }
}

@Composable
fun rememberYoruneItemEntranceState(
    listKey: Any,
    isScrolling: () -> Boolean
): YoruneItemEntranceState {
    val extras = LocalYoruneExtras.current
    val initialDoneState = rememberSaveable(listKey) { mutableStateOf(false) }
    val state = remember(listKey) {
        YoruneItemEntranceState(
            initialDoneState = initialDoneState,
            isScrolling = isScrolling
        )
    }
    state.isScrolling = isScrolling
    if (extras.motionItemEntranceOn && !state.initialDone) {
        LaunchedEffect(state) {
            val scrollWatcher = launch {
                snapshotFlow { state.isScrolling() }.first { it }
                state.initialDone = true
            }
            try {
                state.firstItemSeenFlow.first { it }
                delay(CreamInkMotion.scaledDurationMs(600, extras.animationSpeed).toLong())
                state.initialDone = true
            } finally {
                scrollWatcher.cancel()
            }
        }
    }
    return state
}

/**
 * Outermost graphicsLayer-only item entrance modifier. Runs at most once per [itemKey] and snaps
 * cleanly to identity upon cancellation so no item is ever left hidden or offset.
 */
fun Modifier.yoruneItemEntrance(
    state: YoruneItemEntranceState,
    itemKey: Any,
    index: Int
): Modifier = composed {
    val extras = LocalYoruneExtras.current
    val firstOpenEnabled = extras.motionItemEntranceOn
    val scrollEnabled = extras.motionItemEntranceOnScrollOn
    if (!firstOpenEnabled && !scrollEnabled) {
        return@composed this
    }

    val mode = remember(state, itemKey) {
        state.decideModeForNewItem(
            itemKey = itemKey,
            index = index,
            firstOpenEnabled = firstOpenEnabled,
            scrollEnabled = scrollEnabled
        )
    }
    if (mode == YoruneItemEntranceMode.NONE) {
        return@composed this
    }

    val progress = remember(state, itemKey) { Animatable(0f) }
    val speed = extras.animationSpeed
    LaunchedEffect(state, itemKey) {
        try {
            if (mode == YoruneItemEntranceMode.FIRST_OPEN) {
                val delayMs = ((index * 35) / CreamInkMotion.clampedSpeed(speed))
                    .roundToInt()
                    .coerceIn(0, 400)
                    .toLong()
                if (delayMs > 0L) delay(delayMs)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = CreamInkMotion.screenSpring(speed)
                )
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = CreamInkMotion.scaledDurationMs(200, speed),
                        easing = FastOutSlowInEasing
                    )
                )
            }
        } finally {
            withContext(NonCancellable) {
                progress.snapTo(1f)
            }
        }
    }

    this.graphicsLayer {
        val t = progress.value
        if (t >= 1f && mode == YoruneItemEntranceMode.SCROLL) {
            alpha = 1f
            translationY = 0f
            scaleX = 1f
            scaleY = 1f
        } else if (mode == YoruneItemEntranceMode.FIRST_OPEN) {
            alpha = t.coerceIn(0f, 1f)
            translationY = (1f - t) * 18.dp.toPx()
            val scale = 0.96f + 0.04f * t
            scaleX = scale
            scaleY = scale
        } else {
            alpha = t.coerceIn(0f, 1f)
            translationY = (1f - t) * 20.dp.toPx()
        }
    }
}

/**
 * One-time opening progress `[0f..1f]` keyed by [listKey] (survives tab switches and rotation via
 * [rememberSaveable]). Waits until [hasItems] is true before playing once, and snaps cleanly to
 * `1f` on cancellation. Zero [LaunchedEffect] or [Animatable] work when [enabled] is false or after playback.
 */
@Composable
fun rememberYoruneOpeningProgress(
    listKey: Any,
    enabled: Boolean,
    hasItems: Boolean = true
): () -> Float {
    if (!enabled) {
        return { 1f }
    }
    val extras = LocalYoruneExtras.current
    var played by rememberSaveable(listKey) { mutableStateOf(false) }
    val allowOpening = remember(listKey, enabled) { !played }
    if (!allowOpening) {
        return { 1f }
    }

    val progress = remember(listKey, enabled) { Animatable(0f) }
    if (hasItems) {
        LaunchedEffect(listKey, enabled) {
            played = true
            try {
                val durationMs = (700 / CreamInkMotion.clampedSpeed(extras.animationSpeed))
                    .roundToInt()
                    .coerceIn(200, 1400)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = FastOutSlowInEasing
                    )
                )
            } finally {
                withContext(NonCancellable) {
                    progress.snapTo(1f)
                }
            }
        }
    }
    return { progress.value }
}

private fun GraphicsLayerScope.applyYoruneEdgeFade(
    itemTop: Float,
    itemHeight: Float,
    visibleTop: Float,
    visibleBottom: Float,
    strength: Int
) {
    val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(1f)
    val baseZone = minOf(120.dp.toPx(), visibleHeight * 0.25f)
    val zone = maxOf(baseZone, itemHeight * 0.60f).coerceAtLeast(1f)
    val centerY = itemTop + itemHeight * 0.5f
    val nearestDist = minOf(centerY - visibleTop, visibleBottom - centerY)
    val rawEdge = ((zone - nearestDist) / zone).coerceIn(0f, 1f)
    if (rawEdge <= 0f) {
        alpha = 1f
        scaleX = 1f
        scaleY = 1f
        translationX = 0f
        return
    }
    val edge = rawEdge * rawEdge * (3f - 2f * rawEdge)
    val minAlpha: Float
    val minScale: Float
    val maxSwayDp: Float
    when (strength) {
        0 -> {
            minAlpha = 0.60f
            minScale = 0.97f
            maxSwayDp = 4f
        }
        2 -> {
            minAlpha = 0.15f
            minScale = 0.90f
            maxSwayDp = 12f
        }
        else -> {
            minAlpha = 0.35f
            minScale = 0.94f
            maxSwayDp = 8f
        }
    }
    alpha = (1f + (minAlpha - 1f) * edge).coerceIn(minAlpha, 1f)
    val scale = 1f + (minScale - 1f) * edge
    scaleX = scale
    scaleY = scale
    transformOrigin = TransformOrigin.Center
    translationX = sin(centerY / 90.dp.toPx()) * maxSwayDp.dp.toPx() * edge
}

/**
 * Water-like edge fade/scale/sway applied purely in [graphicsLayer] for [LazyListState] items.
 * Does nothing at all (no graphicsLayer) when `motionEdgeFadeOn` or [enabled] is false.
 */
@Composable
fun Modifier.yoruneEdgeFade(
    itemKey: Any,
    listState: LazyListState,
    enabled: Boolean = true
): Modifier {
    val extras = LocalYoruneExtras.current
    if (!enabled || !extras.motionEdgeFadeOn) return this
    val strength = extras.edgeFadeStrength
    return this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val items = layoutInfo.visibleItemsInfo
        for (i in items.indices) {
            val info = items[i]
            if (info.key == itemKey) {
                applyYoruneEdgeFade(
                    itemTop = info.offset.toFloat(),
                    itemHeight = info.size.toFloat(),
                    visibleTop = (layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding).toFloat(),
                    visibleBottom = (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding).toFloat(),
                    strength = strength
                )
                break
            }
        }
    }
}

/**
 * Water-like edge fade/scale/sway applied purely in [graphicsLayer] for [LazyGridState] items.
 * Does nothing at all (no graphicsLayer) when `motionEdgeFadeOn` or [enabled] is false.
 */
@Composable
fun Modifier.yoruneEdgeFade(
    itemKey: Any,
    gridState: LazyGridState,
    enabled: Boolean = true
): Modifier {
    val extras = LocalYoruneExtras.current
    if (!enabled || !extras.motionEdgeFadeOn) return this
    val strength = extras.edgeFadeStrength
    return this.graphicsLayer {
        val layoutInfo = gridState.layoutInfo
        val items = layoutInfo.visibleItemsInfo
        for (i in items.indices) {
            val info = items[i]
            if (info.key == itemKey) {
                applyYoruneEdgeFade(
                    itemTop = info.offset.y.toFloat(),
                    itemHeight = info.size.height.toFloat(),
                    visibleTop = (layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding).toFloat(),
                    visibleBottom = (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding).toFloat(),
                    strength = strength
                )
                break
            }
        }
    }
}

/**
 * Subtle spring press-scale modifier driven by [InteractionSource] and read strictly inside
 * [graphicsLayer] so pressing never triggers recomposition. Disabled when Reduced Motion,
 * Complex Animations off, or Low Performance mode is active.
 */
@Composable
fun Modifier.yorunePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.92f,
    enabled: Boolean = true
): Modifier {
    val extras = LocalYoruneExtras.current
    val allowMotion = !extras.reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
    if (!allowMotion) return this
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressing = enabled && isPressed
    val scale by animateFloatAsState(
        targetValue = if (pressing) pressedScale else 1f,
        animationSpec = if (pressing) {
            CreamInkMotion.pressSpring(extras.animationSpeed)
        } else {
            CreamInkMotion.releaseSpring(extras.animationSpeed)
        },
        label = "yorune_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

enum class YoruneIconMotion {
    NONE,
    SPIN,
    GEAR,
    WIGGLE,
    TILT,
    BOUNCE,
    NUDGE_LEFT,
    NUDGE_RIGHT,
    FLIP
}

/**
 * Fires a smooth, continuous spring/eased press micro-motion (or continuous spin while
 * [continuousSpin] is true) on the icon glyph only, driven strictly in [graphicsLayer]
 * so animations never trigger recomposition.
 */
@Composable
fun Modifier.yoruneIconMotion(
    interactionSource: InteractionSource,
    motion: YoruneIconMotion,
    continuousSpin: Boolean = false
): Modifier {
    val extras = LocalYoruneExtras.current
    val allowMotion = !extras.reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
    if (!allowMotion || (motion == YoruneIconMotion.NONE && !continuousSpin)) {
        return this
    }

    val localDensity = LocalDensity.current
    val offsetPx = with(localDensity) { 5.dp.toPx() }
    val speed = CreamInkMotion.clampedSpeed(extras.animationSpeed)

    val rotZ = remember { Animatable(0f) }
    val rotY = remember { Animatable(0f) }
    val transX = remember { Animatable(0f) }
    val transY = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }

    LaunchedEffect(continuousSpin, allowMotion, speed) {
        if (continuousSpin) {
            rotY.snapTo(0f)
            transX.snapTo(0f)
            transY.snapTo(0f)
            scale.snapTo(1f)
            while (isActive) {
                val start = rotZ.value % 360f
                rotZ.snapTo(start)
                rotZ.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(
                        durationMillis = CreamInkMotion.scaledDurationMs(950, speed),
                        easing = LinearEasing
                    )
                )
            }
        } else {
            val current = rotZ.value % 360f
            if (current > 1f) {
                rotZ.snapTo(current)
                rotZ.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(
                        durationMillis = CreamInkMotion.scaledDurationMs(260, speed),
                        easing = CreamInkMotion.spinEasing
                    )
                )
            }
            rotZ.snapTo(0f)
        }
    }

    LaunchedEffect(interactionSource, motion, allowMotion, continuousSpin, speed, offsetPx) {
        if (continuousSpin || motion == YoruneIconMotion.NONE) return@LaunchedEffect
        var activeJob: Job? = null
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                activeJob?.cancel()
                activeJob = this@LaunchedEffect.launch {
                    when (motion) {
                        YoruneIconMotion.NONE -> Unit
                        YoruneIconMotion.SPIN -> {
                            val start = rotZ.value % 360f
                            rotZ.snapTo(start)
                            rotZ.animateTo(
                                targetValue = 360f,
                                animationSpec = tween(
                                    durationMillis = CreamInkMotion.scaledDurationMs(500, speed),
                                    easing = CreamInkMotion.spinEasing
                                )
                            )
                            rotZ.snapTo(0f)
                        }
                        YoruneIconMotion.GEAR -> {
                            val start = rotZ.value % 360f
                            rotZ.snapTo(start)
                            rotZ.animateTo(
                                targetValue = 360f,
                                animationSpec = CreamInkMotion.gearSpring(speed)
                            )
                            rotZ.snapTo(0f)
                        }
                        YoruneIconMotion.WIGGLE -> {
                            rotZ.animateTo(
                                targetValue = 0f,
                                animationSpec = CreamInkMotion.wiggleSpring(speed),
                                initialVelocity = 380f * speed
                            )
                        }
                        YoruneIconMotion.TILT -> {
                            coroutineScope {
                                launch {
                                    rotZ.animateTo(
                                        targetValue = 0f,
                                        animationSpec = CreamInkMotion.tiltSpring(speed),
                                        initialVelocity = -490f * speed
                                    )
                                }
                                scale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = CreamInkMotion.tiltSpring(speed),
                                    initialVelocity = 2.8f * speed
                                )
                            }
                        }
                        YoruneIconMotion.BOUNCE -> {
                            transY.animateTo(
                                targetValue = 0f,
                                animationSpec = CreamInkMotion.bounceSpring(speed),
                                initialVelocity = -offsetPx * 37f * speed
                            )
                        }
                        YoruneIconMotion.NUDGE_LEFT -> {
                            transX.animateTo(
                                targetValue = 0f,
                                animationSpec = CreamInkMotion.nudgeSpring(speed),
                                initialVelocity = -offsetPx * 41f * speed
                            )
                        }
                        YoruneIconMotion.NUDGE_RIGHT -> {
                            transX.animateTo(
                                targetValue = 0f,
                                animationSpec = CreamInkMotion.nudgeSpring(speed),
                                initialVelocity = offsetPx * 41f * speed
                            )
                        }
                        YoruneIconMotion.FLIP -> {
                            val start = rotY.value % 180f
                            rotY.snapTo(start)
                            rotY.animateTo(
                                targetValue = 180f,
                                animationSpec = tween(
                                    durationMillis = CreamInkMotion.scaledDurationMs(400, speed),
                                    easing = CreamInkMotion.flipEasing
                                )
                            )
                            rotY.snapTo(0f)
                        }
                    }
                }
            }
        }
    }

    return this.graphicsLayer {
        rotationZ = rotZ.value
        rotationY = rotY.value
        translationX = transX.value
        translationY = transY.value
        scaleX = scale.value
        scaleY = scale.value
        if (rotY.value != 0f) {
            cameraDistance = 12f * density
        }
    }
}

/**
 * Shared favorite heart icon with smooth tint transition and a spring pop when toggled
 * from false to true after initial composition. Suppressed when Reduced Motion is enabled.
 */
@Composable
fun YoruneFavoriteIcon(
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    tintOff: Color = LocalYoruneColors.current.mutedText,
    contentDescription: String? = if (isFavorite) "Remove from favorites" else "Add to favorites",
    itemKey: Any? = null
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val targetTint = if (isFavorite) colors.redSpark else tintOff
    val allowBurst = !extras.reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
    val sparkColor = colors.redSpark

    val popScale = remember(itemKey) { Animatable(1f) }
    val burstProgress = remember(itemKey) { Animatable(0f) }
    val colorAnim = remember(itemKey) { Animatable(targetTint) }
    var previousFavorite by remember(itemKey) { mutableStateOf(isFavorite) }

    LaunchedEffect(itemKey, isFavorite, targetTint, extras.reducedMotion, allowBurst, extras.animationSpeed) {
        val changedToFavorite = !previousFavorite && isFavorite
        val changed = previousFavorite != isFavorite
        previousFavorite = isFavorite

        if (extras.reducedMotion) {
            colorAnim.snapTo(targetTint)
            popScale.snapTo(1f)
            burstProgress.snapTo(0f)
            return@LaunchedEffect
        }

        if (changed) {
            launch {
                colorAnim.animateTo(
                    targetValue = targetTint,
                    animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 180)
                )
            }
            if (changedToFavorite) {
                if (allowBurst) {
                    launch {
                        burstProgress.snapTo(0f)
                        burstProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = CreamInkMotion.scaledDurationMs(450, extras.animationSpeed),
                                easing = CreamInkMotion.burstEasing
                            )
                        )
                        burstProgress.snapTo(0f)
                    }
                } else {
                    burstProgress.snapTo(0f)
                }
                popScale.snapTo(1f)
                popScale.animateTo(
                    targetValue = 1.25f,
                    animationSpec = CreamInkMotion.movementSpring(extras.animationSpeed)
                )
                popScale.animateTo(
                    targetValue = 1f,
                    animationSpec = CreamInkMotion.movementSpring(extras.animationSpeed)
                )
            } else {
                popScale.snapTo(1f)
                burstProgress.snapTo(0f)
            }
        } else {
            colorAnim.snapTo(targetTint)
        }
    }

    val painter = rememberVectorPainter(
        image = if (isFavorite) YoruneIcons.FavoriteFilled else YoruneIcons.FavoriteBorder
    )
    val semanticsMod = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(semanticsMod)
            .drawBehind {
                val p = burstProgress.value
                if (allowBurst && p > 0f && p < 1f) {
                    val alpha = (1f - p).coerceIn(0f, 1f)
                    val baseRadius = size.minDimension * 0.5f
                    val ringRadius = baseRadius * (1f + 0.8f * p)
                    val ringStroke = (1.5.dp.toPx() * (1f - 0.55f * p)).coerceAtLeast(0.5.dp.toPx())
                    drawCircle(
                        color = sparkColor.copy(alpha = alpha * 0.85f),
                        radius = ringRadius,
                        style = Stroke(width = ringStroke)
                    )
                    val dotTravel = baseRadius + 10.dp.toPx() * p
                    val dotRadius = (2.2.dp.toPx() * (1f - 0.45f * p)).coerceAtLeast(0.75.dp.toPx())
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    for (i in 0 until 6) {
                        val angleRad = (i * 60.0 - 30.0) * (PI / 180.0)
                        val dx = cx + (cos(angleRad) * dotTravel).toFloat()
                        val dy = cy + (sin(angleRad) * dotTravel).toFloat()
                        drawCircle(
                            color = sparkColor.copy(alpha = alpha),
                            radius = dotRadius,
                            center = Offset(dx, dy)
                        )
                    }
                }
            }
            .graphicsLayer {
                val s = if (extras.reducedMotion) 1f else popScale.value
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                with(painter) {
                    draw(
                        size = size,
                        colorFilter = ColorFilter.tint(colorAnim.value)
                    )
                }
            }
    )
}

/**
 * Shared Play/Pause glyph that rotates and scales softly on state change (never on first
 * composition), falling back to an instant swap when reduced motion or low performance is active.
 */
@Composable
fun YoruneAnimatedPlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    playIcon: ImageVector = YoruneIcons.PlaySolid,
    pauseIcon: ImageVector = YoruneIcons.PauseSolid
) {
    val extras = LocalYoruneExtras.current
    val allowMotion = !extras.reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
    if (!allowMotion) {
        Icon(
            imageVector = if (isPlaying) pauseIcon else playIcon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier
        )
        return
    }

    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            fadeIn(
                animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 200)
            ) togetherWith fadeOut(
                animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 170)
            )
        },
        label = "yorune_play_pause_icon"
    ) { playing ->
        val springSpec = CreamInkMotion.playPauseSpring(extras.animationSpeed)
        val glyphScale by transition.animateFloat(
            transitionSpec = { springSpec },
            label = "play_pause_scale"
        ) { state ->
            when (state) {
                EnterExitState.PreEnter -> 0.6f
                EnterExitState.Visible -> 1.0f
                EnterExitState.PostExit -> 0.6f
            }
        }
        val glyphRotation by transition.animateFloat(
            transitionSpec = { springSpec },
            label = "play_pause_rotation"
        ) { state ->
            when (state) {
                EnterExitState.PreEnter -> 45f
                EnterExitState.Visible -> 0f
                EnterExitState.PostExit -> -45f
            }
        }
        Icon(
            imageVector = if (playing) pauseIcon else playIcon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier.graphicsLayer {
                scaleX = glyphScale
                scaleY = glyphScale
                rotationZ = glyphRotation
            }
        )
    }
}

/**
 * Shuffle icon with smooth tint transition and a TILT + scale pop when toggled ON after
 * initial composition. All animated values are read only in graphicsLayer / drawBehind.
 */
@Composable
fun YoruneAnimatedShuffleIcon(
    shuffleEnabled: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
    contentDescription: String = "Shuffle"
) {
    val extras = LocalYoruneExtras.current
    val allowMotion = !extras.reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
    val speed = CreamInkMotion.clampedSpeed(extras.animationSpeed)
    val targetTint = if (shuffleEnabled) activeColor else inactiveColor

    val colorAnim = remember { Animatable(targetTint) }
    val popScale = remember { Animatable(1f) }
    val tiltRot = remember { Animatable(0f) }
    var prevShuffle by remember { mutableStateOf(shuffleEnabled) }

    LaunchedEffect(shuffleEnabled, targetTint, allowMotion, speed) {
        val turnedOn = !prevShuffle && shuffleEnabled
        val changed = prevShuffle != shuffleEnabled
        prevShuffle = shuffleEnabled

        if (!allowMotion) {
            colorAnim.snapTo(targetTint)
            popScale.snapTo(1f)
            tiltRot.snapTo(0f)
            return@LaunchedEffect
        }

        if (changed) {
            launch {
                colorAnim.animateTo(
                    targetValue = targetTint,
                    animationSpec = CreamInkMotion.fadeTween(speed, baseMs = 180)
                )
            }
            if (turnedOn) {
                launch {
                    tiltRot.animateTo(
                        targetValue = 0f,
                        animationSpec = CreamInkMotion.tiltSpring(speed),
                        initialVelocity = -420f * speed
                    )
                }
                popScale.snapTo(1f)
                popScale.animateTo(1.20f, CreamInkMotion.movementSpring(speed))
                popScale.animateTo(1f, CreamInkMotion.movementSpring(speed))
            }
        } else {
            colorAnim.snapTo(targetTint)
        }
    }

    val painter = rememberVectorPainter(image = YoruneIcons.Shuffle)
    Box(
        modifier = modifier
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
            .graphicsLayer {
                if (allowMotion) {
                    scaleX = popScale.value
                    scaleY = popScale.value
                    rotationZ = tiltRot.value
                }
            }
            .drawBehind {
                with(painter) {
                    draw(size = size, colorFilter = ColorFilter.tint(colorAnim.value))
                }
            }
    )
}

/**
 * Repeat icon with smooth tint transition, scale pop on mode changes, and short crossfade
 * when toggling Repeat One after initial composition.
 */
@Composable
fun YoruneAnimatedRepeatIcon(
    isRepeatOne: Boolean,
    isRepeatActive: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val allowMotion = !extras.reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
    val speed = CreamInkMotion.clampedSpeed(extras.animationSpeed)
    val targetTint = if (isRepeatActive) activeColor else inactiveColor

    val colorAnim = remember { Animatable(targetTint) }
    val popScale = remember { Animatable(1f) }
    var prevState by remember { mutableStateOf(Pair(isRepeatActive, isRepeatOne)) }

    LaunchedEffect(isRepeatActive, isRepeatOne, targetTint, allowMotion, speed) {
        val currentState = Pair(isRepeatActive, isRepeatOne)
        val changed = prevState != currentState
        prevState = currentState

        if (!allowMotion) {
            colorAnim.snapTo(targetTint)
            popScale.snapTo(1f)
            return@LaunchedEffect
        }

        if (changed) {
            launch {
                colorAnim.animateTo(
                    targetValue = targetTint,
                    animationSpec = CreamInkMotion.fadeTween(speed, baseMs = 180)
                )
            }
            popScale.snapTo(1f)
            popScale.animateTo(1.18f, CreamInkMotion.movementSpring(speed))
            popScale.animateTo(1f, CreamInkMotion.movementSpring(speed))
        } else {
            colorAnim.snapTo(targetTint)
        }
    }

    Box(
        modifier = modifier
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
            .graphicsLayer {
                if (allowMotion) {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Crossfade(
            targetState = isRepeatOne,
            animationSpec = if (allowMotion) {
                CreamInkMotion.fadeTween(speed, baseMs = 180)
            } else {
                tween(durationMillis = 0)
            },
            label = "yorune_repeat_icon"
        ) { repeatOne ->
            val painter = rememberVectorPainter(
                image = if (repeatOne) YoruneIcons.RepeatOne else YoruneIcons.Repeat
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        with(painter) {
                            draw(size = size, colorFilter = ColorFilter.tint(colorAnim.value))
                        }
                    }
            )
        }
    }
}

/**
 * Fires a light tactile haptic tick only when the user's Accessibility > Haptic feedback setting is ON.
 */
fun performCreamInkLightHaptic(view: View, enabled: Boolean) {
    if (!enabled) return
    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

@Composable
fun rememberCreamInkHaptic(): () -> Unit {
    val view = LocalView.current
    val enabled by rememberUpdatedState(LocalYoruneExtras.current.hapticFeedback)
    return remember(view) {
        { performCreamInkLightHaptic(view, enabled) }
    }
}

@Composable
fun CreamInkLargeNumeral(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    maxLines: Int = 1,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.displayMedium
) {
    val effectiveStyle = if (text.contains('<')) {
        style.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.4).sp
        )
    } else {
        style
    }
    Text(
        text = text,
        style = effectiveStyle,
        color = color,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
fun CreamInkVerticalEdgeLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalYoruneColors.current.mutedText.copy(alpha = 0.72f)
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.sp,
            lineHeight = 14.sp,
            letterSpacing = 2.6.sp,
            fontWeight = FontWeight.Medium
        ),
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .clearAndSetSemantics {}
            .layout { measurable, constraints ->
                // Swap width/height constraints so the rotated text measures cleanly at the screen edge
                val swapped = constraints.copy(
                    minWidth = constraints.minHeight,
                    maxWidth = constraints.maxHeight,
                    minHeight = constraints.minWidth,
                    maxHeight = constraints.maxWidth
                )
                val placeable = measurable.measure(swapped)
                layout(placeable.height, placeable.width) {
                    placeable.placeWithLayer(
                        x = (placeable.height - placeable.width) / 2,
                        y = (placeable.width - placeable.height) / 2
                    ) {
                        rotationZ = 90f
                    }
                }
            }
    )
}

@Composable
fun CreamInkSparkleMark(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 12.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clearAndSetSemantics {}
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val inner = minOf(w, h) * 0.14f
                val path = Path().apply {
                    moveTo(cx, 0f)
                    quadraticTo(cx + inner * 0.45f, cy - inner * 0.45f, w, cy)
                    quadraticTo(cx + inner * 0.45f, cy + inner * 0.45f, cx, h)
                    quadraticTo(cx - inner * 0.45f, cy + inner * 0.45f, 0f, cy)
                    quadraticTo(cx - inner * 0.45f, cy - inner * 0.45f, cx, 0f)
                    close()
                }
                onDrawBehind {
                    drawPath(path = path, color = color, style = Fill)
                }
            }
    )
}

/**
 * Fine halftone screentone dot pattern cached as a repeating tile ImageShader.
 * Disabled in Low performance mode.
 */
@Composable
fun CreamInkScreentoneOverlay(
    modifier: Modifier = Modifier,
    dotColor: Color = Color.White,
    alpha: Float = 0.07f
) {
    val extras = LocalYoruneExtras.current
    if (extras.isLowPerformance || !extras.enableComplexAnimations) return

    val clampedAlpha = alpha.coerceIn(0.06f, 0.08f)
    val density = LocalDensity.current
    val spacingPx = with(density) { 6.dp.toPx() }.roundToInt().coerceAtLeast(6)
    val radiusPx = with(density) { 0.95.dp.toPx() }.coerceAtLeast(0.8f)

    val tileBitmap = remember(spacingPx, radiusPx, dotColor, clampedAlpha) {
        val tileSize = spacingPx * 2
        val bmp = ImageBitmap(tileSize, tileSize)
        val canvas = Canvas(bmp)
        val paint = Paint().apply {
            color = dotColor.copy(alpha = clampedAlpha)
            isAntiAlias = true
        }
        val half = spacingPx / 2f
        // Staggered 45-degree manga halftone grid tiled seamlessly
        canvas.drawCircle(Offset(half, half), radiusPx, paint)
        canvas.drawCircle(Offset(half + spacingPx, half), radiusPx, paint)
        canvas.drawCircle(Offset(spacingPx.toFloat(), half + spacingPx), radiusPx, paint)
        canvas.drawCircle(Offset(0f, half + spacingPx), radiusPx, paint)
        canvas.drawCircle(Offset(tileSize.toFloat(), half + spacingPx), radiusPx, paint)
        bmp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .drawWithCache {
                val brush = ShaderBrush(
                    ImageShader(
                        image = tileBitmap,
                        tileModeX = TileMode.Repeated,
                        tileModeY = TileMode.Repeated
                    )
                )
                onDrawBehind {
                    drawRect(brush = brush)
                }
            }
    )
}

@Composable
fun CreamInkHeroOverlayIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    motion: YoruneIconMotion = YoruneIconMotion.NONE
) {
    val shape = RoundedCornerShape(LocalYoruneExtras.current.smallRadius)
    val interactionSource = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .yorunePressScale(interactionSource)
            .size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(shape)
                .background(Color(0x7312100E)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(20.dp)
                    .yoruneIconMotion(interactionSource, motion)
            )
        }
    }
}

/**
 * Edge-to-edge wide hero artwork that extends directly under the status bar.
 *
 * - Sharp main artwork (never blurred); falls back to the tonal placeholder with music note icon.
 * - Soft dark scrim at top and bottom (the ONLY gradient allowed in the app) keeping status bar
 *   icons, overlaid controls, and hero titles readable on any artwork in Light, Dark, and AMOLED.
 * - Half-speed scroll parallax (~0.5x) via [graphicsLayer] (zero recompositions), automatically
 *   disabled when Reduced Motion is on or [parallaxEnabled] is false.
 * - Optional cached screentone overlay (only for Statistics header art; disabled in Low perf mode).
 */
@Composable
fun CreamInkImmersiveHeroArtwork(
    artworkUri: String?,
    contentDescription: String,
    heroHeight: Dp,
    modifier: Modifier = Modifier,
    artworkModifier: Modifier = Modifier,
    scrollOffsetPx: () -> Float = { 0f },
    parallaxEnabled: Boolean = true,
    showScreentone: Boolean = false,
    statusBarActive: Boolean = true,
    topScrimAlpha: Float = 0.62f,
    bottomScrimAlpha: Float = 0.80f,
    overlayContent: @Composable BoxScope.() -> Unit = {}
) {
    val extras = LocalYoruneExtras.current
    val effectiveParallax = parallaxEnabled && !extras.reducedMotion && extras.enableComplexAnimations
    val artScaleOn = extras.motionArtScaleOn
    val dynamicHeroCornerShape = remember(artScaleOn, heroHeight) {
        if (!artScaleOn) {
            RectangleShape
        } else {
            object : Shape {
                override fun createOutline(
                    size: Size,
                    layoutDirection: LayoutDirection,
                    density: Density
                ): Outline {
                    val rawOffset = scrollOffsetPx().coerceAtLeast(0f)
                    val heroPx = with(density) { heroHeight.toPx() }.coerceAtLeast(1f)
                    val t = (rawOffset / heroPx).coerceIn(0f, 1f)
                    val radiusPx = with(density) { (12.dp * t).toPx() }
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

    CreamInkHeroStatusBarEffect(active = statusBarActive)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
    ) {
        // Sharp full-bleed hero artwork with ~0.5x scroll parallax via graphicsLayer (no recomposition)
        MediaArtworkBox(
            artworkUri = artworkUri,
            contentDescription = contentDescription,
            isVideo = false,
            cornerRadius = 0.dp,
            decodeSizePx = extras.maxArtworkPx,
            placeholderIconSize = 56.dp,
            modifier = artworkModifier
                .fillMaxSize()
                .graphicsLayer {
                    if (artScaleOn) {
                        val rawOffset = scrollOffsetPx().coerceAtLeast(0f)
                        val heroPx = heroHeight.toPx().coerceAtLeast(1f)
                        val t = (rawOffset / heroPx).coerceIn(0f, 1f)
                        if (effectiveParallax) {
                            translationY = rawOffset * CreamInkMotion.PARALLAX_FACTOR
                        }
                        val scale = 1.04f + (0.88f - 1.04f) * t
                        scaleX = scale
                        scaleY = scale
                        alpha = 1.0f + (0.35f - 1.0f) * t
                        if (t > 0.001f) {
                            shape = dynamicHeroCornerShape
                            clip = true
                        } else {
                            shape = RectangleShape
                            clip = false
                        }
                    } else if (effectiveParallax) {
                        val rawOffset = scrollOffsetPx().coerceAtLeast(0f)
                        translationY = rawOffset * CreamInkMotion.PARALLAX_FACTOR
                        // Slight overscan prevents any gap at top during spring bounce
                        scaleX = 1.04f
                        scaleY = 1.04f
                    }
                }
        )

        // Optional cached halftone screentone dots (Statistics header art only; off in Low perf mode)
        if (showScreentone) {
            CreamInkScreentoneOverlay(
                modifier = Modifier.fillMaxSize(),
                alpha = 0.07f
            )
        }

        // Top soft dark scrim cached in drawWithCache (no per-recomposition gradient allocation)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight * 0.44f)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val brush = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = topScrimAlpha),
                        0.62f to Color.Black.copy(alpha = topScrimAlpha * 0.42f),
                        1.0f to Color.Transparent
                    )
                    onDrawBehind { drawRect(brush = brush) }
                }
        )

        // Bottom soft dark scrim cached in drawWithCache
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight * 0.60f)
                .align(Alignment.BottomCenter)
                .drawWithCache {
                    val brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.42f to Color.Black.copy(alpha = bottomScrimAlpha * 0.52f),
                        1.0f to Color.Black.copy(alpha = bottomScrimAlpha)
                    )
                    onDrawBehind { drawRect(brush = brush) }
                }
        )

        overlayContent()
    }
}
