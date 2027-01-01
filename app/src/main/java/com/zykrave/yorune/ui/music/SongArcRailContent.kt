package com.zykrave.yorune.ui.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.CreamInkAudioQualityBadge
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.DefaultCoverGenerator
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatAudioSpecsLabel
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.isHdAudioTrack
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val RAIL_MID_REACH = 56.dp
private val RAIL_CARD_START = 84.dp
private val RAIL_INNER_ARC_OFFSET = 6.dp
private val RAIL_TICK_DOTS_OFFSET = 14.dp
private val RAIL_NODE_DIAMETER = 12.dp
private val RAIL_NODE_CENTER_DOT_RADIUS = 2.5.dp
private val RAIL_ITEM_SPACING = 10.dp
private val RAIL_EDGE_FADE_ZONE = 60.dp

/**
 * Exact circular arc geometry derived from the full list viewport height:
 *   h = height / 2
 *   s = 56.dp (clamped to h only if viewport height < 112.dp)
 *   R = (h*h + s*s) / (2*s)
 *
 * The circle center sits off-screen at (s - R, h) so its right edge reaches 56.dp from the
 * start edge at vertical center (y = h) and 0.dp at the top (y = 0) and bottom (y = height).
 */
private class ArcRailGeometry(
    val height: Float,
    val width: Float,
    val reachPx: Float,
    val isRtl: Boolean
) {
    val h: Float = (height * 0.5f).coerceAtLeast(1f)
    val s: Float = minOf(reachPx, h).coerceAtLeast(1f)
    val radius: Float = (h * h + s * s) / (2f * s)
    val centerX: Float = s - radius
    val centerY: Float = h
    val maxHalfAngle: Float = asin((h / radius).coerceIn(0.01f, 1f))

    /** Distance from the start edge (left in LTR, right in RTL) to the main arc at pixel [y]. */
    fun arcXFromStart(y: Float): Float {
        val dy = y - centerY
        val underRoot = (radius * radius - dy * dy).coerceAtLeast(0f)
        return centerX + sqrt(underRoot)
    }

    /** Converts a start-edge coordinate into Canvas pixel X (mirrors automatically for RTL). */
    fun toCanvasX(xFromStart: Float): Float {
        return if (isRtl) width - xFromStart else xFromStart
    }

    /** Smooth edge fade factor in [0f, 1f] within [fadePx] of the top or bottom edge. */
    fun edgeAlpha(y: Float, fadePx: Float): Float {
        if (fadePx <= 0f) return 1f
        val topFade = (y / fadePx).coerceIn(0f, 1f)
        val bottomFade = ((height - y) / fadePx).coerceIn(0f, 1f)
        return minOf(topFade, bottomFade)
    }
}

