package com.zykrave.yorune.ui.video

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import com.zykrave.yorune.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.zykrave.yorune.data.local.VideoBookmarkEntity
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.media.VideoChapter
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.CreamInkAdaptiveButtonRow
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkChipMinHeight
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneAnimatedPlayPauseIcon
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneFilterChipBorder
import com.zykrave.yorune.ui.theme.yoruneFilterChipColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneSliderColors
import com.zykrave.yorune.ui.theme.yoruneSwitchColors
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
internal enum class VideoAspectMode(val label: String, val resizeMode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    CROP("Crop", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FIXED_WIDTH("Width", AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH),
    FIXED_HEIGHT("Height", AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT)
}

internal data class SelectableTrack(
    val id: String,
    val label: String,
    val group: TrackGroup?,
    val trackIndex: Int,
    val selected: Boolean
)

/**
 * Crisp thin-line screen orientation toggle icon matching Yorune's minimalist rounded line style.
 */
internal val ThinScreenOrientationIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ThinScreenOrientation",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val strokeColor = SolidColor(Color.Black)
        val strokeW = 1.65f
        // Tilted rounded screen outline
        path(
            fill = null,
            stroke = strokeColor,
            strokeLineWidth = strokeW,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9.65f, 5.35f)
            quadTo(10.5f, 4.5f, 11.35f, 5.35f)
            lineTo(18.65f, 12.65f)
            quadTo(19.5f, 13.5f, 18.65f, 14.35f)
            lineTo(14.35f, 18.65f)
            quadTo(13.5f, 19.5f, 12.65f, 18.65f)
            lineTo(5.35f, 11.35f)
            quadTo(4.5f, 10.5f, 5.35f, 9.65f)
            close()
        }
        // Top-right rotation arc & arrowhead
        path(
            fill = null,
            stroke = strokeColor,
            strokeLineWidth = strokeW,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(15.5f, 3.2f)
            quadTo(19.6f, 4.4f, 20.8f, 8.5f)
            moveTo(18.3f, 8.5f)
            lineTo(20.8f, 8.5f)
            lineTo(20.8f, 6.0f)
        }
        // Bottom-left rotation arc & arrowhead
        path(
            fill = null,
            stroke = strokeColor,
            strokeLineWidth = strokeW,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8.5f, 20.8f)
            quadTo(4.4f, 19.6f, 3.2f, 15.5f)
            moveTo(5.7f, 15.5f)
            lineTo(3.2f, 15.5f)
            lineTo(3.2f, 18.0f)
        }
    }.build()
}

