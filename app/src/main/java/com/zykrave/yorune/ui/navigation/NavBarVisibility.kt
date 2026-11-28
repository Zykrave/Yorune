package com.zykrave.yorune.ui.navigation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Shared app-shell state holder controlling auto-hide visibility of the compact floating
 * bottom navigation bar during vertical scrolling.
 *
 * Animation progress is exposed through [hiddenFraction] (`0f` = visible, `1f` = hidden)
 * so consumers can read it inside `Modifier.graphicsLayer` and `Modifier.offset {}` without
 * triggering per-frame recompositions.
 */
@Stable
class NavBarVisibility(
    private val scope: CoroutineScope,
    initialThresholdPx: Float = 42f,
    initialEnabled: Boolean = true,
    initialReducedMotion: Boolean = false,
    initialAnimationSpeed: Float = 1.0f
) {
    private val hiddenFractionAnimatable = Animatable(0f)
    private var accumulatedDeltaY: Float = 0f
    private var animationJob: Job? = null

    var thresholdPx: Float = initialThresholdPx.coerceAtLeast(1f)
    var reducedMotion: Boolean = initialReducedMotion
    var animationSpeed: Float = initialAnimationSpeed

    /**
     * Vertical distance in pixels that floating chrome (mini-player, FABs, scrim) shifts
     * downward when the navigation bar hides. Zero on expanded/rail layouts.
     */
    var floatingShiftPx: Float by mutableFloatStateOf(0f)

    var enabled: Boolean = initialEnabled
        set(value) {
            field = value
            if (!value) {
                accumulatedDeltaY = 0f
                show()
            }
        }

    var isVisible: Boolean by mutableStateOf(true)
        private set

    /** Discrete interactivity flag: the bar only accepts touches while visible. */
    val isInteractive: Boolean
        get() = isVisible

    /** Continuous animation fraction: `0f` = fully visible, `1f` = fully hidden. */
    val hiddenFraction: Float
        get() = hiddenFractionAnimatable.value

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            handlePostScroll(consumedY = consumed.y, availableY = available.y)
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            handlePostFling(availableVelocityY = available.y)
            return Velocity.Zero
        }
    }

    private fun buildAnimationSpec(): AnimationSpec<Float> {
        val speed = animationSpeed.coerceIn(0.4f, 2.0f)
        val baseDuration = if (reducedMotion) 180f else 250f
        val durationMs = (baseDuration / speed).roundToInt().coerceIn(80, 500)
        return tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
    }

    private fun animateTo(target: Float) {
        val targetVisible = target < 0.5f
        isVisible = targetVisible
        if (!hiddenFractionAnimatable.isRunning && kotlin.math.abs(hiddenFractionAnimatable.value - target) < 0.001f) {
            return
        }
        animationJob?.cancel()
        animationJob = scope.launch {
            hiddenFractionAnimatable.animateTo(
                targetValue = target,
                animationSpec = buildAnimationSpec()
            )
        }
    }

    fun show() {
        accumulatedDeltaY = 0f
        if (!isVisible || hiddenFractionAnimatable.value > 0.001f || hiddenFractionAnimatable.targetValue > 0.5f) {
            animateTo(0f)
        }
    }

    fun showImmediate() {
        accumulatedDeltaY = 0f
        isVisible = true
        animationJob?.cancel()
        animationJob = scope.launch {
            hiddenFractionAnimatable.snapTo(0f)
        }
    }

    fun hide() {
        if (!enabled) return
        accumulatedDeltaY = 0f
        if (isVisible || hiddenFractionAnimatable.value < 0.999f || hiddenFractionAnimatable.targetValue < 0.5f) {
            animateTo(1f)
        }
    }

    fun settleToNearest() {
        accumulatedDeltaY = 0f
        if (!enabled) {
            show()
            return
        }
        if (!hiddenFractionAnimatable.isRunning) {
            val current = hiddenFractionAnimatable.value
            when {
                current >= 0.5f && current < 0.999f -> animateTo(1f)
                current < 0.5f && current > 0.001f -> animateTo(0f)
            }
        }
    }

    internal fun handlePostScroll(consumedY: Float, availableY: Float) {
        if (!enabled) {
            accumulatedDeltaY = 0f
            return
        }
        // User pulled past the top edge (overscroll / pull-to-refresh): always reveal.
        if (availableY > 0f && consumedY == 0f) {
            show()
            return
        }
        // Unscrollable / short list or bottom overscroll: do not change visibility.
        if (consumedY == 0f) return

        val threshold = thresholdPx.coerceAtLeast(1f)
        if (isVisible) {
            // Reading forward (finger moves up -> consumedY < 0f)
            accumulatedDeltaY = (accumulatedDeltaY + consumedY).coerceAtMost(0f)
            if (accumulatedDeltaY <= -threshold) {
                hide()
            }
        } else {
            // Scrolling back up (finger moves down -> consumedY > 0f)
            accumulatedDeltaY = (accumulatedDeltaY + consumedY).coerceAtLeast(0f)
            if (accumulatedDeltaY >= threshold) {
                show()
            }
        }
    }

    internal fun handlePostFling(availableVelocityY: Float) {
        accumulatedDeltaY = 0f
        if (!enabled) {
            show()
            return
        }
        // Upward fling carried leftover velocity past the top edge: guarantee bar is visible.
        if (availableVelocityY > 0f) {
            show()
            return
        }
        settleToNearest()
    }
}

