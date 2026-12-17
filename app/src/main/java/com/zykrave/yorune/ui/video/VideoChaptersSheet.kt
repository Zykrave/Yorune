package com.zykrave.yorune.ui.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zykrave.yorune.R
import com.zykrave.yorune.data.media.ChapterNavigation
import com.zykrave.yorune.data.media.VideoChapter
import com.zykrave.yorune.ui.common.formatCompactDuration
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yorunePressScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Crisp thin-line chapters/list icon matching Yorune's minimalist rounded line style
 * (same 1.65f stroke and rounded caps as [ThinScreenOrientationIcon]).
 */
internal val ThinChaptersIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ThinChaptersList",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val strokeColor = SolidColor(Color.Black)
        val strokeW = 1.65f
        // Three bullet markers
        path(
            fill = null,
            stroke = strokeColor,
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4.5f, 6.5f)
            lineTo(4.6f, 6.5f)
            moveTo(4.5f, 12.0f)
            lineTo(4.6f, 12.0f)
            moveTo(4.5f, 17.5f)
            lineTo(4.6f, 17.5f)
        }
        // Three clean horizontal chapter lines
        path(
            fill = null,
            stroke = strokeColor,
            strokeLineWidth = strokeW,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8.5f, 6.5f)
            lineTo(19.5f, 6.5f)
            moveTo(8.5f, 12.0f)
            lineTo(19.5f, 12.0f)
            moveTo(8.5f, 17.5f)
            lineTo(16.5f, 17.5f)
        }
    }.build()
}

/**
 * Computes normalized interior chapter boundary positions in (0f, 1f) for segmented seek bar drawing.
 * Returns an empty [FloatArray] when fewer than 2 chapters exist or duration is invalid.
 */
fun computeChapterBoundaryFractions(
    chapters: List<VideoChapter>,
    durationMs: Long
): FloatArray {
    if (chapters.size < 2 || durationMs <= 0L) return FloatArray(0)
    val boundaries = ArrayList<Float>(chapters.size)
    for (chapter in chapters) {
        if (chapter.startMs in 1L until durationMs) {
            val frac = (chapter.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            if (frac > 0f && frac < 1f && (boundaries.isEmpty() || frac > boundaries.last() + 0.0001f)) {
                boundaries.add(frac)
            }
        }
    }
    return boundaries.toFloatArray()
}

/**
 * Formats a chapter's length compactly (e.g. "1:30", "0:45", "1:04:12").
 */
fun formatChapterLength(durationMs: Long): String = formatCompactDuration(durationMs)

/**
 * Formats the scrub preview label, appending the chapter title when 2 or more chapters exist,
 * e.g. "12:34 · Part B". Falls back to the plain formatted timestamp when no chapter matches.
 */
fun formatScrubPreviewLabel(
    positionMs: Long,
    chapters: List<VideoChapter>
): String {
    val timeText = formatDuration(positionMs)
    if (chapters.size < 2) return timeText
    val chapter = ChapterNavigation.findChapterAtPosition(chapters, positionMs) ?: return timeText
    return "$timeText · ${chapter.title}"
}

/**
 * Lazily extracts and caches small (~160px wide) chapter start thumbnails using
 * [MediaMetadataRetriever.getScaledFrameAtTime] on [Dispatchers.IO].
 *
 * Uses a single-permit semaphore so background frame extraction never contends with active
 * hardware video decoding while playback continues behind the Chapters section.
 */
internal object ChapterThumbnailLoader {
    private const val TARGET_WIDTH_PX = 160
    private const val TARGET_HEIGHT_PX = 160
    private const val MAX_CACHE_ENTRIES = 64
    private const val MAX_FAILED_ENTRIES = 128

    private val cacheLock = Any()
    private val bitmapCache = LruCache<String, Bitmap>(MAX_CACHE_ENTRIES)
    private val failedKeys = LinkedHashSet<String>()
    private val decodeSemaphore = Semaphore(permits = 1)

    private fun cacheKey(videoUri: String, startMs: Long): String = "$videoUri|$startMs"

    fun getCached(videoUri: String, startMs: Long): Bitmap? {
        val key = cacheKey(videoUri, startMs)
        return synchronized(cacheLock) {
            bitmapCache.get(key)?.takeIf { !it.isRecycled }
        }
    }

    suspend fun loadThumbnail(
        context: Context,
        videoUri: String,
        startMs: Long
    ): Bitmap? {
        val key = cacheKey(videoUri, startMs)
        synchronized(cacheLock) {
            bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
            if (key in failedKeys) return null
        }

        return decodeSemaphore.withPermit {
            synchronized(cacheLock) {
                bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withPermit it }
                if (key in failedKeys) return@withPermit null
            }

            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context.applicationContext, Uri.parse(videoUri))
                    val timeUs = startMs.coerceAtLeast(0L) * 1_000L
                    val frame = retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        TARGET_WIDTH_PX,
                        TARGET_HEIGHT_PX
                    )
                    if (frame != null && !frame.isRecycled) {
                        synchronized(cacheLock) {
                            bitmapCache.put(key, frame)
                        }
                        frame
                    } else {
                        markFailed(key)
                        null
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    markFailed(key)
                    null
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }
    }

    private fun markFailed(key: String) {
        synchronized(cacheLock) {
            if (failedKeys.size >= MAX_FAILED_ENTRIES) {
                val first = failedKeys.firstOrNull()
                if (first != null) failedKeys.remove(first)
            }
            failedKeys.add(key)
        }
    }
}

