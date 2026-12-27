package com.zykrave.yorune.ui.music

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yorunePlayerReveal
import com.zykrave.yorune.ui.theme.yorunePressScale
import kotlinx.coroutines.launch

@Composable
fun SongStackedDeckContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    onTrackClick: (Int) -> Unit,
    onFavoriteClick: (AudioTrackEntity) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    emptyMessage: String = "No songs yet",
    onPickSafFolder: (() -> Unit)? = null,
    openingKey: Any = "stackeddeck",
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
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val decodePx = 400.coerceAtMost(extras.maxArtworkPx)
    val allowComplex = extras.enableComplexAnimations && !extras.reducedMotion

    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } }
    }
    val initialIndex = playingTargetIndex ?: 0
    var currentIndex by rememberSaveable { mutableIntStateOf(initialIndex) }

    LaunchedEffect(tracks.size) {
        if (tracks.isNotEmpty() && currentIndex >= tracks.size) {
            currentIndex = tracks.lastIndex
        }
    }

    val safeIndex = currentIndex.coerceIn(0, tracks.lastIndex)
    val topTrack = tracks[safeIndex]
    val isTopPlaying = topTrack.uri == playingUri

    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val topAlpha = remember { Animatable(1f) }
    var isTransitioning by remember { mutableStateOf(false) }
    var lastUserInteractMs by remember { mutableLongStateOf(0L) }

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
        if (followPlayingSong &&
            !isTransitioning &&
            (SystemClock.uptimeMillis() - lastUserInteractMs) >= 4000L
        ) {
            currentIndex = target.coerceIn(0, tracks.lastIndex)
        }
    }

    fun resetCardAndSetIndex(targetIndex: Int) {
        coroutineScope.launch {
            dragX.snapTo(0f)
            dragY.snapTo(0f)
            topAlpha.snapTo(1f)
            currentIndex = targetIndex.coerceIn(0, tracks.lastIndex)
            isTransitioning = false
        }
    }

    fun stepDeck(delta: Int, coverWidthPx: Float) {
        val target = safeIndex + delta
        if (target !in tracks.indices || isTransitioning) return
        isTransitioning = true
        coroutineScope.launch {
            if (allowComplex) {
                val exitX = if (delta > 0) -coverWidthPx * 1.45f else coverWidthPx * 1.45f
                launch { dragX.animateTo(exitX, tween(durationMillis = 160)) }
                topAlpha.animateTo(0f, tween(durationMillis = 150))
            } else {
                topAlpha.animateTo(0f, tween(durationMillis = 110))
            }
            resetCardAndSetIndex(target)
        }
    }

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
            modifier = Modifier
                .fillMaxWidth()
                .weight(2.2f),
            contentAlignment = Alignment.Center
        ) {
            val deckSize = minOf(
                this.maxWidth * 0.70f,
                this.maxHeight * 0.88f,
                340.dp
            ).coerceAtLeast(140.dp)
            val coverWidthPx = with(density) { deckSize.toPx() }
            val maxDepth = minOf(2, tracks.lastIndex - safeIndex)

            Box(
                modifier = Modifier.size(deckSize),
                contentAlignment = Alignment.Center
            ) {
                for (depth in maxDepth downTo 0) {
                    val trackIdx = safeIndex + depth
                    val track = tracks[trackIdx]
                    key(track.uri) {
                        val isTop = depth == 0
                        val cardModifier = Modifier
                            .size(deckSize)
                            .graphicsLayer {
                                val openP = if (entranceOn) openingProgress() else 1f
                                if (openP < 1f) {
                                    val topOpen = FastOutSlowInEasing.transform((openP / 0.55f).coerceIn(0f, 1f))
                                    val topOpenScale = 0.92f + 0.08f * topOpen
                                    val fanOpen = FastOutSlowInEasing.transform(((openP - 0.20f) / 0.65f).coerceIn(0f, 1f))
                                    when (depth) {
                                        0 -> {
                                            translationX = dragX.value
                                            translationY = dragY.value
                                            scaleX = topOpenScale
                                            scaleY = topOpenScale
                                            alpha = topAlpha.value * topOpen
                                            if (allowComplex && coverWidthPx > 0f) {
                                                rotationZ = (dragX.value / coverWidthPx) * 14f
                                            }
                                        }
                                        1 -> {
                                            val s = topOpenScale + (0.92f - topOpenScale) * fanOpen
                                            scaleX = s
                                            scaleY = s
                                            alpha = (0.70f + (0.85f - 0.70f) * fanOpen) * topOpen
                                            translationX = 10.dp.toPx() * fanOpen
                                            translationY = 9.dp.toPx() * fanOpen
                                            if (allowComplex) rotationZ = 4f * fanOpen
                                        }
                                        else -> {
                                            val s = topOpenScale + (0.84f - topOpenScale) * fanOpen
                                            scaleX = s
                                            scaleY = s
                                            alpha = (0.45f + (0.60f - 0.45f) * fanOpen) * topOpen
                                            translationX = (-10).dp.toPx() * fanOpen
                                            translationY = 18.dp.toPx() * fanOpen
                                            if (allowComplex) rotationZ = -4f * fanOpen
                                        }
                                    }
                                } else {
                                    when (depth) {
                                        0 -> {
                                            translationX = dragX.value
                                            translationY = dragY.value
                                            alpha = topAlpha.value
                                            if (allowComplex && coverWidthPx > 0f) {
                                                rotationZ = (dragX.value / coverWidthPx) * 14f
                                            }
                                        }
                                        1 -> {
                                            scaleX = 0.92f
                                            scaleY = 0.92f
                                            alpha = 0.85f
                                            translationX = 10.dp.toPx()
                                            translationY = 9.dp.toPx()
                                            if (allowComplex) rotationZ = 4f
                                        }
                                        else -> {
                                            scaleX = 0.84f
                                            scaleY = 0.84f
                                            alpha = 0.60f
                                            translationX = (-10).dp.toPx()
                                            translationY = 18.dp.toPx()
                                            if (allowComplex) rotationZ = -4f
                                        }
                                    }
                                }
                            }
                            .creamInkCard(shape = cardShape)
                            .then(
                                if (isTop) {
                                    Modifier
                                        .pointerInput(safeIndex, tracks.size, allowComplex, coverWidthPx) {
                                            val tracker = VelocityTracker()
                                            detectDragGestures(
                                                onDragStart = {
                                                    lastUserInteractMs = SystemClock.uptimeMillis()
                                                    tracker.resetTracking()
                                                },
                                                onDrag = { change, dragAmount ->
                                                    if (isTransitioning) return@detectDragGestures
                                                    change.consume()
                                                    tracker.addPosition(change.uptimeMillis, change.position)
                                                    coroutineScope.launch {
                                                        dragX.snapTo(dragX.value + dragAmount.x)
                                                        dragY.snapTo(dragY.value + dragAmount.y * 0.45f)
                                                    }
                                                },
                                                onDragEnd = {
                                                    lastUserInteractMs = SystemClock.uptimeMillis()
                                                    if (isTransitioning) return@detectDragGestures
                                                    val vx = tracker.calculateVelocity().x
                                                    val threshold = coverWidthPx * 0.35f
                                                    val goNext = dragX.value < -threshold || vx < -900f
                                                    val goPrev = dragX.value > threshold || vx > 900f
                                                    when {
                                                        goNext && safeIndex < tracks.lastIndex -> stepDeck(1, coverWidthPx)
                                                        goPrev && safeIndex > 0 -> stepDeck(-1, coverWidthPx)
                                                        else -> {
                                                            coroutineScope.launch {
                                                                launch { dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                                                dragY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    if (isTransitioning) return@detectDragGestures
                                                    coroutineScope.launch {
                                                        launch { dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                                        dragY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                                    }
                                                }
                                            )
                                        }
                                        .clickable(enabled = !isTransitioning) {
                                            onTrackClick(safeIndex)
                                        }
                                } else {
                                    Modifier
                                }
                            )

                        Box(
                            modifier = cardModifier,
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
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = (
                if (entranceOn) {
                    Modifier.yorunePlayerReveal(
                        progress = openingProgress,
                        start = 0.40f,
                        end = 0.85f,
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
                if (isTopPlaying) {
                    CreamInkAccentDot()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = topTrack.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isTopPlaying) MaterialTheme.colorScheme.primary else colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${topTrack.artist} · ${formatDuration(topTrack.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${safeIndex + 1} / ${tracks.size}",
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
                    start = 0.55f,
                    end = 0.98f,
                    rise = 12.dp
                )
            } else {
                Modifier
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val prevInteractionSource = remember { MutableInteractionSource() }
            IconButton(
                enabled = safeIndex > 0 && !isTransitioning,
                interactionSource = prevInteractionSource,
                onClick = {
                    lastUserInteractMs = SystemClock.uptimeMillis()
                    coroutineScope.launch {
                        if (allowComplex) {
                            topAlpha.animateTo(0f, tween(90))
                        }
                        resetCardAndSetIndex(safeIndex - 1)
                    }
                },
                modifier = Modifier
                    .yorunePressScale(prevInteractionSource)
                    .size(48.dp)
            ) {
                Icon(
                    imageVector = YoruneIcons.SkipPrevious,
                    contentDescription = "Previous song",
                    tint = if (safeIndex > 0) colors.onBackground else colors.mutedText.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(24.dp)
                        .yoruneIconMotion(prevInteractionSource, YoruneIconMotion.NUDGE_LEFT)
                )
            }

            IconButton(
                onClick = { onFavoriteClick(topTrack) },
                modifier = Modifier.size(48.dp)
            ) {
                YoruneFavoriteIcon(
                    isFavorite = topTrack.isFavorite,
                    tintOff = colors.mutedText,
                    itemKey = topTrack.uri,
                    modifier = Modifier.size(24.dp)
                )
            }

            CreamInkPlayIconPlate(
                isPlaying = false,
                onClick = { onTrackClick(safeIndex) },
                contentDescription = "Play"
            )

            CreamInkPlainIconButton(
                icon = YoruneIcons.MoreVert,
                contentDescription = "More options",
                onClick = { onMenuClick(topTrack) },
                tint = colors.mutedText,
                motion = YoruneIconMotion.BOUNCE
            )

            val nextInteractionSource = remember { MutableInteractionSource() }
            IconButton(
                enabled = safeIndex < tracks.lastIndex && !isTransitioning,
                interactionSource = nextInteractionSource,
                onClick = {
                    lastUserInteractMs = SystemClock.uptimeMillis()
                    coroutineScope.launch {
                        if (allowComplex) {
                            topAlpha.animateTo(0f, tween(90))
                        }
                        resetCardAndSetIndex(safeIndex + 1)
                    }
                },
                modifier = Modifier
                    .yorunePressScale(nextInteractionSource)
                    .size(48.dp)
            ) {
                Icon(
                    imageVector = YoruneIcons.SkipNext,
                    contentDescription = "Next song",
                    tint = if (safeIndex < tracks.lastIndex) colors.onBackground else colors.mutedText.copy(alpha = 0.35f),
                    modifier = Modifier
                        .size(24.dp)
                        .yoruneIconMotion(nextInteractionSource, YoruneIconMotion.NUDGE_RIGHT)
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.55f))
    }
}
