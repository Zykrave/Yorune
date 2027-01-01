package com.zykrave.yorune.ui.video

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.domain.VideoFolderNode
import com.zykrave.yorune.domain.VideoFolderTree
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyGrid
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.navigation.ShowNavBarWhenModalCloses
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkBaselineActionRow
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkChipMinHeight
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBar
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBarDefaults
import com.zykrave.yorune.ui.theme.CreamInkMediaListSkeleton
import com.zykrave.yorune.ui.theme.CreamInkScrollDivider
import com.zykrave.yorune.ui.theme.CreamInkSegmentedIconBar
import com.zykrave.yorune.ui.theme.CreamInkSegmentedIconItem
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.collapsingTopBarFraction
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneErrorButtonColors
import com.zykrave.yorune.ui.theme.yoruneFilterChipBorder
import com.zykrave.yorune.ui.theme.yoruneFilterChipColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneListItemColors
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class VideoCategory(val label: String) {
    FOLDERS("Folders"),
    ALL("All Videos"),
    CONTINUE("Continue Watching"),
    RECENT_WATCHED("Recently Watched"),
    RECENT_ADDED("Recently Added"),
    FAVORITES("Favorites"),
    BOOKMARKS("Bookmarks")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLibraryScreen(
    viewModel: YoruneViewModel,
    onOpenVideo: (VideoItemEntity, Long?) -> Unit,
    onPlayVideoList: (List<VideoItemEntity>) -> Unit = { videos ->
        videos.firstOrNull()?.let { onOpenVideo(it, 0L) }
    },
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickSafFolder: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(bottom = 112.dp)
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatchingVideos.collectAsStateWithLifecycle()
    val recentlyWatched by viewModel.recentlyWatchedVideos.collectAsStateWithLifecycle()
    val recentAdded by viewModel.recentAddedVideos.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteVideos.collectAsStateWithLifecycle()
    val folderTree by viewModel.videoFolderTree.collectAsStateWithLifecycle()
    val bookmarks by viewModel.videoBookmarkItems.collectAsStateWithLifecycle()
    val continueCandidate by viewModel.continuePlayingCandidate.collectAsStateWithLifecycle()
    val scanStatus by viewModel.scanStatus.collectAsStateWithLifecycle()

    var activeCategoryName by rememberSaveable { mutableStateOf(VideoCategory.FOLDERS.name) }
    val activeCategory = remember(activeCategoryName) {
        runCatching { VideoCategory.valueOf(activeCategoryName) }.getOrDefault(VideoCategory.FOLDERS)
    }
    var openedFolderPath by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedUris = remember { mutableStateListOf<String>() }

    var showSortMenu by remember { mutableStateOf(false) }
    var contextVideo by remember { mutableStateOf<VideoItemEntity?>(null) }
    var renameVideo by remember { mutableStateOf<VideoItemEntity?>(null) }
    var infoVideo by remember { mutableStateOf<VideoItemEntity?>(null) }
    var deleteVideo by remember { mutableStateOf<VideoItemEntity?>(null) }
    var contextFolder by remember { mutableStateOf<VideoFolderNode?>(null) }
    var propertiesFolder by remember { mutableStateOf<VideoFolderNode?>(null) }

    val navBarVisibility = LocalNavBarVisibility.current
    val sortOption = settings.videoSortOption
    val isGrid = settings.videoLibraryGridView
    val currentFolder = remember(openedFolderPath, folderTree) {
        openedFolderPath?.let { folderTree.findFolder(it) }
    }

    LaunchedEffect(activeCategory, openedFolderPath, isGrid, navBarVisibility) {
        navBarVisibility.show()
    }
    ShowNavBarWhenModalCloses(
        isModalOpen = showSortMenu ||
            contextFolder != null ||
            propertiesFolder != null ||
            contextVideo != null ||
            renameVideo != null ||
            infoVideo != null ||
            deleteVideo != null,
        navBarVisibility = navBarVisibility
    )

    // If an opened folder becomes empty or excluded (e.g. after delete/exclude/rescan), walk back to nearest existing ancestor or root
    LaunchedEffect(openedFolderPath, folderTree) {
        val path = openedFolderPath ?: return@LaunchedEffect
        if (folderTree.findFolder(path) == null && folderTree.nodesByPath.isNotEmpty()) {
            var cursor: String? = path.substringBeforeLast('/', "")
                .takeIf { it.isNotBlank() && it != path }
            while (cursor != null && folderTree.findFolder(cursor) == null) {
                cursor = cursor.substringBeforeLast('/', "")
                    .takeIf { it.isNotBlank() && it != cursor }
            }
            openedFolderPath = cursor
        }
    }

    fun navigateUpFolder() {
        openedFolderPath = currentFolder?.parentPath
    }

    BackHandler(enabled = openedFolderPath != null || selectedUris.isNotEmpty()) {
        if (selectedUris.isNotEmpty()) {
            selectedUris.clear()
        } else {
            navigateUpFolder()
        }
    }

    val baseCategoryVideos = when (activeCategory) {
        VideoCategory.ALL -> allVideos
        VideoCategory.CONTINUE -> continueWatching
        VideoCategory.RECENT_WATCHED -> recentlyWatched
        VideoCategory.RECENT_ADDED -> recentAdded
        VideoCategory.FAVORITES -> favorites
        else -> emptyList()
    }

    val isSortableView = openedFolderPath != null ||
        activeCategory == VideoCategory.FOLDERS ||
        activeCategory == VideoCategory.ALL ||
        activeCategory == VideoCategory.FAVORITES

    val sortedCategoryVideos by produceState(
        initialValue = baseCategoryVideos,
        key1 = activeCategory,
        key2 = baseCategoryVideos,
        key3 = sortOption
    ) {
        value = when (activeCategory) {
            VideoCategory.ALL,
            VideoCategory.FAVORITES -> withContext(Dispatchers.Default) {
                VideoFolderTree.sortVideos(baseCategoryVideos, sortOption)
            }
            else -> baseCategoryVideos
        }
    }

    val showContinueFab = continueCandidate != null &&
        selectedUris.isEmpty() &&
        (openedFolderPath != null || activeCategory == VideoCategory.FOLDERS || activeCategory == VideoCategory.ALL)

    val fabBottomInset = bottomPadding.calculateBottomPadding()
    val listBottomDp = fabBottomInset + if (showContinueFab) 76.dp else 0.dp
    val listBottomPadding = PaddingValues(bottom = listBottomDp)

    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val triggerHaptic = rememberCreamInkHaptic()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { CreamInkCollapsingTopBarDefaults.CollapseRange.toPx() }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val rootTopContentPadding = statusBarTop +
        CreamInkCollapsingTopBarDefaults.ExpandedTotalHeight +
        CreamInkCollapsingTopBarDefaults.PinnedSubContentHeight

    val rootFoldersGridState = rememberLazyGridState()
    val rootFoldersListState = rememberLazyListState()
    val bookmarksListState = rememberLazyListState()
    val categoryGridState = rememberLazyGridState()
    val categoryListState = rememberLazyListState()
    val openedFolderGridState = rememberLazyGridState()
    val openedFolderListState = rememberLazyListState()
    val showOpenedFolderDivider by remember(isGrid, openedFolderGridState, openedFolderListState) {
        derivedStateOf {
            if (isGrid) openedFolderGridState.canScrollBackward
            else openedFolderListState.canScrollBackward
        }
    }

    val isRootCollapsingView = openedFolderPath == null && selectedUris.isEmpty()

    val activeCollapseFraction: () -> Float = {
        when {
            scanStatus.isScanning && allVideos.isEmpty() -> 0f
            activeCategory == VideoCategory.FOLDERS && folderTree.rootFolders.isNotEmpty() ->
                if (isGrid) rootFoldersGridState.collapsingTopBarFraction(collapseRangePx)
                else rootFoldersListState.collapsingTopBarFraction(collapseRangePx)
            activeCategory == VideoCategory.BOOKMARKS && bookmarks.isNotEmpty() ->
                bookmarksListState.collapsingTopBarFraction(collapseRangePx)
            activeCategory != VideoCategory.FOLDERS && activeCategory != VideoCategory.BOOKMARKS && sortedCategoryVideos.isNotEmpty() ->
                if (isGrid) categoryGridState.collapsingTopBarFraction(collapseRangePx)
                else categoryListState.collapsingTopBarFraction(collapseRangePx)
            else -> 0f
        }
    }

    fun handleVideoClick(video: VideoItemEntity) {
        val isSelected = video.uri in selectedUris
        if (selectedUris.isNotEmpty()) {
            if (isSelected) selectedUris.remove(video.uri) else selectedUris.add(video.uri)
        } else {
            onOpenVideo(video, null)
        }
    }

    fun handleVideoLongClick(video: VideoItemEntity) {
        if (video.uri in selectedUris) selectedUris.remove(video.uri) else selectedUris.add(video.uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("video_library_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectedUris.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val closeSelInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { selectedUris.clear() },
                        interactionSource = closeSelInteraction,
                        modifier = Modifier
                            .yorunePressScale(closeSelInteraction, pressedScale = 0.92f)
                            .size(48.dp)
                    ) {
                        Icon(
                            YoruneIcons.Close,
                            contentDescription = "Cancel selection",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.yoruneIconMotion(closeSelInteraction, YoruneIconMotion.BOUNCE)
                        )
                    }
                    Text(
                        text = "${selectedUris.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    CreamInkSegmentedIconBar(
                        items = listOf(
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.FavoriteBorder,
                                contentDescription = "Favorite selected",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                motion = YoruneIconMotion.BOUNCE,
                                onClick = {
                                    triggerHaptic()
                                    selectedUris.forEach { uri ->
                                        allVideos.find { it.uri == uri }?.let { viewModel.toggleVideoFavorite(it) }
                                    }
                                    selectedUris.clear()
                                }
                            ),
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.Delete,
                                contentDescription = "Remove selected",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                motion = YoruneIconMotion.WIGGLE,
                                onClick = {
                                    selectedUris.forEach { viewModel.deleteVideoFromLibrary(it) }
                                    selectedUris.clear()
                                }
                            )
                        ),
                        containerColorOverride = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                        borderOverride = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                    )
                }
            } else if (openedFolderPath != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CreamInkBackIconPlate(
                            onClick = { navigateUpFolder() },
                            modifier = Modifier.testTag("video_folder_back_button")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentFolder?.name
                                    ?: openedFolderPath!!.substringAfterLast('/').ifBlank { "Folder" },
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            CreamInkBrushStroke(width = 36.dp, height = 4.dp)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = VideoFolderTree.formatDisplayPath(openedFolderPath!!),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val sortVideosCd = stringResource(id = R.string.cd_sort_videos)
                    val folderOptionsCd = stringResource(id = R.string.cd_folder_options)
                    val folderBarItems = buildList {
                        if (isSortableView) {
                            add(
                                CreamInkSegmentedIconItem(
                                    icon = YoruneIcons.Sort,
                                    contentDescription = sortVideosCd,
                                    onClick = { showSortMenu = true },
                                    motion = YoruneIconMotion.BOUNCE,
                                    testTag = "video_sort_button",
                                    overlayContent = {
                                        VideoSortDropdownMenu(
                                            expanded = showSortMenu,
                                            selectedOption = sortOption,
                                            onSelect = { viewModel.setVideoSortOption(it) },
                                            onDismiss = { showSortMenu = false }
                                        )
                                    }
                                )
                            )
                        }
                        add(
                            CreamInkSegmentedIconItem(
                                icon = if (isGrid) YoruneIcons.ViewList else YoruneIcons.GridView,
                                contentDescription = "Switch grid or list layout",
                                onClick = { viewModel.setVideoLibraryGridView(!isGrid) },
                                motion = YoruneIconMotion.FLIP,
                                testTag = "video_layout_toggle_button"
                            )
                        )
                        if (currentFolder != null) {
                            add(
                                CreamInkSegmentedIconItem(
                                    icon = YoruneIcons.MoreVert,
                                    contentDescription = folderOptionsCd,
                                    onClick = { contextFolder = currentFolder },
                                    motion = YoruneIconMotion.BOUNCE,
                                    testTag = "video_folder_page_more_button"
                                )
                            )
                        }
                    }
                    CreamInkSegmentedIconBar(items = folderBarItems)
                }
                CreamInkScrollDivider(visible = showOpenedFolderDivider)
            }

            when {
                openedFolderPath == null && scanStatus.isScanning && allVideos.isEmpty() -> {
                    CreamInkMediaListSkeleton(
                        rowCount = 6,
                        modifier = Modifier.padding(top = if (isRootCollapsingView) rootTopContentPadding else 8.dp)
                    )
                }

                openedFolderPath != null -> {
                    val folder = currentFolder
                    if (folder == null || (folder.subfolders.isEmpty() && folder.directVideos.isEmpty())) {
                        CreamInkEmptyState(
                            message = "This folder has no videos yet",
                            actionLabel = "Back to Folders",
                            onAction = { navigateUpFolder() }
                        )
                    } else if (isGrid) {
                        val folderGridEntrance = rememberYoruneItemEntranceState(
                            listKey = "video_folder_grid_$openedFolderPath",
                            isScrolling = { openedFolderGridState.isScrollInProgress }
                        )
                        BindNavBarToLazyGrid(state = openedFolderGridState, navBarVisibility = navBarVisibility)
                        LazyVerticalGrid(
                            state = openedFolderGridState,
                            columns = GridCells.Adaptive(160.dp),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = 8.dp,
                                bottom = listBottomDp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                                .testTag("video_folder_page_grid")
                        ) {
                            if (folder.subfolders.isNotEmpty() && folder.directVideos.isNotEmpty()) {
                                item(key = "subfolders_header", contentType = "section_header", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        text = "Folders (${folder.subfolders.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.mutedText,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            itemsIndexed(folder.subfolders, key = { _, sub -> "folder:${sub.path}" }, contentType = { _, _ -> "folder_tile" }) { idx, sub ->
                                VideoFolderGridTile(
                                    folder = sub,
                                    onClick = { openedFolderPath = sub.path },
                                    onOpenMenu = { contextFolder = sub },
                                    modifier = Modifier
                                        .yoruneEdgeFade("folder:${sub.path}", openedFolderGridState)
                                        .yoruneItemEntrance(folderGridEntrance, "folder:${sub.path}", idx)
                                )
                            }
                            if (folder.subfolders.isNotEmpty() && folder.directVideos.isNotEmpty()) {
                                item(key = "videos_header", contentType = "section_header", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(
                                        text = "Videos (${folder.directVideos.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.mutedText,
                                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)
                                    )
                                }
                            }
                            itemsIndexed(folder.directVideos, key = { _, v -> "video:${v.uri}" }, contentType = { _, _ -> "video_grid_card" }) { idx, video ->
                                VideoGridCard(
                                    video = video,
                                    isSelected = video.uri in selectedUris,
                                    onClick = { handleVideoClick(video) },
                                    onLongClick = { handleVideoLongClick(video) },
                                    onOpenMenu = { contextVideo = video },
                                    modifier = Modifier
                                        .yoruneEdgeFade("video:${video.uri}", openedFolderGridState)
                                        .yoruneItemEntrance(folderGridEntrance, "video:${video.uri}", folder.subfolders.size + idx)
                                )
                            }
                        }
                    } else {
                        val folderListEntrance = rememberYoruneItemEntranceState(
                            listKey = "video_folder_list_$openedFolderPath",
                            isScrolling = { openedFolderListState.isScrollInProgress }
                        )
                        BindNavBarToLazyList(state = openedFolderListState, navBarVisibility = navBarVisibility)
                        LazyColumn(
                            state = openedFolderListState,
                            contentPadding = listBottomPadding,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                                .testTag("video_folder_page_list")
                        ) {
                            if (folder.subfolders.isNotEmpty() && folder.directVideos.isNotEmpty()) {
                                item(key = "subfolders_header", contentType = "section_header") {
                                    Text(
                                        text = "Folders (${folder.subfolders.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.mutedText,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            itemsIndexed(folder.subfolders, key = { _, sub -> "folder:${sub.path}" }, contentType = { _, _ -> "folder_row" }) { idx, sub ->
                                VideoFolderListRow(
                                    folder = sub,
                                    onClick = { openedFolderPath = sub.path },
                                    onOpenMenu = { contextFolder = sub },
                                    modifier = Modifier
                                        .yoruneEdgeFade("folder:${sub.path}", openedFolderListState)
                                        .yoruneItemEntrance(folderListEntrance, "folder:${sub.path}", idx)
                                )
                            }
                            if (folder.subfolders.isNotEmpty() && folder.directVideos.isNotEmpty()) {
                                item(key = "videos_header", contentType = "section_header") {
                                    Text(
                                        text = "Videos (${folder.directVideos.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.mutedText,
                                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp)
                                    )
                                }
                            }
                            itemsIndexed(folder.directVideos, key = { _, v -> "video:${v.uri}" }, contentType = { _, _ -> "video_list_row" }) { idx, video ->
                                VideoListRow(
                                    video = video,
                                    isSelected = video.uri in selectedUris,
                                    onClick = { handleVideoClick(video) },
                                    onLongClick = { handleVideoLongClick(video) },
                                    onOpenMenu = { contextVideo = video },
                                    modifier = Modifier
                                        .yoruneEdgeFade("video:${video.uri}", openedFolderListState)
                                        .yoruneItemEntrance(folderListEntrance, "video:${video.uri}", folder.subfolders.size + idx)
                                )
                            }
                        }
                    }
                }

                activeCategory == VideoCategory.FOLDERS -> {
                    val rootFolders = folderTree.rootFolders
                    if (rootFolders.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = if (isRootCollapsingView) rootTopContentPadding else 0.dp)
                        ) {
                            CreamInkEmptyState(
                                message = "No video folders yet",
                                actionLabel = "Select Folder",
                                onAction = onPickSafFolder
                            )
                        }
                    } else if (isGrid) {
                        val rootFoldersGridEntrance = rememberYoruneItemEntranceState(
                            listKey = "video_folders_grid",
                            isScrolling = { rootFoldersGridState.isScrollInProgress }
                        )
                        BindNavBarToLazyGrid(state = rootFoldersGridState, navBarVisibility = navBarVisibility)
                        LazyVerticalGrid(
                            state = rootFoldersGridState,
                            columns = GridCells.Adaptive(156.dp),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = if (isRootCollapsingView) rootTopContentPadding + 4.dp else 4.dp,
                                bottom = listBottomDp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                                .testTag("video_folders_grid")
                        ) {
                            item(key = "folders_top_row", contentType = "folders_top_row", span = { GridItemSpan(maxLineSpan) }) {
                                CreamInkBaselineActionRow(
                                    title = "${rootFolders.size} ${if (rootFolders.size == 1) "folder" else "folders"} · ${sortOption.label}",
                                    actionLabel = "+ Select Folder",
                                    onActionClick = onPickSafFolder,
                                    titleStyle = MaterialTheme.typography.labelLarge,
                                    titleColor = colors.mutedText,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            itemsIndexed(rootFolders, key = { _, f -> f.path }, contentType = { _, _ -> "folder_tile" }) { idx, folder ->
                                VideoFolderGridTile(
                                    folder = folder,
                                    onClick = { openedFolderPath = folder.path },
                                    onOpenMenu = { contextFolder = folder },
                                    modifier = Modifier
                                        .yoruneEdgeFade(folder.path, rootFoldersGridState)
                                        .yoruneItemEntrance(rootFoldersGridEntrance, folder.path, idx)
                                )
                            }
                        }
                    } else {
                        val rootFoldersListEntrance = rememberYoruneItemEntranceState(
                            listKey = "video_folders_list",
                            isScrolling = { rootFoldersListState.isScrollInProgress }
                        )
                        BindNavBarToLazyList(state = rootFoldersListState, navBarVisibility = navBarVisibility)
                        LazyColumn(
                            state = rootFoldersListState,
                            contentPadding = PaddingValues(
                                top = if (isRootCollapsingView) rootTopContentPadding else 0.dp,
                                bottom = listBottomDp
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                                .testTag("video_folders_list")
                        ) {
                            item(key = "folders_top_row", contentType = "folders_top_row") {
                                CreamInkBaselineActionRow(
                                    title = "${rootFolders.size} ${if (rootFolders.size == 1) "folder" else "folders"} · ${sortOption.label}",
                                    actionLabel = "+ Select Folder",
                                    onActionClick = onPickSafFolder,
                                    titleStyle = MaterialTheme.typography.labelLarge,
                                    titleColor = colors.mutedText,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                                )
                            }
                            itemsIndexed(rootFolders, key = { _, f -> f.path }, contentType = { _, _ -> "folder_row" }) { idx, folder ->
                                VideoFolderListRow(
                                    folder = folder,
                                    onClick = { openedFolderPath = folder.path },
                                    onOpenMenu = { contextFolder = folder },
                                    modifier = Modifier
                                        .yoruneEdgeFade(folder.path, rootFoldersListState)
                                        .yoruneItemEntrance(rootFoldersListEntrance, folder.path, idx)
                                )
                            }
                        }
                    }
                }

                activeCategory == VideoCategory.BOOKMARKS -> {
                    if (bookmarks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = if (isRootCollapsingView) rootTopContentPadding else 0.dp)
                        ) {
                            CreamInkEmptyState(
                                message = "No bookmarks yet",
                                actionLabel = "Browse Videos",
                                onAction = { activeCategoryName = VideoCategory.ALL.name }
                            )
                        }
                    } else {
                        val bookmarksEntrance = rememberYoruneItemEntranceState(
                            listKey = "video_bookmarks",
                            isScrolling = { bookmarksListState.isScrollInProgress }
                        )
                        BindNavBarToLazyList(state = bookmarksListState, navBarVisibility = navBarVisibility)
                        LazyColumn(
                            state = bookmarksListState,
                            contentPadding = PaddingValues(
                                top = if (isRootCollapsingView) rootTopContentPadding else 0.dp,
                                bottom = listBottomDp
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                        ) {
                            itemsIndexed(
                                items = bookmarks,
                                key = { _, bmItem -> bmItem.bookmark.id },
                                contentType = { _, _ -> "bookmark_row" }
                            ) { idx, bmItem ->
                                val bm = bmItem.bookmark
                                val video = bmItem.video
                                val bmRowInteraction = remember(bm.id) { MutableInteractionSource() }
                                val bmDelInteraction = remember(bm.id) { MutableInteractionSource() }
                                ListItem(
                                    headlineContent = { Text(bm.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text("${video?.title ?: "Video"} · ${bmItem.formattedTimestamp}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    leadingContent = {
                                        Icon(
                                            YoruneIcons.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingContent = {
                                        IconButton(
                                            onClick = { viewModel.deleteBookmark(bm.id) },
                                            interactionSource = bmDelInteraction,
                                            modifier = Modifier
                                                .yorunePressScale(bmDelInteraction, pressedScale = 0.92f)
                                                .size(48.dp)
                                        ) {
                                            Icon(
                                                YoruneIcons.Delete,
                                                contentDescription = "Delete bookmark",
                                                tint = colors.mutedText,
                                                modifier = Modifier.yoruneIconMotion(bmDelInteraction, YoruneIconMotion.WIGGLE)
                                            )
                                        }
                                    },
                                    colors = yoruneListItemColors(),
                                    modifier = Modifier
                                        .yoruneItemEntrance(bookmarksEntrance, bm.id, idx)
                                        .yorunePressScale(bmRowInteraction, pressedScale = 0.98f)
                                        .clickable(
                                            interactionSource = bmRowInteraction,
                                            indication = LocalIndication.current
                                        ) {
                                            if (video != null) onOpenVideo(video, bm.timestampMs)
                                        }
                                )
                            }
                        }
                    }
                }

                sortedCategoryVideos.isEmpty() -> {
                    val (emptyMsg, actionLabel, onAction) = when (activeCategory) {
                        VideoCategory.CONTINUE -> Triple(
                            "No paused videos yet",
                            "Browse Videos",
                            { activeCategoryName = VideoCategory.ALL.name }
                        )
                        VideoCategory.RECENT_WATCHED -> Triple(
                            "No recently watched videos yet",
                            "Browse Videos",
                            { activeCategoryName = VideoCategory.ALL.name }
                        )
                        VideoCategory.FAVORITES -> Triple(
                            "No favorite videos yet",
                            "Browse Videos",
                            { activeCategoryName = VideoCategory.ALL.name }
                        )
                        else -> Triple(
                            "No videos yet",
                            "Select Folder",
                            onPickSafFolder
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = if (isRootCollapsingView) rootTopContentPadding else 0.dp)
                    ) {
                        CreamInkEmptyState(
                            message = emptyMsg,
                            actionLabel = actionLabel,
                            onAction = onAction
                        )
                    }
                }

                isGrid -> {
                    val categoryGridEntrance = rememberYoruneItemEntranceState(
                        listKey = "video_${activeCategory.name}_grid",
                        isScrolling = { categoryGridState.isScrollInProgress }
                    )
                    BindNavBarToLazyGrid(state = categoryGridState, navBarVisibility = navBarVisibility)
                    LazyVerticalGrid(
                        state = categoryGridState,
                        columns = GridCells.Adaptive(164.dp),
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = if (isRootCollapsingView) rootTopContentPadding + 8.dp else 8.dp,
                            bottom = listBottomDp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(navBarVisibility.nestedScrollConnection)
                            .testTag("video_category_grid")
                    ) {
                        itemsIndexed(sortedCategoryVideos, key = { _, v -> v.uri }, contentType = { _, _ -> "video_grid_card" }) { idx, video ->
                            VideoGridCard(
                                video = video,
                                isSelected = video.uri in selectedUris,
                                onClick = { handleVideoClick(video) },
                                onLongClick = { handleVideoLongClick(video) },
                                onOpenMenu = { contextVideo = video },
                                modifier = Modifier
                                    .yoruneEdgeFade(video.uri, categoryGridState)
                                    .yoruneItemEntrance(categoryGridEntrance, video.uri, idx)
                            )
                        }
                    }
                }

                else -> {
                    val categoryListEntrance = rememberYoruneItemEntranceState(
                        listKey = "video_${activeCategory.name}_list",
                        isScrolling = { categoryListState.isScrollInProgress }
                    )
                    BindNavBarToLazyList(state = categoryListState, navBarVisibility = navBarVisibility)
                    LazyColumn(
                        state = categoryListState,
                        contentPadding = PaddingValues(
                            top = if (isRootCollapsingView) rootTopContentPadding else 0.dp,
                            bottom = listBottomDp
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(navBarVisibility.nestedScrollConnection)
                            .testTag("video_category_list")
                    ) {
                        itemsIndexed(sortedCategoryVideos, key = { _, v -> v.uri }, contentType = { _, _ -> "video_list_row" }) { idx, video ->
                            VideoListRow(
                                video = video,
                                isSelected = video.uri in selectedUris,
                                onClick = { handleVideoClick(video) },
                                onLongClick = { handleVideoLongClick(video) },
                                onOpenMenu = { contextVideo = video },
                                modifier = Modifier
                                    .yoruneEdgeFade(video.uri, categoryListState)
                                    .yoruneItemEntrance(categoryListEntrance, video.uri, idx)
                            )
                        }
                    }
                }
            }
        }

        // Large Headline Collapsing Top Bar + pinned category chips (zero layout passes per scroll frame)
        if (isRootCollapsingView) {
            CreamInkCollapsingTopBar(
                title = stringResource(id = R.string.nav_videos),
                collapseFraction = activeCollapseFraction,
                modifier = Modifier.align(Alignment.TopCenter),
                actions = {
                    val sortCd = stringResource(id = R.string.cd_sort_videos)
                    val settingsCd = stringResource(id = R.string.cd_settings)
                    val rootBarItems = buildList {
                        if (isSortableView) {
                            add(
                                CreamInkSegmentedIconItem(
                                    icon = YoruneIcons.Sort,
                                    contentDescription = sortCd,
                                    onClick = { showSortMenu = true },
                                    motion = YoruneIconMotion.BOUNCE,
                                    testTag = "video_sort_button",
                                    overlayContent = {
                                        VideoSortDropdownMenu(
                                            expanded = showSortMenu,
                                            selectedOption = sortOption,
                                            onSelect = { viewModel.setVideoSortOption(it) },
                                            onDismiss = { showSortMenu = false }
                                        )
                                    }
                                )
                            )
                        }
                        add(
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.Refresh,
                                contentDescription = "Rescan videos",
                                onClick = { viewModel.scanLibrary() },
                                motion = YoruneIconMotion.SPIN,
                                continuousSpin = scanStatus.isScanning,
                                testTag = "video_rescan_button"
                            )
                        )
                        add(
                            CreamInkSegmentedIconItem(
                                icon = if (isGrid) YoruneIcons.ViewList else YoruneIcons.GridView,
                                contentDescription = "Switch grid or list layout",
                                onClick = { viewModel.setVideoLibraryGridView(!isGrid) },
                                motion = YoruneIconMotion.FLIP,
                                testTag = "video_layout_toggle_button"
                            )
                        )
                        add(
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.Search,
                                contentDescription = "Search videos",
                                onClick = onOpenSearch,
                                motion = YoruneIconMotion.TILT,
                                testTag = "video_search_button"
                            )
                        )
                        add(
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.Settings,
                                contentDescription = settingsCd,
                                onClick = onOpenSettings,
                                motion = YoruneIconMotion.GEAR,
                                testTag = "video_settings_button"
                            )
                        )
                    }
                    CreamInkSegmentedIconBar(items = rootBarItems)
                },
                pinnedSubContent = {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("video_category_chips")
                    ) {
                        items(VideoCategory.entries, key = { it.name }, contentType = { "video_category_chip" }) { cat ->
                            val selected = activeCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = { activeCategoryName = cat.name },
                                label = { Text(cat.label, maxLines = 1, softWrap = false) },
                                shape = RoundedCornerShape(999.dp),
                                colors = yoruneFilterChipColors(),
                                border = yoruneFilterChipBorder(selected = selected),
                                modifier = Modifier
                                    .heightIn(min = CreamInkChipMinHeight)
                                    .testTag("video_chip_${cat.name.lowercase()}")
                            )
                        }
                    }
                }
            )
        }

        // Floating Continue Playing button (bottom-right, moves down with the mini-player/bar space)
        ContinueVideoFab(
            visible = showContinueFab,
            onClick = {
                viewModel.resolveContinueLastVideo { video, startPositionMs ->
                    onOpenVideo(video, startPositionMs)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = fabBottomInset)
                .offset {
                    IntOffset(
                        0,
                        (navBarVisibility.hiddenFraction * navBarVisibility.floatingShiftPx).roundToInt()
                    )
                }
        )
    }

    contextFolder?.let { folder ->
        FolderActionBottomSheet(
            folder = folder,
            onDismiss = { contextFolder = null },
            onPlayAll = {
                val allInFolder = folder.allVideosRecursive()
                if (allInFolder.isNotEmpty()) {
                    onPlayVideoList(allInFolder)
                } else {
                    viewModel.showToast("No playable videos in ${folder.name}")
                }
            },
            onRescanFolder = { viewModel.rescanVideoFolder(folder.path) },
            onExcludeFolder = {
                val currentPath = openedFolderPath
                if (currentPath != null &&
                    (currentPath.equals(folder.path, ignoreCase = true) ||
                        currentPath.startsWith("${folder.path}/", ignoreCase = true))
                ) {
                    openedFolderPath = folder.parentPath
                }
                viewModel.toggleFolderExclusion(folder.path, exclude = true)
            },
            onShowProperties = { propertiesFolder = folder }
        )
    }

    propertiesFolder?.let { folder ->
        FolderPropertiesDialog(
            folder = folder,
            onDismiss = { propertiesFolder = null }
        )
    }

    contextVideo?.let { v ->
        val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { contextVideo = null },
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            shape = sheetShape,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = v.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ListItem(
                    headlineContent = { Text(if (v.isFavorite) "Remove from Favorites" else "Add to Favorites", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = {
                        Icon(
                            if (v.isFavorite) YoruneIcons.FavoriteFilled else YoruneIcons.FavoriteBorder,
                            contentDescription = null,
                            tint = if (v.isFavorite) colors.redSpark else colors.onSurface
                        )
                    },
                    colors = yoruneListItemColors(containerColor = colors.cardSurface),
                    modifier = Modifier.clickable {
                        triggerHaptic()
                        viewModel.toggleVideoFavorite(v)
                        contextVideo = null
                    }
                )
                ListItem(
                    headlineContent = { Text("Rename Display Title", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(YoruneIcons.Edit, contentDescription = null) },
                    colors = yoruneListItemColors(containerColor = colors.cardSurface),
                    modifier = Modifier.clickable { renameVideo = v; contextVideo = null }
                )
                ListItem(
                    headlineContent = { Text("Share Video", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(YoruneIcons.Share, contentDescription = null) },
                    colors = yoruneListItemColors(containerColor = colors.cardSurface),
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    viewModel.fileManager.buildShareIntent(Uri.parse(v.uri), v.mimeType),
                                    "Share Video"
                                )
                            )
                        }
                        contextVideo = null
                    }
                )
                ListItem(
                    headlineContent = { Text("File Information", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(YoruneIcons.Info, contentDescription = null) },
                    colors = yoruneListItemColors(containerColor = colors.cardSurface),
                    modifier = Modifier.clickable { infoVideo = v; contextVideo = null }
                )
                ListItem(
                    headlineContent = { Text("Remove from Library", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(YoruneIcons.Delete, contentDescription = null) },
                    colors = yoruneListItemColors(containerColor = colors.cardSurface),
                    modifier = Modifier.clickable { deleteVideo = v; contextVideo = null }
                )
            }
        }
    }

    renameVideo?.let { v ->
        var text by remember(v) { mutableStateOf(v.title) }
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { renameVideo = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Rename Video", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                CreamInkTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { viewModel.renameVideoLocally(v.uri, text); renameVideo = null }
                ) { CreamInkButtonLabel("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameVideo = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    infoVideo?.let { v ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { infoVideo = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Video Information", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("File: ${v.displayName}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                    Text(
                        "Folder: ${VideoFolderTree.formatDisplayPath(v.folderPath)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText
                    )
                    Text(
                        "Resolution: ${if (v.width > 0) "${v.width} × ${v.height}" else "Unknown"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText
                    )
                    Text("Duration: ${formatDuration(v.durationMs)}", style = MaterialTheme.typography.bodySmall, color = colors.mutedText)
                    Text("Format: ${v.mimeType}", style = MaterialTheme.typography.bodySmall, color = colors.mutedText)
                    Text("Size: ${formatFileSize(v.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = colors.mutedText)
                }
            },
            confirmButton = {
                TextButton(onClick = { infoVideo = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Close") }
            }
        )
    }

    deleteVideo?.let { v ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { deleteVideo = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Remove Video?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("Remove \"${v.title}\" from Yorune's video library?", color = colors.mutedText) },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneErrorButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { viewModel.deleteVideoFromLibrary(v.uri); deleteVideo = null }
                ) { CreamInkButtonLabel("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteVideo = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") }
            }
        )
    }
}
