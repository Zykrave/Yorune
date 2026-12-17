package com.zykrave.yorune.ui.music

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCardBorder
import com.zykrave.yorune.ui.theme.yorunePressScale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val USER_BUSY_WINDOW_MS = 4000L
private const val LONG_JUMP_THRESHOLD_ITEMS = 30
private const val LONG_JUMP_PRE_OFFSET_ITEMS = 12

/**
 * Scroll-container adapter unifying [LazyListState] and [LazyGridState] for centered
 * auto-follow and locate jumps without duplicating visibility or offset math.
 */
@Stable
interface FollowScrollAdapter {
    val isScrollInProgress: Boolean
    val totalItemsCount: Int
    val firstVisibleItemIndex: Int
    val lastVisibleItemIndex: Int
    val visibleTopOffset: Int
    val visibleBottomOffset: Int
    val estimatedItemHeightPx: Int
    fun visibleItemBounds(index: Int): IntRange?
    suspend fun scrollToItem(index: Int, scrollOffset: Int)
    suspend fun animateScrollToItem(index: Int, scrollOffset: Int)
}

@Composable
fun rememberFollowScrollAdapter(listState: LazyListState): FollowScrollAdapter {
    return remember(listState) {
        object : FollowScrollAdapter {
            override val isScrollInProgress: Boolean
                get() = listState.isScrollInProgress

            override val totalItemsCount: Int
                get() = listState.layoutInfo.totalItemsCount

            override val firstVisibleItemIndex: Int
                get() = listState.firstVisibleItemIndex

            override val lastVisibleItemIndex: Int
                get() = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: listState.firstVisibleItemIndex

            override val visibleTopOffset: Int
                get() = listState.layoutInfo.let { it.viewportStartOffset + it.beforeContentPadding }

            override val visibleBottomOffset: Int
                get() = listState.layoutInfo.let { it.viewportEndOffset - it.afterContentPadding }

            override val estimatedItemHeightPx: Int
                get() {
                    val items = listState.layoutInfo.visibleItemsInfo
                    if (items.isEmpty()) return 180
                    var sum = 0
                    for (i in items.indices) sum += items[i].size
                    return (sum / items.size).coerceAtLeast(1)
                }

            override fun visibleItemBounds(index: Int): IntRange? {
                val items = listState.layoutInfo.visibleItemsInfo
                for (i in items.indices) {
                    val info = items[i]
                    if (info.index == index) {
                        return info.offset..(info.offset + info.size)
                    }
                }
                return null
            }

            override suspend fun scrollToItem(index: Int, scrollOffset: Int) {
                listState.scrollToItem(index, scrollOffset)
            }

            override suspend fun animateScrollToItem(index: Int, scrollOffset: Int) {
                listState.animateScrollToItem(index, scrollOffset)
            }
        }
    }
}

@Composable
fun rememberFollowScrollAdapter(gridState: LazyGridState): FollowScrollAdapter {
    return remember(gridState) {
        object : FollowScrollAdapter {
            override val isScrollInProgress: Boolean
                get() = gridState.isScrollInProgress

            override val totalItemsCount: Int
                get() = gridState.layoutInfo.totalItemsCount

            override val firstVisibleItemIndex: Int
                get() = gridState.firstVisibleItemIndex

            override val lastVisibleItemIndex: Int
                get() = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: gridState.firstVisibleItemIndex

            override val visibleTopOffset: Int
                get() = gridState.layoutInfo.let { it.viewportStartOffset + it.beforeContentPadding }

            override val visibleBottomOffset: Int
                get() = gridState.layoutInfo.let { it.viewportEndOffset - it.afterContentPadding }

            override val estimatedItemHeightPx: Int
                get() {
                    val items = gridState.layoutInfo.visibleItemsInfo
                    if (items.isEmpty()) return 220
                    var sum = 0
                    for (i in items.indices) sum += items[i].size.height
                    return (sum / items.size).coerceAtLeast(1)
                }

            override fun visibleItemBounds(index: Int): IntRange? {
                val items = gridState.layoutInfo.visibleItemsInfo
                for (i in items.indices) {
                    val info = items[i]
                    if (info.index == index) {
                        return info.offset.y..(info.offset.y + info.size.height)
                    }
                }
                return null
            }

            override suspend fun scrollToItem(index: Int, scrollOffset: Int) {
                gridState.scrollToItem(index, scrollOffset)
            }

            override suspend fun animateScrollToItem(index: Int, scrollOffset: Int) {
                gridState.animateScrollToItem(index, scrollOffset)
            }
        }
    }
}