/**
 * Adaptive Chapters section overlay:
 * - Portrait: rounded-top bottom sheet (max 60% height) with drag handle & swipe-down dismiss.
 * - Landscape: right-hand sliding side panel (~40% width) keeping the playing video unobstructed.
 *
 * Playback continues while open; closes via swipe down, tapping outside, close button, or Back.
 */
@Composable
internal fun VideoChaptersOverlay(
    visible: Boolean,
    videoUri: String,
    chapters: List<VideoChapter>,
    currentChapter: VideoChapter?,
    onSelectChapter: (VideoChapter) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chapters.size < 2) return

    BackHandler(enabled = visible) {
        onDismiss()
    }

    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 72.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val containerMaxHeight = maxHeight
        val containerMaxWidth = maxWidth

        LaunchedEffect(visible, isLandscape) {
            if (visible) {
                dragOffsetY.snapTo(0f)
            }
        }

        // Scrim for tap-outside dismissal
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 180)),
            exit = fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 160))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim.copy(alpha = if (isLandscape) 0.24f else 0.44f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("chapters_scrim")
            )
        }

        if (isLandscape) {
            val panelWidth = (containerMaxWidth * 0.40f).coerceIn(280.dp, 420.dp)
            AnimatedVisibility(
                visible = visible,
                enter = if (extras.reducedMotion) {
                    fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
                } else {
                    slideInHorizontally(
                        initialOffsetX = { it },
                        animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 220)
                    ) + fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 160))
                },
                exit = if (extras.reducedMotion) {
                    fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 120))
                } else {
                    slideOutHorizontally(
                        targetOffsetX = { it },
                        animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 180)
                    ) + fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                val panelShape = RoundedCornerShape(
                    topStart = extras.modalRadius,
                    bottomStart = extras.modalRadius
                )
                val safePanelInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
                ChaptersPanelBody(
                    visible = visible,
                    videoUri = videoUri,
                    chapters = chapters,
                    currentChapter = currentChapter,
                    isLandscape = true,
                    dragOffsetY = dragOffsetY,
                    dismissThresholdPx = dismissThresholdPx,
                    onSelectChapter = onSelectChapter,
                    onPreviousChapter = onPreviousChapter,
                    onNextChapter = onNextChapter,
                    onDismiss = onDismiss,
                    modifier = Modifier
                        .width(panelWidth)
                        .fillMaxHeight()
                        .graphicsLayer { translationY = dragOffsetY.value.coerceAtLeast(0f) }
                        .clip(panelShape)
                        .background(colors.cardSurface.copy(alpha = 0.97f))
                        .creamInkModalEdgeBorder(panelShape)
                        .windowInsetsPadding(safePanelInsets)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("chapters_side_panel")
                )
            }
        } else {
            val maxSheetHeight = (containerMaxHeight * 0.60f).coerceAtLeast(240.dp)
            AnimatedVisibility(
                visible = visible,
                enter = if (extras.reducedMotion) {
                    fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
                } else {
                    slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 220)
                    ) + fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 160))
                },
                exit = if (extras.reducedMotion) {
                    fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 120))
                } else {
                    slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 180)
                    ) + fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val sheetShape = RoundedCornerShape(
                    topStart = extras.modalRadius,
                    topEnd = extras.modalRadius
                )
                ChaptersPanelBody(
                    visible = visible,
                    videoUri = videoUri,
                    chapters = chapters,
                    currentChapter = currentChapter,
                    isLandscape = false,
                    dragOffsetY = dragOffsetY,
                    dismissThresholdPx = dismissThresholdPx,
                    onSelectChapter = onSelectChapter,
                    onPreviousChapter = onPreviousChapter,
                    onNextChapter = onNextChapter,
                    onDismiss = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetHeight)
                        .graphicsLayer { translationY = dragOffsetY.value.coerceAtLeast(0f) }
                        .clip(sheetShape)
                        .background(colors.cardSurface)
                        .creamInkModalEdgeBorder(sheetShape)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("chapters_bottom_sheet")
                )
            }
        }
    }
}

