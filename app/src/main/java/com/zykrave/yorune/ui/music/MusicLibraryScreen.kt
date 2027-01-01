package com.zykrave.yorune.ui.music

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.data.local.AlbumSummary
import com.zykrave.yorune.data.local.ArtistSummary
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.SongViewStyle
import com.zykrave.yorune.ui.common.CreamInkAudioQualityBadge
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatAudioSpecsLabel
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.common.isHdAudioTrack
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyGrid
import com.zykrave.yorune.ui.navigation.BindNavBarToLazyList
import com.zykrave.yorune.ui.navigation.LocalNavBarVisibility
import com.zykrave.yorune.ui.navigation.ShowNavBarWhenModalCloses
import com.zykrave.yorune.ui.theme.CreamInkAccentDot
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkBaselineActionRow
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkChipMinHeight
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBar
import com.zykrave.yorune.ui.theme.CreamInkCollapsingTopBarDefaults
import com.zykrave.yorune.ui.theme.CreamInkHeroOverlayIconButton
import com.zykrave.yorune.ui.theme.CreamInkImmersiveHeroArtwork
import com.zykrave.yorune.ui.theme.CreamInkLargeNumeral
import com.zykrave.yorune.ui.theme.CreamInkMediaListSkeleton
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.CreamInkPlayIconPlate
import com.zykrave.yorune.ui.theme.CreamInkScrollDivider
import com.zykrave.yorune.ui.theme.CreamInkSegmentedButtonBar
import com.zykrave.yorune.ui.theme.CreamInkSegmentedButtonItem
import com.zykrave.yorune.ui.theme.CreamInkSegmentedIconBar
import com.zykrave.yorune.ui.theme.CreamInkSegmentedIconItem
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.CreamInkVerticalEdgeLabel
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.collapsingTopBarFraction
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.YoruneFavoriteIcon
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneErrorButtonColors
import com.zykrave.yorune.ui.theme.yoruneFilterChipBorder
import com.zykrave.yorune.ui.theme.yoruneFilterChipColors
import com.zykrave.yorune.ui.theme.yoruneListItemColors
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface MusicDrillDestination {
    data object Library : MusicDrillDestination
    data class Album(val album: AlbumSummary) : MusicDrillDestination
    data class Artist(val artist: ArtistSummary) : MusicDrillDestination
    data class Genre(val genre: String) : MusicDrillDestination
    data class Folder(val folder: String) : MusicDrillDestination
}