@Stable
class FollowPlayingController internal constructor(
    internal val adapter: FollowScrollAdapter
) {
    internal var activeProgrammaticScrolls by mutableIntStateOf(0)
    internal var lastUserScrollEndMs by mutableLongStateOf(0L)
    internal var hasUserScrolled by mutableStateOf(false)
    internal var activeScrollJob: Job? = null

    fun isUserBusy(nowMs: Long = SystemClock.uptimeMillis()): Boolean {
        val userScrolling = adapter.isScrollInProgress && activeProgrammaticScrolls == 0
        return userScrolling || (hasUserScrolled && (nowMs - lastUserScrollEndMs) < USER_BUSY_WINDOW_MS)
    }

    internal suspend fun scrollToCentered(
        targetIndex: Int,
        animated: Boolean
    ) {
        val total = adapter.totalItemsCount
        if (total <= 0) return
        val safeIndex = targetIndex.coerceIn(0, total - 1)
        val itemHeight = adapter.visibleItemBounds(safeIndex)?.let { it.last - it.first }
            ?: adapter.estimatedItemHeightPx
        val visibleHeight = (adapter.visibleBottomOffset - adapter.visibleTopOffset).coerceAtLeast(1)
        // Positive scrollOffset moves item upward off top; negative places item downward into center.
        val centeredOffset = -((visibleHeight - itemHeight) / 2).coerceAtLeast(0)

        activeProgrammaticScrolls++
        try {
            if (!animated) {
                adapter.scrollToItem(safeIndex, centeredOffset)
            } else {
                val centerVisible = (adapter.firstVisibleItemIndex + adapter.lastVisibleItemIndex) / 2
                val distance = abs(safeIndex - centerVisible)
                if (distance > LONG_JUMP_THRESHOLD_ITEMS) {
                    val intermediate = if (safeIndex > centerVisible) {
                        (safeIndex - LONG_JUMP_PRE_OFFSET_ITEMS).coerceAtLeast(0)
                    } else {
                        (safeIndex + LONG_JUMP_PRE_OFFSET_ITEMS).coerceAtMost(total - 1)
                    }
                    adapter.scrollToItem(intermediate, 0)
                }
                adapter.animateScrollToItem(safeIndex, centeredOffset)
            }
        } finally {
            activeProgrammaticScrolls = (activeProgrammaticScrolls - 1).coerceAtLeast(0)
        }
    }
}

private fun FollowScrollAdapter.isIndexFullyVisible(index: Int): Boolean {
    val bounds = visibleItemBounds(index) ?: return false
    return bounds.first >= visibleTopOffset && bounds.last <= visibleBottomOffset
}

private fun FollowScrollAdapter.isIndexVisibleInViewport(index: Int): Boolean {
    val bounds = visibleItemBounds(index) ?: return false
    return bounds.last > visibleTopOffset && bounds.first < visibleBottomOffset
}

/**
 * Coordinates first-open jump, 4-second user-scroll grace window, centered auto-follow on track
 * changes, and exposes [FollowPlayingController] for [YoruneLocatePlayingButton].
 */