/**
 * Isolated seek bar & time labels.
 * Position state lives ONLY here so playback progression never recomposes the rest of the overlay.
 * Polls ExoPlayer at ~4Hz ONLY when controls are visible, playing, in foreground, and not in PiP.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoTimelineBar(
    player: ExoPlayer?,
    videoUri: String,
    durationMs: Long,
    isPlaying: Boolean,
    controlsVisible: Boolean,
    isInForeground: Boolean,
    isInPipMode: Boolean,
    seekSignalProvider: () -> Int,
    onTouchHud: () -> Unit,
    chapters: List<VideoChapter> = emptyList(),
    onPositionSeeked: (Long) -> Unit = {},
    onScrubPreviewChanged: (String?) -> Unit = {},
    onScrubbingChanged: (Boolean) -> Unit = {},
    externalPositionMsFlow: StateFlow<Long>? = null,
    onExternalSeekTo: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor = colors.onOverlay.copy(alpha = 0.35f)
    val thumbColor = colors.onOverlay

    val fallbackPositionFlow = remember { MutableStateFlow(0L) }
    val activeExternalPositionFlow = externalPositionMsFlow ?: fallbackPositionFlow
    val externalPositionMs by activeExternalPositionFlow.collectAsStateWithLifecycle()
    val hasExternalPosition = externalPositionMsFlow != null

    var displayPositionMs by remember(videoUri) {
        mutableLongStateOf(
            player?.currentPosition?.coerceAtLeast(0L)
                ?: if (hasExternalPosition) externalPositionMs.coerceAtLeast(0L) else 0L
        )
    }
    var isScrubbing by remember(videoUri) { mutableStateOf(false) }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val hasChapters = chapters.size >= 2
    val boundaryFractions = remember(chapters, safeDuration) {
        computeChapterBoundaryFractions(chapters, safeDuration)
    }
    val latestChapters by rememberUpdatedState(chapters)
    val latestHasChapters by rememberUpdatedState(hasChapters)
    val latestOnPositionSeeked by rememberUpdatedState(onPositionSeeked)
    val latestOnScrubPreviewChanged by rememberUpdatedState(onScrubPreviewChanged)
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    val latestSeekSignalProvider by rememberUpdatedState(seekSignalProvider)

    DisposableEffect(videoUri) {
        onDispose {
            latestOnScrubbingChanged(false)
            latestOnScrubPreviewChanged(null)
        }
    }

    // Sync immediately whenever controls become visible, video changes, or external position updates
    LaunchedEffect(player, hasExternalPosition, externalPositionMs, videoUri, controlsVisible) {
        if (!isScrubbing) {
            if (player != null) {
                displayPositionMs = player.currentPosition.coerceAtLeast(0L)
            } else if (hasExternalPosition) {
                displayPositionMs = externalPositionMs.coerceAtLeast(0L)
            }
        }
    }

    // Sync immediately whenever an external seek fires without recomposing parent overlays
    LaunchedEffect(player, hasExternalPosition, videoUri, controlsVisible) {
        snapshotFlow { latestSeekSignalProvider() }.collect {
            if (!isScrubbing) {
                if (player != null) {
                    displayPositionMs = player.currentPosition.coerceAtLeast(0L)
                } else if (hasExternalPosition) {
                    displayPositionMs = activeExternalPositionFlow.value.coerceAtLeast(0L)
                }
            }
        }
    }

    // Tick ~4 times/sec ONLY when controls are visible, playing, foreground, and not in PiP
    LaunchedEffect(player, isPlaying, controlsVisible, isInForeground, isInPipMode) {
        if (player == null || !controlsVisible || !isPlaying || !isInForeground || isInPipMode) {
            return@LaunchedEffect
        }
        while (true) {
            if (!isScrubbing) {
                displayPositionMs = player.currentPosition.coerceAtLeast(0L)
            }
            delay(250L)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatDuration(displayPositionMs),
            color = colors.onOverlay,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.testTag("video_elapsed_time")
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .testTag("video_seek_bar")
                .pointerInput(controlsVisible, safeDuration, player, onExternalSeekTo) {
                    if (!controlsVisible) return@pointerInput
                    detectTapGestures { offset ->
                        val target = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * safeDuration).toLong()
                        displayPositionMs = target
                        if (player != null) {
                            player.setSeekParameters(SeekParameters.DEFAULT)
                            player.seekTo(target)
                        } else {
                            onExternalSeekTo?.invoke(target)
                        }
                        latestOnPositionSeeked(target)
                        onTouchHud()
                    }
                }
                .pointerInput(controlsVisible, safeDuration, player, onExternalSeekTo) {
                    if (!controlsVisible) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isScrubbing = true
                            latestOnScrubbingChanged(true)
                            player?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                            val target = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * safeDuration).toLong()
                            displayPositionMs = target
                            if (player != null) player.seekTo(target) else onExternalSeekTo?.invoke(target)
                            if (latestHasChapters) {
                                latestOnScrubPreviewChanged(formatScrubPreviewLabel(target, latestChapters))
                            }
                            onTouchHud()
                        },
                        onHorizontalDrag = { change, _ ->
                            val target = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * safeDuration).toLong()
                            displayPositionMs = target
                            if (player != null) player.seekTo(target) else onExternalSeekTo?.invoke(target)
                            if (latestHasChapters) {
                                latestOnScrubPreviewChanged(formatScrubPreviewLabel(target, latestChapters))
                            }
                            onTouchHud()
                        },
                        onDragEnd = {
                            isScrubbing = false
                            latestOnScrubPreviewChanged(null)
                            if (player != null) {
                                player.setSeekParameters(SeekParameters.DEFAULT)
                                player.seekTo(displayPositionMs)
                            } else {
                                onExternalSeekTo?.invoke(displayPositionMs)
                            }
                            latestOnPositionSeeked(displayPositionMs)
                            latestOnScrubbingChanged(false)
                            onTouchHud()
                        },
                        onDragCancel = {
                            isScrubbing = false
                            latestOnScrubbingChanged(false)
                            latestOnScrubPreviewChanged(null)
                            player?.setSeekParameters(SeekParameters.DEFAULT)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
            ) {
                val barH = 6.dp.toPx()
                val topY = (size.height - barH) / 2f
                val progressFrac = (displayPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                val filledW = (size.width * progressFrac).coerceIn(0f, size.width)

                if (boundaryFractions.isEmpty()) {
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, barH),
                        cornerRadius = CornerRadius(999f, 999f)
                    )
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, topY),
                        size = Size(filledW, barH),
                        cornerRadius = CornerRadius(999f, 999f)
                    )
                } else {
                    val gapPx = 2.dp.toPx()
                    val halfGap = gapPx / 2f
                    val segCorner = CornerRadius(barH / 2f, barH / 2f)
                    val segCount = boundaryFractions.size + 1
                    for (i in 0 until segCount) {
                        val rawStart = if (i == 0) 0f else boundaryFractions[i - 1] * size.width
                        val rawEnd = if (i == segCount - 1) size.width else boundaryFractions[i] * size.width
                        val segLeft = if (i == 0) 0f else rawStart + halfGap
                        val segRight = if (i == segCount - 1) size.width else rawEnd - halfGap
                        val segWidth = segRight - segLeft
                        if (segWidth > 0.5f) {
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(segLeft, topY),
                                size = Size(segWidth, barH),
                                cornerRadius = segCorner
                            )
                            if (filledW > segLeft) {
                                val segFillWidth = (minOf(filledW, segRight) - segLeft).coerceAtLeast(0f)
                                if (segFillWidth > 0.5f) {
                                    drawRoundRect(
                                        color = accentColor,
                                        topLeft = Offset(segLeft, topY),
                                        size = Size(segFillWidth, barH),
                                        cornerRadius = segCorner
                                    )
                                }
                            }
                        }
                    }
                }

                val thumbW = 4.5.dp.toPx()
                val thumbH = 16.dp.toPx()
                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(
                        (filledW - thumbW / 2f).coerceIn(0f, size.width - thumbW),
                        (size.height - thumbH) / 2f
                    ),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(999f, 999f)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = formatDuration(durationMs),
            color = colors.onOverlay,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.testTag("video_total_duration")
        )
    }
}

/**
 * Full-screen controls overlay animated purely with graphicsLayer alpha (zero recomposition/tree teardown).
 * Solid translucent Cream Ink fills only (no blur / heavy glass).
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoControlsOverlay(
    video: VideoItemEntity,
    player: ExoPlayer?,
    durationMs: Long,
    isPlaying: Boolean,
    controlsVisible: Boolean,
    isInForeground: Boolean,
    isInPipMode: Boolean,
    screenLocked: Boolean,
    activeDecoderIsHw: Boolean,
    audioOnlyMode: Boolean,
    orientationOverridden: Boolean,
    playbackSpeed: Float,
    repeatLoop: Boolean,
    abActive: Boolean,
    zoomScale: Float,
    hasPrevious: Boolean,
    hasNext: Boolean,
    hiddenCtrls: Set<String>,
    seekSignal: Int = 0,
    seekSignalProvider: () -> Int = { seekSignal },
    chapters: List<VideoChapter>,
    currentChapter: VideoChapter?,
    chaptersSheetOpen: Boolean,
    onExit: () -> Unit,
    onToggleDecoder: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenSubSheet: () -> Unit,
    onOpenMoreSheet: () -> Unit,
    onOpenChapters: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onLockScreen: () -> Unit,
    onUnlockScreen: () -> Unit,
    onRotateScreen: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onToggleRepeat: () -> Unit,
    onCycleAbRepeat: () -> Unit,
    onScreenshot: () -> Unit,
    onCycleZoom: () -> Unit,
    onEnterPip: () -> Unit,
    onCycleAspect: () -> Unit,
    onPositionSeeked: (Long) -> Unit,
    onScrubPreviewChanged: (String?) -> Unit,
    onTouchHud: () -> Unit,
    onScrubbingChanged: (Boolean) -> Unit = {},
    externalPositionMsFlow: StateFlow<Long>? = null,
    onExternalSeekTo: ((Long) -> Unit)? = null
) {
    val colors = LocalYoruneColors.current
    val hasChapters = chapters.size >= 2
    val safeOverlayInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (controlsVisible) 160 else 200),
        label = "video_controls_alpha"
    )
    val interactive = controlsVisible && controlsAlpha > 0.05f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = controlsAlpha }
    ) {
        if (screenLocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(safeOverlayInsets)
                    .padding(20.dp)
            ) {
                OverlayCircleButton(
                    icon = Icons.Rounded.LockOpen,
                    contentDescription = stringResource(R.string.cd_video_unlock),
                    enabled = interactive,
                    motion = YoruneIconMotion.BOUNCE,
                    onClick = onUnlockScreen,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .testTag("video_unlock_button")
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(safeOverlayInsets)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        OverlayCircleButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_video_exit),
                            enabled = interactive,
                            motion = YoruneIconMotion.NUDGE_LEFT,
                            onClick = onExit,
                            modifier = Modifier.testTag("video_back_button")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.overlay)
                                .border(1.dp, colors.overlayBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = video.displayName,
                                color = colors.onOverlay,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if ("decoder" !in hiddenCtrls) {
                            val decoderInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .yorunePressScale(decoderInteraction, pressedScale = 0.96f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.overlay)
                                    .border(1.dp, colors.overlayBorder, RoundedCornerShape(999.dp))
                                    .then(
                                        if (interactive) {
                                            Modifier.clickable(
                                                interactionSource = decoderInteraction,
                                                indication = LocalIndication.current,
                                                onClick = onToggleDecoder
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("video_decoder_toggle")
                            ) {
                                Text(
                                    text = if (activeDecoderIsHw) "HW" else "SW",
                                    color = colors.onOverlay,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        if ("audio_track" !in hiddenCtrls) {
                            OverlayCircleButton(
                                icon = Icons.Rounded.MusicNote,
                                contentDescription = stringResource(R.string.cd_video_audio_track),
                                enabled = interactive,
                                motion = YoruneIconMotion.BOUNCE,
                                onClick = onOpenAudioSheet
                            )
                        }
                        if ("subtitles" !in hiddenCtrls) {
                            OverlayCircleButton(
                                icon = Icons.Rounded.ClosedCaption,
                                contentDescription = stringResource(R.string.cd_video_subtitles),
                                enabled = interactive,
                                motion = YoruneIconMotion.BOUNCE,
                                onClick = onOpenSubSheet
                            )
                        }
                        OverlayCircleButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            enabled = interactive,
                            motion = YoruneIconMotion.BOUNCE,
                            onClick = onOpenMoreSheet
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlayCircleButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.pip_action_previous),
                        enabled = interactive,
                        dimmed = !hasPrevious,
                        motion = YoruneIconMotion.NUDGE_LEFT,
                        onClick = onPrevious,
                        modifier = Modifier.testTag("video_previous_button")
                    )

                    val centerPlayInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .yorunePressScale(centerPlayInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(colors.overlay)
                            .border(1.dp, colors.overlayBorder, CircleShape)
                            .then(
                                if (interactive) {
                                    Modifier.clickable(
                                        interactionSource = centerPlayInteraction,
                                        indication = LocalIndication.current,
                                        onClick = onTogglePlayPause
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("video_center_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        YoruneAnimatedPlayPauseIcon(
                            isPlaying = isPlaying,
                            tint = colors.onOverlay,
                            contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                            playIcon = Icons.Rounded.PlayArrow,
                            pauseIcon = Icons.Rounded.Pause,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    OverlayCircleButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.pip_action_next),
                        enabled = interactive,
                        dimmed = !hasNext,
                        motion = YoruneIconMotion.NUDGE_RIGHT,
                        onClick = onNext,
                        modifier = Modifier.testTag("video_next_button")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = maxWidth),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if ("audio_mode" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.Headphones,
                                        contentDescription = stringResource(R.string.cd_video_audio_only),
                                        active = audioOnlyMode,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onToggleAudioOnly
                                    )
                                }
                                if ("lock" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.Lock,
                                        contentDescription = stringResource(R.string.cd_video_lock),
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onLockScreen,
                                        modifier = Modifier.testTag("video_lock_button")
                                    )
                                }
                                if ("rotate" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = ThinScreenOrientationIcon,
                                        contentDescription = stringResource(R.string.cd_video_rotate),
                                        active = orientationOverridden,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onRotateScreen,
                                        modifier = Modifier.testTag("video_rotate_button")
                                    )
                                }
                                if (hasChapters) {
                                    OverlayCircleButton(
                                        icon = ThinChaptersIcon,
                                        contentDescription = stringResource(R.string.cd_video_chapters),
                                        active = chaptersSheetOpen,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.NUDGE_RIGHT,
                                        onClick = onOpenChapters,
                                        modifier = Modifier.testTag("video_chapters_button")
                                    )
                                }
                                if ("speed" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.Speed,
                                        contentDescription = stringResource(R.string.cd_video_speed),
                                        active = kotlin.math.abs(playbackSpeed - 1f) > 0.02f,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onOpenSpeedSheet
                                    )
                                }
                                if ("repeat" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = if (repeatLoop) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        contentDescription = stringResource(R.string.cd_video_repeat),
                                        active = repeatLoop,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onToggleRepeat
                                    )
                                }
                                if ("ab_repeat" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.Sync,
                                        contentDescription = stringResource(R.string.cd_video_ab_repeat),
                                        active = abActive,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.SPIN,
                                        onClick = onCycleAbRepeat
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if ("screenshot" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.Camera,
                                        contentDescription = stringResource(R.string.cd_video_screenshot),
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onScreenshot
                                    )
                                }
                                if ("zoom" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.ZoomIn,
                                        contentDescription = stringResource(R.string.cd_video_zoom),
                                        active = kotlin.math.abs(zoomScale - 1f) > 0.02f,
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onCycleZoom
                                    )
                                }
                                if ("pip" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.cd_video_pip),
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onEnterPip,
                                        modifier = Modifier.testTag("video_pip_button")
                                    )
                                }
                                if ("aspect" !in hiddenCtrls) {
                                    OverlayCircleButton(
                                        icon = Icons.Rounded.Fullscreen,
                                        contentDescription = stringResource(R.string.cd_video_aspect),
                                        enabled = interactive,
                                        motion = YoruneIconMotion.BOUNCE,
                                        onClick = onCycleAspect
                                    )
                                }
                            }
                        }
                    }

                    if (hasChapters && currentChapter != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        CurrentChapterLabel(
                            chapter = currentChapter,
                            enabled = interactive,
                            onClick = onOpenChapters
                        )
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    VideoTimelineBar(
                        player = player,
                        videoUri = video.uri,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        controlsVisible = controlsVisible,
                        isInForeground = isInForeground,
                        isInPipMode = isInPipMode,
                        seekSignalProvider = seekSignalProvider,
                        onTouchHud = onTouchHud,
                        chapters = chapters,
                        onPositionSeeked = onPositionSeeked,
                        onScrubPreviewChanged = onScrubPreviewChanged,
                        onScrubbingChanged = onScrubbingChanged,
                        externalPositionMsFlow = externalPositionMsFlow,
                        onExternalSeekTo = onExternalSeekTo
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentChapterLabel(
    chapter: VideoChapter,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val cdText = stringResource(R.string.cd_current_chapter, chapter.title)
    val labelInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .yorunePressScale(labelInteraction, pressedScale = 0.96f)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = labelInteraction,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) { contentDescription = cdText }
            .testTag("video_current_chapter_label"),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedContent(
            targetState = chapter,
            transitionSpec = {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
            },
            label = "current_chapter_label_fade"
        ) { activeChapter ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.overlay)
                    .border(1.dp, colors.overlayBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = activeChapter.title,
                    color = colors.onOverlay,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = YoruneIcons.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onOverlay.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun OverlayCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    motion: YoruneIconMotion = YoruneIconMotion.NONE
) {
    val colors = LocalYoruneColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .yorunePressScale(interactionSource, pressedScale = 0.92f)
            .graphicsLayer { alpha = if (dimmed) 0.38f else 1f }
            .clip(CircleShape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(if (active) colors.accent else colors.overlay)
                .border(1.dp, if (active) colors.accent else colors.overlayBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) colors.onAccent else colors.onOverlay,
                modifier = Modifier
                    .size(21.dp)
                    .yoruneIconMotion(interactionSource, motion)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoPlayerSheets(
    context: Context,
    video: VideoItemEntity,
    player: ExoPlayer?,
    audioTracks: List<SelectableTrack>,
    subtitleTracks: List<SelectableTrack>,
    bookmarks: List<VideoBookmarkEntity>,
    hiddenCtrls: Set<String>,
    playbackSpeed: Float,
    rotationLocked: Boolean,
    sleepTimerMins: Int,
    showAudioSheet: Boolean,
    showSubSheet: Boolean,
    showSpeedSheet: Boolean,
    showMoreSheet: Boolean,
    showBookmarkDialog: Boolean,
    showControlCustomizer: Boolean,
    onDismissAudioSheet: () -> Unit,
    onDismissSubSheet: () -> Unit,
    onDismissSpeedSheet: () -> Unit,
    onDismissMoreSheet: () -> Unit,
    onDismissBookmarkDialog: () -> Unit,
    onDismissControlCustomizer: () -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onFrameStep: () -> Unit,
    onOpenBookmarkDialog: () -> Unit,
    onRotationLockChanged: (Boolean) -> Unit,
    onSleepTimerChanged: (Int) -> Unit,
    onJumpToBookmark: (Long) -> Unit,
    onOpenControlCustomizer: () -> Unit,
    onSaveBookmark: (Long, String) -> Unit,
    onToggleControlVisibility: (String, Boolean) -> Unit,
    onSelectAudioTrack: ((SelectableTrack) -> Unit)? = null,
    onSelectSubtitleTrack: ((SelectableTrack) -> Unit)? = null
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
    val dialogShape = RoundedCornerShape(extras.modalRadius)

    if (showAudioSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissAudioSheet,
            shape = sheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("Audio Tracks", style = MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(10.dp))
                if (audioTracks.isEmpty()) {
                    Text("Default embedded audio track active.", style = MaterialTheme.typography.bodyMedium, color = colors.mutedText)
                } else {
                    audioTracks.forEach { track ->
                        FilterChip(
                            selected = track.selected,
                            onClick = {
                                if (onSelectAudioTrack != null) {
                                    onSelectAudioTrack(track)
                                } else {
                                    val grp = track.group
                                    if (player != null && grp != null) {
                                        player.trackSelectionParameters = player.trackSelectionParameters
                                            .buildUpon()
                                            .setOverrideForType(TrackSelectionOverride(grp, listOf(track.trackIndex)))
                                            .build()
                                    }
                                }
                                onDismissAudioSheet()
                            },
                            label = { Text(track.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = track.selected),
                            modifier = Modifier
                                .padding(vertical = 2.dp)
                                .heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
            }
        }
    }

    if (showSubSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissSubSheet,
            shape = sheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("Subtitles (SRT / ASS / SSA / VTT)", style = MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(8.dp))
                subtitleTracks.forEach { track ->
                    FilterChip(
                        selected = track.selected,
                        onClick = {
                            if (onSelectSubtitleTrack != null) {
                                onSelectSubtitleTrack(track)
                            } else if (player != null) {
                                val builder = player.trackSelectionParameters.buildUpon()
                                if (track.group == null) {
                                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                } else {
                                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    builder.setOverrideForType(TrackSelectionOverride(track.group, listOf(track.trackIndex)))
                                }
                                player.trackSelectionParameters = builder.build()
                            }
                            onDismissSubSheet()
                        },
                        label = { Text(track.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneFilterChipColors(),
                        border = yoruneFilterChipBorder(selected = track.selected),
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .heightIn(min = CreamInkChipMinHeight)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                CreamInkAdaptiveButtonRow(
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp,
                    primaryButton = {
                        Button(
                            onClick = onLoadExternalSubtitle,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneButtonColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            CreamInkButtonLabel("Load External Subtitle")
                        }
                    },
                    secondaryButton = {
                        TextButton(
                            onClick = {
                                val query = Uri.encode(video.title)
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.opensubtitles.org/en/search2/sublanguageid-all/moviename-$query"))
                                    )
                                }
                            },
                            colors = yoruneTextButtonColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            CreamInkButtonLabel("Search Online")
                        }
                    }
                )
            }
        }
    }

    if (showSpeedSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissSpeedSheet,
            shape = sheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
                Text(
                    "Playback Speed · %.2fx".format(playbackSpeed),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Slider(
                    value = playbackSpeed,
                    onValueChange = { spd ->
                        onSpeedChanged(spd)
                        player?.playbackParameters = PlaybackParameters(spd)
                    },
                    valueRange = 0.25f..4.0f,
                    colors = yoruneSliderColors()
                )
                val speedPresets = remember { listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f) }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(speedPresets, key = { it }, contentType = { "speed_preset_chip" }) { spd ->
                        val isSelected = kotlin.math.abs(playbackSpeed - spd) < 0.04f
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onSpeedChanged(spd)
                                player?.playbackParameters = PlaybackParameters(spd)
                            },
                            label = { Text("${spd}x", maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissMoreSheet,
            shape = sheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Video Controls & Tools", style = MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                CreamInkAdaptiveButtonRow(
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp,
                    primaryButton = {
                        Button(
                            onClick = onFrameStep,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneButtonColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            CreamInkButtonLabel("Frame Step +1")
                        }
                    },
                    secondaryButton = {
                        Button(
                            onClick = onOpenBookmarkDialog,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneButtonColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel("Bookmark")
                        }
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Rotation Lock",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(checked = rotationLocked, onCheckedChange = onRotationLockChanged, colors = yoruneSwitchColors())
                }
                Text("Sleep Timer", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sleepPresets = remember { listOf(0, 15, 30, 45, 60) }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(sleepPresets, key = { it }, contentType = { "sleep_preset_chip" }) { m ->
                        val isSelected = sleepTimerMins == m
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSleepTimerChanged(m) },
                            label = { Text(if (m == 0) "Off" else "${m}m", maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
                if (bookmarks.isNotEmpty()) {
                    Text("Saved Bookmarks", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    bookmarks.forEach { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .creamInkCard(RoundedCornerShape(10.dp))
                                .clickable { onJumpToBookmark(bm.timestampMs) }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                bm.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 12.dp)
                            )
                            Text(
                                formatDuration(bm.timestampMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onOpenControlCustomizer,
                    colors = yoruneTextButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    CreamInkButtonLabel("Customize Visible Video Controls")
                }
            }
        }
    }

    if (showBookmarkDialog) {
        val snapshotPos = remember { player?.currentPosition?.coerceAtLeast(0L) ?: 0L }
        var label by remember { mutableStateOf("Scene at ${formatDuration(snapshotPos)}") }
        AlertDialog(
            onDismissRequest = onDismissBookmarkDialog,
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Add Video Bookmark") },
            text = {
                CreamInkTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { onSaveBookmark(snapshotPos, label) }
                ) { CreamInkButtonLabel("Save") }
            },
            dismissButton = {
                TextButton(onClick = onDismissBookmarkDialog, colors = yoruneTextButtonColors()) {
                    CreamInkButtonLabel("Cancel")
                }
            }
        )
    }

    if (showControlCustomizer) {
        val controlItems = listOf(
            "decoder" to "HW/SW Decoder",
            "audio_track" to "Audio Track Selector",
            "subtitles" to "Subtitles Button",
            "audio_mode" to "Headphone / Audio-Only",
            "lock" to "Screen Lock",
            "rotate" to "Manual Rotation",
            "speed" to "Playback Speed",
            "repeat" to "Loop Video",
            "ab_repeat" to "A-B Repeat",
            "screenshot" to "Screenshot",
            "zoom" to "Zoom",
            "pip" to "Picture-in-Picture",
            "aspect" to "Aspect Ratio"
        )
        AlertDialog(
            onDismissRequest = onDismissControlCustomizer,
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Customize Video Controls") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    controlItems.forEach { (key, title) ->
                        val shown = key !in hiddenCtrls
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 12.dp)
                            )
                            Switch(
                                checked = shown,
                                onCheckedChange = { show -> onToggleControlVisibility(key, show) },
                                colors = yoruneSwitchColors()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissControlCustomizer, colors = yoruneTextButtonColors()) {
                    CreamInkButtonLabel("Done")
                }
            }
        )
    }
}
