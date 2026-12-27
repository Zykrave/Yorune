package com.zykrave.yorune.ui.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkAccentDot
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.yorunePressScale

@Composable
fun SongMosaicContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
    emptyMessage: String = "No songs yet",
    onPickSafFolder: (() -> Unit)? = null,
    entranceListKey: Any = "song_mosaic",
    edgeFade: Boolean = false,
    followPlayingSong: Boolean = false,
    followListKey: Any = entranceListKey,
    userBusyPaused: Boolean = false
) {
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

    val navBarVisibility = LocalNavBarVisibility.current
    val blocks = remember(tracks) { tracks.chunked(6) }
    val gap = 8.dp
    val playingBlockIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 }?.div(6) }
    }
    val followAdapter = rememberFollowScrollAdapter(listState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingBlockIndex,
        listKey = followListKey,
        enabled = followPlayingSong,
        userBusyPaused = userBusyPaused
    )
    val entranceState = rememberYoruneItemEntranceState(
        listKey = entranceListKey,
        isScrolling = { listState.isScrollInProgress }
    )

    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val contentWidth = (this.maxWidth - 24.dp).coerceAtLeast(0.dp)
        val smallSize = ((contentWidth - gap * 2) / 3f).coerceAtLeast(0.dp)
        val bigSize = smallSize * 2 + gap

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = topPadding,
                bottom = bottomPadding.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navBarVisibility.nestedScrollConnection)
        ) {
            itemsIndexed(
                items = blocks,
                key = { _, block -> block.first().uri },
                contentType = { _, _ -> "song_mosaic_block" }
            ) { blockIndex, block ->
                val startIndex = blockIndex * 6
                val isLayoutA = blockIndex % 2 == 0

                Column(
                    modifier = Modifier
                        .yoruneEdgeFade(
                            itemKey = block.first().uri,
                            listState = listState,
                            enabled = edgeFade
                        )
                        .yoruneItemEntrance(
                            state = entranceState,
                            itemKey = block.first().uri,
                            index = blockIndex
                        )
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    val bigTrack = block[0]
                    val sideTop = block.getOrNull(1)
                    val sideBottom = block.getOrNull(2)
                    val hasSideColumn = sideTop != null || sideBottom != null

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (hasSideColumn) {
                            Arrangement.spacedBy(gap)
                        } else if (isLayoutA) {
                            Arrangement.Start
                        } else {
                            Arrangement.End
                        }
                    ) {
                        if (isLayoutA) {
                            MosaicTile(
                                track = bigTrack,
                                globalIndex = startIndex,
                                isBig = true,
                                playingUri = playingUri,
                                selectedUris = selectedUris,
                                onTrackClick = onTrackClick,
                                onToggleSelect = onToggleSelect,
                                onMenuClick = onMenuClick,
                                modifier = Modifier.size(bigSize)
                            )
                            if (hasSideColumn) {
                                MosaicSideColumn(
                                    topTrack = sideTop,
                                    topIndex = startIndex + 1,
                                    bottomTrack = sideBottom,
                                    bottomIndex = startIndex + 2,
                                    smallSize = smallSize,
                                    gap = gap,
                                    playingUri = playingUri,
                                    selectedUris = selectedUris,
                                    onTrackClick = onTrackClick,
                                    onToggleSelect = onToggleSelect,
                                    onMenuClick = onMenuClick
                                )
                            }
                        } else {
                            if (hasSideColumn) {
                                MosaicSideColumn(
                                    topTrack = sideTop,
                                    topIndex = startIndex + 1,
                                    bottomTrack = sideBottom,
                                    bottomIndex = startIndex + 2,
                                    smallSize = smallSize,
                                    gap = gap,
                                    playingUri = playingUri,
                                    selectedUris = selectedUris,
                                    onTrackClick = onTrackClick,
                                    onToggleSelect = onToggleSelect,
                                    onMenuClick = onMenuClick
                                )
                            }
                            MosaicTile(
                                track = bigTrack,
                                globalIndex = startIndex,
                                isBig = true,
                                playingUri = playingUri,
                                selectedUris = selectedUris,
                                onTrackClick = onTrackClick,
                                onToggleSelect = onToggleSelect,
                                onMenuClick = onMenuClick,
                                modifier = Modifier.size(bigSize)
                            )
                        }
                    }

                    val rowTracks = listOf(block.getOrNull(3), block.getOrNull(4), block.getOrNull(5))
                    if (rowTracks.any { it != null }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            rowTracks.forEachIndexed { offset, track ->
                                if (track != null) {
                                    MosaicTile(
                                        track = track,
                                        globalIndex = startIndex + 3 + offset,
                                        isBig = false,
                                        playingUri = playingUri,
                                        selectedUris = selectedUris,
                                        onTrackClick = onTrackClick,
                                        onToggleSelect = onToggleSelect,
                                        onMenuClick = onMenuClick,
                                        modifier = Modifier.size(smallSize)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(smallSize))
                                }
                            }
                        }
                    }
                }
            }
        }
        YoruneLocatePlayingButton(
            controller = followController,
            targetIndex = playingBlockIndex,
            bottomClearance = bottomPadding,
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

@Composable
private fun MosaicSideColumn(
    topTrack: AudioTrackEntity?,
    topIndex: Int,
    bottomTrack: AudioTrackEntity?,
    bottomIndex: Int,
    smallSize: Dp,
    gap: Dp,
    playingUri: String?,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        if (topTrack != null) {
            MosaicTile(
                track = topTrack,
                globalIndex = topIndex,
                isBig = false,
                playingUri = playingUri,
                selectedUris = selectedUris,
                onTrackClick = onTrackClick,
                onToggleSelect = onToggleSelect,
                onMenuClick = onMenuClick,
                modifier = Modifier.size(smallSize)
            )
        } else {
            Spacer(modifier = Modifier.size(smallSize))
        }
        if (bottomTrack != null) {
            MosaicTile(
                track = bottomTrack,
                globalIndex = bottomIndex,
                isBig = false,
                playingUri = playingUri,
                selectedUris = selectedUris,
                onTrackClick = onTrackClick,
                onToggleSelect = onToggleSelect,
                onMenuClick = onMenuClick,
                modifier = Modifier.size(smallSize)
            )
        } else {
            Spacer(modifier = Modifier.size(smallSize))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MosaicTile(
    track: AudioTrackEntity,
    globalIndex: Int,
    isBig: Boolean,
    playingUri: String?,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val tileShape = RoundedCornerShape(extras.cardRadius)
    val isPlaying = track.uri == playingUri
    val isSelected = track.uri in selectedUris
    val decodePx = (if (isBig) 480 else 240).coerceAtMost(extras.maxArtworkPx)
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

    val borderModifier = when {
        isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, tileShape)
        isPlaying -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, tileShape)
        else -> Modifier
    }

    Box(
        modifier = modifier
            .yorunePressScale(
                interactionSource = interactionSource,
                pressedScale = 0.96f,
                enabled = !longPressTriggered
            )
            .creamInkCard(shape = tileShape)
            .then(borderModifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = {
                    if (selectedUris.isNotEmpty()) onToggleSelect(track.uri)
                    else onTrackClick(globalIndex)
                },
                onLongClick = {
                    longPressTriggered = true
                    onToggleSelect(track.uri)
                }
            )
    ) {
        MediaArtworkBox(
            artworkUri = track.artworkUri,
            contentDescription = track.title,
            decodeSizePx = decodePx,
            cornerRadius = extras.cardRadius,
            placeholderIconSize = if (isBig) 36.dp else 22.dp,
            audioTrackUri = track.uri,
            audioSizeBytes = track.sizeBytes,
            audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
            modifier = Modifier.fillMaxSize()
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            )
            Icon(
                imageVector = YoruneIcons.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(20.dp)
            )
        }

        // Top-right 3-dot button on a semi-transparent dark round plate
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(if (isBig) 8.dp else 4.dp)
                .size(if (isBig) 30.dp else 24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f)),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = { onMenuClick(track) },
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = YoruneIcons.MoreVert,
                    contentDescription = "More options",
                    tint = Color.White,
                    modifier = Modifier.size(if (isBig) 18.dp else 14.dp)
                )
            }
        }

        // Bottom dark gradient + track text
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))
                    )
                )
                .padding(
                    horizontal = if (isBig) 10.dp else 6.dp,
                    vertical = if (isBig) 10.dp else 6.dp
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPlaying) {
                        CreamInkAccentDot()
                        Spacer(modifier = Modifier.width(if (isBig) 6.dp else 4.dp))
                    }
                    Text(
                        text = track.title,
                        style = if (isBig) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isBig) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${track.artist} · ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
