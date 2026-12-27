package com.zykrave.yorune.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.domain.SearchScope
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkBaselineActionRow
import com.zykrave.yorune.ui.theme.CreamInkChipMinHeight
import com.zykrave.yorune.ui.theme.CreamInkScrollDivider
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneFilterChipBorder
import com.zykrave.yorune.ui.theme.yoruneFilterChipColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.yoruneListItemColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.viewmodel.YoruneViewModel

@Composable
fun SearchScreen(
    viewModel: YoruneViewModel,
    initialScope: SearchScope = SearchScope.UNIFIED,
    onOpenVideo: (VideoItemEntity) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val scope by viewModel.searchScope.collectAsStateWithLifecycle()
    val formatFilter by viewModel.searchFormatFilter.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()

    LaunchedEffect(initialScope) {
        viewModel.updateSearchScope(initialScope)
    }

    val formats = remember { listOf("All", "mp3", "flac", "opus", "wav", "m4a", "mp4", "mkv", "webm") }

    val extras = LocalYoruneExtras.current
    val resultsListState = rememberLazyListState()
    val showTopDivider by remember(resultsListState) {
        derivedStateOf { resultsListState.canScrollBackward }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("search_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CreamInkBackIconPlate(
                onClick = onBack,
                modifier = Modifier.testTag("search_back_button")
            )
            CreamInkTextField(
                value = query,
                onValueChange = { viewModel.updateSearchQuery(it) },
                placeholder = { Text("Search songs, videos, folders", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                leadingIcon = { Icon(YoruneIcons.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        val clearInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = { viewModel.updateSearchQuery("") },
                            interactionSource = clearInteraction,
                            modifier = Modifier
                                .yorunePressScale(clearInteraction, pressedScale = 0.92f)
                                .size(48.dp)
                        ) {
                            Icon(
                                YoruneIcons.Close,
                                contentDescription = "Clear",
                                modifier = Modifier.yoruneIconMotion(clearInteraction, YoruneIconMotion.BOUNCE)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_input")
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SearchScope.entries, key = { it.name }, contentType = { "scope_chip" }) { s ->
                val isSelected = scope == s
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.updateSearchScope(s) },
                    label = { Text(s.label, maxLines = 1, softWrap = false) },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneFilterChipColors(),
                    border = yoruneFilterChipBorder(selected = isSelected),
                    modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(formats, key = { it }, contentType = { "format_chip" }) { fmt ->
                val isSelected = formatFilter == fmt
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.updateSearchFormatFilter(fmt) },
                    label = { Text(fmt.uppercase(), maxLines = 1, softWrap = false) },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneFilterChipColors(),
                    border = yoruneFilterChipBorder(selected = isSelected),
                    modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                )
            }
        }

        CreamInkScrollDivider(visible = showTopDivider)

        val searchEntranceState = rememberYoruneItemEntranceState(
            listKey = "search_${scope.name}_${if (query.isBlank()) "history" else "results"}",
            isScrolling = { resultsListState.isScrollInProgress }
        )
        val visibleAudio = remember(results) {
            if (results.audioTracks.isNotEmpty()) results.audioTracks.take(40) else emptyList()
        }
        val visibleVideos = remember(results) {
            if (results.videos.isNotEmpty()) results.videos.take(30) else emptyList()
        }

        LazyColumn(
            state = resultsListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            if (query.isBlank() && history.isNotEmpty()) {
                item(key = "history_header", contentType = "section_header") {
                    CreamInkBaselineActionRow(
                        title = "Recent Searches",
                        actionLabel = "Clear History",
                        onActionClick = { viewModel.clearSearchHistory() },
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
                itemsIndexed(history, key = { _, it -> it.query }, contentType = { _, _ -> "history_row" }) { idx, item ->
                    val historyInteraction = remember(item.query) { MutableInteractionSource() }
                    ListItem(
                        headlineContent = { Text(item.query, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Icon(YoruneIcons.History, contentDescription = null) },
                        colors = yoruneListItemColors(),
                        modifier = Modifier
                            .yoruneEdgeFade(item.query, resultsListState)
                            .yoruneItemEntrance(searchEntranceState, "hist_${item.query}", idx)
                            .yorunePressScale(historyInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = historyInteraction,
                                indication = LocalIndication.current,
                                onClick = { viewModel.updateSearchQuery(item.query) }
                            )
                    )
                }
            }

            if (query.isNotBlank() && results.audioTracks.isEmpty() && results.videos.isEmpty() && results.folders.isEmpty()) {
                item(key = "search_empty", contentType = "empty_state") {
                    CreamInkEmptyState(
                        message = "No matching media found",
                        actionLabel = "Clear Search",
                        onAction = { viewModel.updateSearchQuery("") }
                    )
                }
            }

            if (visibleAudio.isNotEmpty()) {
                item(key = "music_results_header", contentType = "section_header") {
                    Text(
                        "Music (${results.audioTracks.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                itemsIndexed(visibleAudio, key = { _, t -> t.uri }, contentType = { _, _ -> "audio_result" }) { idx, track ->
                    val trackInteraction = remember(track.uri) { MutableInteractionSource() }
                    ListItem(
                        headlineContent = { Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${track.artist} · ${formatDuration(track.durationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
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
                        },
                        colors = yoruneListItemColors(),
                        modifier = Modifier
                            .yoruneEdgeFade(track.uri, resultsListState)
                            .yoruneItemEntrance(searchEntranceState, "audio_${track.uri}", idx)
                            .yorunePressScale(trackInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = trackInteraction,
                                indication = LocalIndication.current
                            ) {
                                viewModel.recordSearchQuery(query, scope.name)
                                viewModel.playback.playTrackList(results.audioTracks, idx)
                            }
                    )
                }
            }

            if (visibleVideos.isNotEmpty()) {
                item(key = "video_results_header", contentType = "section_header") {
                    Text(
                        "Videos (${results.videos.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                itemsIndexed(visibleVideos, key = { _, it -> it.uri }, contentType = { _, _ -> "video_result" }) { idx, video ->
                    val videoInteraction = remember(video.uri) { MutableInteractionSource() }
                    ListItem(
                        headlineContent = { Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${video.displayName} · ${formatDuration(video.durationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
                            MediaArtworkBox(
                                artworkUri = video.uri,
                                contentDescription = video.title,
                                isVideo = true,
                                videoId = video.mediaStoreId,
                                videoDateModifiedSec = video.dateModifiedSec,
                                videoDurationMs = video.durationMs,
                                decodeWidthPx = 200,
                                decodeHeightPx = 124,
                                cornerRadius = extras.smallRadius,
                                placeholderIconSize = 18.dp,
                                modifier = Modifier.width(68.dp).height(42.dp)
                            )
                        },
                        colors = yoruneListItemColors(),
                        modifier = Modifier
                            .yoruneEdgeFade(video.uri, resultsListState)
                            .yoruneItemEntrance(searchEntranceState, "video_${video.uri}", visibleAudio.size + idx)
                            .yorunePressScale(videoInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = videoInteraction,
                                indication = LocalIndication.current
                            ) {
                                viewModel.recordSearchQuery(query, scope.name)
                                onOpenVideo(video)
                            }
                    )
                }
            }

            if (results.folders.isNotEmpty() && query.isNotBlank()) {
                item(key = "folder_results_header", contentType = "section_header") {
                    Text(
                        "Folders (${results.folders.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                itemsIndexed(results.folders.take(15), key = { _, it -> it }, contentType = { _, _ -> "folder_result" }) { idx, folder ->
                    val folderInteraction = remember(folder) { MutableInteractionSource() }
                    ListItem(
                        headlineContent = { Text(folder.substringAfterLast('/').ifBlank { folder }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(folder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Icon(YoruneIcons.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        colors = yoruneListItemColors(),
                        modifier = Modifier
                            .yoruneEdgeFade(folder, resultsListState)
                            .yoruneItemEntrance(searchEntranceState, "folder_$folder", visibleAudio.size + visibleVideos.size + idx)
                            .yorunePressScale(folderInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = folderInteraction,
                                indication = LocalIndication.current
                            ) {
                                val folderTracks = viewModel.allTracks.value.filter { it.folderPath == folder }
                                if (folderTracks.isNotEmpty()) viewModel.playback.playTrackList(folderTracks, 0)
                            }
                    )
                }
            }
        }
    }
}
