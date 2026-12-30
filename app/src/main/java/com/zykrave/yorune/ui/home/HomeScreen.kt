package com.zykrave.yorune.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.HomeSection
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.theme.CreamInkAdaptiveButtonRow
import com.zykrave.yorune.ui.theme.CreamInkBaselineActionRow
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBar
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBarDefaults
import com.zykrave.yorune.ui.theme.CreamInkLargeNumeral
import com.zykrave.yorune.ui.theme.CreamInkMediaListSkeleton
import com.zykrave.yorune.ui.theme.CreamInkPlayIconPlate
import com.zykrave.yorune.ui.theme.CreamInkSectionHeader
import com.zykrave.yorune.ui.theme.CreamInkTopBarSearchAndSettingsActions
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.collapsingTopBarFraction
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneSwitchColors
import com.zykrave.yorune.viewmodel.YoruneViewModel

@Composable
fun HomeScreen(
    viewModel: YoruneViewModel,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onPickSafFolder: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVideo: (VideoItemEntity) -> Unit,
    onOpenMusicTab: () -> Unit,
    onOpenVideosTab: () -> Unit,
    onOpenPlaylistsTab: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenFileManager: () -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(bottom = 112.dp)
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeState by viewModel.homeUiState.collectAsStateWithLifecycle()
    val recentPlayed = homeState.recentPlayed
    val favoriteTracks = homeState.favorites
    val recentAdded = homeState.recentAdded
    val mostPlayed = homeState.mostPlayed
    val allVideos = homeState.allVideos
    val continueWatching = homeState.continueWatching
    val recentlyWatched = homeState.recentlyWatched
    val playlists = homeState.playlists
    val audioFolders = homeState.audioFolders
    val scanStatus = homeState.scanStatus
    val isLibraryEmpty = homeState.totalTracksCount == 0 && homeState.totalVideosCount == 0

    val extras = LocalYoruneExtras.current
    val triggerHaptic = rememberCreamInkHaptic()
    val navBarVisibility = LocalNavBarVisibility.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val fallbackTopBarHeight = statusBarTop + CreamInkCollapsingTopBarDefaults.ExpandedTotalHeight
    var measuredTopBarHeight by remember { mutableStateOf(fallbackTopBarHeight) }
    val effectiveTopPadding = maxOf(fallbackTopBarHeight, measuredTopBarHeight) + 12.dp
    val collapseRangePx = with(density) { CreamInkCollapsingTopBarDefaults.CollapseRange.toPx() }
    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navBarVisibility.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = bottomContentPadding.calculateStartPadding(layoutDirection),
                top = effectiveTopPadding,
                end = bottomContentPadding.calculateEndPadding(layoutDirection),
                bottom = bottomContentPadding.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (scanStatus.isScanning && isLibraryEmpty) {
                item(key = "home_scanning_skeleton", contentType = "skeleton") {
                    CreamInkMediaListSkeleton(rowCount = 4)
                }
            }

            // First-run permission & folder scanner card when needed or empty
            if (!hasMediaPermission || (isLibraryEmpty && !scanStatus.isScanning)) {
                item(key = "home_onboarding", contentType = "onboarding") {
                    val cardShape = RoundedCornerShape(extras.cardRadius)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .creamInkCard(shape = cardShape)
                            .padding(24.dp)
                    ) {
                        Column {
                            Text(
                                text = if (!hasMediaPermission) "Connect your offline media" else "Your library is ready to scan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (!hasMediaPermission) {
                                    "Grant local audio and video access or authorize specific folders via Storage Access Framework. Yorune stays 100% offline."
                                } else {
                                    "Scan internal storage or pick a music/video folder on your device, SD card, or USB drive."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            CreamInkAdaptiveButtonRow(
                                horizontalSpacing = 12.dp,
                                verticalSpacing = 10.dp,
                                primaryButton = {
                                    Button(
                                        onClick = if (!hasMediaPermission) onRequestMediaPermission else { { viewModel.scanLibrary() } },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = yoruneButtonColors(),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_scan_action_button")
                                    ) {
                                        Icon(YoruneIcons.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        CreamInkButtonLabel(
                                            text = if (!hasMediaPermission) "Grant Access" else if (scanStatus.isScanning) "Scanning..." else "Scan Media"
                                        )
                                    }
                                },
                                secondaryButton = {
                                    OutlinedButton(
                                        onClick = onPickSafFolder,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = yoruneOutlinedButtonColors(),
                                        border = yoruneOutlinedButtonBorder(),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_add_folder_button")
                                    ) {
                                        Icon(YoruneIcons.CreateNewFolder, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        CreamInkButtonLabel(text = "Pick Folder")
                                    }
                                }
                            )
                        }
                    }
                }
            }

        val orderedSections = settings.orderedHomeSections
        orderedSections.forEach { section ->
            when (section) {
                HomeSection.DAILY_SUMMARY -> {
                    item(key = section.id, contentType = "daily_summary") {
                        DailySummaryCard(
                            formattedAudioTime = homeState.formattedAudioTime,
                            formattedVideoTime = homeState.formattedVideoTime,
                            unlockedCount = homeState.unlockedAchievementsCount,
                            totalAchievements = homeState.totalAchievementsCount.coerceAtLeast(8),
                            latestTrack = recentPlayed.firstOrNull() ?: recentAdded.firstOrNull(),
                            onPlayLatest = {
                                triggerHaptic()
                                val list = if (recentPlayed.isNotEmpty()) recentPlayed else viewModel.allTracks.value
                                if (list.isNotEmpty()) viewModel.playback.resumeRecentTrack(list, 0)
                            },
                            onOpenStats = onOpenStats
                        )
                    }
                }

                HomeSection.RECENTLY_PLAYED -> {
                    if (recentPlayed.isNotEmpty()) {
                        item(key = section.id, contentType = "track_carousel") {
                            TrackCarouselSection(
                                title = section.title,
                                tracks = recentPlayed,
                                onTrackClick = { idx -> viewModel.playback.resumeRecentTrack(recentPlayed, idx) },
                                onSeeAll = onOpenMusicTab
                            )
                        }
                    }
                }

                HomeSection.CONTINUE_WATCHING -> {
                    if (continueWatching.isNotEmpty()) {
                        item(key = section.id, contentType = "video_carousel") {
                            VideoCarouselSection(
                                title = section.title,
                                videos = continueWatching,
                                showProgress = true,
                                onVideoClick = onOpenVideo,
                                onSeeAll = onOpenVideosTab
                            )
                        }
                    }
                }

                HomeSection.FAVORITES -> {
                    if (favoriteTracks.isNotEmpty()) {
                        item(key = section.id, contentType = "track_carousel") {
                            TrackCarouselSection(
                                title = section.title,
                                tracks = favoriteTracks,
                                onTrackClick = { idx -> viewModel.playback.playTrackList(favoriteTracks, idx) },
                                onSeeAll = onOpenMusicTab
                            )
                        }
                    }
                }

                HomeSection.RECENTLY_ADDED -> {
                    if (recentAdded.isNotEmpty()) {
                        item(key = section.id, contentType = "track_carousel") {
                            TrackCarouselSection(
                                title = section.title,
                                tracks = recentAdded,
                                onTrackClick = { idx -> viewModel.playback.playTrackList(recentAdded, idx) },
                                onSeeAll = onOpenMusicTab
                            )
                        }
                    }
                }

                HomeSection.RECENTLY_WATCHED -> {
                    if (recentlyWatched.isNotEmpty()) {
                        item(key = section.id, contentType = "video_carousel") {
                            VideoCarouselSection(
                                title = section.title,
                                videos = recentlyWatched,
                                showProgress = true,
                                onVideoClick = onOpenVideo,
                                onSeeAll = onOpenVideosTab
                            )
                        }
                    }
                }

                HomeSection.FOLDERS -> {
                    item(key = section.id, contentType = "folders_carousel") {
                        Column {
                            CreamInkSectionHeader(
                                title = section.title,
                                actionLabel = "File Manager",
                                onActionClick = onOpenFileManager
                            )
                            if (audioFolders.isEmpty()) {
                                val cardShape = RoundedCornerShape(extras.cardRadius)
                                val emptyFolderInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp)
                                        .yorunePressScale(emptyFolderInteraction, pressedScale = 0.96f)
                                        .creamInkCard(shape = cardShape)
                                        .clickable(
                                            interactionSource = emptyFolderInteraction,
                                            indication = LocalIndication.current,
                                            onClick = onPickSafFolder
                                        )
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(YoruneIcons.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        "Tap to pick internal, SD card, or USB media folders",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                val cardShape = RoundedCornerShape(extras.cardRadius)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    items(audioFolders.take(10), key = { it.folderPath }, contentType = { "folder_card" }) { folder ->
                                        val folderInteraction = remember(folder.folderPath) { MutableInteractionSource() }
                                        Column(
                                            modifier = Modifier
                                                .width(148.dp)
                                                .yorunePressScale(folderInteraction, pressedScale = 0.96f)
                                                .creamInkCard(shape = cardShape)
                                                .clickable(
                                                    interactionSource = folderInteraction,
                                                    indication = LocalIndication.current
                                                ) {
                                                    val folderTracks = viewModel.allTracks.value.filter { it.folderPath == folder.folderPath }
                                                    if (folderTracks.isNotEmpty()) viewModel.playback.playTrackList(folderTracks, 0)
                                                }
                                                .padding(16.dp)
                                        ) {
                                            Icon(YoruneIcons.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = folder.folderPath.substringAfterLast('/').ifBlank { "Root" },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${folder.itemCount} tracks",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSection.VIDEOS -> {
                    if (allVideos.isNotEmpty()) {
                        item(key = section.id, contentType = "video_carousel") {
                            VideoCarouselSection(
                                title = section.title,
                                videos = allVideos,
                                showProgress = false,
                                onVideoClick = onOpenVideo,
                                onSeeAll = onOpenVideosTab
                            )
                        }
                    }
                }

                HomeSection.PLAYLISTS -> {
                    item(key = section.id, contentType = "playlists_carousel") {
                        Column {
                            CreamInkSectionHeader(
                                title = section.title,
                                actionLabel = "Manage",
                                onActionClick = onOpenPlaylistsTab
                            )
                            if (playlists.isEmpty()) {
                                val cardShape = RoundedCornerShape(extras.cardRadius)
                                val emptyPlaylistInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp)
                                        .yorunePressScale(emptyPlaylistInteraction, pressedScale = 0.96f)
                                        .creamInkCard(shape = cardShape)
                                        .clickable(
                                            interactionSource = emptyPlaylistInteraction,
                                            indication = LocalIndication.current,
                                            onClick = onOpenPlaylistsTab
                                        )
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(YoruneIcons.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        "Create playlists or import M3U collections",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    items(playlists, key = { it.id }, contentType = { "playlist_card" }) { pl ->
                                        val plInteraction = remember(pl.id) { MutableInteractionSource() }
                                        Column(
                                            modifier = Modifier
                                                .width(120.dp)
                                                .yorunePressScale(plInteraction, pressedScale = 0.96f)
                                                .clickable(
                                                    interactionSource = plInteraction,
                                                    indication = LocalIndication.current,
                                                    onClick = onOpenPlaylistsTab
                                                )
                                        ) {
                                            MediaArtworkBox(
                                                artworkUri = pl.coverUri,
                                                contentDescription = pl.name,
                                                decodeSizePx = 280,
                                                cornerRadius = extras.cardRadius,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(98.dp)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSection.MOST_PLAYED -> {
                    if (mostPlayed.isNotEmpty()) {
                        item(key = section.id, contentType = "track_carousel") {
                            TrackCarouselSection(
                                title = section.title,
                                tracks = mostPlayed,
                                onTrackClick = { idx -> viewModel.playback.playTrackList(mostPlayed, idx) },
                                onSeeAll = onOpenMusicTab
                            )
                        }
                    }
                }

                HomeSection.LISTENING_STATS -> {
                    item(key = section.id, contentType = "listening_stats") {
                        Column {
                            CreamInkSectionHeader(
                                title = section.title,
                                actionLabel = "Details",
                                onActionClick = onOpenStats
                            )
                            val cardShape = RoundedCornerShape(extras.cardRadius)
                            val statsCardInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .yorunePressScale(statsCardInteraction, pressedScale = 0.96f)
                                    .creamInkCard(shape = cardShape)
                                    .clickable(
                                        interactionSource = statsCardInteraction,
                                        indication = LocalIndication.current,
                                        onClick = onOpenStats
                                    )
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(extras.smallRadius))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(YoruneIcons.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${homeState.totalTracksCount} songs · ${homeState.totalVideosCount} videos",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Audio ${homeState.formattedAudioTime} · Video ${homeState.formattedVideoTime}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                val unlocked = homeState.unlockedAchievementsCount
                                val totalAch = homeState.totalAchievementsCount.coerceAtLeast(8)
                                Row(verticalAlignment = Alignment.Bottom) {
                                    CreamInkLargeNumeral(
                                        text = "$unlocked",
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.alignByBaseline()
                                    )
                                    Text(
                                        text = "/$totalAch",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .alignByBaseline()
                                            .padding(start = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        CreamInkCollapsingTopBar(
            title = stringResource(id = R.string.app_name),
            collapseFraction = { listState.collapsingTopBarFraction(collapseRangePx) },
            showTitleSparkle = true,
            leadingContent = {
                Image(
                    painter = painterResource(id = R.drawable.yorune_logo_color),
                    contentDescription = stringResource(id = R.string.cd_yorune_logo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(28.dp)
                )
            },
            actions = {
                CreamInkTopBarSearchAndSettingsActions(
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                    searchTestTag = "home_search_button",
                    settingsTestTag = "home_settings_button"
                )
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { size ->
                    val measured = with(density) { size.height.toDp() }
                    if (measured > 0.dp && measured != measuredTopBarHeight) {
                        measuredTopBarHeight = measured
                    }
                }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeCustomizeSectionsSheet(
    viewModel: YoruneViewModel,
    onDismiss: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current

    val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) },
        shape = sheetShape
    ) {
        val allOrdered = remember(settings.homeOrderCsv) {
            val parsed = settings.homeOrderCsv.split(",").mapNotNull { id -> HomeSection.entries.find { it.id == id } }
            (parsed + HomeSection.entries).distinct()
        }
        val hiddenSet = settings.hiddenHomeSet

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .testTag("home_customize_sheet")
        ) {
            CreamInkBaselineActionRow(
                title = "Customize Home",
                actionLabel = "Restore Defaults",
                onActionClick = {
                    viewModel.updateSettings {
                        it.copy(
                            homeOrderCsv = HomeSection.entries.joinToString(",") { sec -> sec.id },
                            hiddenHomeCsv = "",
                            homeCompactGrid = false
                        )
                    }
                },
                titleStyle = MaterialTheme.typography.titleLarge,
                titleColor = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = allOrdered,
                    key = { _, sec -> sec.id },
                    contentType = { _, _ -> "home_section_row" }
                ) { idx, sec ->
                    val visible = sec.id !in hiddenSet
                    val rowShape = RoundedCornerShape(extras.smallRadius)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(creamInkTonalPlateColor(onCard = true))
                            .border(1.dp, colors.outlineSubtle, rowShape)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sec.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                val mutable = allOrdered.toMutableList()
                                val moved = mutable.removeAt(idx)
                                mutable.add(idx - 1, moved)
                                viewModel.updateSettings { s ->
                                    s.copy(homeOrderCsv = mutable.joinToString(",") { it.id })
                                }
                            }
                        ) {
                            Icon(
                                YoruneIcons.ArrowUpward,
                                contentDescription = "Move up",
                                tint = if (idx > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                        }
                        IconButton(
                            enabled = idx < allOrdered.lastIndex,
                            onClick = {
                                val mutable = allOrdered.toMutableList()
                                val moved = mutable.removeAt(idx)
                                mutable.add(idx + 1, moved)
                                viewModel.updateSettings { s ->
                                    s.copy(homeOrderCsv = mutable.joinToString(",") { it.id })
                                }
                            }
                        ) {
                            Icon(
                                YoruneIcons.ArrowDownward,
                                contentDescription = "Move down",
                                tint = if (idx < allOrdered.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                        }
                        Switch(
                            checked = visible,
                            colors = yoruneSwitchColors(),
                            onCheckedChange = { show ->
                                val nextHidden = hiddenSet.toMutableSet()
                                if (show) nextHidden.remove(sec.id) else nextHidden.add(sec.id)
                                viewModel.updateSettings { s ->
                                    s.copy(hiddenHomeCsv = nextHidden.joinToString(","))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySummaryCard(
    formattedAudioTime: String,
    formattedVideoTime: String,
    unlockedCount: Int,
    totalAchievements: Int,
    latestTrack: AudioTrackEntity?,
    onPlayLatest: () -> Unit,
    onOpenStats: () -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val shape = RoundedCornerShape(extras.cardRadius)
    val summaryInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .yorunePressScale(summaryInteraction, pressedScale = 0.96f)
            .creamInkCard(shape = shape)
            .clickable(
                interactionSource = summaryInteraction,
                indication = LocalIndication.current,
                onClick = onOpenStats
            )
            .padding(16.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DAILY SUMMARY",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        CreamInkLargeNumeral(
                            text = formattedAudioTime,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 32.sp,
                                lineHeight = 36.sp
                            ),
                            modifier = Modifier.alignByBaseline()
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "listened",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$formattedVideoTime video watched · $unlockedCount/$totalAchievements badges",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (latestTrack != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    CreamInkPlayIconPlate(
                        isPlaying = false,
                        onClick = onPlayLatest,
                        contentDescription = "Quick play",
                        onCard = true,
                        modifier = Modifier.testTag("home_quick_play_button")
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (unlockedCount.toFloat() / totalAchievements.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(extras.smallRadius)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = colors.outlineSubtle
            )
        }
    }
}

@Composable
private fun TrackCarouselSection(
    title: String,
    tracks: List<AudioTrackEntity>,
    onTrackClick: (Int) -> Unit,
    onSeeAll: () -> Unit
) {
    val extras = LocalYoruneExtras.current
    val visibleTracks = remember(tracks) { tracks.take(15) }
    Column {
        CreamInkSectionHeader(title = title, actionLabel = "See all", onActionClick = onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            itemsIndexed(
                items = visibleTracks,
                key = { _, t -> t.uri },
                contentType = { _, _ -> "track_card" }
            ) { idx, track ->
                val trackInteraction = remember(track.uri) { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .width(120.dp)
                        .yorunePressScale(trackInteraction, pressedScale = 0.96f)
                        .clickable(
                            interactionSource = trackInteraction,
                            indication = LocalIndication.current,
                            onClick = { onTrackClick(idx) }
                        )
                ) {
                    MediaArtworkBox(
                        artworkUri = track.artworkUri,
                        contentDescription = track.title,
                        decodeSizePx = 280,
                        cornerRadius = extras.cardRadius,
                        audioTrackUri = track.uri,
                        audioSizeBytes = track.sizeBytes,
                        audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                        modifier = Modifier.size(120.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoCarouselSection(
    title: String,
    videos: List<VideoItemEntity>,
    showProgress: Boolean,
    onVideoClick: (VideoItemEntity) -> Unit,
    onSeeAll: () -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val visibleVideos = remember(videos) { videos.take(12) }
    Column {
        CreamInkSectionHeader(title = title, actionLabel = "See all", onActionClick = onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(visibleVideos, key = { it.uri }, contentType = { "video_card" }) { video ->
                val videoInteraction = remember(video.uri) { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .width(176.dp)
                        .yorunePressScale(videoInteraction, pressedScale = 0.96f)
                        .clickable(
                            interactionSource = videoInteraction,
                            indication = LocalIndication.current,
                            onClick = { onVideoClick(video) }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        MediaArtworkBox(
                            artworkUri = video.uri,
                            contentDescription = video.title,
                            isVideo = true,
                            videoId = video.mediaStoreId,
                            videoDateModifiedSec = video.dateModifiedSec,
                            videoDurationMs = video.durationMs,
                            decodeWidthPx = 420,
                            decodeHeightPx = 240,
                            cornerRadius = extras.cardRadius,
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
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onOverlay
                            )
                        }
                        if (showProgress && video.progressFraction > 0.01f) {
                            LinearProgressIndicator(
                                progress = { video.progressFraction },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = colors.scrim
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