/**
 * Finite LazyColumn-backed **Arc Rail** song view style.
 *
 * Uses one Canvas behind the LazyColumn, reads `LazyListState.layoutInfo.visibleItemsInfo`
 * strictly in the draw/layer phase so scrolling never recomposes the list, keeps song cards
 * straight at `84.dp` from the start edge, mirrors cleanly for RTL, and adapts to any
 * portrait/landscape height using Cream Ink theme tokens.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongArcRailContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long> = remember { MutableStateFlow(0L) },
    durationMs: Long = 0L,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
    emptyMessage: String = "No songs yet",
    onPickSafFolder: (() -> Unit)? = null,
    showAudioSpecs: Boolean = false,
    showHdAudioBadge: Boolean = false,
    showTrackDuration: Boolean = true,
    showPlayCount: Boolean = false,
    followPlayingSong: Boolean = false,
    followListKey: Any = "arc_rail",
    userBusyPaused: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val cs = MaterialTheme.colorScheme
    val accent = cs.primary
    val bgColor = cs.background
    val hairline = colors.hairline
    val muted = colors.mutedText
    val navBarVisibility = LocalNavBarVisibility.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding, bottom = bottomPadding.calculateBottomPadding())
        ) {
            CreamInkEmptyState(
                message = emptyMessage,
                actionLabel = if (onPickSafFolder != null) "Add Folder" else null,
                onAction = onPickSafFolder
            )
        }
        return
    }

    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } }
    }
    val followAdapter = rememberFollowScrollAdapter(listState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingTargetIndex,
        listKey = followListKey,
        enabled = followPlayingSong,
        userBusyPaused = userBusyPaused
    )
    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)

    val reachPx = with(density) { RAIL_MID_REACH.toPx() }
    val cardStartPx = with(density) { RAIL_CARD_START.toPx() }
    val innerArcOffsetPx = with(density) { RAIL_INNER_ARC_OFFSET.toPx() }
    val tickDotsOffsetPx = with(density) { RAIL_TICK_DOTS_OFFSET.toPx() }
    val accentArcStrokePx = with(density) { 2.dp.toPx() }
    val hairlineStrokePx = with(density) { 1.dp.toPx() }
    val nodeRadiusPx = with(density) { (RAIL_NODE_DIAMETER / 2f).toPx() }
    val nodeRingStrokePx = with(density) { 1.5.dp.toPx() }
    val centerDotRadiusPx = with(density) { RAIL_NODE_CENTER_DOT_RADIUS.toPx() }
    val minorTickDotRadiusPx = with(density) { 1.5.dp.toPx() }
    val majorTickDotRadiusPx = with(density) { 2.25.dp.toPx() }
    val tickSpacingPx = with(density) { 16.dp.toPx() }
    val itemSpacingPx = with(density) { RAIL_ITEM_SPACING.toPx() }
    val edgeFadePx = with(density) { RAIL_EDGE_FADE_ZONE.toPx() }
    val cardShape = RoundedCornerShape(18.dp)
    val mainArcPath = remember { Path() }
    val innerArcPath = remember { Path() }

    Box(modifier = Modifier.fillMaxSize()) {
        // Single Canvas strictly behind the LazyColumn.
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.height <= 1f || size.width <= 1f) return@Canvas

            val geometry = ArcRailGeometry(
                height = size.height,
                width = size.width,
                reachPx = reachPx,
                isRtl = isRtl
            )

            // 1. Primary 2dp accent arc + thin hairline arc just inside it
            val arcSteps = 56
            mainArcPath.reset()
            innerArcPath.reset()
            val innerRadius = (geometry.radius - innerArcOffsetPx).coerceAtLeast(1f)
            val tickRadius = (geometry.radius - tickDotsOffsetPx).coerceAtLeast(1f)

            for (i in 0..arcSteps) {
                val frac = i.toFloat() / arcSteps
                val angle = -geometry.maxHalfAngle + (2f * geometry.maxHalfAngle) * frac
                val sinA = sin(angle)
                val cosA = cos(angle)

                val mainX = geometry.toCanvasX(geometry.centerX + geometry.radius * cosA)
                val mainY = geometry.centerY + geometry.radius * sinA

                val innerX = geometry.toCanvasX(geometry.centerX + innerRadius * cosA)
                val innerY = geometry.centerY + innerRadius * sinA

                if (i == 0) {
                    mainArcPath.moveTo(mainX, mainY)
                    innerArcPath.moveTo(innerX, innerY)
                } else {
                    mainArcPath.lineTo(mainX, mainY)
                    innerArcPath.lineTo(innerX, innerY)
                }
            }

            drawPath(
                path = mainArcPath,
                color = accent,
                style = Stroke(width = accentArcStrokePx, cap = StrokeCap.Round)
            )
            drawPath(
                path = innerArcPath,
                color = hairline,
                style = Stroke(width = hairlineStrokePx, cap = StrokeCap.Round)
            )

            // 2. Small tick dots further inside that move along the curve as the list scrolls
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val avgPitchPx = if (visibleItems.size >= 2) {
                val span = (visibleItems.last().offset - visibleItems.first().offset).toFloat()
                (span / (visibleItems.size - 1)).coerceAtLeast(1f)
            } else {
                val singleSize = visibleItems.firstOrNull()?.size?.toFloat() ?: 0f
                (singleSize + itemSpacingPx).coerceAtLeast(1f)
            }
            val scrollPx = listState.firstVisibleItemIndex * avgPitchPx + listState.firstVisibleItemScrollOffset
            val scrollAngleRad = scrollPx / tickRadius
            val tickStepRad = (tickSpacingPx / tickRadius).coerceAtLeast(0.01f)
            val firstTickIdx = ((scrollAngleRad - geometry.maxHalfAngle) / tickStepRad).toInt() - 1
            val lastTickIdx = ((scrollAngleRad + geometry.maxHalfAngle) / tickStepRad).toInt() + 1

            for (tickIdx in firstTickIdx..lastTickIdx) {
                val angle = tickIdx * tickStepRad - scrollAngleRad
                if (angle < -geometry.maxHalfAngle || angle > geometry.maxHalfAngle) continue
                val dotY = geometry.centerY + tickRadius * sin(angle)
                val dotXFromStart = geometry.centerX + tickRadius * cos(angle)
                if (dotXFromStart < -majorTickDotRadiusPx || dotY < 0f || dotY > size.height) continue

                val fade = geometry.edgeAlpha(dotY, edgeFadePx * 0.55f)
                if (fade <= 0.02f) continue

                val isMajor = ((tickIdx % 4) + 4) % 4 == 0
                drawCircle(
                    color = muted.copy(alpha = (if (isMajor) 0.65f else 0.36f) * fade),
                    radius = if (isMajor) majorTickDotRadiusPx else minorTickDotRadiusPx,
                    center = Offset(geometry.toCanvasX(dotXFromStart), dotY)
                )
            }

            // 3. Per-visible-card 12dp node (ring + center dot) and 1dp horizontal line to card edge
            val viewportStartOffset = layoutInfo.viewportStartOffset
            visibleItems.forEach { info ->
                if (info.index !in tracks.indices) return@forEach
                val visualTopY = (info.offset - viewportStartOffset).toFloat()
                val centerY = visualTopY + info.size * 0.5f
                if (centerY < -nodeRadiusPx || centerY > size.height + nodeRadiusPx) return@forEach

                val fade = geometry.edgeAlpha(centerY, edgeFadePx)
                if (fade <= 0.02f) return@forEach

                val nodeXFromStart = geometry.arcXFromStart(centerY)
                val isCurrent = info.index == playingTargetIndex
                val lineColor = (if (isCurrent) accent else hairline).copy(alpha = fade)
                val nodeColor = (if (isCurrent) accent else muted.copy(alpha = 0.78f)).copy(alpha = fade)

                val lineStart = geometry.toCanvasX(nodeXFromStart + nodeRadiusPx)
                val lineEnd = geometry.toCanvasX(cardStartPx)
                drawLine(
                    color = lineColor,
                    start = Offset(lineStart, centerY),
                    end = Offset(lineEnd, centerY),
                    strokeWidth = hairlineStrokePx,
                    cap = StrokeCap.Round
                )

                val nodeCenter = Offset(geometry.toCanvasX(nodeXFromStart), centerY)
                // Clean background cutout so the arc line breaks neatly inside the ring
                drawCircle(
                    color = bgColor.copy(alpha = fade),
                    radius = nodeRadiusPx,
                    center = nodeCenter
                )
                drawCircle(
                    color = nodeColor,
                    radius = nodeRadiusPx,
                    center = nodeCenter,
                    style = Stroke(width = nodeRingStrokePx)
                )
                drawCircle(
                    color = nodeColor,
                    radius = centerDotRadiusPx,
                    center = nodeCenter
                )
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = RAIL_CARD_START,
                end = 16.dp,
                top = topPadding + 6.dp,
                bottom = bottomPadding.calculateBottomPadding() + 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(RAIL_ITEM_SPACING),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navBarVisibility.nestedScrollConnection)
        ) {
            itemsIndexed(
                items = tracks,
                key = { _, t -> t.uri },
                contentType = { _, _ -> "arc_rail_row" }
            ) { idx, track ->
                val isCurrent = track.uri == playingUri
                val isSelected = track.uri in selectedUris
                val cardBg = if (isSelected) cs.primaryContainer else colors.cardSurface
                val cardBorder = when {
                    isCurrent -> BorderStroke(1.5.dp, accent)
                    isSelected -> BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                    else -> BorderStroke(1.dp, hairline)
                }

                val subtitleText = remember(track.artist, track.durationMs, track.playCount, showTrackDuration, showPlayCount) {
                    buildList {
                        if (track.artist.isNotBlank()) add(track.artist)
                        if (showTrackDuration) add(formatDuration(track.durationMs))
                        if (showPlayCount && track.playCount > 0) {
                            add(if (track.playCount == 1) "1 play" else "${track.playCount} plays")
                        }
                    }.joinToString(" · ")
                }
                val specsLabel = remember(track.mimeType, track.displayName, track.bitrateKbps, showAudioSpecs) {
                    if (showAudioSpecs) formatAudioSpecsLabel(track) else null
                }
                val showHdBadge = remember(track.mimeType, track.displayName, track.bitrateKbps, showHdAudioBadge) {
                    showHdAudioBadge && isHdAudioTrack(track)
                }
                val resolvedDurationMs = if (isCurrent && durationMs > 0L) durationMs else track.durationMs

                Surface(
                    shape = cardShape,
                    color = cardBg,
                    border = cardBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .graphicsLayer {
                            // Read visible item offset in graphicsLayer phase (zero recomposition).
                            val layoutInfo = listState.layoutInfo
                            val vh = layoutInfo.viewportSize.height.toFloat()
                            val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                            if (info != null && vh > 0f) {
                                val visualTopY = (info.offset - layoutInfo.viewportStartOffset).toFloat()
                                val centerY = visualTopY + info.size * 0.5f
                                val topFade = (centerY / edgeFadePx).coerceIn(0f, 1f)
                                val bottomFade = ((vh - centerY) / edgeFadePx).coerceIn(0f, 1f)
                                alpha = minOf(topFade, bottomFade)
                            }
                        }
                        .combinedClickable(
                            onClick = {
                                if (selectedUris.isNotEmpty()) {
                                    onToggleSelect(track.uri)
                                } else {
                                    onTrackClick(idx)
                                }
                            },
                            onLongClick = { onToggleSelect(track.uri) }
                        )
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                MediaArtworkBox(
                                    artworkUri = track.artworkUri,
                                    contentDescription = track.title,
                                    decodeSizePx = 128,
                                    cornerRadius = 12.dp,
                                    audioTrackUri = track.uri,
                                    audioSizeBytes = track.sizeBytes,
                                    audioDefaultCoverKey = DefaultCoverGenerator.coverKey(track),
                                    modifier = Modifier.size(46.dp)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = YoruneIcons.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = accent,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) accent else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (subtitleText.isNotEmpty()) {
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (showHdBadge || specsLabel != null) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (showHdBadge) {
                                            CreamInkAudioQualityBadge(label = "HQ")
                                        }
                                        if (specsLabel != null) {
                                            Text(
                                                text = specsLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = muted.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (isCurrent) onTogglePlayPause() else onTrackClick(idx)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCurrent && isPlaying) YoruneIcons.PauseSolid else YoruneIcons.PlaySolid,
                                    contentDescription = if (isCurrent && isPlaying) "Pause" else "Play",
                                    tint = if (isCurrent) accent else colors.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            CreamInkPlainIconButton(
                                icon = YoruneIcons.MoreVert,
                                contentDescription = "More options",
                                onClick = { onMenuClick(track) },
                                tint = muted,
                                motion = YoruneIconMotion.BOUNCE
                            )
                        }
                        if (isCurrent) {
                            ArcRailCardProgressBar(
                                positionMsFlow = positionMsFlow,
                                durationMs = resolvedDurationMs,
                                trackColor = hairline,
                                progressColor = accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                            )
                        }
                    }
                }
            }
        }

        YoruneLocatePlayingButton(
            controller = followController,
            targetIndex = playingTargetIndex,
            bottomClearance = bottomPadding,
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

/**
 * Isolated thin progress bar for the playing Arc Rail card so position ticks
 * only redraw this single line and never recompose the song list.
 */
@Composable
private fun ArcRailCardProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Canvas(modifier = modifier) {
        drawRect(color = trackColor.copy(alpha = 0.45f))
        if (fraction > 0f) {
            drawRect(
                color = progressColor,
                size = size.copy(width = size.width * fraction)
            )
        }
    }
}
