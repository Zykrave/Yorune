package com.zykrave.yorune.ui.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyGrid
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkAccentDot
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.yorunePressScale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongThreeColumnContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    gridState: LazyGridState = rememberLazyGridState(),
    emptyMessage: String = "No songs yet",
    onPickSafFolder: (() -> Unit)? = null,
    entranceListKey: Any = "song_three_col",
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

    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val decodePx = 220.coerceAtMost(extras.maxArtworkPx)
    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } }
    }
    val followAdapter = rememberFollowScrollAdapter(gridState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingTargetIndex,
        listKey = followListKey,
        enabled = followPlayingSong,
        userBusyPaused = userBusyPaused
    )
    val entranceState = rememberYoruneItemEntranceState(
        listKey = entranceListKey,
        isScrolling = { gridState.isScrollInProgress }
    )

    BindNavBarToLazyGrid(state = gridState, navBarVisibility = navBarVisibility)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = topPadding,
            bottom = bottomPadding.calculateBottomPadding()
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(navBarVisibility.nestedScrollConnection)
    ) {
        itemsIndexed(
            items = tracks,
            key = { _, t -> t.uri },
            contentType = { _, _ -> "song_three_col_card" }
        ) { idx, track ->
            val isPlaying = track.uri == playingUri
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
            val cardBg = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                isPlaying -> colors.cardSurface
                else -> colors.cardSurface
            }

            Column(
                modifier = Modifier
                    .yoruneEdgeFade(
                        itemKey = track.uri,
                        gridState = gridState,
                        enabled = edgeFade
                    )
                    .yoruneItemEntrance(
                        state = entranceState,
                        itemKey = track.uri,
                        index = idx
                    )
                    .yorunePressScale(
                        interactionSource = interactionSource,
                        pressedScale = 0.96f,
                        enabled = !longPressTriggered
                    )
                    .creamInkCard(shape = cardShape, backgroundColor = cardBg)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = {
                            if (selectedUris.isNotEmpty()) onToggleSelect(track.uri)
                            else onTrackClick(idx)
                        },
                        onLongClick = {
                            longPressTriggered = true
                            onToggleSelect(track.uri)
                        }
                    )
                    .padding(8.dp)
            ) {
                Box {
                    MediaArtworkBox(
                        artworkUri = track.artworkUri,
                        contentDescription = track.title,
                        decodeSizePx = decodePx,
                        cornerRadius = extras.smallRadius,
                        audioTrackUri = track.uri,
                        audioSizeBytes = track.sizeBytes,
                        audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = YoruneIcons.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isPlaying) {
                                CreamInkAccentDot()
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isPlaying) MaterialTheme.colorScheme.primary else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onMenuClick(track) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = YoruneIcons.MoreVert,
                            contentDescription = "More options",
                            tint = colors.mutedText,
                            modifier = Modifier.size(16.dp)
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
