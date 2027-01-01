package com.zykrave.yorune.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun NowPlayingPillArtwork(
    previousTrack: AudioTrackEntity?,
    currentTrack: AudioTrackEntity?,
    nextTrack: AudioTrackEntity?,
    currentQueueIndex: Int,
    maxArtworkPx: Int,
    maxArtHeightDp: Dp,
    onSwipeToNext: () -> Unit,
    onSwipeToPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    swipeToSkipEnabled: Boolean = true
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val density = LocalDensity.current

    val latestOnNext by rememberUpdatedState(onSwipeToNext)
    val latestOnPrev by rememberUpdatedState(onSwipeToPrevious)

    val window = remember(previousTrack?.uri, previousTrack?.artworkUri, currentTrack?.uri, currentTrack?.artworkUri, nextTrack?.uri, nextTrack?.artworkUri, currentQueueIndex) {
        buildList {
            if (previousTrack != null) add(-1 to previousTrack)
            add(0 to currentTrack)
            if (nextTrack != null) add(1 to nextTrack)
        }
    }
    val centerIndex = remember(window) { window.indexOfFirst { it.first == 0 }.coerceAtLeast(0) }
    val trackKey = "${currentQueueIndex}_${currentTrack?.uri.orEmpty()}"

    val pagerState = rememberPagerState(
        initialPage = centerIndex,
        pageCount = { window.size }
    )

    LaunchedEffect(trackKey, centerIndex) {
        if (pagerState.currentPage != centerIndex) {
            pagerState.scrollToPage(centerIndex)
        }
    }

    LaunchedEffect(pagerState, centerIndex, trackKey) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != centerIndex && settled in window.indices) {
                    val slot = window[settled].first
                    if (slot > 0) {
                        latestOnNext()
                    } else if (slot < 0) {
                        latestOnPrev()
                    }
                }
            }
    }

    val pillShape = RoundedCornerShape(
        topStartPercent = 0,
        topEndPercent = 0,
        bottomStartPercent = 50,
        bottomEndPercent = 50
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        val pillWidth = (maxWidth * 0.78f).coerceAtMost(320.dp)
        val pillHeight = (pillWidth * 1.5f).coerceAtMost(maxArtHeightDp)
        val decodePx = with(density) { pillHeight.roundToPx() }.coerceIn(256, maxArtworkPx)

        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(pillHeight)
                .then(
                    if (extras.enableShadows) {
                        Modifier.shadow(
                            elevation = 12.dp,
                            shape = pillShape,
                            ambientColor = colors.shadowTint,
                            spotColor = colors.shadowTint
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(pillShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .testTag("now_playing_pill_artwork")
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = swipeToSkipEnabled && window.size > 1,
                key = { page -> "${window[page].first}_${window[page].second?.uri.orEmpty()}" },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val track = window[page].second
                MediaArtworkBox(
                    artworkUri = track?.artworkUri,
                    contentDescription = track?.title ?: "No Track Selected",
                    decodeSizePx = decodePx,
                    cornerRadius = 0.dp,
                    audioTrackUri = track?.uri,
                    audioSizeBytes = track?.sizeBytes ?: 0L,
                    audioDefaultCoverKey = track?.let { com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(it) },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Bottom dark gradient scrim for readable title & artist
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.45f)
                    .drawWithCache {
                        val brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.5f to Color.Black.copy(alpha = 0.30f),
                            1.0f to Color.Black.copy(alpha = 0.62f)
                        )
                        onDrawBehind { drawRect(brush = brush) }
                    }
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = (pillWidth * 0.14f).coerceAtLeast(24.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = currentTrack?.title ?: "No Track Selected",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (!currentTrack?.artist.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = currentTrack.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
