package com.zykrave.yorune.ui.music

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.CreamInkAccentDot
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.CreamInkPlayIconPlate
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneFavoriteIcon
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.rememberYoruneOpeningProgress
import com.zykrave.yorune.ui.theme.yorunePlayerReveal
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun SongCoverFlowContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    onTrackClick: (Int) -> Unit,
    onFavoriteClick: (AudioTrackEntity) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    emptyMessage: String = "No songs yet",
    onPickSafFolder: (() -> Unit)? = null,
    openingKey: Any = "coverflow",
    followPlayingSong: Boolean = false
) {
    val extras = LocalYoruneExtras.current
    val entranceOn = extras.motionItemEntranceOn
    val openingProgress = rememberYoruneOpeningProgress(
        listKey = openingKey,
        enabled = entranceOn,
        hasItems = tracks.isNotEmpty()
    )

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

    val colors = LocalYoruneColors.current
    val coroutineScope = rememberCoroutineScope()
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val decodePx = 400.coerceAtMost(extras.maxArtworkPx)

    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } }
    }
    val initialPage = playingTargetIndex ?: 0
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, tracks.lastIndex),
        pageCount = { tracks.size }
    )

    LaunchedEffect(tracks.size) {
        if (tracks.isNotEmpty() && pagerState.currentPage >= tracks.size) {
            pagerState.scrollToPage(tracks.lastIndex)
        }
    }

    var lastUserInteractMs by remember { mutableLongStateOf(0L) }
    var programmaticScroll by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .collect { scrolling ->
                if (!programmaticScroll && scrolling) {
                    lastUserInteractMs = SystemClock.uptimeMillis()
                } else if (!programmaticScroll) {
                    lastUserInteractMs = SystemClock.uptimeMillis()
                }
            }
    }

    var previousPlayingTarget by remember(openingKey) { mutableStateOf<Int?>(null) }
    var followInitialized by remember(openingKey) { mutableStateOf(false) }
    LaunchedEffect(openingKey, playingTargetIndex, followPlayingSong) {
        if (!followInitialized) {
            followInitialized = true
            previousPlayingTarget = playingTargetIndex
            return@LaunchedEffect
        }
        if (playingTargetIndex == previousPlayingTarget) return@LaunchedEffect
        previousPlayingTarget = playingTargetIndex
        val target = playingTargetIndex ?: return@LaunchedEffect
        if (!followPlayingSong ||
            pagerState.isScrollInProgress ||
            (SystemClock.uptimeMillis() - lastUserInteractMs) < 4000L ||
            pagerState.currentPage == target
        ) {
            return@LaunchedEffect
        }
        programmaticScroll = true
        try {
            val safeTarget = target.coerceIn(0, tracks.lastIndex)
            if (extras.reducedMotion) {
                pagerState.scrollToPage(safeTarget)
            } else {
                pagerState.animateScrollToPage(safeTarget)
            }
        } finally {
            programmaticScroll = false
        }
    }

    val centeredIndex = pagerState.currentPage.coerceIn(0, tracks.lastIndex)
    val centeredTrack = tracks[centeredIndex]
    val isCenteredPlaying = centeredTrack.uri == playingUri

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = topPadding,
                bottom = bottomPadding.calculateBottomPadding()
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(0.35f))

        BoxWithConstraints(
            modifier = (
                if (entranceOn) {
                    Modifier.yorunePlayerReveal(
                        progress = openingProgress,
                        start = 0.00f,
                        end = 0.60f,
                        rise = 0.dp,
                        startScale = 0.92f
                    )
                } else {
                    Modifier
                }
                )
                .fillMaxWidth()
                .weight(2.2f),
            contentAlignment = Alignment.Center
        ) {
            val coverSize = minOf(
                this.maxWidth * 0.60f,
                this.maxHeight * 0.90f,
                340.dp
            ).coerceAtLeast(140.dp)
            val horizontalPadding = ((this.maxWidth - coverSize) / 2f).coerceAtLeast(24.dp)

            HorizontalPager(
                state = pagerState,
                key = { idx -> tracks.getOrNull(idx)?.uri ?: idx },
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                pageSpacing = 8.dp,
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    pagerSnapDistance = PagerSnapDistance.atMost(1)
                ),
                modifier = Modifier.fillMaxWidth()
            ) { pageIdx ->
                val track = tracks.getOrNull(pageIdx) ?: return@HorizontalPager

                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .graphicsLayer {
                            val signedOffset = (pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction
                            val absOffset = signedOffset.absoluteValue
                            val s = if (absOffset <= 1f) {
                                lerp(1.0f, 0.80f, absOffset)
                            } else {
                                lerp(0.80f, 0.70f, (absOffset - 1f).coerceIn(0f, 1f))
                            }
                            val a = if (absOffset <= 1f) {
                                lerp(1.0f, 0.60f, absOffset)
                            } else {
                                lerp(0.60f, 0.40f, (absOffset - 1f).coerceIn(0f, 1f))
                            }
                            scaleX = s
                            scaleY = s
                            alpha = a
                            if (extras.enableComplexAnimations && !extras.reducedMotion) {
                                rotationY = signedOffset.coerceIn(-1.5f, 1.5f) * 20f
                                cameraDistance = 12f * density
                            }
                        }
                        .creamInkCard(shape = cardShape)
                        .clickable {
                            if (pageIdx == pagerState.currentPage) {
                                onTrackClick(pageIdx)
                            } else {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pageIdx)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    MediaArtworkBox(
                        artworkUri = track.artworkUri,
                        contentDescription = track.title,
                        decodeSizePx = decodePx,
                        cornerRadius = extras.cardRadius,
                        placeholderIconSize = 48.dp,
                        audioTrackUri = track.uri,
                        audioSizeBytes = track.sizeBytes,
                        audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = (
                if (entranceOn) {
                    Modifier.yorunePlayerReveal(
                        progress = openingProgress,
                        start = 0.35f,
                        end = 0.80f,
                        rise = 14.dp
                    )
                } else {
                    Modifier
                }
                )
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isCenteredPlaying) {
                    CreamInkAccentDot()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = centeredTrack.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isCenteredPlaying) MaterialTheme.colorScheme.primary else colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${centeredTrack.artist} · ${formatDuration(centeredTrack.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${centeredIndex + 1} / ${tracks.size}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedText.copy(alpha = 0.78f),
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = if (entranceOn) {
                Modifier.yorunePlayerReveal(
                    progress = openingProgress,
                    start = 0.50f,
                    end = 0.95f,
                    rise = 12.dp
                )
            } else {
                Modifier
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            IconButton(
                onClick = { onFavoriteClick(centeredTrack) },
                modifier = Modifier.size(48.dp)
            ) {
                YoruneFavoriteIcon(
                    isFavorite = centeredTrack.isFavorite,
                    tintOff = colors.mutedText,
                    itemKey = centeredTrack.uri,
                    modifier = Modifier.size(24.dp)
                )
            }

            CreamInkPlayIconPlate(
                isPlaying = false,
                onClick = { onTrackClick(centeredIndex) },
                contentDescription = "Play"
            )

            CreamInkPlainIconButton(
                icon = YoruneIcons.MoreVert,
                contentDescription = "More options",
                onClick = { onMenuClick(centeredTrack) },
                tint = colors.mutedText,
                motion = YoruneIconMotion.BOUNCE
            )
        }

        Spacer(modifier = Modifier.weight(0.55f))
    }
}
