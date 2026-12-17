package com.zykrave.yorune.ui.playlists

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.PlaylistEntity
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.navigation.ShowNavBarWhenModalCloses
import androidx.compose.ui.graphics.Color
import com.zykrave.yorune.ui.theme.CreamInkAdaptiveButtonRow
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBar
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBarDefaults
import com.zykrave.yorune.ui.theme.CreamInkHeroOverlayIconButton
import com.zykrave.yorune.ui.theme.CreamInkImmersiveHeroArtwork
import com.zykrave.yorune.ui.theme.CreamInkLargeNumeral
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.CreamInkSectionHeader
import com.zykrave.yorune.ui.theme.CreamInkSparkleMark
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.CreamInkTopBarSearchAndSettingsActions
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.collapsingTopBarFraction
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneCheckboxColors
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.ui.music.YoruneLocatePlayingButton
import com.zykrave.yorune.ui.music.rememberFollowScrollAdapter
import com.zykrave.yorune.ui.music.rememberYoruneFollowPlayingSong
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlaylistsScreen(
    viewModel: YoruneViewModel,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(bottom = 128.dp)
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playlistItems by viewModel.playlistListItems.collectAsStateWithLifecycle()
    val playlistTracksMap by viewModel.playlistTracksMap.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val recentAdded by viewModel.recentAddedTracks.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val triggerHaptic = rememberCreamInkHaptic()
    val rootExtras = LocalYoruneExtras.current

    var activePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var pendingCoverPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

    // Zero-permission Android Photo Picker for custom playlist artwork
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val pl = pendingCoverPlaylist
        if (uri != null && pl != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.updatePlaylist(pl.copy(coverUri = uri.toString()))
            activePlaylist = pl.copy(coverUri = uri.toString())
        }
        pendingCoverPlaylist = null
    }

    // M3U Import launcher via SAF
    val importM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported Playlist"
                viewModel.importM3uPlaylist(name, text)
            }
        }
    }

    BackHandler(enabled = activePlaylist != null) { activePlaylist = null }

    val opened = activePlaylist?.let { cur -> playlistItems.find { it.playlist.id == cur.id }?.playlist ?: cur }
    val navBarVisibility = LocalNavBarVisibility.current
    LaunchedEffect(opened?.id, navBarVisibility) {
        navBarVisibility.show()
    }
    ShowNavBarWhenModalCloses(
        isModalOpen = showCreateDialog || editingPlaylist != null,
        navBarVisibility = navBarVisibility
    )

    val enhancedTransitions = rootExtras.motionScreenTransitionsOn
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = opened,
            contentKey = { it?.id ?: -1L },
            transitionSpec = {
                val isForward = targetState != null
                if (enhancedTransitions) {
                    CreamInkMotion.drillInTransformSoft(rootExtras.animationSpeed)
                } else {
                    CreamInkMotion.drillInTransform(
                        isForward = isForward,
                        animationSpeed = rootExtras.animationSpeed,
                        reducedMotion = rootExtras.reducedMotion
                    )
                }
            },
            label = "playlists_detail_transition",
            modifier = Modifier.fillMaxSize()
        ) { targetOpened ->
            if (targetOpened != null) {
                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                val resolvedTracks = playlistTracksMap[targetOpened.id].orEmpty()
                PlaylistDetailView(
                    playlist = targetOpened,
                    tracks = resolvedTracks,
                    allLibraryTracks = allTracks,
                    playingUri = playbackState.currentTrack?.uri,
                    parallaxEnabled = settings.artworkParallax,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@AnimatedContent,
                    onBack = { activePlaylist = null },
                    onPlayAll = {
                        if (resolvedTracks.isNotEmpty()) {
                            triggerHaptic()
                            viewModel.playback.playTrackList(resolvedTracks, 0)
                        }
                    },
                    onShuffle = {
                        if (resolvedTracks.isNotEmpty()) {
                            triggerHaptic()
                            viewModel.playback.playTrackList(resolvedTracks.shuffled(), 0)
                        }
                    },
                    onTrackClick = { idx ->
                        triggerHaptic()
                        viewModel.playback.playTrackList(resolvedTracks, idx)
                    },
                    onMoveTrack = { from, to ->
                        if (from in resolvedTracks.indices && to in resolvedTracks.indices) {
                            val mutable = resolvedTracks.map { it.uri }.toMutableList()
                            val moved = mutable.removeAt(from)
                            mutable.add(to, moved)
                            viewModel.replacePlaylistTrackOrder(targetOpened.id, mutable)
                        }
                    },
                    onRemoveTrack = { idx ->
                        val mutable = resolvedTracks.map { it.uri }.toMutableList()
                        if (idx in mutable.indices) {
                            mutable.removeAt(idx)
                            viewModel.replacePlaylistTrackOrder(targetOpened.id, mutable)
                        }
                    },
                    onAddTracks = { uris -> viewModel.addTracksToPlaylist(targetOpened.id, uris, skipDuplicates = true) },
                    onSortByTitle = {
                        viewModel.replacePlaylistTrackOrder(targetOpened.id, resolvedTracks.sortedBy { it.title.lowercase() }.map { it.uri })
                        viewModel.showToast("Sorted by title")
                    },
                    onEditInfo = { editingPlaylist = targetOpened },
                    onPickCover = {
                        pendingCoverPlaylist = targetOpened
                        coverPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onExportM3u = {
                        val m3u = viewModel.exportPlaylistAsM3u(targetOpened)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${targetOpened.name}.m3u")
                            putExtra(Intent.EXTRA_TEXT, m3u)
                        }
                        context.startActivity(Intent.createChooser(share, "Export M3U Playlist"))
                    },
                    onDeletePlaylist = {
                        viewModel.deletePlaylist(targetOpened.id)
                        activePlaylist = null
                    },
                    bottomPadding = bottomPadding,
                    followPlayingSong = settings.followPlayingSong
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag("playlists_screen")
                ) {
                    val baseBottomClearance = bottomPadding.calculateBottomPadding()
                    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    val playlistsListState = rememberLazyListState()
                    val screenColors = LocalYoruneColors.current
                    val screenExtras = LocalYoruneExtras.current
                    val density = LocalDensity.current
                    val collapseRangePx = with(density) { CreamInkCollapsingTopBarDefaults.CollapseRange.toPx() }
                    val playlistsEntranceState = rememberYoruneItemEntranceState(
                        listKey = "playlists_hub",
                        isScrolling = { playlistsListState.isScrollInProgress }
                    )
                    BindNavBarToLazyList(state = playlistsListState, navBarVisibility = navBarVisibility)
                    LazyColumn(
                        state = playlistsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(navBarVisibility.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            top = statusBarTop + CreamInkCollapsingTopBarDefaults.ExpandedTotalHeight + 8.dp,
                            bottom = baseBottomClearance + 76.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Smart Playlists Section (with single Cream Ink brush stroke under section header)
                        item(key = "smart_playlists", contentType = "smart_playlists") {
                            CreamInkSectionHeader(title = "Smart Playlists")
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SmartPlaylistRow("Favorites", "${favorites.size} tracks") {
                                    if (favorites.isNotEmpty()) {
                                        triggerHaptic()
                                        viewModel.playback.playTrackList(favorites, 0)
                                    } else {
                                        viewModel.showToast("No favorite songs yet")
                                    }
                                }
                                SmartPlaylistRow("Most Played", "${mostPlayed.size} tracks") {
                                    if (mostPlayed.isNotEmpty()) {
                                        triggerHaptic()
                                        viewModel.playback.playTrackList(mostPlayed, 0)
                                    } else {
                                        viewModel.showToast("Play tracks to build Most Played")
                                    }
                                }
                                SmartPlaylistRow("Recently Added", "${recentAdded.size} tracks") {
                                    if (recentAdded.isNotEmpty()) {
                                        triggerHaptic()
                                        viewModel.playback.playTrackList(recentAdded, 0)
                                    } else {
                                        viewModel.showToast("Scan music to populate Recently Added")
                                    }
                                }
                            }
                        }

                        // Your Playlists Section Header (single brush stroke + Import M3U text action)
                        item(key = "your_playlists_header", contentType = "section_header") {
                            CreamInkSectionHeader(
                                title = "Your Playlists (${playlistItems.size})",
                                actionLabel = "Import M3U",
                                onActionClick = { importM3uLauncher.launch(arrayOf("audio/x-mpegurl", "text/*", "*/*")) }
                            )
                        }

                        if (playlistItems.isEmpty()) {
                            item(key = "playlists_empty", contentType = "empty_state") {
                                CreamInkEmptyState(
                                    message = "No playlists yet",
                                    actionLabel = "New Playlist",
                                    onAction = { showCreateDialog = true }
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = playlistItems,
                                key = { _, plItem -> plItem.playlist.id },
                                contentType = { _, _ -> "playlist_row" }
                            ) { idx, plItem ->
                                val pl = plItem.playlist
                                val count = plItem.trackCount
                                val resolvedCover = plItem.coverUri
                                val sharedArtModifier = if (!screenExtras.reducedMotion && screenExtras.enableComplexAnimations) {
                                    with(this@SharedTransitionLayout) {
                                        Modifier.sharedElement(
                                            state = rememberSharedContentState(key = "playlist_art_${pl.id}"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                            boundsTransform = CreamInkMotion.boundsTransform(
                                                screenExtras.animationSpeed,
                                                screenExtras.reducedMotion
                                            )
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                                val plInteraction = remember(pl.id) { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .yoruneItemEntrance(playlistsEntranceState, pl.id, idx)
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp)
                                        .yorunePressScale(plInteraction, pressedScale = 0.96f)
                                        .creamInkCard(RoundedCornerShape(screenExtras.cardRadius))
                                        .clickable(
                                            interactionSource = plInteraction,
                                            indication = LocalIndication.current,
                                            onClick = { activePlaylist = pl }
                                        )
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MediaArtworkBox(
                                        artworkUri = resolvedCover,
                                        contentDescription = pl.name,
                                        decodeSizePx = 128,
                                        cornerRadius = screenExtras.smallRadius,
                                        modifier = sharedArtModifier.size(56.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.name, style = MaterialTheme.typography.titleMedium, color = screenColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            pl.description.ifBlank { "$count track(s)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = screenColors.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text("$count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    CreamInkCollapsingTopBar(
                        title = "Playlists",
                        collapseFraction = { playlistsListState.collapsingTopBarFraction(collapseRangePx) },
                        actions = {
                            CreamInkTopBarSearchAndSettingsActions(
                                onOpenSearch = onOpenSearch,
                                onOpenSettings = onOpenSettings,
                                searchContentDescription = "Search playlists",
                                searchTestTag = "playlists_search_button",
                                settingsTestTag = "playlists_settings_button"
                            )
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )

                    val fabShape = RoundedCornerShape(screenExtras.cardRadius)
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        shape = fabShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp,
                            focusedElevation = 0.dp,
                            hoveredElevation = 0.dp
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 24.dp, bottom = baseBottomClearance)
                            .offset {
                                IntOffset(
                                    0,
                                    (navBarVisibility.hiddenFraction * navBarVisibility.floatingShiftPx).roundToInt()
                                )
                            }
                            .then(
                                if (screenExtras.enableShadows) {
                                    Modifier.shadow(
                                        elevation = 8.dp,
                                        shape = fabShape,
                                        ambientColor = screenColors.shadowTint,
                                        spotColor = screenColors.shadowTint
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("create_playlist_fab")
                    ) {
                        Icon(YoruneIcons.Add, contentDescription = "Create playlist", modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }

    val dialogColors = LocalYoruneColors.current
    val dialogExtras = LocalYoruneExtras.current

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        val dialogShape = RoundedCornerShape(dialogExtras.modalRadius)
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = dialogColors.cardSurface,
            titleContentColor = dialogColors.onSurface,
            textContentColor = dialogColors.onSurface,
            title = { Text("New Playlist", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CreamInkTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CreamInkTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        viewModel.createPlaylist(name, desc)
                        showCreateDialog = false
                    }
                ) { CreamInkButtonLabel("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") } }
        )
    }

    editingPlaylist?.let { pl ->
        var name by remember(pl) { mutableStateOf(pl.name) }
        var desc by remember(pl) { mutableStateOf(pl.description) }
        val dialogShape = RoundedCornerShape(dialogExtras.modalRadius)
        AlertDialog(
            onDismissRequest = { editingPlaylist = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = dialogColors.cardSurface,
            titleContentColor = dialogColors.onSurface,
            textContentColor = dialogColors.onSurface,
            title = { Text("Edit Playlist", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CreamInkTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CreamInkTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        val updated = pl.copy(name = name.trim(), description = desc.trim())
                        viewModel.updatePlaylist(updated)
                        activePlaylist = updated
                        editingPlaylist = null
                    }
                ) { CreamInkButtonLabel("Save") }
            },
            dismissButton = { TextButton(onClick = { editingPlaylist = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") } }
        )
    }
}

@Composable
private fun SmartPlaylistRow(title: String, subtitle: String, onClick: () -> Unit) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .yorunePressScale(rowInteraction, pressedScale = 0.98f)
            .creamInkCard(RoundedCornerShape(extras.cardRadius))
            .clickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(YoruneIcons.PlayArrow, contentDescription = "Play", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PlaylistDetailView(
    playlist: PlaylistEntity,
    tracks: List<AudioTrackEntity>,
    allLibraryTracks: List<AudioTrackEntity>,
    playingUri: String?,
    parallaxEnabled: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onAddTracks: (List<String>) -> Unit,
    onSortByTitle: () -> Unit,
    onEditInfo: () -> Unit,
    onPickCover: () -> Unit,
    onExportM3u: () -> Unit,
    onDeletePlaylist: () -> Unit,
    bottomPadding: PaddingValues,
    followPlayingSong: Boolean = false
) {
    var showAddTracksDialog by remember { mutableStateOf(false) }
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val detailListState = rememberLazyListState()
    val heroArtworkUri = remember(playlist.coverUri, tracks) {
        playlist.coverUri ?: tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    }
    val sharedArtModifier = if (!extras.reducedMotion) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                state = rememberSharedContentState(key = "playlist_art_${playlist.id}"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = CreamInkMotion.boundsTransform(extras.animationSpeed, extras.reducedMotion)
            )
        }
    } else {
        Modifier
    }

    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 }?.plus(2) }
    }
    val followAdapter = rememberFollowScrollAdapter(detailListState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingTargetIndex,
        listKey = "follow_playlist_${playlist.id}",
        enabled = followPlayingSong,
        userBusyPaused = showAddTracksDialog
    )
    val detailEntranceState = rememberYoruneItemEntranceState(
        listKey = "playlist_detail_${playlist.id}",
        isScrolling = { detailListState.isScrollInProgress }
    )
    BindNavBarToLazyList(state = detailListState, navBarVisibility = navBarVisibility)
    ShowNavBarWhenModalCloses(
        isModalOpen = showAddTracksDialog,
        navBarVisibility = navBarVisibility
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
        state = detailListState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .nestedScroll(navBarVisibility.nestedScrollConnection)
            .testTag("playlist_detail_screen"),
        contentPadding = bottomPadding
    ) {
        item(key = "playlist_hero", contentType = "playlist_hero") {
            CreamInkImmersiveHeroArtwork(
                artworkUri = heroArtworkUri,
                contentDescription = playlist.name,
                heroHeight = 292.dp,
                artworkModifier = sharedArtModifier,
                scrollOffsetPx = {
                    if (detailListState.firstVisibleItemIndex == 0) {
                        detailListState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        600f
                    }
                },
                parallaxEnabled = parallaxEnabled,
                showScreentone = false
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CreamInkHeroOverlayIconButton(
                        icon = YoruneIcons.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        motion = YoruneIconMotion.NUDGE_LEFT,
                        modifier = Modifier.testTag("playlist_detail_back")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CreamInkHeroOverlayIconButton(icon = YoruneIcons.Image, contentDescription = "Set cover", onClick = onPickCover, motion = YoruneIconMotion.BOUNCE)
                        CreamInkHeroOverlayIconButton(icon = YoruneIcons.Edit, contentDescription = "Edit playlist", onClick = onEditInfo, motion = YoruneIconMotion.TILT)
                        CreamInkHeroOverlayIconButton(icon = YoruneIcons.Sort, contentDescription = "Sort tracks", onClick = onSortByTitle, motion = YoruneIconMotion.BOUNCE)
                        CreamInkHeroOverlayIconButton(icon = YoruneIcons.FileDownload, contentDescription = "Export M3U", onClick = onExportM3u, motion = YoruneIconMotion.TILT)
                        CreamInkHeroOverlayIconButton(icon = YoruneIcons.Delete, contentDescription = "Delete playlist", onClick = onDeletePlaylist, tint = Color(0xFFFFB4AB), motion = YoruneIconMotion.WIGGLE)
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        CreamInkSparkleMark(size = 12.dp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    CreamInkBrushStroke(width = 40.dp, height = 4.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (playlist.description.isNotBlank()) {
                        Text(
                            text = playlist.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${tracks.size} tracks",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        item(key = "playlist_actions", contentType = "playlist_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CreamInkAdaptiveButtonRow(
                    primaryButton = {
                        Button(
                            onClick = onPlayAll,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneButtonColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(YoruneIcons.PlaySolid, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel("Play")
                        }
                    },
                    secondaryButton = {
                        OutlinedButton(
                            onClick = onShuffle,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneOutlinedButtonColors(),
                            border = yoruneOutlinedButtonBorder(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(YoruneIcons.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel("Shuffle")
                        }
                    }
                )
                OutlinedButton(
                    onClick = { showAddTracksDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(YoruneIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    CreamInkButtonLabel("Add Songs")
                }
            }
        }

        itemsIndexed(
            items = tracks,
            key = { idx, t -> "${t.uri}_$idx" },
            contentType = { _, _ -> "playlist_track" }
        ) { idx, track ->
            val isPlaying = track.uri == playingUri
            val trackNumber = if (idx + 1 < 10) "0${idx + 1}" else "${idx + 1}"
            val trackInteraction = remember(idx, track.uri) { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .yoruneEdgeFade("${track.uri}_$idx", detailListState)
                    .yoruneItemEntrance(detailEntranceState, "${track.uri}_$idx", idx)
                    .fillMaxWidth()
                    .yorunePressScale(trackInteraction, pressedScale = 0.98f)
                    .clickable(
                        interactionSource = trackInteraction,
                        indication = LocalIndication.current,
                        onClick = { onTrackClick(idx) }
                    )
                    .padding(start = 24.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CreamInkLargeNumeral(
                    text = trackNumber,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else colors.mutedText.copy(alpha = 0.52f),
                    modifier = Modifier.width(56.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} · ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(enabled = idx > 0, onClick = { onMoveTrack(idx, idx - 1) }) {
                    Icon(YoruneIcons.ArrowUpward, contentDescription = "Move up", tint = if (idx > 0) colors.onBackground else colors.mutedText.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
                }
                IconButton(enabled = idx < tracks.lastIndex, onClick = { onMoveTrack(idx, idx + 1) }) {
                    Icon(YoruneIcons.ArrowDownward, contentDescription = "Move down", tint = if (idx < tracks.lastIndex) colors.onBackground else colors.mutedText.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
                }
                val removeInteraction = remember(idx, track.uri) { MutableInteractionSource() }
                IconButton(
                    onClick = { onRemoveTrack(idx) },
                    interactionSource = removeInteraction,
                    modifier = Modifier.yorunePressScale(removeInteraction, pressedScale = 0.92f)
                ) {
                    Icon(
                        YoruneIcons.Close,
                        contentDescription = "Remove",
                        tint = colors.mutedText,
                        modifier = Modifier
                            .size(20.dp)
                            .yoruneIconMotion(removeInteraction, YoruneIconMotion.WIGGLE)
                    )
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

    if (showAddTracksDialog) {
        val chosen = remember { mutableStateOf(setOf<String>()) }
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { showAddTracksDialog = false },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Add Songs to ${playlist.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(allLibraryTracks, key = { it.uri }, contentType = { "add_track_row" }) { t ->
                        val isPicked = t.uri in chosen.value
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosen.value = if (isPicked) chosen.value - t.uri else chosen.value + t.uri
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isPicked,
                                onCheckedChange = { checked ->
                                    chosen.value = if (checked) chosen.value + t.uri else chosen.value - t.uri
                                },
                                colors = yoruneCheckboxColors()
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = t.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isPicked) MaterialTheme.colorScheme.primary else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = chosen.value.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        onAddTracks(chosen.value.toList())
                        showAddTracksDialog = false
                    }
                ) { CreamInkButtonLabel("Add (${chosen.value.size})") }
            },
            dismissButton = { TextButton(onClick = { showAddTracksDialog = false }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") } }
        )
    }
}