val LocalNavBarVisibility = staticCompositionLocalOf<NavBarVisibility> {
    NavBarVisibility(
        scope = CoroutineScope(SupervisorJob()),
        initialEnabled = false
    )
}

@Composable
fun rememberNavBarVisibility(
    enabled: Boolean,
    reducedMotion: Boolean,
    animationSpeed: Float,
    floatingShiftPx: Float,
    thresholdDp: Dp = 14.dp
): NavBarVisibility {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdPx = with(density) { thresholdDp.toPx() }
    val state = remember(scope) {
        NavBarVisibility(
            scope = scope,
            initialThresholdPx = thresholdPx,
            initialEnabled = enabled,
            initialReducedMotion = reducedMotion,
            initialAnimationSpeed = animationSpeed
        ).apply {
            this.floatingShiftPx = floatingShiftPx
        }
    }
    SideEffect {
        state.thresholdPx = thresholdPx
        state.reducedMotion = reducedMotion
        state.animationSpeed = animationSpeed
        state.floatingShiftPx = floatingShiftPx
    }
    LaunchedEffect(enabled, state) {
        state.enabled = enabled
    }
    return state
}

private fun isScreenReaderActive(accessibilityManager: AccessibilityManager?): Boolean {
    if (accessibilityManager == null || !accessibilityManager.isEnabled) return false
    if (accessibilityManager.isTouchExplorationEnabled) return true
    return runCatching {
        accessibilityManager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN)
            .isNotEmpty()
    }.getOrDefault(false)
}

/**
 * Observes Android AccessibilityManager to detect TalkBack or any spoken screen reader.
 */
@Composable
fun rememberScreenReaderEnabled(): Boolean {
    val context = LocalContext.current
    val accessibilityManager = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var active by remember(accessibilityManager) {
        mutableStateOf(isScreenReaderActive(accessibilityManager))
    }
    DisposableEffect(accessibilityManager) {
        if (accessibilityManager == null) return@DisposableEffect onDispose {}
        val a11yListener = AccessibilityManager.AccessibilityStateChangeListener {
            active = isScreenReaderActive(accessibilityManager)
        }
        val touchListener = AccessibilityManager.TouchExplorationStateChangeListener {
            active = isScreenReaderActive(accessibilityManager)
        }
        accessibilityManager.addAccessibilityStateChangeListener(a11yListener)
        accessibilityManager.addTouchExplorationStateChangeListener(touchListener)
        active = isScreenReaderActive(accessibilityManager)
        onDispose {
            accessibilityManager.removeAccessibilityStateChangeListener(a11yListener)
            accessibilityManager.removeTouchExplorationStateChangeListener(touchListener)
        }
    }
    return active
}

/**
 * Ensures the floating navigation bar always returns whenever a [LazyListState] is at
 * the very top or too short to scroll.
 */
@Composable
fun BindNavBarToLazyList(
    state: LazyListState,
    navBarVisibility: NavBarVisibility = LocalNavBarVisibility.current
) {
    LaunchedEffect(state, navBarVisibility) {
        snapshotFlow { !state.canScrollBackward }
            .distinctUntilChanged()
            .collect { atTopOrShort ->
                if (atTopOrShort) {
                    navBarVisibility.show()
                }
            }
    }
}

/**
 * Ensures the floating navigation bar always returns whenever a [LazyGridState] is at
 * the very top or too short to scroll.
 */
@Composable
fun BindNavBarToLazyGrid(
    state: LazyGridState,
    navBarVisibility: NavBarVisibility = LocalNavBarVisibility.current
) {
    LaunchedEffect(state, navBarVisibility) {
        snapshotFlow { !state.canScrollBackward }
            .distinctUntilChanged()
            .collect { atTopOrShort ->
                if (atTopOrShort) {
                    navBarVisibility.show()
                }
            }
    }
}

/**
 * Restores the floating navigation bar whenever a dialog, bottom sheet, menu, or overlay closes.
 */
@Composable
fun ShowNavBarWhenModalCloses(
    isModalOpen: Boolean,
    navBarVisibility: NavBarVisibility = LocalNavBarVisibility.current
) {
    var wasOpen by remember { mutableStateOf(isModalOpen) }
    LaunchedEffect(isModalOpen, navBarVisibility) {
        if (wasOpen && !isModalOpen) {
            navBarVisibility.show()
        }
        wasOpen = isModalOpen
    }
}
