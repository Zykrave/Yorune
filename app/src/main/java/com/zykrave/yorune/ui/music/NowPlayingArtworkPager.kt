package com.zykrave.yorune.ui.music

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.PlayerLayoutStyle
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.rememberLowResBlurredArtwork
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.hypot

/**
 * Single named constant controlling artwork side double-tap seek increment.
 */
const val ARTWORK_DOUBLE_TAP_SEEK_MS: Long = 10_000L

private const val NEIGHBOR_ARTWORK_DECODE_PX = 160
private const val NEIGHBOR_SCALE = 0.85f
private const val NEIGHBOR_PEEK_WIDTH_FRACTION = 0.09f
private const val SIDE_DOUBLE_TAP_CHAIN_WINDOW_MS = 800L

private enum class ArtworkSlot {
    PREVIOUS,
    CURRENT,
    NEXT
}

private enum class ArtworkTapZone {
    LEFT,
    CENTER,
    RIGHT
}

private data class ArtworkPageEntry(
    val slot: ArtworkSlot,
    val track: AudioTrackEntity?
)

private data class ArtworkWindow(
    val entries: List<ArtworkPageEntry>,
    val centerIndex: Int,
    val trackKey: String
)

private fun buildArtworkWindow(
    previousTrack: AudioTrackEntity?,
    currentTrack: AudioTrackEntity?,
    nextTrack: AudioTrackEntity?,
    currentIndex: Int
): ArtworkWindow {
    val list = ArrayList<ArtworkPageEntry>(3)
    if (previousTrack != null) {
        list.add(ArtworkPageEntry(ArtworkSlot.PREVIOUS, previousTrack))
    }
    val centerIdx = list.size
    list.add(ArtworkPageEntry(ArtworkSlot.CURRENT, currentTrack))
    if (nextTrack != null) {
        list.add(ArtworkPageEntry(ArtworkSlot.NEXT, nextTrack))
    }
    return ArtworkWindow(
        entries = list,
        centerIndex = centerIdx,
        trackKey = "${currentIndex}_${currentTrack?.uri.orEmpty()}"
    )
}

/**
 * Three-page window peeking artwork pager with:
 * - Real player order (shuffle & repeat aware) previous/next peeking previews (~9% width, 0.85x scale, dimmed & API 31+ blurred)
 * - Small downscaled neighbor bitmaps from Coil cache & tonal music-note placeholders
 * - Horizontal swipe-to-skip with silent pager recentering and no feedback loops
 * - Smooth external track change animation
 * - Axis-locked horizontal swipes that do not fight vertical sheet/scroll drags
 * - 3-zone artwork gestures: immediate center tap play/pause + side double-tap ±10s accumulating seek with ripple & light haptic
 */
