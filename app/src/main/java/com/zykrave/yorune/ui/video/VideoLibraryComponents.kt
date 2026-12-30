package com.zykrave.yorune.ui.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.local.VideoSortOption
import com.zykrave.yorune.domain.VideoFolderNode
import com.zykrave.yorune.domain.VideoFolderTree
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkModalBorder
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneListItemColors
import com.zykrave.yorune.ui.theme.yoruneMenuItemColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoFolderGridTile(
    folder: VideoFolderNode,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val tileShape = RoundedCornerShape(extras.cardRadius)
    val badgeShape = RoundedCornerShape(extras.smallRadius)
    val tileInteraction = remember(folder.path) { MutableInteractionSource() }
    var longPressTriggered by remember(folder.path) { mutableStateOf(false) }
    LaunchedEffect(tileInteraction) {
        tileInteraction.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press ||
                interaction is PressInteraction.Release ||
                interaction is PressInteraction.Cancel
            ) {
                longPressTriggered = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .yorunePressScale(tileInteraction, pressedScale = 0.96f, enabled = !longPressTriggered)
            .combinedClickable(
                interactionSource = tileInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    longPressTriggered = true
                    onOpenMenu()
                }
            )
            .testTag("video_folder_tile_${folder.path}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.22f)
                .creamInkCard(tileShape)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
                    .clip(badgeShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = YoruneIcons.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            val menuInteraction = remember(folder.path) { MutableInteractionSource() }
            IconButton(
                onClick = onOpenMenu,
                interactionSource = menuInteraction,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .yorunePressScale(menuInteraction, pressedScale = 0.92f)
                    .size(48.dp)
                    .testTag("video_folder_menu_${folder.path}")
            ) {
                Icon(
                    imageVector = YoruneIcons.MoreVert,
                    contentDescription = stringResource(id = R.string.cd_folder_options),
                    tint = colors.mutedText,
                    modifier = Modifier
                        .size(24.dp)
                        .yoruneIconMotion(menuInteraction, YoruneIconMotion.BOUNCE)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium.copy(
                lineHeight = 24.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = true)
            ),
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = folder.formatCountLabel(),
            style = MaterialTheme.typography.labelMedium.copy(
                lineHeight = 18.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = true)
            ),
            color = colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoFolderListRow(
    folder: VideoFolderNode,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val rowShape = RoundedCornerShape(extras.cardRadius)
    val rowInteraction = remember(folder.path) { MutableInteractionSource() }
    var longPressTriggered by remember(folder.path) { mutableStateOf(false) }
    LaunchedEffect(rowInteraction) {
        rowInteraction.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press ||
                interaction is PressInteraction.Release ||
                interaction is PressInteraction.Cancel
            ) {
                longPressTriggered = false
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .yorunePressScale(rowInteraction, pressedScale = 0.98f, enabled = !longPressTriggered)
            .creamInkCard(rowShape)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    longPressTriggered = true
                    onOpenMenu()
                }
            )
            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
            .testTag("video_folder_row_${folder.path}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(extras.smallRadius))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = YoruneIcons.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    lineHeight = 24.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = true)
                ),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = folder.formatCountLabel(),
                style = MaterialTheme.typography.labelMedium.copy(
                    lineHeight = 18.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = true)
                ),
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val menuInteraction = remember(folder.path) { MutableInteractionSource() }
        IconButton(
            onClick = onOpenMenu,
            interactionSource = menuInteraction,
            modifier = Modifier
                .yorunePressScale(menuInteraction, pressedScale = 0.92f)
                .size(48.dp)
                .testTag("video_folder_menu_${folder.path}")
        ) {
            Icon(
                imageVector = YoruneIcons.MoreVert,
                contentDescription = stringResource(id = R.string.cd_folder_options),
                tint = colors.mutedText,
                modifier = Modifier
                    .size(24.dp)
                    .yoruneIconMotion(menuInteraction, YoruneIconMotion.BOUNCE)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoGridCard(
    video: VideoItemEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val shape = RoundedCornerShape(extras.cardRadius)
    val cardInteraction = remember(video.uri) { MutableInteractionSource() }
    var longPressTriggered by remember(video.uri) { mutableStateOf(false) }
    LaunchedEffect(cardInteraction) {
        cardInteraction.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press ||
                interaction is PressInteraction.Release ||
                interaction is PressInteraction.Cancel
            ) {
                longPressTriggered = false
            }
        }
    }

    Column(
        modifier = modifier
            .yorunePressScale(cardInteraction, pressedScale = 0.96f, enabled = !longPressTriggered)
            .creamInkCard(
                shape = shape,
                backgroundColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else colors.cardSurface
            )
            .combinedClickable(
                interactionSource = cardInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    longPressTriggered = true
                    onLongClick()
                }
            )
            .testTag("video_grid_card_${video.mediaStoreId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            MediaArtworkBox(
                artworkUri = video.uri,
                contentDescription = video.title,
                isVideo = true,
                videoId = video.mediaStoreId,
                videoDateModifiedSec = video.dateModifiedSec,
                videoDurationMs = video.durationMs,
                decodeWidthPx = 480,
                decodeHeightPx = 270,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(extras.smallRadius))
                    .background(colors.overlay)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = formatDuration(video.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onOverlay
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = YoruneIcons.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            if (video.progressFraction > 0.02f) {
                LinearProgressIndicator(
                    progress = { video.progressFraction },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = colors.scrim
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val menuInteraction = remember(video.uri) { MutableInteractionSource() }
            IconButton(
                onClick = onOpenMenu,
                interactionSource = menuInteraction,
                modifier = Modifier
                    .yorunePressScale(menuInteraction, pressedScale = 0.92f)
                    .size(48.dp)
            ) {
                Icon(
                    imageVector = YoruneIcons.MoreVert,
                    contentDescription = stringResource(id = R.string.cd_more_options),
                    tint = colors.mutedText,
                    modifier = Modifier
                        .size(24.dp)
                        .yoruneIconMotion(menuInteraction, YoruneIconMotion.BOUNCE)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoListRow(
    video: VideoItemEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val thumbShape = RoundedCornerShape(extras.smallRadius)
    val rowInteraction = remember(video.uri) { MutableInteractionSource() }
    var longPressTriggered by remember(video.uri) { mutableStateOf(false) }
    LaunchedEffect(rowInteraction) {
        rowInteraction.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press ||
                interaction is PressInteraction.Release ||
                interaction is PressInteraction.Cancel
            ) {
                longPressTriggered = false
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .yorunePressScale(rowInteraction, pressedScale = 0.98f, enabled = !longPressTriggered)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else colors.background
            )
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    longPressTriggered = true
                    onLongClick()
                }
            )
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .testTag("video_list_row_${video.mediaStoreId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .height(64.dp)
                .clip(thumbShape)
        ) {
            MediaArtworkBox(
                artworkUri = video.uri,
                contentDescription = video.title,
                isVideo = true,
                videoId = video.mediaStoreId,
                videoDateModifiedSec = video.dateModifiedSec,
                videoDurationMs = video.durationMs,
                decodeWidthPx = 240,
                decodeHeightPx = 136,
                cornerRadius = extras.smallRadius,
                placeholderIconSize = 22.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(extras.smallRadius))
                    .background(colors.overlay)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = formatDuration(video.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onOverlay
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = YoruneIcons.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(18.dp)
                )
            }
            if (video.progressFraction > 0.02f) {
                LinearProgressIndicator(
                    progress = { video.progressFraction },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = colors.scrim
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${if (video.width > 0) "${video.width}×${video.height} · " else ""}${formatFileSize(video.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val menuInteraction = remember(video.uri) { MutableInteractionSource() }
        IconButton(
            onClick = onOpenMenu,
            interactionSource = menuInteraction,
            modifier = Modifier
                .yorunePressScale(menuInteraction, pressedScale = 0.92f)
                .size(48.dp)
        ) {
            Icon(
                imageVector = YoruneIcons.MoreVert,
                contentDescription = stringResource(id = R.string.cd_more_options),
                tint = colors.mutedText,
                modifier = Modifier
                    .size(24.dp)
                    .yoruneIconMotion(menuInteraction, YoruneIconMotion.BOUNCE)
            )
        }
    }
}

@Composable
fun ContinueVideoFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val shape = RoundedCornerShape(14.dp)
    val label = stringResource(id = R.string.cd_continue_last_video)

    AnimatedVisibility(
        visible = visible,
        enter = if (extras.reducedMotion || !extras.enableComplexAnimations) {
            fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
        } else {
            fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200)) +
                scaleIn(
                    initialScale = 0.86f,
                    animationSpec = CreamInkMotion.movementSpring(extras.animationSpeed)
                )
        },
        exit = if (extras.reducedMotion || !extras.enableComplexAnimations) {
            fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 120))
        } else {
            fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200)) +
                scaleOut(
                    targetScale = 0.86f,
                    animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200)
                )
        },
        modifier = modifier
    ) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .then(
                    if (extras.enableShadows) {
                        Modifier.shadow(
                            elevation = 8.dp,
                            shape = shape,
                            ambientColor = colors.shadowTint,
                            spotColor = colors.shadowTint
                        )
                    } else {
                        Modifier
                    }
                )
                .size(56.dp)
                .semantics {
                    contentDescription = label
                    role = Role.Button
                }
                .testTag("video_continue_fab")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = YoruneIcons.PlaySolid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun VideoSortDropdownMenu(
    expanded: Boolean,
    selectedOption: VideoSortOption,
    onSelect: (VideoSortOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(extras.cardRadius),
        containerColor = colors.cardSurface,
        border = creamInkModalBorder()
    ) {
        VideoSortOption.entries.forEach { option ->
            val isSelected = option == selectedOption
            DropdownMenuItem(
                text = {
                    Text(
                        text = option.label,
                        style = if (isSelected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = YoruneIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    null
                },
                colors = yoruneMenuItemColors(),
                onClick = {
                    onSelect(option)
                    onDismiss()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderActionBottomSheet(
    folder: VideoFolderNode,
    onDismiss: () -> Unit,
    onPlayAll: () -> Unit,
    onRescanFolder: () -> Unit,
    onExcludeFolder: () -> Unit,
    onShowProperties: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) },
        shape = sheetShape
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = VideoFolderTree.formatDisplayPath(folder.path),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ListItem(
                headlineContent = { Text("Play all", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(folder.formatCountLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = {
                    Icon(
                        imageVector = YoruneIcons.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                colors = yoruneListItemColors(containerColor = colors.cardSurface),
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onPlayAll()
                    }
                    .testTag("folder_action_play_all")
            )
            ListItem(
                headlineContent = { Text("Rescan this folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Icon(YoruneIcons.Refresh, contentDescription = null) },
                colors = yoruneListItemColors(containerColor = colors.cardSurface),
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onRescanFolder()
                    }
                    .testTag("folder_action_rescan")
            )
            ListItem(
                headlineContent = { Text("Exclude this folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Icon(YoruneIcons.FolderOff, contentDescription = null) },
                colors = yoruneListItemColors(containerColor = colors.cardSurface),
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onExcludeFolder()
                    }
                    .testTag("folder_action_exclude")
            )
            ListItem(
                headlineContent = { Text("Properties", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Icon(YoruneIcons.Info, contentDescription = null) },
                colors = yoruneListItemColors(containerColor = colors.cardSurface),
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onShowProperties()
                    }
                    .testTag("folder_action_properties")
            )
        }
    }
}

@Composable
fun FolderPropertiesDialog(
    folder: VideoFolderNode,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val dialogShape = RoundedCornerShape(extras.modalRadius)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
        shape = dialogShape,
        containerColor = colors.cardSurface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = { Text("Folder Properties", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Name: ${folder.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface
                )
                Text(
                    text = "Path: ${VideoFolderTree.formatDisplayPath(folder.path)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                Text(
                    text = "Videos: ${folder.totalVideoCount}" +
                        if (folder.subfolders.isNotEmpty()) " (${folder.directVideos.size} here)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                Text(
                    text = "Subfolders: ${folder.subfolders.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                Text(
                    text = "Total Size: ${formatFileSize(folder.totalSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                Text(
                    text = "Total Duration: ${formatDuration(folder.totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, colors = yoruneTextButtonColors()) {
                CreamInkButtonLabel("Close")
            }
        }
    )
}
