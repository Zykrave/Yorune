package com.zykrave.yorune.ui.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongWheelContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    isPlaying: Boolean,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    emptyMessage: String = "No songs yet",
    onPickSafFolder: (() -> Unit)? = null,
    openingKey: Any = "wheel"
) {
    val extras = LocalYoruneExtras.current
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
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val navBarVisibility = LocalNavBarVisibility.current

    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = playingTargetIndex ?: 0)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    LaunchedEffect(openingKey) {
        val target = playingTargetIndex ?: return@LaunchedEffect
        if (target in tracks.indices) {
            listState.scrollToItem(target)
        }
    }

    val centeredIndex by remember(listState, tracks.size) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) return@derivedStateOf 0
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2f) - viewportCenter)
            }?.index ?: 0
        }
    }

    var hasInitializedHaptic by remember { mutableStateOf(false) }
    LaunchedEffect(centeredIndex) {
        if (!hasInitializedHaptic) {
            hasInitializedHaptic = true
            return@LaunchedEffect
        }
        performCreamInkLightHaptic(view, enabled = extras.hapticFeedback)
    }

    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)

    val cardShape = RoundedCornerShape(extras.cardRadius)
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
    val maxCurveShiftPx = with(density) { 42.dp.toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val bottomInset = bottomPadding.calculateBottomPadding()
        val viewportHeight = (maxHeight - topPadding - bottomInset).coerceAtLeast(160.dp)
        val rowHeight = 72.dp
        val halfPadding = ((viewportHeight - rowHeight) / 2f).coerceAtLeast(0.dp)

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(
                top = topPadding + halfPadding,
                bottom = bottomInset + halfPadding,
                start = 36.dp,
                end = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navBarVisibility.nestedScrollConnection)
        ) {
            itemsIndexed(
                items = tracks,
                key = { _, t -> t.uri },
                contentType = { _, _ -> "wheel_row" }
            ) { idx, track ->
                val isFocused = idx == centeredIndex
                val isTrackPlaying = track.uri == playingUri
                val isSelected = track.uri in selectedUris
                val interactionSource = remember(track.uri) { MutableInteractionSource() }
                var longPressTriggered by remember(track.uri) { mutableStateOf(false) }

                LaunchedEffect(interactionSource) {
                    interactionSource.interactions.collect { interaction ->
                        if (interaction is PressInteraction.Press ||
                            interaction is PressInteraction.Release ||
                            interaction is PressInteraction.Cancel
                        ) {
                            longPressTriggered = false
                        }
                    }
                }

                val cardContainer = when {
                    isSelected -> secondaryContainer
                    isFocused -> primaryContainer
                    else -> colors.cardSurface
                }
                val titleColor = when {
                    isFocused -> onPrimaryContainer
                    isTrackPlaying -> primaryColor
                    else -> colors.onSurface
                }
                val subColor = if (isFocused) {
                    onPrimaryContainer.copy(alpha = 0.78f)
                } else {
                    colors.mutedText
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .graphicsLayer {
                            val layoutInfo = listState.layoutInfo
                            val viewportHeightPx = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset)
                                .toFloat()
                                .coerceAtLeast(1f)
                            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                            if (itemInfo != null) {
                                val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                val normalizedDist = (abs(itemCenter - viewportCenter) / (viewportHeightPx * 0.5f))
                                    .coerceIn(0f, 1f)
                                val scale = lerp(1.15f, 0.85f, normalizedDist)
                                val rowAlpha = lerp(1f, 0.6f, normalizedDist)
                                val shiftPx = (normalizedDist * normalizedDist) * maxCurveShiftPx
                                scaleX = scale
                                scaleY = scale
                                alpha = rowAlpha
                                translationX = shiftPx
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                            }
                        }
                        .clip(cardShape)
                        .background(cardContainer)
                        .border(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) primaryColor.copy(alpha = 0.5f) else colors.outlineSubtle,
                            shape = cardShape
                        )
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            enabled = !longPressTriggered || selectedUris.isNotEmpty(),
                            onClick = {
                                if (selectedUris.isNotEmpty()) {
                                    onToggleSelect(track.uri)
                                } else {
                                    onTrackClick(idx)
                                    coroutineScope.launch { listState.animateScrollToItem(idx) }
                                }
                            },
                            onLongClick = {
                                longPressTriggered = true
                                onToggleSelect(track.uri)
                            }
                        )
                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaArtworkBox(
                        artworkUri = track.artworkUri,
                        contentDescription = track.title,
                        decodeSizePx = 128,
                        cornerRadius = extras.smallRadius,
                        audioTrackUri = track.uri,
                        audioSizeBytes = track.sizeBytes,
                        audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isTrackPlaying && isFocused) {
                                WheelPlayingEqualizer(
                                    isPlaying = isPlaying && !extras.reducedMotion,
                                    color = primaryColor
                                )
                            }
                            Text(
                                text = track.title,
                                style = if (isFocused) {
                                    MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    MaterialTheme.typography.titleMedium
                                },
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${track.artist} · ${formatDuration(track.durationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = YoruneIcons.CheckCircle,
                            contentDescription = "Selected",
                            tint = primaryColor,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(20.dp)
                        )
                    }
                    CreamInkPlainIconButton(
                        icon = YoruneIcons.MoreVert,
                        contentDescription = "More options",
                        onClick = { onMenuClick(track) },
                        tint = subColor,
                        motion = YoruneIconMotion.BOUNCE
                    )
                }
            }
        }
    }
}

@Composable
private fun WheelPlayingEqualizer(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wheel_eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_bar_1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 440, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_bar_2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 310, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_bar_3"
    )

    Canvas(modifier = modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val barWidth = w / 5f
        val gap = barWidth
        val heights = if (isPlaying) floatArrayOf(bar1, bar2, bar3) else floatArrayOf(0.45f, 0.75f, 0.55f)
        for (i in 0..2) {
            val barH = (h * heights[i]).coerceAtLeast(2.dp.toPx())
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, h - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