@Composable
private fun ChaptersPanelBody(
    visible: Boolean,
    videoUri: String,
    chapters: List<VideoChapter>,
    currentChapter: VideoChapter?,
    isLandscape: Boolean,
    dragOffsetY: Animatable<Float, *>,
    dismissThresholdPx: Float,
    onSelectChapter: (VideoChapter) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Auto-scroll to the active chapter whenever the section opens or video changes
    LaunchedEffect(visible, videoUri) {
        if (visible) {
            val idx = currentChapter?.index ?: 0
            if (idx in chapters.indices) {
                listState.scrollToItem((idx - 1).coerceAtLeast(0))
            }
        }
    }

    // Keep the newly active chapter visible when using the Prev/Next chapter buttons
    val activeIdx = currentChapter?.index
    LaunchedEffect(activeIdx) {
        if (activeIdx != null && activeIdx in chapters.indices) {
            val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (visibleIndices.isNotEmpty() && activeIdx !in visibleIndices) {
                listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
            }
        }
    }

    val extras = LocalYoruneExtras.current
    val nestedScrollConnection = remember(dismissThresholdPx, onDismiss, extras.animationSpeed) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val cur = dragOffsetY.value
                if (cur > 0f && available.y < 0f) {
                    val consumedY = available.y.coerceAtLeast(-cur)
                    scope.launch { dragOffsetY.snapTo((cur + consumedY).coerceAtLeast(0f)) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    scope.launch { dragOffsetY.snapTo((dragOffsetY.value + available.y).coerceAtLeast(0f)) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val cur = dragOffsetY.value
                if (cur > 0f) {
                    if (cur > dismissThresholdPx || available.y > 900f) {
                        onDismiss()
                    } else {
                        dragOffsetY.animateTo(0f, CreamInkMotion.movementSpring(extras.animationSpeed))
                    }
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    if (dragOffsetY.value > dismissThresholdPx) {
                        onDismiss()
                    } else {
                        dragOffsetY.animateTo(0f, CreamInkMotion.movementSpring(extras.animationSpeed))
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val headerDragModifier = Modifier.pointerInput(dismissThresholdPx, onDismiss, extras.animationSpeed) {
        detectVerticalDragGestures(
            onVerticalDrag = { _, dragAmount ->
                scope.launch {
                    dragOffsetY.snapTo((dragOffsetY.value + dragAmount).coerceAtLeast(0f))
                }
            },
            onDragEnd = {
                if (dragOffsetY.value > dismissThresholdPx) {
                    onDismiss()
                } else {
                    scope.launch {
                        dragOffsetY.animateTo(0f, CreamInkMotion.movementSpring(extras.animationSpeed))
                    }
                }
            },
            onDragCancel = {
                scope.launch {
                    dragOffsetY.animateTo(0f, CreamInkMotion.movementSpring(extras.animationSpeed))
                }
            }
        )
    }

    val hasNextChapter = currentChapter == null || currentChapter.index < chapters.lastIndex
    val hasPrevChapter = currentChapter != null

    Column(modifier = modifier.nestedScroll(nestedScrollConnection)) {
        // Drag handle & Header (supports swipe-down dismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier)
        ) {
            if (!isLandscape) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.outlineSubtle)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.chapters_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("chapters_header_title")
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.cardSurface)
                            .border(1.dp, colors.outlineSubtle, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("chapters_header_count")
                    ) {
                        Text(
                            text = chapters.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val prevChapterInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onPreviousChapter,
                        enabled = hasPrevChapter,
                        interactionSource = prevChapterInteraction,
                        modifier = Modifier
                            .yorunePressScale(prevChapterInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("chapters_prev_button")
                    ) {
                        Icon(
                            imageVector = YoruneIcons.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous_chapter),
                            tint = if (hasPrevChapter) colors.onSurface else colors.mutedText.copy(alpha = 0.4f),
                            modifier = Modifier
                                .size(22.dp)
                                .yoruneIconMotion(prevChapterInteraction, YoruneIconMotion.NUDGE_LEFT)
                        )
                    }
                    val nextChapterInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onNextChapter,
                        enabled = hasNextChapter,
                        interactionSource = nextChapterInteraction,
                        modifier = Modifier
                            .yorunePressScale(nextChapterInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("chapters_next_button")
                    ) {
                        Icon(
                            imageVector = YoruneIcons.SkipNext,
                            contentDescription = stringResource(R.string.cd_next_chapter),
                            tint = if (hasNextChapter) colors.onSurface else colors.mutedText.copy(alpha = 0.4f),
                            modifier = Modifier
                                .size(22.dp)
                                .yoruneIconMotion(nextChapterInteraction, YoruneIconMotion.NUDGE_RIGHT)
                        )
                    }
                    val closeChapterInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onDismiss,
                        interactionSource = closeChapterInteraction,
                        modifier = Modifier
                            .yorunePressScale(closeChapterInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("chapters_close_button")
                    ) {
                        Icon(
                            imageVector = YoruneIcons.Close,
                            contentDescription = stringResource(R.string.cd_close_chapters),
                            tint = colors.mutedText,
                            modifier = Modifier
                                .size(20.dp)
                                .yoruneIconMotion(closeChapterInteraction, YoruneIconMotion.BOUNCE)
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = colors.outlineSubtle, thickness = 1.dp)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isLandscape) Modifier.weight(1f) else Modifier.weight(1f, fill = false))
                .testTag("chapters_list")
        ) {
            items(
                items = chapters,
                key = { ch -> "${ch.index}_${ch.startMs}" },
                contentType = { "chapter_row" }
            ) { chapter ->
                val isCurrent = currentChapter?.index == chapter.index
                ChapterListRow(
                    videoUri = videoUri,
                    chapter = chapter,
                    isCurrent = isCurrent,
                    onClick = { onSelectChapter(chapter) }
                )
            }
        }
    }
}

@Composable
private fun ChapterListRow(
    videoUri: String,
    chapter: VideoChapter,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val context = LocalContext.current

    // Lazily load scaled ~160px thumbnail ONLY while this row is visible in the LazyColumn
    val thumbnailBitmap by produceState<Bitmap?>(
        initialValue = ChapterThumbnailLoader.getCached(videoUri, chapter.startMs),
        key1 = videoUri,
        key2 = chapter.startMs
    ) {
        if (value == null) {
            value = ChapterThumbnailLoader.loadThumbnail(context, videoUri, chapter.startMs)
        }
    }

    val rowShape = RoundedCornerShape(extras.smallRadius)
    val rowBg = if (isCurrent) colors.accent.copy(alpha = 0.12f) else colors.background.copy(alpha = 0.45f)
    val rowBorderColor = if (isCurrent) colors.accent else colors.outlineSubtle
    val chapterDurationMs = (chapter.endMs - chapter.startMs).coerceAtLeast(0L)

    val rowInteraction = remember(chapter.index) { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .yorunePressScale(rowInteraction, pressedScale = 0.98f)
            .clip(rowShape)
            .background(rowBg)
            .border(1.dp, rowBorderColor, rowShape)
            .clickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("chapter_row_${chapter.index}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left 16:9 chapter thumbnail with tonal placeholder
        val thumbShape = RoundedCornerShape(8.dp)
        Box(
            modifier = Modifier
                .width(80.dp)
                .height(46.dp)
                .clip(thumbShape)
                .background(creamInkTonalPlateColor(onCard = true))
                .then(
                    if (isCurrent) {
                        Modifier.border(1.5.dp, colors.accent, thumbShape)
                    } else {
                        Modifier.border(1.dp, colors.outlineSubtle, thumbShape)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumbnailBitmap
            if (bmp != null && !bmp.isRecycled) {
                val imgBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imgBitmap,
                    contentDescription = stringResource(R.string.cd_chapter_thumbnail, chapter.index + 1),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = YoruneIcons.Movie,
                    contentDescription = null,
                    tint = colors.mutedText.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${chapter.index + 1}.",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (isCurrent) colors.accent else colors.mutedText,
                    modifier = Modifier.padding(top = 1.dp)
                )
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isCurrent) colors.accent else colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatDuration(chapter.startMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = if (isCurrent) colors.accent else colors.mutedText
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText.copy(alpha = 0.7f)
                )
                Text(
                    text = formatChapterLength(chapterDurationMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = colors.mutedText
                )

                if (isCurrent) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("chapter_now_playing_badge")
                    ) {
                        Icon(
                            imageVector = YoruneIcons.GraphicEq,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(R.string.chapters_now_playing),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.accent,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