enum class MusicCategory(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders"),
    RECENTLY_ADDED("Recently Added"),
    RECENTLY_PLAYED("Recently Played"),
    FAVORITES("Favorites"),
    MOST_PLAYED("Most Played"),
    PLAYLISTS("Playlists")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun MusicLibraryScreen(
    viewModel: YoruneViewModel,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylistsTab: () -> Unit,
    onPickSafFolder: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(bottom = 128.dp)
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val recentAdded by viewModel.recentAddedTracks.collectAsStateWithLifecycle()
    val recentPlayed by viewModel.recentPlayedTracks.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val folders by viewModel.audioFolders.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val scanStatus by viewModel.scanStatus.collectAsStateWithLifecycle()
    val triggerHaptic = rememberCreamInkHaptic()
    val rootExtras = LocalYoruneExtras.current

    var activeCategory by remember { mutableStateOf(MusicCategory.SONGS) }
    val songViewStyle = if (settings.songViewStyle.isAvailable) settings.songViewStyle else SongViewStyle.LIST
    var showViewStyleSheet by remember { mutableStateOf(false) }
    val selectedUris = remember { mutableStateListOf<String>() }

    // Drill-down subviews
    var selectedAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var selectedArtist by remember { mutableStateOf<ArtistSummary?>(null) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }

    // Context sheets / dialogs
    var contextTrack by remember { mutableStateOf<AudioTrackEntity?>(null) }
    var metadataTrack by remember { mutableStateOf<AudioTrackEntity?>(null) }
    var fileInfoTrack by remember { mutableStateOf<AudioTrackEntity?>(null) }
    var addToPlaylistTargets by remember { mutableStateOf<List<AudioTrackEntity>?>(null) }
    var deleteConfirmTrack by remember { mutableStateOf<AudioTrackEntity?>(null) }
    var fallbackLocationPath by remember { mutableStateOf<String?>(null) }
    var pendingCoverTrack by remember { mutableStateOf<AudioTrackEntity?>(null) }
    val pickCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        val target = pendingCoverTrack
        pendingCoverTrack = null
        if (pickedUri != null && target != null) {
            viewModel.setCustomCover(target, pickedUri)
        }
    }

    val navBarVisibility = LocalNavBarVisibility.current
    LaunchedEffect(activeCategory, songViewStyle, selectedAlbum, selectedArtist, selectedGenre, selectedFolder, navBarVisibility) {
        navBarVisibility.show()
    }
    ShowNavBarWhenModalCloses(
        isModalOpen = showViewStyleSheet ||
            contextTrack != null ||
            metadataTrack != null ||
            fileInfoTrack != null ||
            fallbackLocationPath != null ||
            addToPlaylistTargets != null ||
            deleteConfirmTrack != null,
        navBarVisibility = navBarVisibility
    )

    val inDetail = selectedAlbum != null || selectedArtist != null || selectedGenre != null || selectedFolder != null
    BackHandler(enabled = inDetail || selectedUris.isNotEmpty()) {
        when {
            selectedUris.isNotEmpty() -> selectedUris.clear()
            selectedAlbum != null -> selectedAlbum = null
            selectedArtist != null -> selectedArtist = null
            selectedGenre != null -> selectedGenre = null
            selectedFolder != null -> selectedFolder = null
        }
    }

    val destination: MusicDrillDestination = when {
        selectedAlbum != null -> MusicDrillDestination.Album(selectedAlbum!!)
        selectedArtist != null -> MusicDrillDestination.Artist(selectedArtist!!)
        selectedGenre != null -> MusicDrillDestination.Genre(selectedGenre!!)
        selectedFolder != null -> MusicDrillDestination.Folder(selectedFolder!!)
        else -> MusicDrillDestination.Library
    }

    val enhancedTransitions = rootExtras.motionScreenTransitionsOn
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = destination,
            contentKey = { dest ->
                when (dest) {
                    MusicDrillDestination.Library -> "library"
                    is MusicDrillDestination.Album -> "album:${dest.album.album}|${dest.album.artist}"
                    is MusicDrillDestination.Artist -> "artist:${dest.artist.artist}"
                    is MusicDrillDestination.Genre -> "genre:${dest.genre}"
                    is MusicDrillDestination.Folder -> "folder:${dest.folder}"
                }
            },
            transitionSpec = {
                val isForward = initialState == MusicDrillDestination.Library ||
                    (initialState is MusicDrillDestination.Artist && targetState is MusicDrillDestination.Album)
                if (enhancedTransitions) {
                    val usesSharedElement =
                        initialState is MusicDrillDestination.Album ||
                            targetState is MusicDrillDestination.Album ||
                            initialState is MusicDrillDestination.Artist ||
                            targetState is MusicDrillDestination.Artist
                    if (usesSharedElement) {
                        CreamInkMotion.drillInTransformSoft(rootExtras.animationSpeed)
                    } else {
                        CreamInkMotion.drillInTransformEnhanced(
                            isForward = isForward,
                            animationSpeed = rootExtras.animationSpeed
                        )
                    }
                } else {
                    CreamInkMotion.drillInTransform(
                        isForward = isForward,
                        animationSpeed = rootExtras.animationSpeed,
                        reducedMotion = rootExtras.reducedMotion
                    )
                }
            },
            label = "music_drill_transition",
            modifier = Modifier.fillMaxSize()
        ) { targetDest ->
            when (targetDest) {
                is MusicDrillDestination.Album -> {
                    val album = targetDest.album
                    val albumTracks by produceState(
                        initialValue = emptyList<AudioTrackEntity>(),
                        key1 = allTracks,
                        key2 = album
                    ) {
                        value = withContext(Dispatchers.Default) {
                            allTracks.filter { it.album == album.album && it.artist == album.artist }
                                .sortedBy { it.trackNumber }
                        }
                    }
                    AlbumDetailView(
                        album = album,
                        tracks = albumTracks,
                        playingUri = playbackState.currentTrack?.uri,
                        parallaxEnabled = settings.artworkParallax,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@AnimatedContent,
                        onBack = { selectedAlbum = null },
                        onPlayAll = {
                            if (albumTracks.isNotEmpty()) {
                                triggerHaptic()
                                viewModel.playback.playTrackList(albumTracks, 0)
                            }
                        },
                        onShuffle = {
                            if (albumTracks.isNotEmpty()) {
                                triggerHaptic()
                                viewModel.playback.playTrackList(albumTracks.shuffled(), 0)
                            }
                        },
                        onTrackClick = { idx ->
                            triggerHaptic()
                            viewModel.playback.playTrackList(albumTracks, idx)
                        },
                        onTrackMenu = { contextTrack = it },
                        bottomPadding = bottomPadding,
                        followPlayingSong = settings.followPlayingSong
                    )
                }

                is MusicDrillDestination.Artist -> {
                    val artist = targetDest.artist
                    val artistTracks by produceState(
                        initialValue = emptyList<AudioTrackEntity>(),
                        key1 = allTracks,
                        key2 = artist
                    ) {
                        value = withContext(Dispatchers.Default) {
                            allTracks.filter { it.artist == artist.artist }
                        }
                    }
                    val artistAlbums = remember(albums, artist.artist) {
                        albums.filter { it.artist == artist.artist }
                    }
                    ArtistDetailView(
                        artist = artist,
                        albums = artistAlbums,
                        tracks = artistTracks,
                        playingUri = playbackState.currentTrack?.uri,
                        parallaxEnabled = settings.artworkParallax,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@AnimatedContent,
                        onBack = { selectedArtist = null },
                        onAlbumClick = { selectedAlbum = it },
                        onPlayAll = {
                            if (artistTracks.isNotEmpty()) {
                                triggerHaptic()
                                viewModel.playback.playTrackList(artistTracks, 0)
                            }
                        },
                        onShuffle = {
                            if (artistTracks.isNotEmpty()) {
                                triggerHaptic()
                                viewModel.playback.playTrackList(artistTracks.shuffled(), 0)
                            }
                        },
                        onTrackClick = { idx ->
                            triggerHaptic()
                            viewModel.playback.playTrackList(artistTracks, idx)
                        },
                        onTrackMenu = { contextTrack = it },
                        bottomPadding = bottomPadding,
                        followPlayingSong = settings.followPlayingSong
                    )
                }

                is MusicDrillDestination.Genre, is MusicDrillDestination.Folder -> {
                    val genreName = (targetDest as? MusicDrillDestination.Genre)?.genre
                    val folderPath = (targetDest as? MusicDrillDestination.Folder)?.folder
                    val heading = genreName ?: folderPath!!.substringAfterLast('/').ifBlank { "Folder" }
                    val filtered by produceState(
                        initialValue = emptyList<AudioTrackEntity>(),
                        key1 = allTracks,
                        key2 = genreName,
                        key3 = folderPath
                    ) {
                        value = withContext(Dispatchers.Default) {
                            if (genreName != null) {
                                allTracks.filter { it.genre == genreName }
                            } else {
                                allTracks.filter { it.folderPath == folderPath }
                            }
                        }
                    }
                    val subListState = rememberLazyListState()
                    val showSubDivider by remember(subListState) {
                        derivedStateOf { subListState.canScrollBackward }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CreamInkBackIconPlate(onClick = { selectedGenre = null; selectedFolder = null })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(heading, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(3.dp))
                                CreamInkBrushStroke(width = 32.dp, height = 4.dp)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("${filtered.size} tracks", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (folderPath != null) {
                                TextButton(
                                    onClick = {
                                        viewModel.toggleFolderExclusion(folderPath, exclude = true)
                                        selectedFolder = null
                                    },
                                    colors = yoruneTextButtonColors()
                                ) {
                                    CreamInkButtonLabel("Exclude")
                                }
                            }
                            CreamInkPlayIconPlate(
                                isPlaying = false,
                                onClick = {
                                    if (filtered.isNotEmpty()) {
                                        triggerHaptic()
                                        viewModel.playback.playTrackList(filtered, 0)
                                    }
                                },
                                contentDescription = "Play all"
                            )
                        }
                        CreamInkScrollDivider(visible = showSubDivider)
                        TrackListContent(
                            tracks = filtered,
                            playingUri = playbackState.currentTrack?.uri,
                            selectedUris = selectedUris,
                            onTrackClick = { idx ->
                                triggerHaptic()
                                viewModel.playback.playTrackList(filtered, idx)
                            },
                            onToggleSelect = { uri -> if (uri in selectedUris) selectedUris.remove(uri) else selectedUris.add(uri) },
                            onMenuClick = { contextTrack = it },
                            onFavoriteClick = {
                                triggerHaptic()
                                viewModel.toggleTrackFavorite(it)
                            },
                            bottomPadding = bottomPadding,
                            listState = subListState,
                            entranceListKey = genreName?.let { "music_genre_$it" } ?: "music_folder_${folderPath.orEmpty()}",
                            edgeFade = true,
                            showAudioSpecs = settings.showAudioSpecs,
                            showHdAudioBadge = settings.showHdAudioBadge,
                            showTrackDuration = settings.showTrackDuration,
                            showPlayCount = settings.showPlayCount,
                            followPlayingSong = settings.followPlayingSong,
                            followListKey = genreName?.let { "follow_genre_$it" } ?: "follow_folder_${folderPath.orEmpty()}",
                            userBusyPaused = selectedUris.isNotEmpty() || contextTrack != null
                        )
                    }
                }

                MusicDrillDestination.Library -> {
                    val colors = LocalYoruneColors.current
                    val extras = LocalYoruneExtras.current
                    val density = LocalDensity.current
                    val collapseRangePx = with(density) { CreamInkCollapsingTopBarDefaults.CollapseRange.toPx() }
                    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    val expandedContentTopPadding = statusBarTop +
                        CreamInkCollapsingTopBarDefaults.ExpandedTotalHeight +
                        CreamInkCollapsingTopBarDefaults.PinnedSubContentHeight + 4.dp

        val songsListState = rememberLazyListState()
        val songsGridState = rememberLazyGridState()
        val albumsGridState = rememberLazyGridState()
        val artistsListState = rememberLazyListState()
        val genresListState = rememberLazyListState()
        val foldersListState = rememberLazyListState()

        val activeCollapseFraction: () -> Float = {
            when (activeCategory) {
                MusicCategory.SONGS,
                MusicCategory.RECENTLY_ADDED,
                MusicCategory.RECENTLY_PLAYED,
                MusicCategory.FAVORITES,
                MusicCategory.MOST_PLAYED -> {
                    when (songViewStyle) {
                        SongViewStyle.COVER_FLOW,
                        SongViewStyle.STACKED_DECK,
                        SongViewStyle.WHEEL -> 0f
                        SongViewStyle.GRID,
                        SongViewStyle.THREE_COLUMN -> songsGridState.collapsingTopBarFraction(collapseRangePx)
                        else -> songsListState.collapsingTopBarFraction(collapseRangePx)
                    }
                }
                MusicCategory.ALBUMS -> albumsGridState.collapsingTopBarFraction(collapseRangePx)
                MusicCategory.ARTISTS -> artistsListState.collapsingTopBarFraction(collapseRangePx)
                MusicCategory.GENRES -> genresListState.collapsingTopBarFraction(collapseRangePx)
                MusicCategory.FOLDERS -> foldersListState.collapsingTopBarFraction(collapseRangePx)
                MusicCategory.PLAYLISTS -> 0f
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("music_library_screen")
        ) {
            // Category content (scrolls seamlessly behind the collapsing top bar)
            when (activeCategory) {
                MusicCategory.SONGS,
                MusicCategory.RECENTLY_ADDED,
                MusicCategory.RECENTLY_PLAYED,
                MusicCategory.FAVORITES,
                MusicCategory.MOST_PLAYED -> {
                    val list = when (activeCategory) {
                        MusicCategory.SONGS -> allTracks
                        MusicCategory.RECENTLY_ADDED -> recentAdded
                        MusicCategory.RECENTLY_PLAYED -> recentPlayed
                        MusicCategory.FAVORITES -> favorites
                        MusicCategory.MOST_PLAYED -> mostPlayed
                        else -> allTracks
                    }
                    if (scanStatus.isScanning && list.isEmpty()) {
                        Box(modifier = Modifier.padding(top = expandedContentTopPadding)) {
                            CreamInkMediaListSkeleton(rowCount = 6)
                        }
                    } else if (list.isEmpty()) {
                        val emptyMessage = when (activeCategory) {
                            MusicCategory.SONGS -> "No songs yet"
                            MusicCategory.RECENTLY_ADDED -> "No recently added songs yet"
                            MusicCategory.RECENTLY_PLAYED -> "No recently played songs yet"
                            MusicCategory.FAVORITES -> "No favorite songs yet"
                            MusicCategory.MOST_PLAYED -> "No played songs yet"
                            else -> "No songs yet"
                        }
                        Box(modifier = Modifier.padding(top = expandedContentTopPadding)) {
                            CreamInkEmptyState(
                                message = emptyMessage,
                                actionLabel = "Add Folder",
                                onAction = onPickSafFolder
                            )
                        }
                    } else {
                        val songEntranceKey = "songs_${activeCategory.name}_${songViewStyle.name}"
                        val songFollowKey = "follow_${activeCategory.name}_${songViewStyle.name}"
                        val isFollowPaused = selectedUris.isNotEmpty() ||
                            contextTrack != null ||
                            showViewStyleSheet ||
                            metadataTrack != null ||
                            fileInfoTrack != null ||
                            addToPlaylistTargets != null ||
                            deleteConfirmTrack != null
                        when (songViewStyle) {
                            SongViewStyle.GRID -> SongGridContent(
                                tracks = list,
                                gridState = songsGridState,
                                topPadding = expandedContentTopPadding,
                                bottomPadding = bottomPadding,
                                onTrackClick = { idx -> viewModel.playback.playTrackList(list, idx) },
                                entranceListKey = songEntranceKey,
                                edgeFade = true,
                                playingUri = playbackState.currentTrack?.uri,
                                followPlayingSong = settings.followPlayingSong,
                                followListKey = songFollowKey,
                                userBusyPaused = isFollowPaused
                            )
                            SongViewStyle.THREE_COLUMN -> SongThreeColumnContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                selectedUris = selectedUris,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onToggleSelect = { uri -> if (uri in selectedUris) selectedUris.remove(uri) else selectedUris.add(uri) },
                                onMenuClick = { contextTrack = it },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                gridState = songsGridState,
                                onPickSafFolder = onPickSafFolder,
                                entranceListKey = songEntranceKey,
                                edgeFade = true,
                                followPlayingSong = settings.followPlayingSong,
                                followListKey = songFollowKey,
                                userBusyPaused = isFollowPaused
                            )
                            SongViewStyle.MOSAIC -> SongMosaicContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                selectedUris = selectedUris,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onToggleSelect = { uri -> if (uri in selectedUris) selectedUris.remove(uri) else selectedUris.add(uri) },
                                onMenuClick = { contextTrack = it },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                listState = songsListState,
                                onPickSafFolder = onPickSafFolder,
                                entranceListKey = songEntranceKey,
                                edgeFade = true,
                                followPlayingSong = settings.followPlayingSong,
                                followListKey = songFollowKey,
                                userBusyPaused = isFollowPaused
                            )
                            SongViewStyle.COVER_FLOW -> SongCoverFlowContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onFavoriteClick = {
                                    triggerHaptic()
                                    viewModel.toggleTrackFavorite(it)
                                },
                                onMenuClick = { contextTrack = it },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                onPickSafFolder = onPickSafFolder,
                                openingKey = "coverflow_${activeCategory.name}",
                                followPlayingSong = settings.followPlayingSong
                            )
                            SongViewStyle.STACKED_DECK -> SongStackedDeckContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onFavoriteClick = {
                                    triggerHaptic()
                                    viewModel.toggleTrackFavorite(it)
                                },
                                onMenuClick = { contextTrack = it },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                onPickSafFolder = onPickSafFolder,
                                openingKey = "stackeddeck_${activeCategory.name}",
                                followPlayingSong = settings.followPlayingSong
                            )
                            SongViewStyle.WHEEL -> SongWheelContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                isPlaying = playbackState.isPlaying,
                                selectedUris = selectedUris,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onToggleSelect = { uri -> if (uri in selectedUris) selectedUris.remove(uri) else selectedUris.add(uri) },
                                onMenuClick = { contextTrack = it },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                onPickSafFolder = onPickSafFolder,
                                openingKey = "wheel_${activeCategory.name}"
                            )
                            SongViewStyle.ARC_RAIL -> SongArcRailContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                isPlaying = playbackState.isPlaying,
                                positionMsFlow = viewModel.playbackPositionMs,
                                durationMs = playbackState.durationMs,
                                selectedUris = selectedUris,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onTogglePlayPause = {
                                    triggerHaptic()
                                    viewModel.playback.togglePlayPause()
                                },
                                onToggleSelect = { uri -> if (uri in selectedUris) selectedUris.remove(uri) else selectedUris.add(uri) },
                                onMenuClick = { contextTrack = it },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                listState = songsListState,
                                onPickSafFolder = onPickSafFolder,
                                showAudioSpecs = settings.showAudioSpecs,
                                showHdAudioBadge = settings.showHdAudioBadge,
                                showTrackDuration = settings.showTrackDuration,
                                showPlayCount = settings.showPlayCount,
                                followPlayingSong = settings.followPlayingSong,
                                followListKey = songFollowKey,
                                userBusyPaused = isFollowPaused
                            )
                            SongViewStyle.LIST -> TrackListContent(
                                tracks = list,
                                playingUri = playbackState.currentTrack?.uri,
                                selectedUris = selectedUris,
                                onTrackClick = { idx ->
                                    triggerHaptic()
                                    viewModel.playback.playTrackList(list, idx)
                                },
                                onToggleSelect = { uri -> if (uri in selectedUris) selectedUris.remove(uri) else selectedUris.add(uri) },
                                onMenuClick = { contextTrack = it },
                                onFavoriteClick = {
                                    triggerHaptic()
                                    viewModel.toggleTrackFavorite(it)
                                },
                                bottomPadding = bottomPadding,
                                topPadding = expandedContentTopPadding,
                                listState = songsListState,
                                entranceListKey = songEntranceKey,
                                edgeFade = true,
                                showAudioSpecs = settings.showAudioSpecs,
                                showHdAudioBadge = settings.showHdAudioBadge,
                                showTrackDuration = settings.showTrackDuration,
                                showPlayCount = settings.showPlayCount,
                                followPlayingSong = settings.followPlayingSong,
                                followListKey = songFollowKey,
                                userBusyPaused = isFollowPaused
                            )
                        }
                    }
                }

                MusicCategory.ALBUMS -> {
                    if (albums.isEmpty()) {
                        Box(modifier = Modifier.padding(top = expandedContentTopPadding)) {
                            CreamInkEmptyState(
                                message = "No albums yet",
                                actionLabel = "Scan Media",
                                onAction = { viewModel.scanLibrary() }
                            )
                        }
                    } else {
                        BindNavBarToLazyGrid(state = albumsGridState, navBarVisibility = navBarVisibility)
                        LazyVerticalGrid(
                            state = albumsGridState,
                            columns = GridCells.Adaptive(156.dp),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = expandedContentTopPadding,
                                bottom = bottomPadding.calculateBottomPadding()
                            ),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                        ) {
                            items(albums, key = { "${it.album}|${it.artist}" }, contentType = { "album_grid_card" }) { album ->
                                val sharedAlbumModifier = if (!extras.reducedMotion && extras.enableComplexAnimations) {
                                    with(this@SharedTransitionLayout) {
                                        Modifier.sharedElement(
                                            state = rememberSharedContentState(key = "album_art_${album.album}|${album.artist}"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                            boundsTransform = CreamInkMotion.boundsTransform(extras.animationSpeed, extras.reducedMotion)
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                                Column(
                                    modifier = Modifier
                                        .creamInkCard(RoundedCornerShape(extras.cardRadius))
                                        .clickable { selectedAlbum = album }
                                        .padding(12.dp)
                                ) {
                                    MediaArtworkBox(
                                        artworkUri = album.artworkUri,
                                        contentDescription = album.album,
                                        decodeSizePx = 320,
                                        cornerRadius = extras.cardRadius,
                                        modifier = sharedAlbumModifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(album.album, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${album.artist} · ${album.trackCount} tracks",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                MusicCategory.ARTISTS -> {
                    if (artists.isEmpty()) {
                        Box(modifier = Modifier.padding(top = expandedContentTopPadding)) {
                            CreamInkEmptyState(
                                message = "No artists yet",
                                actionLabel = "Scan Media",
                                onAction = { viewModel.scanLibrary() }
                            )
                        }
                    } else {
                        val artistsEntranceState = rememberYoruneItemEntranceState(
                            listKey = "music_artists",
                            isScrolling = { artistsListState.isScrollInProgress }
                        )
                        BindNavBarToLazyList(state = artistsListState, navBarVisibility = navBarVisibility)
                        LazyColumn(
                            state = artistsListState,
                            contentPadding = PaddingValues(
                                top = expandedContentTopPadding,
                                bottom = bottomPadding.calculateBottomPadding()
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                        ) {
                            itemsIndexed(artists, key = { _, a -> a.artist }, contentType = { _, _ -> "artist_row" }) { idx, artist ->
                                val sharedArtistModifier = if (!extras.reducedMotion && extras.enableComplexAnimations) {
                                    with(this@SharedTransitionLayout) {
                                        Modifier.sharedElement(
                                            state = rememberSharedContentState(key = "artist_art_${artist.artist}"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                            boundsTransform = CreamInkMotion.boundsTransform(extras.animationSpeed, extras.reducedMotion)
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                                ListItem(
                                    headlineContent = { Text(artist.artist, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text("${artist.albumCount} albums · ${artist.trackCount} songs", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingContent = {
                                        MediaArtworkBox(
                                            artworkUri = artist.artworkUri,
                                            contentDescription = artist.artist,
                                            decodeSizePx = 128,
                                            cornerRadius = extras.smallRadius,
                                            modifier = sharedArtistModifier.size(48.dp)
                                        )
                                    },
                                    colors = yoruneListItemColors(),
                                    modifier = Modifier
                                        .yoruneItemEntrance(artistsEntranceState, artist.artist, idx)
                                        .clickable { selectedArtist = artist }
                                )
                            }
                        }
                    }
                }

                MusicCategory.GENRES -> {
                    if (genres.isEmpty()) {
                        Box(modifier = Modifier.padding(top = expandedContentTopPadding)) {
                            CreamInkEmptyState(
                                message = "No genres yet",
                                actionLabel = "Scan Media",
                                onAction = { viewModel.scanLibrary() }
                            )
                        }
                    } else {
                        val genresEntranceState = rememberYoruneItemEntranceState(
                            listKey = "music_genres",
                            isScrolling = { genresListState.isScrollInProgress }
                        )
                        BindNavBarToLazyList(state = genresListState, navBarVisibility = navBarVisibility)
                        LazyColumn(
                            state = genresListState,
                            contentPadding = PaddingValues(
                                top = expandedContentTopPadding,
                                bottom = bottomPadding.calculateBottomPadding()
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(navBarVisibility.nestedScrollConnection)
                        ) {
                            itemsIndexed(genres, key = { _, g -> g.genre }, contentType = { _, _ -> "genre_row" }) { idx, g ->
                                ListItem(
                                    headlineContent = { Text(g.genre, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text("${g.trackCount} tracks", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingContent = {
                                        Icon(YoruneIcons.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    colors = yoruneListItemColors(),
                                    modifier = Modifier
                                        .yoruneEdgeFade(g.genre, genresListState)
                                        .yoruneItemEntrance(genresEntranceState, g.genre, idx)
                                        .clickable { selectedGenre = g.genre }
                                )
                            }
                        }
                    }
                }

                MusicCategory.FOLDERS -> {
                    val foldersEntranceState = rememberYoruneItemEntranceState(
                        listKey = "music_folders",
                        isScrolling = { foldersListState.isScrollInProgress }
                    )
                    BindNavBarToLazyList(state = foldersListState, navBarVisibility = navBarVisibility)
                    LazyColumn(
                        state = foldersListState,
                        contentPadding = PaddingValues(
                            top = expandedContentTopPadding,
                            bottom = bottomPadding.calculateBottomPadding()
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(navBarVisibility.nestedScrollConnection)
                    ) {
                        item(key = "folders_header", contentType = "section_header") {
                            CreamInkBaselineActionRow(
                                title = "Storage Folders",
                                actionLabel = "+ Add Folder",
                                onActionClick = onPickSafFolder,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                            )
                        }
                        if (folders.isEmpty()) {
                            item(key = "folders_empty", contentType = "empty_state") {
                                CreamInkEmptyState(
                                    message = "No music folders yet",
                                    actionLabel = "Pick Folder",
                                    onAction = onPickSafFolder
                                )
                            }
                        } else {
                            itemsIndexed(folders, key = { _, f -> f.folderPath }, contentType = { _, _ -> "folder_row" }) { idx, f ->
                                ListItem(
                                    headlineContent = { Text(f.folderPath.substringAfterLast('/').ifBlank { "Root" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text("${f.folderPath} · ${f.itemCount} songs · ${formatDuration(f.totalDurationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingContent = { Icon(YoruneIcons.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                    colors = yoruneListItemColors(),
                                    modifier = Modifier
                                        .yoruneEdgeFade(f.folderPath, foldersListState)
                                        .yoruneItemEntrance(foldersEntranceState, f.folderPath, idx)
                                        .clickable { selectedFolder = f.folderPath }
                                )
                            }
                        }
                    }
                }

                MusicCategory.PLAYLISTS -> Unit
            }

            // Top bar (Collapsing Headline + Category Chips) OR Multi-Select action bar
            if (selectedUris.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedUris.clear() }) {
                        Icon(YoruneIcons.Close, contentDescription = "Cancel selection", tint = MaterialTheme.colorScheme.onPrimaryContainer)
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
                                icon = YoruneIcons.QueueMusic,
                                contentDescription = "Add to queue",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = {
                                    val chosen = allTracks.filter { it.uri in selectedUris }
                                    chosen.forEach { viewModel.playback.addToQueue(it) }
                                    viewModel.showToast("Added ${chosen.size} tracks to queue")
                                    selectedUris.clear()
                                }
                            ),
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.PlaylistAdd,
                                contentDescription = "Add to playlist",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = {
                                    addToPlaylistTargets = allTracks.filter { it.uri in selectedUris }
                                }
                            )
                        ),
                        containerColorOverride = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                        borderOverride = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                    )
                }
            } else {
                CreamInkCollapsingTopBar(
                    title = "Music",
                    collapseFraction = activeCollapseFraction,
                    actions = {
                        CreamInkSegmentedIconBar(
                            items = listOf(
                                CreamInkSegmentedIconItem(
                                    icon = YoruneIcons.Refresh,
                                    contentDescription = "Rescan library",
                                    onClick = { viewModel.scanLibrary() },
                                    motion = YoruneIconMotion.SPIN,
                                    continuousSpin = scanStatus.isScanning
                                ),
                                CreamInkSegmentedIconItem(
                                    icon = songViewStyleIcon(songViewStyle),
                                    contentDescription = "Song view style",
                                    onClick = { showViewStyleSheet = true },
                                    motion = YoruneIconMotion.FLIP
                                ),
                                CreamInkSegmentedIconItem(
                                    icon = YoruneIcons.Search,
                                    contentDescription = "Search music",
                                    onClick = onOpenSearch,
                                    motion = YoruneIconMotion.TILT,
                                    testTag = "music_search_button"
                                ),
                                CreamInkSegmentedIconItem(
                                    icon = YoruneIcons.Settings,
                                    contentDescription = "Settings",
                                    onClick = onOpenSettings,
                                    motion = YoruneIconMotion.GEAR,
                                    testTag = "music_settings_button"
                                )
                            )
                        )
                    },
                    pinnedSubContent = {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(MusicCategory.entries, key = { it.name }, contentType = { "category_chip" }) { cat ->
                                val selected = activeCategory == cat
                                val chipInteractionSource = remember(cat.name) { MutableInteractionSource() }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (cat == MusicCategory.PLAYLISTS) onOpenPlaylistsTab()
                                        else activeCategory = cat
                                    },
                                    label = { Text(cat.label, maxLines = 1, softWrap = false) },
                                    interactionSource = chipInteractionSource,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = yoruneFilterChipColors(),
                                    border = yoruneFilterChipBorder(selected = selected),
                                    modifier = Modifier
                                        .heightIn(min = CreamInkChipMinHeight)
                                        .yorunePressScale(chipInteractionSource, pressedScale = 0.96f)
                                        .testTag("music_cat_${cat.name.lowercase()}")
                                )
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
                }
            }
        }
    }

    val sheetColors = LocalYoruneColors.current
    val sheetExtras = LocalYoruneExtras.current

    if (showViewStyleSheet) {
        val sheetShape = RoundedCornerShape(topStart = sheetExtras.modalRadius, topEnd = sheetExtras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { showViewStyleSheet = false },
            shape = sheetShape,
            containerColor = sheetColors.cardSurface,
            contentColor = sheetColors.onSurface,
            scrimColor = sheetColors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = sheetColors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = "Song View Style",
                    style = MaterialTheme.typography.titleMedium,
                    color = sheetColors.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    thickness = 1.dp,
                    color = sheetColors.outlineSubtle
                )
                SongViewStyle.availableEntries.forEach { style ->
                    val selected = style == songViewStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                triggerHaptic()
                                viewModel.setSongViewStyle(style)
                                showViewStyleSheet = false
                            }
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = songViewStyleIcon(style),
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else sheetColors.mutedText,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.primary else sheetColors.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = YoruneIcons.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Complete 10-action Song Context Bottom Sheet
    contextTrack?.let { track ->
        val sheetShape = RoundedCornerShape(topStart = sheetExtras.modalRadius, topEnd = sheetExtras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { contextTrack = null },
            shape = sheetShape,
            containerColor = sheetColors.cardSurface,
            contentColor = sheetColors.onSurface,
            scrimColor = sheetColors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = sheetColors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaArtworkBox(track.artworkUri, track.title, decodeSizePx = 128, cornerRadius = sheetExtras.smallRadius, audioTrackUri = track.uri, audioSizeBytes = track.sizeBytes, audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track), modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, color = sheetColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${track.artist} · ${track.album}", style = MaterialTheme.typography.bodyMedium, color = sheetColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = sheetColors.outlineSubtle)
                ActionSheetRow(YoruneIcons.PlayArrow, "Play now") {
                    viewModel.playback.playTrackList(listOf(track), 0); contextTrack = null
                }
                ActionSheetRow(YoruneIcons.QueuePlayNext, "Play next") {
                    viewModel.playback.playNext(track); viewModel.showToast("Queued next"); contextTrack = null
                }
                ActionSheetRow(YoruneIcons.QueueMusic, "Add to queue") {
                    viewModel.playback.addToQueue(track); viewModel.showToast("Added to queue"); contextTrack = null
                }
                ActionSheetRow(YoruneIcons.PlaylistAdd, "Add to playlist") {
                    addToPlaylistTargets = listOf(track); contextTrack = null
                }
                ActionSheetRow(
                    icon = if (track.isFavorite) YoruneIcons.FavoriteFilled else YoruneIcons.FavoriteBorder,
                    label = if (track.isFavorite) "Remove from favorites" else "Add to favorites",
                    iconTint = if (track.isFavorite) sheetColors.redSpark else sheetColors.mutedText
                ) {
                    triggerHaptic()
                    viewModel.toggleTrackFavorite(track)
                    contextTrack = null
                }
                ActionSheetRow(YoruneIcons.Edit, "Edit metadata") {
                    metadataTrack = track; contextTrack = null
                }
                ActionSheetRow(YoruneIcons.NotificationsActive, "Set as ringtone") {
                    if (viewModel.fileManager.canWriteSystemSettings()) {
                        runCatching {
                            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, Uri.parse(track.uri))
                            viewModel.showToast("Ringtone updated")
                        }.onFailure { viewModel.showToast("Android restricted ringtone change for this URI") }
                    } else {
                        runCatching {
                            context.startActivity(viewModel.fileManager.buildWriteSettingsIntent())
                        }
                        viewModel.showToast("Allow Modify System Settings to set ringtones")
                    }
                    contextTrack = null
                }
                ActionSheetRow(YoruneIcons.Share, "Share audio file") {
                    runCatching {
                        context.startActivity(Intent.createChooser(viewModel.fileManager.buildShareIntent(Uri.parse(track.uri), track.mimeType), "Share track"))
                    }
                    contextTrack = null
                }
                ActionSheetRow(YoruneIcons.Info, "View file information") {
                    fileInfoTrack = track; contextTrack = null
                }
                ActionSheetRow(YoruneIcons.Image, "Change cover") {
                    pendingCoverTrack = track
                    contextTrack = null
                    pickCoverLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                if (viewModel.customCoverStore.hasCustomCover(track)) {
                    ActionSheetRow(YoruneIcons.Delete, "Remove custom cover") {
                        viewModel.removeCustomCover(track)
                        contextTrack = null
                    }
                }
                if (settings.showOpenFileLocation) {
                    ActionSheetRow(YoruneIcons.Folder, "Open file location") {
                        openTrackFolderOrFallback(
                            context = context,
                            viewModel = viewModel,
                            track = track,
                            onFallback = { fallbackLocationPath = it }
                        )
                        contextTrack = null
                    }
                }
                ActionSheetRow(YoruneIcons.Delete, "Delete from library") {
                    deleteConfirmTrack = track; contextTrack = null
                }
            }
        }
    }

    fallbackLocationPath?.let { path ->
        OpenFileLocationFallbackDialog(
            folderPath = path,
            onCopied = { viewModel.showToast("Path copied") },
            onDismiss = { fallbackLocationPath = null }
        )
    }

    // Metadata Editor Dialog
    metadataTrack?.let { track ->
        var title by remember(track) { mutableStateOf(track.title) }
        var artist by remember(track) { mutableStateOf(track.artist) }
        var album by remember(track) { mutableStateOf(track.album) }
        var genre by remember(track) { mutableStateOf(track.genre) }
        var year by remember(track) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
        val dialogShape = RoundedCornerShape(sheetExtras.modalRadius)
        AlertDialog(
            onDismissRequest = { metadataTrack = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = sheetColors.cardSurface,
            titleContentColor = sheetColors.onSurface,
            textContentColor = sheetColors.onSurface,
            title = { Text("Edit Metadata", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CreamInkTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CreamInkTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CreamInkTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CreamInkTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    CreamInkTextField(value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        viewModel.updateTrackMetadata(track.uri, title.ifBlank { track.title }, artist.ifBlank { "Unknown Artist" }, album.ifBlank { "Unknown Album" }, genre.ifBlank { "Unknown" }, year.toIntOrNull() ?: 0)
                        metadataTrack = null
                    }
                ) { CreamInkButtonLabel("Save") }
            },
            dismissButton = { TextButton(onClick = { metadataTrack = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") } }
        )
    }

    // File Info Dialog
    fileInfoTrack?.let { t ->
        val dialogShape = RoundedCornerShape(sheetExtras.modalRadius)
        AlertDialog(
            onDismissRequest = { fileInfoTrack = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = sheetColors.cardSurface,
            titleContentColor = sheetColors.onSurface,
            textContentColor = sheetColors.onSurface,
            title = { Text("File Information", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("File: ${t.displayName}", style = MaterialTheme.typography.bodyMedium, color = sheetColors.onSurface)
                    Text("Folder: ${t.folderPath}", style = MaterialTheme.typography.bodySmall, color = sheetColors.mutedText)
                    Text("Format: ${t.mimeType}", style = MaterialTheme.typography.bodySmall, color = sheetColors.mutedText)
                    Text("Duration: ${formatDuration(t.durationMs)}", style = MaterialTheme.typography.bodySmall, color = sheetColors.mutedText)
                    Text("Size: ${formatFileSize(t.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = sheetColors.mutedText)
                    if (t.bitrateKbps > 0) Text("Bitrate: ${t.bitrateKbps} kbps", style = MaterialTheme.typography.bodySmall, color = sheetColors.mutedText)
                    Text("Play count: ${t.playCount}", style = MaterialTheme.typography.bodySmall, color = sheetColors.mutedText)
                }
            },
            confirmButton = { TextButton(onClick = { fileInfoTrack = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Close") } }
        )
    }

    // Add to Playlist Picker Dialog
    addToPlaylistTargets?.let { targets ->
        var newName by remember { mutableStateOf("") }
        val dialogShape = RoundedCornerShape(sheetExtras.modalRadius)
        AlertDialog(
            onDismissRequest = { addToPlaylistTargets = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = sheetColors.cardSurface,
            titleContentColor = sheetColors.onSurface,
            textContentColor = sheetColors.onSurface,
            title = { Text("Add ${targets.size} track(s) to Playlist", maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .creamInkCard(
                                    shape = RoundedCornerShape(sheetExtras.smallRadius),
                                    backgroundColor = creamInkTonalPlateColor(onCard = true)
                                )
                                .clickable {
                                    viewModel.addTracksToPlaylist(pl.id, targets.map { it.uri })
                                    addToPlaylistTargets = null
                                    selectedUris.clear()
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pl.name, style = MaterialTheme.typography.titleMedium, color = sheetColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    CreamInkTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Or create new playlist", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        viewModel.createPlaylist(newName, initialTracks = targets.map { it.uri })
                        addToPlaylistTargets = null
                        selectedUris.clear()
                    }
                ) { CreamInkButtonLabel("Create & Add") }
            },
            dismissButton = { TextButton(onClick = { addToPlaylistTargets = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") } }
        )
    }

    // Delete Confirmation Dialog
    deleteConfirmTrack?.let { t ->
        val dialogShape = RoundedCornerShape(sheetExtras.modalRadius)
        AlertDialog(
            onDismissRequest = { deleteConfirmTrack = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = sheetColors.cardSurface,
            titleContentColor = sheetColors.onSurface,
            textContentColor = sheetColors.onSurface,
            title = { Text("Remove Track?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("Remove \"${t.title}\" from Yorune's library index? (Use File Manager to permanently delete files from storage.)", color = sheetColors.mutedText) },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneErrorButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { viewModel.removeTrackFromLibrary(t); deleteConfirmTrack = null }
                ) { CreamInkButtonLabel("Remove") }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmTrack = null }, colors = yoruneTextButtonColors()) { CreamInkButtonLabel("Cancel") } }
        )
    }
}

private fun songViewStyleIcon(style: SongViewStyle): androidx.compose.ui.graphics.vector.ImageVector = when (style) {
    SongViewStyle.LIST -> YoruneIcons.ViewList
    SongViewStyle.GRID -> YoruneIcons.GridView
    SongViewStyle.MOSAIC -> YoruneIcons.Dashboard
    SongViewStyle.THREE_COLUMN -> YoruneIcons.Apps
    SongViewStyle.COVER_FLOW -> YoruneIcons.ViewCarousel
    SongViewStyle.STACKED_DECK -> YoruneIcons.Layers
    SongViewStyle.WHEEL -> YoruneIcons.GraphicEq
    SongViewStyle.ARC_RAIL -> YoruneIcons.MyLocation
}

@Composable
private fun SongGridContent(
    tracks: List<AudioTrackEntity>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    topPadding: Dp,
    bottomPadding: PaddingValues,
    onTrackClick: (Int) -> Unit,
    entranceListKey: Any = "song_grid",
    edgeFade: Boolean = false,
    playingUri: String? = null,
    followPlayingSong: Boolean = false,
    followListKey: Any = entranceListKey,
    userBusyPaused: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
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
            columns = GridCells.Adaptive(156.dp),
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = topPadding,
                bottom = bottomPadding.calculateBottomPadding()
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navBarVisibility.nestedScrollConnection)
        ) {
            itemsIndexed(
                items = tracks,
                key = { _, t -> t.uri },
                contentType = { _, _ -> "song_grid_card" }
            ) { idx, track ->
                val interactionSource = remember(track.uri) { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .yoruneEdgeFade(track.uri, gridState, enabled = edgeFade)
                        .yoruneItemEntrance(entranceState, track.uri, idx)
                        .yorunePressScale(interactionSource, pressedScale = 0.96f)
                        .creamInkCard(RoundedCornerShape(extras.cardRadius))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = { onTrackClick(idx) }
                        )
                        .padding(12.dp)
                ) {
                    MediaArtworkBox(
                        artworkUri = track.artworkUri,
                        contentDescription = track.title,
                        decodeSizePx = 320,
                        cornerRadius = extras.cardRadius,
                        audioTrackUri = track.uri,
                        audioSizeBytes = track.sizeBytes,
                        audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(track.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackListContent(
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    selectedUris: List<String>,
    onTrackClick: (Int) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMenuClick: (AudioTrackEntity) -> Unit,
    onFavoriteClick: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    topPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
    entranceListKey: Any = "track_list",
    edgeFade: Boolean = false,
    followPlayingSong: Boolean = false,
    followListKey: Any = entranceListKey,
    userBusyPaused: Boolean = false,
    showAudioSpecs: Boolean = false,
    showHdAudioBadge: Boolean = false,
    showTrackDuration: Boolean = true,
    showPlayCount: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val playingTargetIndex = remember(tracks, playingUri) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } }
    }
    val followAdapter = rememberFollowScrollAdapter(listState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingTargetIndex,
        listKey = followListKey,
        enabled = followPlayingSong,
        userBusyPaused = userBusyPaused
    )
    val entranceState = rememberYoruneItemEntranceState(
        listKey = entranceListKey,
        isScrolling = { listState.isScrollInProgress }
    )
    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = bottomPadding.calculateBottomPadding()
        ),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(navBarVisibility.nestedScrollConnection)
    ) {
        itemsIndexed(
            items = tracks,
            key = { _, t -> t.uri },
            contentType = { _, _ -> "track_row" }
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
            Row(
                modifier = Modifier
                    .yoruneEdgeFade(track.uri, listState, enabled = edgeFade)
                    .yoruneItemEntrance(entranceState, track.uri, idx)
                    .fillMaxWidth()
                    .yorunePressScale(
                        interactionSource = interactionSource,
                        pressedScale = 0.98f,
                        enabled = !longPressTriggered
                    )
                    .background(
                        when {
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            isPlaying -> colors.cardSurface
                            else -> colors.background
                        }
                    )
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = {
                            if (selectedUris.isNotEmpty()) onToggleSelect(track.uri) else onTrackClick(idx)
                        },
                        onLongClick = {
                            longPressTriggered = true
                            onToggleSelect(track.uri)
                        }
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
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
                    if (isSelected) {
                        Icon(
                            imageVector = YoruneIcons.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPlaying) {
                            CreamInkAccentDot()
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isPlaying) MaterialTheme.colorScheme.primary else colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val subtitleText = remember(track.artist, track.durationMs, track.playCount, showTrackDuration, showPlayCount) {
                        buildList {
                            if (track.artist.isNotBlank()) add(track.artist)
                            if (showTrackDuration) add(formatDuration(track.durationMs))
                            if (showPlayCount && track.playCount > 0) {
                                add(if (track.playCount == 1) "1 play" else "${track.playCount} plays")
                            }
                        }.joinToString(" · ")
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val specsLabel = remember(track.mimeType, track.displayName, track.bitrateKbps, showAudioSpecs) {
                        if (showAudioSpecs) formatAudioSpecsLabel(track) else null
                    }
                    val showHdBadge = remember(track.mimeType, track.displayName, track.bitrateKbps, showHdAudioBadge) {
                        showHdAudioBadge && isHdAudioTrack(track)
                    }
                    if (showHdBadge || specsLabel != null) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (showHdBadge) {
                                CreamInkAudioQualityBadge(label = "HQ")
                            }
                            if (specsLabel != null) {
                                Text(
                                    text = specsLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedText.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = { onFavoriteClick(track) }, modifier = Modifier.size(48.dp)) {
                    YoruneFavoriteIcon(
                        isFavorite = track.isFavorite,
                        tintOff = colors.mutedText,
                        itemKey = track.uri,
                        modifier = Modifier.size(22.dp)
                    )
                }
                CreamInkPlainIconButton(
                    icon = YoruneIcons.MoreVert,
                    contentDescription = "More options",
                    onClick = { onMenuClick(track) },
                    tint = colors.mutedText,
                    motion = YoruneIconMotion.BOUNCE
                )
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AlbumDetailView(
    album: AlbumSummary,
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    parallaxEnabled: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMenu: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    followPlayingSong: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val listState = rememberLazyListState()
    val sharedAlbumModifier = if (!extras.reducedMotion && extras.enableComplexAnimations) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                state = rememberSharedContentState(key = "album_art_${album.album}|${album.artist}"),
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
    val followAdapter = rememberFollowScrollAdapter(listState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingTargetIndex,
        listKey = "follow_album_${album.album}|${album.artist}",
        enabled = followPlayingSong
    )
    val albumEntranceState = rememberYoruneItemEntranceState(
        listKey = "album_detail_${album.album}|${album.artist}",
        isScrolling = { listState.isScrollInProgress }
    )
    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .nestedScroll(navBarVisibility.nestedScrollConnection)
            .testTag("album_detail_screen"),
        contentPadding = bottomPadding
    ) {
        item(key = "album_hero", contentType = "detail_hero") {
            CreamInkImmersiveHeroArtwork(
                artworkUri = album.artworkUri,
                contentDescription = album.album,
                heroHeight = 312.dp,
                artworkModifier = sharedAlbumModifier,
                scrollOffsetPx = {
                    if (listState.firstVisibleItemIndex == 0) {
                        listState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        600f
                    }
                },
                parallaxEnabled = parallaxEnabled,
                showScreentone = false
            ) {
                CreamInkHeroOverlayIconButton(
                    icon = YoruneIcons.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 12.dp, top = 8.dp)
                        .testTag("album_detail_back")
                )

                CreamInkVerticalEdgeLabel(
                    text = "ALBUM",
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 40.dp, bottom = 20.dp)
                ) {
                    Text(
                        text = album.album,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CreamInkBrushStroke(width = 40.dp, height = 4.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = album.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (album.year > 0) append("${album.year} · ")
                            append("${album.trackCount} tracks · ${formatDuration(album.totalDurationMs)}")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.76f)
                    )
                }
            }
        }

        item(key = "album_actions", contentType = "detail_actions") {
            CreamInkSegmentedButtonBar(
                items = listOf(
                    CreamInkSegmentedButtonItem(
                        label = "Play All",
                        icon = YoruneIcons.PlaySolid,
                        isPrimary = true,
                        onClick = onPlayAll
                    ),
                    CreamInkSegmentedButtonItem(
                        label = "Shuffle",
                        icon = YoruneIcons.Shuffle,
                        isPrimary = false,
                        onClick = onShuffle
                    )
                ),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            )
        }

        itemsIndexed(
            items = tracks,
            key = { _, t -> t.uri },
            contentType = { _, _ -> "album_track" }
        ) { idx, track ->
            val isPlaying = track.uri == playingUri
            val num = if (track.trackNumber > 0) track.trackNumber else idx + 1
            val numText = if (num < 10) "0$num" else "$num"
            Row(
                modifier = Modifier
                    .yoruneEdgeFade(track.uri, listState)
                    .yoruneItemEntrance(albumEntranceState, track.uri, idx)
                    .fillMaxWidth()
                    .clickable { onTrackClick(idx) }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CreamInkLargeNumeral(
                    text = numText,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else colors.mutedText.copy(alpha = 0.52f),
                    modifier = Modifier.width(58.dp)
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
                    Text(formatDuration(track.durationMs), style = MaterialTheme.typography.labelMedium, color = colors.mutedText)
                }
                CreamInkPlainIconButton(
                    icon = YoruneIcons.MoreVert,
                    contentDescription = "More",
                    onClick = { onTrackMenu(track) },
                    tint = colors.mutedText,
                    motion = YoruneIconMotion.BOUNCE
                )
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ArtistDetailView(
    artist: ArtistSummary,
    albums: List<AlbumSummary>,
    tracks: List<AudioTrackEntity>,
    playingUri: String?,
    parallaxEnabled: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onAlbumClick: (AlbumSummary) -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMenu: (AudioTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    followPlayingSong: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val navBarVisibility = LocalNavBarVisibility.current
    val listState = rememberLazyListState()
    val heroArtworkUri = remember(artist.artworkUri, albums) {
        artist.artworkUri ?: albums.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    }
    val sharedArtistModifier = if (!extras.reducedMotion && extras.enableComplexAnimations) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                state = rememberSharedContentState(key = "artist_art_${artist.artist}"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = CreamInkMotion.boundsTransform(extras.animationSpeed, extras.reducedMotion)
            )
        }
    } else {
        Modifier
    }

    val headerItemCount = 3 + if (albums.isNotEmpty()) 1 else 0
    val playingTargetIndex = remember(tracks, playingUri, headerItemCount) {
        playingUri?.let { uri -> tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 }?.plus(headerItemCount) }
    }
    val followAdapter = rememberFollowScrollAdapter(listState)
    val followController = rememberYoruneFollowPlayingSong(
        adapter = followAdapter,
        targetIndex = playingTargetIndex,
        listKey = "follow_artist_${artist.artist}",
        enabled = followPlayingSong
    )
    val artistEntranceState = rememberYoruneItemEntranceState(
        listKey = "artist_detail_${artist.artist}",
        isScrolling = { listState.isScrollInProgress }
    )
    BindNavBarToLazyList(state = listState, navBarVisibility = navBarVisibility)
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .nestedScroll(navBarVisibility.nestedScrollConnection)
            .testTag("artist_detail_screen"),
        contentPadding = bottomPadding
    ) {
        item(key = "artist_hero", contentType = "detail_hero") {
            CreamInkImmersiveHeroArtwork(
                artworkUri = heroArtworkUri,
                contentDescription = artist.artist,
                heroHeight = 296.dp,
                artworkModifier = sharedArtistModifier,
                scrollOffsetPx = {
                    if (listState.firstVisibleItemIndex == 0) {
                        listState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        600f
                    }
                },
                parallaxEnabled = parallaxEnabled,
                showScreentone = false
            ) {
                CreamInkHeroOverlayIconButton(
                    icon = YoruneIcons.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 12.dp, top = 8.dp)
                        .testTag("artist_detail_back")
                )

                CreamInkVerticalEdgeLabel(
                    text = "ARTIST",
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 40.dp, bottom = 20.dp)
                ) {
                    Text(
                        text = artist.artist,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CreamInkBrushStroke(width = 44.dp, height = 4.dp)
                }
            }
        }

        item(key = "artist_counts_and_actions", contentType = "detail_actions") {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        CreamInkLargeNumeral(
                            text = if (artist.albumCount < 10) "0${artist.albumCount}" else "${artist.albumCount}",
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (artist.albumCount == 1) "Album" else "Albums",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText
                        )
                    }
                    Column {
                        CreamInkLargeNumeral(
                            text = if (artist.trackCount < 10) "0${artist.trackCount}" else "${artist.trackCount}",
                            color = colors.mutedText.copy(alpha = 0.72f)
                        )
                        Text(
                            text = if (artist.trackCount == 1) "Song" else "Songs",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                CreamInkSegmentedButtonBar(
                    items = listOf(
                        CreamInkSegmentedButtonItem(
                            label = "Play All",
                            icon = YoruneIcons.PlaySolid,
                            isPrimary = true,
                            onClick = onPlayAll
                        ),
                        CreamInkSegmentedButtonItem(
                            label = "Shuffle",
                            icon = YoruneIcons.Shuffle,
                            isPrimary = false,
                            onClick = onShuffle
                        )
                    )
                )
            }
        }
        if (albums.isNotEmpty()) {
            item(key = "artist_albums_section", contentType = "album_carousel") {
                Text("Albums", style = MaterialTheme.typography.titleLarge, color = colors.onBackground, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(albums, key = { it.album }, contentType = { "artist_album_card" }) { al ->
                        val sharedCarouselAlbumModifier = if (!extras.reducedMotion && extras.enableComplexAnimations) {
                            with(sharedTransitionScope) {
                                Modifier.sharedElement(
                                    state = rememberSharedContentState(key = "album_art_${al.album}|${al.artist}"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = CreamInkMotion.boundsTransform(extras.animationSpeed, extras.reducedMotion)
                                )
                            }
                        } else {
                            Modifier
                        }
                        Column(modifier = Modifier.width(120.dp).clickable { onAlbumClick(al) }) {
                            MediaArtworkBox(
                                artworkUri = al.artworkUri,
                                contentDescription = al.album,
                                decodeSizePx = 240,
                                cornerRadius = extras.cardRadius,
                                modifier = sharedCarouselAlbumModifier.size(120.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(al.album, style = MaterialTheme.typography.titleMedium, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item(key = "artist_songs_header", contentType = "section_header") {
            Text("Songs", style = MaterialTheme.typography.titleLarge, color = colors.onBackground, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
        }
        itemsIndexed(
            items = tracks,
            key = { _, t -> t.uri },
            contentType = { _, _ -> "artist_track_row" }
        ) { idx, track ->
            val isPlaying = track.uri == playingUri
            ListItem(
                headlineContent = {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = { Text("${track.album} · ${formatDuration(track.durationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                trailingContent = {
                    CreamInkPlainIconButton(
                        icon = YoruneIcons.MoreVert,
                        contentDescription = "More",
                        onClick = { onTrackMenu(track) },
                        tint = colors.mutedText,
                        motion = YoruneIconMotion.BOUNCE
                    )
                },
                colors = yoruneListItemColors(),
                modifier = Modifier
                    .yoruneEdgeFade(track.uri, listState)
                    .yoruneItemEntrance(artistEntranceState, track.uri, idx)
                    .clickable { onTrackClick(idx) }
            )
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

@Composable
private fun ActionSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconTint: Color = LocalYoruneColors.current.mutedText,
    onClick: () -> Unit
) {
    val colors = LocalYoruneColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
    }
}

internal fun openTrackFolderOrFallback(
    context: android.content.Context,
    viewModel: YoruneViewModel,
    track: AudioTrackEntity,
    onFallback: (String) -> Unit
) {
    val location = viewModel.fileManager.resolveTrackFolderLocation(track.uri, track.folderPath)
    val docUri = location.documentUri
    if (docUri == null) {
        onFallback(location.displayPath)
        return
    }
    try {
        context.startActivity(viewModel.fileManager.buildOpenFolderIntent(docUri))
    } catch (_: android.content.ActivityNotFoundException) {
        onFallback(location.displayPath)
    } catch (_: Exception) {
        onFallback(location.displayPath)
    }
}

@Composable
internal fun OpenFileLocationFallbackDialog(
    folderPath: String,
    onCopied: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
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
        title = { Text("File Location", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Text(
                text = folderPath,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface
            )
        },
        confirmButton = {
            TextButton(
                colors = yoruneTextButtonColors(),
                onClick = {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as? android.content.ClipboardManager
                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Folder path", folderPath))
                    onCopied()
                    onDismiss()
                }
            ) {
                CreamInkButtonLabel("Copy path")
            }
        },
        dismissButton = {
            TextButton(
                colors = yoruneTextButtonColors(),
                onClick = onDismiss
            ) {
                CreamInkButtonLabel("Close")
            }
        }
    )
}