@Composable
fun rememberYoruneFollowPlayingSong(
    adapter: FollowScrollAdapter,
    targetIndex: Int?,
    listKey: Any,
    enabled: Boolean,
    userBusyPaused: Boolean = false
): FollowPlayingController {
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val controller = remember(adapter) { FollowPlayingController(adapter) }
    val latestPaused by rememberUpdatedState(userBusyPaused)
    val latestReduced by rememberUpdatedState(extras.reducedMotion)

    // Track real user scrolling while ignoring programmatic auto-scrolls started by this helper
    LaunchedEffect(adapter, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow { adapter.isScrollInProgress }
            .distinctUntilChanged()
            .collect { inProgress ->
                if (controller.activeProgrammaticScrolls > 0) return@collect
                if (inProgress) {
                    controller.hasUserScrolled = true
                    controller.lastUserScrollEndMs = SystemClock.uptimeMillis()
                    controller.activeScrollJob?.cancel()
                } else if (controller.hasUserScrolled) {
                    controller.lastUserScrollEndMs = SystemClock.uptimeMillis()
                }
            }
    }

    // First-open jump once per listKey when items are ready and user has not scrolled yet
    var firstOpenJumpDone by rememberSaveable(listKey) { mutableStateOf(false) }
    val hasTargetAndItems = targetIndex != null && adapter.totalItemsCount > 0
    LaunchedEffect(listKey, enabled, hasTargetAndItems) {
        val idx = targetIndex ?: return@LaunchedEffect
        if (!firstOpenJumpDone && enabled && adapter.totalItemsCount > 0 && !controller.hasUserScrolled && !latestPaused) {
            firstOpenJumpDone = true
            controller.scrollToCentered(idx, animated = false)
            navBarVisibility.show()
        }
    }

    // Auto-follow subsequent song changes (skipped on initial composition)
    var previousTarget by remember(listKey) { mutableStateOf<Int?>(null) }
    var initializedTrackWatch by remember(listKey) { mutableStateOf(false) }
    LaunchedEffect(listKey, targetIndex, enabled) {
        if (!initializedTrackWatch) {
            initializedTrackWatch = true
            previousTarget = targetIndex
            return@LaunchedEffect
        }
        if (targetIndex == previousTarget) return@LaunchedEffect
        previousTarget = targetIndex
        controller.activeScrollJob?.cancel()
        val idx = targetIndex ?: return@LaunchedEffect
        if (!enabled || adapter.totalItemsCount <= 0 || latestPaused || controller.isUserBusy()) {
            return@LaunchedEffect
        }
        if (adapter.isIndexFullyVisible(idx)) {
            return@LaunchedEffect
        }
        controller.activeScrollJob = launch {
            controller.scrollToCentered(idx, animated = !latestReduced)
            navBarVisibility.show()
        }
    }

    return controller
}

/**
 * Floating 44dp Cream Ink circular locate button (with 48dp touch area) anchored above bottom
 * padding whenever [targetIndex] exists and is scrolled outside the visible viewport.
 */
@Composable
fun YoruneLocatePlayingButton(
    controller: FollowPlayingController,
    targetIndex: Int?,
    bottomClearance: PaddingValues,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val coroutineScope = rememberCoroutineScope()
    val speed = CreamInkMotion.clampedSpeed(extras.animationSpeed)

    val visible by remember(controller, targetIndex) {
        derivedStateOf {
            targetIndex != null &&
                controller.adapter.totalItemsCount > 0 &&
                !controller.adapter.isIndexVisibleInViewport(targetIndex)
        }
    }

    val enter = if (extras.reducedMotion) {
        EnterTransition.None
    } else {
        fadeIn(CreamInkMotion.fadeTween(speed, baseMs = 180)) +
            scaleIn(initialScale = 0.86f, animationSpec = CreamInkMotion.screenSpring(speed))
    }
    val exit = if (extras.reducedMotion) {
        ExitTransition.None
    } else {
        fadeOut(CreamInkMotion.fadeTween(speed, baseMs = 140)) +
            scaleOut(targetScale = 0.86f, animationSpec = CreamInkMotion.fadeTween(speed, baseMs = 140))
    }

    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit,
        modifier = modifier
            .padding(
                end = 16.dp,
                bottom = bottomClearance.calculateBottomPadding() + 12.dp
            )
    ) {
        val idx = targetIndex ?: return@AnimatedVisibility
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(48.dp)
                .yorunePressScale(interactionSource, pressedScale = 0.92f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = {
                        controller.activeScrollJob?.cancel()
                        controller.activeScrollJob = coroutineScope.launch {
                            controller.scrollToCentered(idx, animated = !extras.reducedMotion)
                            navBarVisibility.show()
                        }
                    }
                )
                .semantics { contentDescription = "Locate playing song" }
                .testTag("locate_playing_song_button"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .then(
                        if (extras.enableShadows) {
                            Modifier.shadow(
                                elevation = 4.dp,
                                shape = CircleShape,
                                ambientColor = colors.shadowTint,
                                spotColor = colors.shadowTint
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(CircleShape)
                    .background(colors.cardSurface)
                    .border(creamInkCardBorder(), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = YoruneIcons.MyLocation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
