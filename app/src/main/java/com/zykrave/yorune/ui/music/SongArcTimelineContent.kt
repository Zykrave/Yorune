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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.CreamInkAudioQualityBadge
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatAudioSpecsLabel
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.isHdAudioTrack
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import kotlin.math.abs

private val ARC_PEAK_X = 28.dp
private val ARC_CURVE_DEPTH = 16.dp
private val ARC_INNER_OFFSET = 10.dp
private val ARC_CONNECTOR_LENGTH = 16.dp
private val ARC_NODE_RADIUS = 4.dp
private val ARC_ACTIVE_NODE_RADIUS = 5.5.dp
private val CARD_START_BASE = ARC_PEAK_X + ARC_CONNECTOR_LENGTH + 4.dp

/**
 * Finite LazyColumn-backed song view with a rotating radial arc dial on the left edge,
 * scroll-linked tick marks, per-row connector nodes/lines, and subtle arc-following card offsets.
 *
 * Scroll positions and arc geometry are read strictly inside draw (`Canvas`) and placement/layer
 * (`graphicsLayer`) phases so scrolling stays smooth with minimal recompositions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongArcTimelineContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    isPlaying: Boolean,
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
    followListKey: Any = "arc_timeline",
    userBusyPaused: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val accent = MaterialTheme.colorScheme.primary
    val navBarVisibility = LocalNavBarVisibility.current
    val density = LocalDensity.current

    if (tracks.isEmpty()) {
        Box(modifier = Modifier.padding(top = topPadding)) {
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

    val arcPeakXPx = with(density) { ARC_PEAK_X.toPx() }
    val arcCurveDepthPx = with(density) { ARC_CURVE_DEPTH.toPx() }
    val arcInnerOffsetPx = with(density) { ARC_INNER_OFFSET.toPx() }
    val connectorLenPx = with(density) { ARC_CONNECTOR_LENGTH.toPx() }
    val nodeRadiusPx = with(density) { ARC_NODE_RADIUS.toPx() }
    val activeNodeRadiusPx = with(density) { ARC_ACTIVE_NODE_RADIUS.toPx() }
    val strokePx = with(density) { 1.5.dp.toPx() }
    val thinStrokePx = with(density) { 1.dp.toPx() }
    val tickShortPx = with(density) { 5.dp.toPx() }
    val tickLongPx = with(density) { 10.dp.toPx() }
    val topPaddingPx = with(density) { topPadding.toPx() }
    val cardShape = RoundedCornerShape(18.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        // Left-side rotating radial arc dial + live visible-item connector nodes and lines.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = size.height
            if (h <= 0f) return@Canvas

            val topBound = topPaddingPx.coerceIn(0f, h * 0.45f)
            val usableH = (h - topBound).coerceAtLeast(1f)
            val midY = topBound + usableH * 0.5f
            val halfH = (usableH * 0.5f).coerceAtLeast(1f)

            fun arcX(y: Float): Float {
                val dy = ((y - midY) / halfH).coerceIn(-1.15f, 1.15f)
                return arcPeakXPx - arcCurveDepthPx * dy * dy
            }

            // Primary arc curve + subtle concentric inner arc
            val steps = 36
            val outerPath = Path()
            val innerPath = Path()
            for (i in 0..steps) {
                val frac = i.toFloat() / steps
                val y = topBound + usableH * frac
                val x = arcX(y)
                if (i == 0) {
                    outerPath.moveTo(x, y)
                    innerPath.moveTo(x - arcInnerOffsetPx, y)
                } else {
                    outerPath.lineTo(x, y)
                    innerPath.lineTo(x - arcInnerOffsetPx, y)
                }
            }
            drawPath(
                path = outerPath,
                color = colors.outlineSubtle,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawPath(
                path = innerPath,
                color = colors.outlineSubtle.copy(alpha = 0.45f),
                style = Stroke(width = thinStrokePx, cap = StrokeCap.Round)
            )

            // Scroll-linked rotating tick marks along the arc dial (read in draw phase only)
            val layoutInfo = listState.layoutInfo
            val estScrollPx = (listState.firstVisibleItemIndex * 220f) + listState.firstVisibleItemScrollOffset
            val tickSpacingPx = usableH / 22f
            val scrollPhase = ((estScrollPx / 4.2f) % tickSpacingPx + tickSpacingPx) % tickSpacingPx
            val baseTickIndex = (estScrollPx / (4.2f * tickSpacingPx)).toInt()

            var ty = topBound - scrollPhase
            var tickIdx = 0
            while (ty <= h) {
                if (ty >= topBound) {
                    val tx = arcX(ty)
                    val isMajor = ((tickIdx + baseTickIndex) % 3 == 0)
                    val len = if (isMajor) tickLongPx else tickShortPx
                    val edgeFade = (1f - abs((ty - midY) / halfH) * 0.65f).coerceIn(0.2f, 1f)
                    drawLine(
                        color = colors.outlineStrong.copy(alpha = (if (isMajor) 0.65f else 0.35f) * edgeFade),
                        start = Offset(tx - len, ty),
                        end = Offset(tx, ty),
                        strokeWidth = if (isMajor) strokePx else thinStrokePx,
                        cap = StrokeCap.Round
                    )
                }
                ty += tickSpacingPx
                tickIdx++
            }

            // Connector nodes and lines synced to each visible item's vertical center
            val visibleItems = layoutInfo.visibleItemsInfo
            visibleItems.forEach { info ->
                if (info.index !in tracks.indices) return@forEach
                val centerY = info.offset + info.size * 0.5f + layoutInfo.viewportStartOffset.toFloat() * 0f
                if (centerY < topBound - info.size * 0.35f || centerY > h + info.size * 0.35f) return@forEach

                val nodeX = arcX(centerY)
                val dy = ((centerY - midY) / halfH).coerceIn(-1f, 1f)
                val cardShift = -arcCurveDepthPx * dy * dy * 0.45f
                val lineEndX = arcPeakXPx + connectorLenPx + cardShift + with(density) { 4.dp.toPx() }
                val isCurrent = info.index == playingTargetIndex

                drawLine(
                    color = if (isCurrent) accent else colors.outlineSubtle,
                    start = Offset(nodeX, centerY),
                    end = Offset(lineEndX.coerceAtLeast(nodeX + 4f), centerY),
                    strokeWidth = if (isCurrent) strokePx else thinStrokePx,
                    cap = StrokeCap.Round
                )

                if (isCurrent) {
                    drawCircle(
                        color = accent.copy(alpha = 0.22f),
                        radius = activeNodeRadiusPx * 1.8f,
                        center = Offset(nodeX, centerY)
                    )
                    drawCircle(
                        color = accent,
                        radius = activeNodeRadiusPx,
                        center = Offset(nodeX, centerY)
                    )
                } else {
                    drawCircle(
                        color = colors.cardSurface,
                        radius = nodeRadiusPx,
                        center = Offset(nodeX, centerY)
                    )
                    drawCircle(
                        color = colors.outlineStrong.copy(alpha = 0.65f),
                        radius = nodeRadiusPx,
                        center = Offset(nodeX, centerY),
                        style = Stroke(width = thinStrokePx)
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = CARD_START_BASE,
                end = 16.dp,
                top = topPadding + 6.dp,
                bottom = bottomPadding.calculateBottomPadding() + 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navBarVisibility.nestedScrollConnection)
        ) {
            itemsIndexed(
                items = tracks,
                key = { _, t -> t.uri },
                contentType = { _, _ -> "arc_timeline_row" }
            ) { idx, track ->
                val isCurrent = track.uri == playingUri
                val isSelected = track.uri in selectedUris
                val cardBg = when {
                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                    else -> colors.cardSurface
                }
                val cardBorder = when {
                    isCurrent -> BorderStroke(1.5.dp, accent)
                    isSelected -> BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                    else -> BorderStroke(1.dp, colors.outlineSubtle)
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

                Surface(
                    shape = cardShape,
                    color = cardBg,
                    border = cardBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val layoutInfo = listState.layoutInfo
                            val vh = layoutInfo.viewportSize.height.toFloat()
                            val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                            if (info != null && vh > 0f) {
                                val topBound = topPaddingPx.coerceIn(0f, vh * 0.45f)
                                val usableH = (vh - topBound).coerceAtLeast(1f)
                                val midY = topBound + usableH * 0.5f
                                val halfH = (usableH * 0.5f).coerceAtLeast(1f)
                                val centerY = info.offset + info.size * 0.5f
                                val dy = ((centerY - midY) / halfH).coerceIn(-1f, 1f)
                                translationX = -arcCurveDepthPx * dy * dy * 0.45f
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                                    color = colors.mutedText,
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
                                            color = colors.mutedText.copy(alpha = 0.85f),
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
                            modifier = Modifier.size(40.dp)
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
                            tint = colors.mutedText,
                            motion = YoruneIconMotion.BOUNCE
                        )
                    }
                }
            }
        }

        if (!extras.reducedMotion || followPlayingSong) {
            YoruneLocatePlayingButton(
                controller = followController,
                targetIndex = playingTargetIndex,
                bottomClearance = bottomPadding,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}