@Composable
fun NowPlayingArtworkPager(
    previousTrack: AudioTrackEntity?,
    currentTrack: AudioTrackEntity?,
    nextTrack: AudioTrackEntity?,
    currentQueueIndex: Int,
    isPlaying: Boolean,
    isVisible: Boolean,
    playerLayout: PlayerLayoutStyle,
    artworkRotation: Boolean,
    reducedMotion: Boolean,
    isLowPerformance: Boolean,
    enableBlur: Boolean,
    maxArtworkPx: Int,
    maxArtHeightDp: Dp,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSwipeToNext: () -> Unit,
    onSwipeToPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    immersiveHero: Boolean = true,
    parallaxEnabled: Boolean = true,
    parallaxOffsetPx: () -> Float = { 0f }
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val accent = MaterialTheme.colorScheme.primary
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val latestWindow = remember(previousTrack?.uri, currentTrack?.uri, nextTrack?.uri, currentQueueIndex) {
        buildArtworkWindow(previousTrack, currentTrack, nextTrack, currentQueueIndex)
    }

    // Rendered window latches during a user swipe until the player's track update lands, preventing a 1-frame flash
    var renderedWindow by remember { mutableStateOf(latestWindow) }
    var isResettingPager by remember { mutableStateOf(false) }
    var pendingSwipeTargetUri by remember { mutableStateOf<String?>(null) }
    var lastChangeWasSwipe by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(
        initialPage = renderedWindow.centerIndex,
        pageCount = { renderedWindow.entries.size }
    )

    val latestOnSwipeNext by rememberUpdatedState(onSwipeToNext)
    val latestOnSwipePrev by rememberUpdatedState(onSwipeToPrevious)
    val latestOnTogglePlayPause by rememberUpdatedState(onTogglePlayPause)
    val latestOnSeekBy by rememberUpdatedState(onSeekBy)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestHapticEnabled by rememberUpdatedState(extras.hapticFeedback)

    // Synchronize renderedWindow and silently recenter pager when player track or neighbors change
    LaunchedEffect(latestWindow) {
        val currentUri = currentTrack?.uri
        val pendingUri = pendingSwipeTargetUri
        if (pendingUri != null) {
            if (currentUri == pendingUri) {
                lastChangeWasSwipe = true
                isResettingPager = true
                renderedWindow = latestWindow
                pagerState.scrollToPage(latestWindow.centerIndex)
                pendingSwipeTargetUri = null
                isResettingPager = false
            }
            // If player hasn't emitted the new track yet, keep renderedWindow latched
            return@LaunchedEffect
        }

        // External track or neighbor change (buttons, notification, auto-advance, shuffle/repeat toggle)
        lastChangeWasSwipe = false
        val previousCenter = renderedWindow.centerIndex
        renderedWindow = latestWindow
        if (pagerState.currentPage != latestWindow.centerIndex || previousCenter != latestWindow.centerIndex) {
            isResettingPager = true
            pagerState.scrollToPage(latestWindow.centerIndex)
            isResettingPager = false
        }
    }

    // Safety timeout: if a swipe was requested but player didn't transition (e.g. player busy), smoothly recenter
    LaunchedEffect(pendingSwipeTargetUri) {
        val pending = pendingSwipeTargetUri ?: return@LaunchedEffect
        delay(450L)
        if (pendingSwipeTargetUri == pending) {
            pendingSwipeTargetUri = null
            isResettingPager = true
            renderedWindow = latestWindow
            pagerState.animateScrollToPage(latestWindow.centerIndex)
            isResettingPager = false
        }
    }

    // Detect when the user finishes swiping onto the previous or next page
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (settled, scrolling) ->
                if (scrolling || isResettingPager || pendingSwipeTargetUri != null) return@collect
                val entry = renderedWindow.entries.getOrNull(settled) ?: return@collect
                when (entry.slot) {
                    ArtworkSlot.NEXT -> {
                        val target = entry.track ?: return@collect
                        pendingSwipeTargetUri = target.uri
                        latestOnSwipeNext()
                    }
                    ArtworkSlot.PREVIOUS -> {
                        val target = entry.track ?: return@collect
                        pendingSwipeTargetUri = target.uri
                        latestOnSwipePrev()
                    }
                    ArtworkSlot.CURRENT -> Unit
                }
            }
    }

    // Axis-locking NestedScrollConnection: while horizontally swiping artwork, prevent vertical leakage;
    // also absorb horizontal overscroll at queue boundaries.
    val axisLockNestedScroll = remember(pagerState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                return if (pagerState.isScrollInProgress && abs(available.y) > 0f) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                return if (abs(available.x) > 0f) Offset(available.x, 0f) else Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return Velocity(available.x, 0f)
            }
        }
    }

    // Center tap play/pause visual feedback state
    var showPlayPauseOverlay by remember { mutableStateOf(false) }
    var playPauseOverlayIconIsPlaying by remember { mutableStateOf(isPlaying) }
    val playPauseOverlayAlpha = remember { Animatable(0f) }
    val playPauseOverlayScale = remember { Animatable(1f) }
    var playPauseOverlayJob by remember { mutableStateOf<Job?>(null) }

    // Side double-tap seek feedback state (left or right, accumulating +10s / +20s / +30s)
    var seekOverlayZone by remember { mutableStateOf<ArtworkTapZone?>(null) }
    var seekAccumulatedSeconds by remember { mutableIntStateOf(0) }
    var seekRippleOrigin by remember { mutableStateOf(Offset.Zero) }
    val seekRippleProgress = remember { Animatable(0f) }
    val seekOverlayAlpha = remember { Animatable(0f) }
    var seekOverlayDismissJob by remember { mutableStateOf<Job?>(null) }

    // Tap/double-tap gesture timing state hoisted above pager so slot shifts never corrupt it
    var lastCenterTapUptime by remember { mutableLongStateOf(0L) }
    var lastSideZone by remember { mutableStateOf<ArtworkTapZone?>(null) }
    var lastSideTapUptime by remember { mutableLongStateOf(0L) }
    var lastSideSeekUptime by remember { mutableLongStateOf(0L) }

    // Reset transient overlays and tap timing when track changes
    LaunchedEffect(currentTrack?.uri) {
        seekOverlayDismissJob?.cancel()
        seekOverlayZone = null
        seekAccumulatedSeconds = 0
        seekOverlayAlpha.snapTo(0f)
        lastCenterTapUptime = 0L
        lastSideZone = null
        lastSideTapUptime = 0L
        lastSideSeekUptime = 0L
    }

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

    val isVinylNight = playerLayout == PlayerLayoutStyle.VINYL_NIGHT
    val isFullBleed = playerLayout == PlayerLayoutStyle.FULL_BLEED
    val isJapanesePoster = playerLayout == PlayerLayoutStyle.JAPANESE_POSTER
    val effectiveRotation = !isVinylNight && !isFullBleed && !isJapanesePoster && artworkRotation && playerLayout != PlayerLayoutStyle.SIDE_PEEK

    // Optional vinyl spin only when enabled, playing, visible, foregrounded, and motion allowed.
    // Kept as State<Float>? and read strictly inside graphicsLayer to prevent 60fps recomposition.
    val spinState: State<Float>? = if (
        effectiveRotation &&
        isPlaying &&
        isVisible &&
        isLifecycleResumed &&
        !reducedMotion &&
        !isLowPerformance &&
        extras.enableComplexAnimations
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "art_spin")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
            label = "spin_deg"
        )
    } else {
        null
    }

    // Pause-preserving spin angle for VINYL_NIGHT: stops immediately when paused and resumes from the same angle.
    var vinylSpinAngle by remember { mutableFloatStateOf(0f) }
    val isVinylSpinning = isVinylNight &&
        isPlaying &&
        isVisible &&
        isLifecycleResumed &&
        !reducedMotion &&
        !isLowPerformance &&
        extras.enableComplexAnimations

    LaunchedEffect(isVinylSpinning) {
        if (!isVinylSpinning) return@LaunchedEffect
        var lastFrameMs = withFrameMillis { it }
        while (true) {
            val nowMs = withFrameMillis { it }
            val deltaMs = (nowMs - lastFrameMs).coerceIn(0L, 100L)
            lastFrameMs = nowMs
            vinylSpinAngle = (vinylSpinAngle + (deltaMs * 360f / 24_000f)) % 360f
        }
    }

    val useEdgeToEdgeHero = immersiveHero && !effectiveRotation && !isVinylNight && !isJapanesePoster
    val canUseNeighborBlur = !useEdgeToEdgeHero &&
        !isVinylNight &&
        !isJapanesePoster &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !isLowPerformance &&
        enableBlur &&
        extras.enableBlur
    val cornerRadius = when {
        effectiveRotation -> 999.dp
        useEdgeToEdgeHero -> 0.dp
        isJapanesePoster -> extras.smallRadius
        else -> extras.modalRadius
    }
    val effectiveParallax = useEdgeToEdgeHero && !isFullBleed && parallaxEnabled && !reducedMotion && extras.enableComplexAnimations
    val stepSeconds = (ARTWORK_DOUBLE_TAP_SEEK_MS / 1000L).toInt().coerceAtLeast(1)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (useEdgeToEdgeHero) Modifier.clipToBounds() else Modifier),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = if (useEdgeToEdgeHero || isJapanesePoster) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            },
            contentAlignment = Alignment.Center
        ) {
            val viewportWidth = maxWidth
            val widthRatio = when (playerLayout) {
                PlayerLayoutStyle.ARTWORK_FOCUS -> 0.74f
                PlayerLayoutStyle.COMPACT_STUDIO -> 0.64f
                PlayerLayoutStyle.SIDE_PEEK -> 0.72f
                PlayerLayoutStyle.VINYL_NIGHT -> 0.80f
                PlayerLayoutStyle.JAPANESE_POSTER -> 1.0f
                else -> 0.71f
            }
            val idealArtSize = viewportWidth * widthRatio
            val artSize = if (isJapanesePoster) {
                maxArtHeightDp.coerceAtLeast(140.dp)
            } else {
                minOf(idealArtSize, maxArtHeightDp, 360.dp).coerceAtLeast(180.dp)
            }
            val pagerHeight = if (useEdgeToEdgeHero || isJapanesePoster) maxArtHeightDp else artSize
            val horizontalPadding = if (useEdgeToEdgeHero || isJapanesePoster) 0.dp else ((viewportWidth - artSize) / 2f).coerceAtLeast(28.dp)
            val targetPeek = viewportWidth * NEIGHBOR_PEEK_WIDTH_FRACTION
            // Account for the 0.85f neighbor scale shrinking its edge inward by 7.5% of artSize
            val neighborScaleInset = artSize * ((1f - NEIGHBOR_SCALE) / 2f)
            val pageSpacing = when {
                useEdgeToEdgeHero || isJapanesePoster -> 0.dp
                isVinylNight -> viewportWidth
                else -> (horizontalPadding - targetPeek - neighborScaleInset).coerceAtLeast(0.dp)
            }

            HorizontalPager(
                state = pagerState,
                key = { idx ->
                    renderedWindow.entries.getOrNull(idx)?.let { "${it.slot.name}_${it.track?.uri.orEmpty()}" } ?: idx
                },
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                pageSpacing = pageSpacing,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pagerHeight)
                    .nestedScroll(axisLockNestedScroll)
                    .testTag("now_playing_artwork_pager")
            ) { pageIdx ->
                val entry = renderedWindow.entries.getOrNull(pageIdx) ?: return@HorizontalPager
                val isCenterSlot = entry.slot == ArtworkSlot.CURRENT
                val slotCornerRadius = if (isCenterSlot) cornerRadius else if (useEdgeToEdgeHero || isJapanesePoster) 0.dp else extras.modalRadius
                val slotShape = remember(slotCornerRadius) { RoundedCornerShape(slotCornerRadius) }

                // Deferred read of pager offset inside graphicsLayer so swiping never recomposes pages
                val pageOffsetProvider: () -> Float = {
                    ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction)
                        .absoluteValue
                        .coerceIn(0f, 1f)
                }

                Box(
                    modifier = Modifier
                        .then(
                            if (useEdgeToEdgeHero || isJapanesePoster) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                            }
                        )
                        .graphicsLayer {
                            if (!useEdgeToEdgeHero && !isJapanesePoster) {
                                val offset = pageOffsetProvider()
                                val s = lerp(1f, NEIGHBOR_SCALE, offset)
                                scaleX = s
                                scaleY = s
                                alpha = lerp(1f, 0.56f, offset)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val artworkModifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (effectiveParallax || (isCenterSlot && effectiveRotation)) {
                                Modifier.graphicsLayer {
                                    if (effectiveParallax) {
                                        val rawOffset = parallaxOffsetPx().coerceAtLeast(0f)
                                        translationY = rawOffset * CreamInkMotion.PARALLAX_FACTOR
                                        scaleX = 1.04f
                                        scaleY = 1.04f
                                    }
                                    if (isCenterSlot && effectiveRotation) {
                                        rotationZ = spinState?.value ?: 0f
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )

                    if (isCenterSlot) {
                        if (isVinylNight) {
                            VinylNightDisc(
                                artworkUri = entry.track?.artworkUri,
                                contentDescription = entry.track?.title ?: "Album Artwork",
                                maxArtworkPx = maxArtworkPx,
                                rotationProvider = { vinylSpinAngle },
                                audioTrackUri = entry.track?.uri,
                                audioSizeBytes = entry.track?.sizeBytes ?: 0L,
                                audioDefaultCoverKey = entry.track?.let { com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(it) },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            // Smooth transition when the track changes via buttons, notification, or auto-advance
                            AnimatedContent(
                                targetState = entry.track?.uri to entry.track?.artworkUri,
                                transitionSpec = {
                                    val fadeInMs = CreamInkMotion.scaledDurationMs(240, extras.animationSpeed)
                                    val fadeOutMs = CreamInkMotion.scaledDurationMs(200, extras.animationSpeed)
                                    if (lastChangeWasSwipe) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else if (reducedMotion) {
                                        fadeIn(tween(fadeInMs)) togetherWith fadeOut(tween(fadeOutMs))
                                    } else {
                                        (fadeIn(tween(fadeInMs, easing = FastOutSlowInEasing)) +
                                            scaleIn(initialScale = 0.96f, animationSpec = tween(fadeInMs, easing = FastOutSlowInEasing))) togetherWith
                                            (fadeOut(tween(fadeOutMs)) +
                                                scaleOut(targetScale = 0.98f, animationSpec = tween(fadeOutMs)))
                                    }
                                },
                                label = "now_playing_artwork_transition",
                                modifier = Modifier.fillMaxSize()
                            ) { (trackUri, artworkUri) ->
                                MediaArtworkBox(
                                    artworkUri = artworkUri,
                                    contentDescription = entry.track?.title ?: "Album Artwork",
                                    cornerRadius = cornerRadius,
                                    decodeSizePx = maxArtworkPx,
                                    crossfade = false,
                                    placeholderIconSize = 58.dp,
                                    audioTrackUri = trackUri,
                                    audioSizeBytes = entry.track?.sizeBytes ?: 0L,
                                    audioDefaultCoverKey = entry.track?.let { com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(it) },
                                    modifier = artworkModifier
                                )
                            }
                        }
                    } else if (!isVinylNight && !isJapanesePoster) {
                        // Side preview: downscaled cached bitmap + pre-blurred 64px bitmap crossfade (zero runtime RenderEffect blur)
                        MediaArtworkBox(
                            artworkUri = entry.track?.artworkUri,
                            contentDescription = null,
                            cornerRadius = slotCornerRadius,
                            decodeSizePx = if (useEdgeToEdgeHero) maxArtworkPx else NEIGHBOR_ARTWORK_DECODE_PX,
                            crossfade = false,
                            placeholderIconSize = 48.dp,
                            audioTrackUri = entry.track?.uri,
                            audioSizeBytes = entry.track?.sizeBytes ?: 0L,
                            audioDefaultCoverKey = entry.track?.let { com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(it) },
                            modifier = artworkModifier
                        )
                        val blurredNeighbor = rememberLowResBlurredArtwork(
                            artworkUri = entry.track?.artworkUri,
                            enabled = canUseNeighborBlur
                        )
                        if (blurredNeighbor != null) {
                            Image(
                                bitmap = blurredNeighbor,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(slotShape)
                                    .graphicsLayer {
                                        alpha = pageOffsetProvider()
                                    }
                            )
                        }
                    }

                    // Theme-token dim overlay animated purely in graphicsLayer (no recomposition during swipe)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(slotShape)
                            .graphicsLayer {
                                val offset = pageOffsetProvider()
                                alpha = lerp(0f, if (useEdgeToEdgeHero) 0.16f else 0.24f, offset)
                            }
                            .background(colors.background)
                    )

                    // 3-zone tap & double-tap gesture overlay active only on the center artwork
                    if (isCenterSlot) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(cornerRadius))
                                .testTag("now_playing_artwork_gestures")
                                .pointerInput(Unit) {
                                    val touchSlop = viewConfiguration.touchSlop
                                    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val downPos = down.position
                                        var movedTooFar = false
                                        var upPos = downPos

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: event.changes.firstOrNull()
                                                ?: break

                                            if (change.isConsumed) {
                                                movedTooFar = true
                                                break
                                            }

                                            val dist = hypot(
                                                change.position.x - downPos.x,
                                                change.position.y - downPos.y
                                            )
                                            if (dist > touchSlop) {
                                                // Let HorizontalPager or vertical sheet handle drags cleanly
                                                movedTooFar = true
                                                break
                                            }

                                            if (!change.pressed) {
                                                upPos = change.position
                                                break
                                            }
                                        }

                                        if (movedTooFar) return@awaitEachGesture

                                        val width = size.width.toFloat().coerceAtLeast(1f)
                                        val zone = when {
                                            upPos.x < width / 3f -> ArtworkTapZone.LEFT
                                            upPos.x > (width * 2f) / 3f -> ArtworkTapZone.RIGHT
                                            else -> ArtworkTapZone.CENTER
                                        }
                                        val now = SystemClock.uptimeMillis()

                                        when (zone) {
                                            ArtworkTapZone.CENTER -> {
                                                // Reset any pending side double-tap
                                                lastSideZone = null
                                                lastSideTapUptime = 0L

                                                // Double tap in center does nothing; single tap toggles immediately with zero delay
                                                if (now - lastCenterTapUptime <= doubleTapTimeout) {
                                                    lastCenterTapUptime = now
                                                    return@awaitEachGesture
                                                }
                                                lastCenterTapUptime = now

                                                val nextPlaying = !latestIsPlaying
                                                performCreamInkLightHaptic(view, latestHapticEnabled)
                                                latestOnTogglePlayPause()

                                                playPauseOverlayIconIsPlaying = nextPlaying
                                                showPlayPauseOverlay = true
                                                playPauseOverlayJob?.cancel()
                                                playPauseOverlayJob = scope.launch {
                                                    val scaleMs = CreamInkMotion.scaledDurationMs(260, extras.animationSpeed)
                                                    val fadeMs = CreamInkMotion.scaledDurationMs(240, extras.animationSpeed)
                                                    playPauseOverlayAlpha.snapTo(0.95f)
                                                    playPauseOverlayScale.snapTo(if (reducedMotion) 1f else 0.86f)
                                                    if (!reducedMotion) {
                                                        launch {
                                                            playPauseOverlayScale.animateTo(
                                                                1.06f,
                                                                tween(scaleMs, easing = FastOutSlowInEasing)
                                                            )
                                                        }
                                                    }
                                                    delay(180L)
                                                    playPauseOverlayAlpha.animateTo(0f, tween(fadeMs))
                                                    showPlayPauseOverlay = false
                                                }
                                            }

                                            ArtworkTapZone.LEFT, ArtworkTapZone.RIGHT -> {
                                                val isChainedTap =
                                                    seekOverlayZone == zone &&
                                                        (now - lastSideSeekUptime <= SIDE_DOUBLE_TAP_CHAIN_WINDOW_MS)
                                                val isDoubleTap =
                                                    lastSideZone == zone &&
                                                        (now - lastSideTapUptime <= doubleTapTimeout)

                                                if (isDoubleTap || isChainedTap) {
                                                    lastSideZone = zone
                                                    lastSideTapUptime = now
                                                    lastSideSeekUptime = now

                                                    val deltaMs = if (zone == ArtworkTapZone.RIGHT) {
                                                        ARTWORK_DOUBLE_TAP_SEEK_MS
                                                    } else {
                                                        -ARTWORK_DOUBLE_TAP_SEEK_MS
                                                    }
                                                    latestOnSeekBy(deltaMs)
                                                    performCreamInkLightHaptic(view, latestHapticEnabled)

                                                    val prevAccum = if (seekOverlayZone == zone) seekAccumulatedSeconds else 0
                                                    seekOverlayZone = zone
                                                    seekAccumulatedSeconds = prevAccum + stepSeconds
                                                    seekRippleOrigin = upPos

                                                    seekOverlayDismissJob?.cancel()
                                                    seekOverlayDismissJob = scope.launch {
                                                        val rippleMs = CreamInkMotion.scaledDurationMs(280, extras.animationSpeed)
                                                        val fadeMs = CreamInkMotion.scaledDurationMs(220, extras.animationSpeed)
                                                        seekOverlayAlpha.snapTo(1f)
                                                        seekRippleProgress.snapTo(0f)
                                                        if (!reducedMotion) {
                                                            launch {
                                                                seekRippleProgress.animateTo(
                                                                    targetValue = 1f,
                                                                    animationSpec = tween(rippleMs, easing = FastOutSlowInEasing)
                                                                )
                                                            }
                                                        } else {
                                                            seekRippleProgress.snapTo(0.6f)
                                                        }
                                                        delay(560L)
                                                        seekOverlayAlpha.animateTo(0f, tween(fadeMs))
                                                        seekOverlayZone = null
                                                        seekAccumulatedSeconds = 0
                                                    }
                                                } else {
                                                    // Single tap in side zones does nothing
                                                    lastSideZone = zone
                                                    lastSideTapUptime = now
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            // Soft side ripple & "+10s" / "-10s" seek indicator (reads alpha/ripple in draw/layer phase only)
                            val activeSeekZone = seekOverlayZone
                            if (activeSeekZone != null && seekAccumulatedSeconds > 0) {
                                val isRight = activeSeekZone == ArtworkTapZone.RIGHT

                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val currentSeekAlpha = seekOverlayAlpha.value
                                    if (currentSeekAlpha <= 0.01f) return@Canvas
                                    val halfW = size.width * 0.52f
                                    val circleCenter = Offset(
                                        x = if (isRight) size.width * 0.92f else size.width * 0.08f,
                                        y = size.height / 2f
                                    )
                                    drawCircle(
                                        color = colors.overlay.copy(alpha = 0.36f * currentSeekAlpha),
                                        radius = halfW * 0.95f,
                                        center = circleCenter
                                    )
                                    val rippleRadius = (size.minDimension * 0.14f) +
                                        (size.minDimension * 0.36f * seekRippleProgress.value)
                                    drawCircle(
                                        color = accent.copy(alpha = 0.24f * currentSeekAlpha),
                                        radius = rippleRadius,
                                        center = seekRippleOrigin
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(if (isRight) Alignment.CenterEnd else Alignment.CenterStart)
                                        .padding(horizontal = 24.dp)
                                        .graphicsLayer { this.alpha = seekOverlayAlpha.value }
                                        .clip(RoundedCornerShape(extras.cardRadius))
                                        .background(colors.overlay)
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = if (isRight) YoruneIcons.FastForward else YoruneIcons.FastRewind,
                                            contentDescription = null,
                                            tint = colors.onOverlay,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (isRight) "+${seekAccumulatedSeconds}s" else "-${seekAccumulatedSeconds}s",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.onOverlay
                                        )
                                    }
                                }
                            }

                            // Brief Play / Pause icon overlay in center zone (reads alpha/scale only in graphicsLayer)
                            if (showPlayPauseOverlay) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(68.dp)
                                        .graphicsLayer {
                                            this.alpha = playPauseOverlayAlpha.value
                                            scaleX = playPauseOverlayScale.value
                                            scaleY = playPauseOverlayScale.value
                                        }
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.overlay),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (playPauseOverlayIconIsPlaying) YoruneIcons.PlaySolid else YoruneIcons.PauseSolid,
                                        contentDescription = null,
                                        tint = colors.onOverlay,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
