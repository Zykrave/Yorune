package com.zykrave.yorune.ui.navigation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.NavTab
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.data.media.AvailableRelease
import com.zykrave.yorune.domain.SearchScope
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.files.FileManagerScreen
import com.zykrave.yorune.ui.home.HomeScreen
import com.zykrave.yorune.ui.music.ExpandablePlayerSheet
import com.zykrave.yorune.ui.music.MINI_PLAYER_HEIGHT
import com.zykrave.yorune.ui.music.MusicLibraryScreen
import com.zykrave.yorune.ui.music.rememberPlayerSheetState
import com.zykrave.yorune.ui.playlists.PlaylistsScreen
import com.zykrave.yorune.ui.search.SearchScreen
import com.zykrave.yorune.ui.settings.SettingsScreen
import com.zykrave.yorune.ui.stats.StatsAndAchievementsScreen
import com.zykrave.yorune.ui.theme.CreamInkActionSnackbar
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.CreamInkToast
import com.zykrave.yorune.ui.theme.creamInkModalBorder
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.ui.video.VideoLibraryScreen
import com.zykrave.yorune.ui.video.VideoPlayerScreen
import com.zykrave.yorune.viewmodel.YoruneViewModel
import com.zykrave.yorune.widget.WidgetStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private fun requiredMediaPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun hasGrantedMediaPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

private fun navIconFor(tab: NavTab): ImageVector = when (tab) {
    NavTab.HOME -> Icons.Rounded.Home
    NavTab.MUSIC -> Icons.Rounded.LibraryMusic
    NavTab.VIDEOS -> Icons.Rounded.VideoLibrary
    NavTab.PLAYLISTS -> Icons.Rounded.PlaylistPlay
}

@Composable
private fun navLabelFor(tab: NavTab): String = when (tab) {
    NavTab.HOME -> stringResource(id = R.string.nav_home)
    NavTab.MUSIC -> stringResource(id = R.string.nav_music)
    NavTab.VIDEOS -> stringResource(id = R.string.nav_videos)
    NavTab.PLAYLISTS -> stringResource(id = R.string.nav_playlists)
}

@Composable
private fun navContentDescriptionFor(tab: NavTab): String = when (tab) {
    NavTab.HOME -> stringResource(id = R.string.cd_nav_home)
    NavTab.MUSIC -> stringResource(id = R.string.cd_nav_music)
    NavTab.VIDEOS -> stringResource(id = R.string.cd_nav_videos)
    NavTab.PLAYLISTS -> stringResource(id = R.string.cd_nav_playlists)
}

@Composable
fun YoruneShell(
    viewModel: YoruneViewModel,
    pendingResumeVideoUri: String?,
    pendingResumeVideoPositionMs: Long? = null,
    onConsumePendingVideoUri: () -> Unit,
    pendingOpenNowPlaying: Boolean = false,
    onConsumeOpenNowPlaying: () -> Unit = {},
    pendingOpenTab: String? = null,
    onConsumeOpenTab: () -> Unit = {},
    isInPipMode: Boolean = false,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val perfTier by viewModel.performanceTier.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val stoppedSnackbar by viewModel.stoppedSnackbar.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()

    var hasMediaPerm by remember { mutableStateOf(hasGrantedMediaPermission(context)) }
    var selectedTabName by rememberSaveable { mutableStateOf(NavTab.HOME.name) }
    var hasAppliedStartTab by rememberSaveable { mutableStateOf(false) }

    // Apply saved start tab once after initial preferences load (never on rotation or return).
    LaunchedEffect(isSettingsLoaded) {
        if (!hasAppliedStartTab && isSettingsLoaded) {
            if (pendingOpenTab == null) {
                val initialVisible = settings.orderedNavTabs
                val target = if (settings.startTab in initialVisible) {
                    settings.startTab
                } else {
                    initialVisible.firstOrNull() ?: NavTab.HOME
                }
                selectedTabName = target.name
            }
            hasAppliedStartTab = true
        }
    }

    // Hold a plain background frame until startTab has been applied once so Home never flashes.
    if (!hasAppliedStartTab && pendingOpenTab == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }

    // Full-screen overlay destinations
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val activeVideoSession by viewModel.activeVideoSession.collectAsStateWithLifecycle()
    val activeVideo = activeVideoSession?.video
    val activeVideoStartMs = activeVideoSession?.initialPositionOverrideMs
    val activeVideoPlaylistOverride = activeVideoSession?.playlistOverride
    var showSearch by remember { mutableStateOf(false) }
    var searchScope by remember { mutableStateOf(SearchScope.UNIFIED) }
    var showStats by remember { mutableStateOf(false) }
    var showFileManager by remember { mutableStateOf(false) }

    // Unified two-state draggable Player Sheet (collapsed mini-player <-> expanded Now Playing)
    val playerSheetState = rememberPlayerSheetState(initialExpanded = false)

    val visibleTabs = settings.orderedNavTabs
    val selectedTab = remember(selectedTabName, visibleTabs) {
        val parsed = runCatching { NavTab.valueOf(selectedTabName) }.getOrDefault(NavTab.HOME)
        if (parsed in visibleTabs) parsed else visibleTabs.firstOrNull() ?: NavTab.HOME
    }
    val reducedMotion = settings.reducedMotion || perfTier.isLowRamDevice

    // Collapse sheet immediately whenever playback has no active track
    LaunchedEffect(playbackState.currentTrack == null) {
        if (playbackState.currentTrack == null) {
            playerSheetState.collapseImmediate()
        }
    }

    // Trigger initial non-blocking library scan when media permission is already granted
    LaunchedEffect(hasMediaPerm) {
        if (hasMediaPerm) {
            viewModel.scanLibrary(showNotification = false)
        }
    }

    // Deep-link from Music Widget -> Now Playing (or Home if nothing active)
    LaunchedEffect(pendingOpenNowPlaying) {
        if (pendingOpenNowPlaying) {
            showSettings = false
            viewModel.closeVideoSession()
            val hasTrack = playbackState.currentTrack != null || (
                WidgetStateStore.readMusicState(context).hasActiveTrack &&
                    withTimeoutOrNull(450L) {
                        viewModel.playbackState.first { it.currentTrack != null }
                    } != null
                )
            if (hasTrack) {
                playerSheetState.expand(
                    reducedMotion = reducedMotion,
                    animationSpeed = settings.animationSpeed
                )
            } else {
                selectedTabName = NavTab.HOME.name
            }
            onConsumeOpenNowPlaying()
        }
    }

    // Deep-link from Video / Music Widget -> Specific Tab (e.g., Videos or Home)
    LaunchedEffect(pendingOpenTab) {
        if (!pendingOpenTab.isNullOrBlank()) {
            showSettings = false
            playerSheetState.collapseImmediate()
            viewModel.closeVideoSession()
            val target = runCatching { NavTab.valueOf(pendingOpenTab) }.getOrNull()
            if (target != null) {
                selectedTabName = target.name
            }
            onConsumeOpenTab()
        }
    }

    // Deep-link from Video Widget ("Resume") without subscribing root shell to allVideos emissions
    LaunchedEffect(pendingResumeVideoUri) {
        if (!pendingResumeVideoUri.isNullOrBlank()) {
            val matched = viewModel.allVideos.value.firstOrNull { it.uri == pendingResumeVideoUri }
                ?: withContext(Dispatchers.IO) {
                    viewModel.db.videoItemDao().getByUri(pendingResumeVideoUri)
                }
            if (matched != null) {
                if (playbackState.isPlaying) {
                    viewModel.playback.pauseForVideoPlayback()
                }
                showSettings = false
                playerSheetState.collapseImmediate()
                viewModel.openVideoSession(
                    video = matched,
                    initialPositionOverrideMs = pendingResumeVideoPositionMs ?: matched.lastPositionMs,
                    playlistOverride = null
                )
                onConsumePendingVideoUri()
            } else {
                selectedTabName = NavTab.VIDEOS.name
                viewModel.showToast("Video is no longer available")
                onConsumePendingVideoUri()
            }
        }
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.any { it } || hasGrantedMediaPermission(context)
        hasMediaPerm = granted
        if (granted) {
            viewModel.scanLibrary(showNotification = true)
        } else {
            viewModel.showToast("Media access denied. You can also add folders via SAF.")
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val name = DocumentFile.fromTreeUri(context, treeUri)?.name
                ?: treeUri.lastPathSegment
                ?: "Selected Folder"
            viewModel.addSafScanFolder(treeUri, name)
        }
    }

    val openVideoHandler: (VideoItemEntity, Long?) -> Unit = { video, startOverride ->
        // Pause music gracefully before starting video playback
        if (playbackState.isPlaying) {
            viewModel.playback.togglePlayPause()
        }
        viewModel.openVideoSession(
            video = video,
            initialPositionOverrideMs = startOverride,
            playlistOverride = null
        )
    }

    val playVideoListHandler: (List<VideoItemEntity>) -> Unit = { videos ->
        val first = videos.firstOrNull()
        if (first != null) {
            if (playbackState.isPlaying) {
                viewModel.playback.togglePlayPause()
            }
            viewModel.openVideoSession(
                video = first,
                initialPositionOverrideMs = 0L,
                playlistOverride = videos
            )
        }
    }

    val showMiniPlayerInTab = playbackState.currentTrack != null &&
        (!settings.miniPlayerMusicOnly || selectedTab in setOf(NavTab.HOME, NavTab.MUSIC, NavTab.PLAYLISTS)) &&
        activeVideo == null &&
        !showSettings

    val isPlayerSheetActive by remember(playerSheetState) {
        derivedStateOf { playerSheetState.isExpandedOrAnimating }
    }
    val hasFullScreenSubOverlay = showSettings || showSearch || showStats || showFileManager
    val showPlayerSheet = playbackState.currentTrack != null &&
        activeVideo == null &&
        !hasFullScreenSubOverlay &&
        (showMiniPlayerInTab || isPlayerSheetActive)

    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    var measuredBottomNavHeight by remember { mutableStateOf(62.dp) }
    val navBarBottomMargin = 12.dp
    val miniPlayerNavGap = 8.dp
    val compactMiniBottomOffset = navBarBottomInset + navBarBottomMargin + measuredBottomNavHeight + miniPlayerNavGap

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("yorune_root_shell"),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerWidth = maxWidth
            val containerHeight = maxHeight
            val isExpanded = containerWidth >= 700.dp
            val isScreenReaderEnabled = rememberScreenReaderEnabled()
            val orientation = LocalConfiguration.current.orientation
            val floatingShiftPx = if (isExpanded) {
                0f
            } else {
                with(density) { (navBarBottomMargin + measuredBottomNavHeight).toPx() }
            }
            val navBarVisibility = rememberNavBarVisibility(
                enabled = settings.hideNavBarOnScroll && !isExpanded && !isScreenReaderEnabled,
                reducedMotion = reducedMotion,
                animationSpeed = settings.animationSpeed,
                floatingShiftPx = floatingShiftPx
            )

            // Always restore bar visibility on tab switches, orientation changes, and closing overlays/sheets
            LaunchedEffect(selectedTab, navBarVisibility) {
                navBarVisibility.show()
            }
            LaunchedEffect(orientation, isExpanded, navBarVisibility) {
                navBarVisibility.showImmediate()
            }
            ShowNavBarWhenModalCloses(
                isModalOpen = hasFullScreenSubOverlay ||
                    activeVideo != null ||
                    isPlayerSheetActive ||
                    availableUpdate != null,
                navBarVisibility = navBarVisibility
            )

            CompositionLocalProvider(LocalNavBarVisibility provides navBarVisibility) {
            if (isExpanded) {
                // Tablet / Foldable / Landscape Canonical NavigationRail Layout
                val contentBottom = PaddingValues(
                    bottom = navBarBottomInset + if (showMiniPlayerInTab) MINI_PLAYER_HEIGHT + 40.dp else 28.dp
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    CreamInkNavigationRail(
                        tabs = visibleTabs,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTabName = it.name }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        YoruneTabHost(
                            selectedTab = selectedTab,
                            tabOrder = visibleTabs,
                            viewModel = viewModel,
                            hasMediaPermission = hasMediaPerm,
                            onRequestMediaPermission = { mediaPermLauncher.launch(requiredMediaPermissions()) },
                            onPickSafFolder = { safFolderLauncher.launch(null) },
                            onOpenSearch = { scope ->
                                searchScope = scope
                                showSearch = true
                            },
                            onOpenSettings = { showSettings = true },
                            onOpenVideo = openVideoHandler,
                            onPlayVideoList = playVideoListHandler,
                            onSelectTab = { selectedTabName = it.name },
                            onOpenStats = { showStats = true },
                            onOpenFileManager = { showFileManager = true },
                            bottomPadding = contentBottom
                        )

                        if (showMiniPlayerInTab) {
                            BottomDockScrim(
                                height = navBarBottomInset + 12.dp + MINI_PLAYER_HEIGHT + 28.dp,
                                solidStopFraction = 0.34f,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            } else {
                // Compact Handheld Layout: Keep bottom padding stable at bar-visible max so lists never jump
                val bottomSpacer = if (showMiniPlayerInTab) {
                    compactMiniBottomOffset + MINI_PLAYER_HEIGHT + 28.dp
                } else {
                    navBarBottomInset + navBarBottomMargin + measuredBottomNavHeight + 28.dp
                }
                val scrimHeight = if (showMiniPlayerInTab) {
                    compactMiniBottomOffset + MINI_PLAYER_HEIGHT + 28.dp
                } else {
                    navBarBottomInset + navBarBottomMargin + measuredBottomNavHeight + 26.dp
                }
                val scrimHeightPx = with(density) { scrimHeight.toPx() }
                val navBarTravelPx = with(density) {
                    (measuredBottomNavHeight + navBarBottomMargin + navBarBottomInset + 16.dp).toPx()
                }
                val revealEdgeHeightPx = with(density) {
                    val extraEdge = if (!showMiniPlayerInTab && (selectedTab == NavTab.HOME || selectedTab == NavTab.MUSIC)) {
                        48.dp
                    } else {
                        24.dp
                    }
                    (navBarBottomInset + extraEdge).toPx()
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .pointerInput(navBarVisibility, revealEdgeHeightPx) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                if (navBarVisibility.isVisible || playerSheetState.isExpandedOrAnimating) {
                                    return@awaitEachGesture
                                }
                                if (down.position.y < size.height - revealEdgeHeightPx) {
                                    return@awaitEachGesture
                                }
                                var movedTooFar = false
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (!movedTooFar) {
                                            change.consume()
                                            navBarVisibility.show()
                                        }
                                        break
                                    }
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (hypot(dx, dy) > touchSlop) {
                                        movedTooFar = true
                                        break
                                    }
                                }
                            }
                        }
                ) {
                    YoruneTabHost(
                        selectedTab = selectedTab,
                        tabOrder = visibleTabs,
                        viewModel = viewModel,
                        hasMediaPermission = hasMediaPerm,
                        onRequestMediaPermission = { mediaPermLauncher.launch(requiredMediaPermissions()) },
                        onPickSafFolder = { safFolderLauncher.launch(null) },
                        onOpenSearch = { scope ->
                            searchScope = scope
                            showSearch = true
                        },
                        onOpenSettings = { showSettings = true },
                        onOpenVideo = openVideoHandler,
                        onPlayVideoList = playVideoListHandler,
                        onSelectTab = { selectedTabName = it.name },
                        onOpenStats = { showStats = true },
                        onOpenFileManager = { showFileManager = true },
                        bottomPadding = PaddingValues(bottom = bottomSpacer)
                    )

                    // Bottom background scrim behind BOTH the mini-player and the floating nav bar
                    // Animated in lockstep via graphicsLayer so no list text ever peeks through
                    BottomDockScrim(
                        height = scrimHeight,
                        solidStopFraction = if (showMiniPlayerInTab) 0.28f else 0.46f,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer {
                                val hide = navBarVisibility.hiddenFraction
                                if (showMiniPlayerInTab) {
                                    alpha = 1f
                                    translationY = hide * navBarVisibility.floatingShiftPx
                                } else {
                                    alpha = (1f - hide).coerceIn(0f, 1f)
                                    translationY = if (reducedMotion) 0f else hide * scrimHeightPx
                                }
                            }
                    )

                    val navBarInteractive = navBarVisibility.isInteractive && !isPlayerSheetActive
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val hide = navBarVisibility.hiddenFraction
                                val sheetFade = (1f - playerSheetState.progress * 2.5f).coerceIn(0f, 1f)
                                alpha = ((1f - hide) * sheetFade).coerceIn(0f, 1f)
                                translationY = if (reducedMotion) 0f else hide * navBarTravelPx
                            }
                            .then(if (navBarInteractive) Modifier else Modifier.clearAndSetSemantics {})
                    ) {
                        CreamInkBottomNavBar(
                            tabs = visibleTabs,
                            selectedTab = selectedTab,
                            reducedMotion = reducedMotion,
                            interactive = navBarInteractive,
                            onSelectTab = { selectedTabName = it.name },
                            onBarHeightMeasured = { heightPx ->
                                val dpVal = with(density) { heightPx.toDp() }
                                if (dpVal >= 48.dp) {
                                    measuredBottomNavHeight = dpVal
                                }
                            }
                        )
                    }
                }
            }

            // Full-Screen Overlays (consistent motion specs scaled by animationSpeed, simple fade in Reduced Motion)
            val enhancedTransitions = LocalYoruneExtras.current.motionScreenTransitionsOn
            val overlayEnter = if (enhancedTransitions) {
                CreamInkMotion.overlayEnterEnhanced(settings.animationSpeed)
            } else {
                CreamInkMotion.overlayEnter(settings.animationSpeed, reducedMotion)
            }
            val overlayExit = if (enhancedTransitions) {
                CreamInkMotion.overlayExitEnhanced(settings.animationSpeed)
            } else {
                CreamInkMotion.overlayExit(settings.animationSpeed, reducedMotion)
            }

            AnimatedVisibility(
                visible = showSettings,
                enter = overlayEnter,
                exit = overlayExit
            ) {
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { showSettings = false },
                    onOpenFileManager = { showFileManager = true },
                    onOpenStats = { showStats = true },
                    onPickSafFolder = { safFolderLauncher.launch(null) },
                    onExitApp = onExitApp
                )
            }

            AnimatedVisibility(
                visible = showSearch,
                enter = overlayEnter,
                exit = overlayExit
            ) {
                SearchScreen(
                    viewModel = viewModel,
                    initialScope = searchScope,
                    onOpenVideo = { video ->
                        showSearch = false
                        openVideoHandler(video, null)
                    },
                    onBack = { showSearch = false }
                )
            }

            AnimatedVisibility(
                visible = showStats,
                enter = overlayEnter,
                exit = overlayExit
            ) {
                StatsAndAchievementsScreen(
                    viewModel = viewModel,
                    onBack = { showStats = false }
                )
            }

            AnimatedVisibility(
                visible = showFileManager,
                enter = overlayEnter,
                exit = overlayExit
            ) {
                FileManagerScreen(
                    viewModel = viewModel,
                    onPickSafFolder = { safFolderLauncher.launch(null) },
                    onBack = { showFileManager = false }
                )
            }

            // Unified Draggable Player Sheet (collapsed Mini-Player <-> expanded Now Playing)
            if (showPlayerSheet) {
                val collapsedWidth: Dp
                val collapsedStartOffset: Dp
                val collapsedBottomOffset: Dp
                if (isExpanded) {
                    val railWidth = 88.dp
                    val contentPaneWidth = (containerWidth - railWidth).coerceAtLeast(240.dp)
                    collapsedWidth = (contentPaneWidth - 40.dp).coerceAtMost(520.dp).coerceAtLeast(220.dp)
                    collapsedStartOffset = railWidth + ((contentPaneWidth - collapsedWidth) / 2f).coerceAtLeast(0.dp)
                    collapsedBottomOffset = navBarBottomInset + 12.dp
                } else {
                    collapsedWidth = (containerWidth - 32.dp).coerceAtMost(460.dp).coerceAtLeast(200.dp)
                    collapsedStartOffset = ((containerWidth - collapsedWidth) / 2f).coerceAtLeast(0.dp)
                    collapsedBottomOffset = compactMiniBottomOffset
                }

                ExpandablePlayerSheet(
                    sheetState = playerSheetState,
                    viewModel = viewModel,
                    playbackState = playbackState,
                    liquidFillEnabled = settings.miniPlayerLiquidFill && !perfTier.isLowRamDevice,
                    flowStyle = settings.miniPlayerFlowStyle,
                    reducedMotion = reducedMotion,
                    animationSpeed = settings.animationSpeed,
                    containerWidth = containerWidth,
                    containerHeight = containerHeight,
                    collapsedWidth = collapsedWidth,
                    collapsedStartOffset = collapsedStartOffset,
                    collapsedBottomOffset = collapsedBottomOffset,
                    onDismissMiniPlayer = {
                        playerSheetState.collapseImmediate()
                        viewModel.dismissMiniPlayerWithUndo()
                    },
                    collapsedNavBarShiftPxProvider = {
                        if (isExpanded) 0f else navBarVisibility.hiddenFraction * navBarVisibility.floatingShiftPx
                    }
                )
            }

            activeVideo?.let { currentVideo ->
                val usingPlaylistQueue = activeVideoPlaylistOverride?.any { it.uri == currentVideo.uri } == true
                val folderSiblings = remember(
                    currentVideo.uri,
                    settings.videoSortOption,
                    activeVideoPlaylistOverride
                ) {
                    activeVideoPlaylistOverride?.takeIf { list -> list.any { it.uri == currentVideo.uri } }
                        ?: viewModel.getOrderedSiblingVideos(currentVideo)
                }
                VideoPlayerScreen(
                    video = currentVideo,
                    playlistVideos = folderSiblings,
                    initialPositionOverrideMs = activeVideoStartMs,
                    viewModel = viewModel,
                    onSelectSiblingVideo = { sibling ->
                        viewModel.selectSiblingVideoInSession(sibling)
                    },
                    onExit = {
                        viewModel.closeVideoSession()
                    },
                    isInPipMode = isInPipMode,
                    isPlaylistQueue = usingPlaylistQueue
                )
            }

            val toastEnter = if (reducedMotion) {
                fadeIn(CreamInkMotion.fadeTween(settings.animationSpeed, baseMs = 200))
            } else {
                fadeIn(CreamInkMotion.fadeTween(settings.animationSpeed, baseMs = 200)) +
                    slideInVertically(CreamInkMotion.movementSpring(settings.animationSpeed)) { it / 2 }
            }
            val toastExit = if (reducedMotion) {
                fadeOut(CreamInkMotion.fadeTween(settings.animationSpeed, baseMs = 180))
            } else {
                fadeOut(CreamInkMotion.fadeTween(settings.animationSpeed, baseMs = 180)) +
                    slideOutVertically(CreamInkMotion.movementSpring(settings.animationSpeed)) { it / 2 }
            }

            // "Playback stopped" + 5s Undo Snackbar (shown after swiping down the mini-player)
            AnimatedVisibility(
                visible = stoppedSnackbar != null && activeVideo == null && !showSettings && !isInPipMode,
                enter = toastEnter,
                exit = toastExit,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (isExpanded) 24.dp else navBarBottomMargin + measuredBottomNavHeight + 12.dp
                    )
                    .offset {
                        val shift = if (isExpanded) 0f else navBarVisibility.hiddenFraction * navBarVisibility.floatingShiftPx
                        IntOffset(0, shift.roundToInt())
                    }
                    .widthIn(max = 460.dp)
            ) {
                stoppedSnackbar?.let {
                    CreamInkActionSnackbar(
                        message = stringResource(id = R.string.snackbar_playback_stopped),
                        actionLabel = stringResource(id = R.string.snackbar_action_undo),
                        onActionClick = { viewModel.undoStoppedPlayback() },
                        actionTestTag = "playback_stopped_undo_button",
                        modifier = Modifier.testTag("playback_stopped_snackbar")
                    )
                }
            }

            // Floating Cream Ink Pill Toast
            AnimatedVisibility(
                visible = toastMessage != null && stoppedSnackbar == null && !isInPipMode,
                enter = toastEnter,
                exit = toastExit,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        bottom = when {
                            activeVideo != null || isPlayerSheetActive || showSettings -> 32.dp
                            showMiniPlayerInTab -> if (isExpanded) 96.dp else navBarBottomMargin + measuredBottomNavHeight + miniPlayerNavGap + MINI_PLAYER_HEIGHT + 14.dp
                            else -> if (isExpanded) 28.dp else navBarBottomMargin + measuredBottomNavHeight + 14.dp
                        }
                    )
                    .offset {
                        val shift = if (!isExpanded && activeVideo == null && !isPlayerSheetActive && !showSettings) {
                            navBarVisibility.hiddenFraction * navBarVisibility.floatingShiftPx
                        } else {
                            0f
                        }
                        IntOffset(0, shift.roundToInt())
                    }
            ) {
                toastMessage?.let { msg ->
                    CreamInkToast(message = msg)
                }
            }
            }
        }
    }

    // GitHub Releases Update Popup Dialog
    availableUpdate?.let { release ->
        GitHubUpdateDialog(
            release = release,
            onDownloadApk = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
                viewModel.clearUpdateDialog()
            },
            onOpenReleasePage = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
                viewModel.clearUpdateDialog()
            },
            onRemindLater = { viewModel.dismissUpdateForOneWeek() },
            onDismiss = { viewModel.clearUpdateDialog() }
        )
    }
}

@Composable
private fun YoruneTabHost(
    selectedTab: NavTab,
    viewModel: YoruneViewModel,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onPickSafFolder: () -> Unit,
    onOpenSearch: (SearchScope) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVideo: (VideoItemEntity, Long?) -> Unit,
    onPlayVideoList: (List<VideoItemEntity>) -> Unit,
    onSelectTab: (NavTab) -> Unit,
    onOpenStats: () -> Unit,
    onOpenFileManager: () -> Unit,
    bottomPadding: PaddingValues,
    tabOrder: List<NavTab> = NavTab.entries
) {
    val extras = LocalYoruneExtras.current
    val enhancedTransitions = extras.motionScreenTransitionsOn
    val saveableStateHolder = rememberSaveableStateHolder()

    // SaveableStateProvider preserves scroll positions and tab sub-states across tab switches
    // while AnimatedContent keeps inactive tabs from collecting flows and smoothly crossfades.
    AnimatedContent(
        targetState = selectedTab,
        transitionSpec = {
            if (enhancedTransitions) {
                val oldIdx = tabOrder.indexOf(initialState).let { if (it >= 0) it else initialState.ordinal }
                val newIdx = tabOrder.indexOf(targetState).let { if (it >= 0) it else targetState.ordinal }
                val directionSign = newIdx.compareTo(oldIdx)
                CreamInkMotion.tabTransformEnhanced(
                    directionSign = directionSign,
                    animationSpeed = extras.animationSpeed
                )
            } else {
                CreamInkMotion.tabTransform(extras.animationSpeed)
            }
        },
        label = "yorune_tab_host"
    ) { tab ->
        saveableStateHolder.SaveableStateProvider(key = tab.route) {
            when (tab) {
                NavTab.HOME -> HomeScreen(
                    viewModel = viewModel,
                    hasMediaPermission = hasMediaPermission,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onPickSafFolder = onPickSafFolder,
                    onOpenSearch = { onOpenSearch(SearchScope.UNIFIED) },
                    onOpenSettings = onOpenSettings,
                    onOpenVideo = { video -> onOpenVideo(video, null) },
                    onOpenMusicTab = { onSelectTab(NavTab.MUSIC) },
                    onOpenVideosTab = { onSelectTab(NavTab.VIDEOS) },
                    onOpenPlaylistsTab = { onSelectTab(NavTab.PLAYLISTS) },
                    onOpenStats = onOpenStats,
                    onOpenFileManager = onOpenFileManager,
                    bottomContentPadding = bottomPadding
                )

                NavTab.MUSIC -> MusicLibraryScreen(
                    viewModel = viewModel,
                    onOpenSearch = { onOpenSearch(SearchScope.MUSIC) },
                    onOpenSettings = onOpenSettings,
                    onOpenPlaylistsTab = { onSelectTab(NavTab.PLAYLISTS) },
                    onPickSafFolder = onPickSafFolder,
                    bottomPadding = bottomPadding
                )

                NavTab.VIDEOS -> VideoLibraryScreen(
                    viewModel = viewModel,
                    onOpenVideo = onOpenVideo,
                    onPlayVideoList = onPlayVideoList,
                    onOpenSearch = { onOpenSearch(SearchScope.VIDEO) },
                    onOpenSettings = onOpenSettings,
                    onPickSafFolder = onPickSafFolder,
                    bottomPadding = bottomPadding
                )

                NavTab.PLAYLISTS -> PlaylistsScreen(
                    viewModel = viewModel,
                    onOpenSearch = { onOpenSearch(SearchScope.MUSIC) },
                    onOpenSettings = onOpenSettings,
                    bottomPadding = bottomPadding
                )
            }
        }
    }
}

@Composable
private fun BottomDockScrim(
    height: Dp,
    solidStopFraction: Float,
    modifier: Modifier = Modifier
) {
    val bg = LocalYoruneColors.current.background
    val extras = LocalYoruneExtras.current
    val solidStop = solidStopFraction.coerceIn(0.15f, 0.7f)
    val midStop = (solidStop * 0.55f).coerceIn(0.05f, solidStop - 0.05f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                if (!extras.enableComplexAnimations) {
                    val translucent = bg.copy(alpha = 0.92f)
                    onDrawBehind { drawRect(color = translucent) }
                } else {
                    val brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to bg.copy(alpha = 0f),
                            midStop to bg.copy(alpha = 0.78f),
                            solidStop to bg,
                            1.0f to bg
                        )
                    )
                    onDrawBehind { drawRect(brush = brush) }
                }
            }
            .testTag("bottom_dock_scrim")
    )
}

@Composable
private fun CreamInkBottomNavBar(
    tabs: List<NavTab>,
    selectedTab: NavTab,
    reducedMotion: Boolean,
    interactive: Boolean = true,
    onSelectTab: (NavTab) -> Unit,
    onBarHeightMeasured: (Int) -> Unit = {}
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val barInnerPadding = 6.dp
    val barShape = MaterialTheme.shapes.extraLarge
    val pillShape = RoundedCornerShape((extras.modalRadius - barInnerPadding).coerceAtLeast(0.dp))
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = colors.cardSurface,
            contentColor = colors.onSurface,
            shape = barShape,
            shadowElevation = if (extras.enableShadows) 8.dp else 0.dp,
            tonalElevation = 0.dp,
            border = creamInkModalBorder(),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .onSizeChanged { size -> onBarHeightMeasured(size.height) }
                .testTag("cream_ink_bottom_nav")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = barInnerPadding, vertical = barInnerPadding),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Equal fixed weight slots prevent layout thrashing across neighbors on tab switches;
                // active pill scale/alpha and tint animate purely in graphicsLayer/draw phase.
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val activeProgress = animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = if (reducedMotion) {
                            CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 180)
                        } else {
                            CreamInkMotion.movementSpring(extras.animationSpeed)
                        },
                        label = "nav_pill_active_${tab.route}"
                    )
                    val targetIconTint = if (isSelected) primaryColor else onSurfaceVariant
                    val iconTint by animateColorAsState(
                        targetValue = targetIconTint,
                        animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, baseMs = 200),
                        label = "nav_icon_tint_${tab.route}"
                    )
                    val tabLabel = navLabelFor(tab)
                    val tabDescription = navContentDescriptionFor(tab)
                    val tabInteractionSource = remember(tab) { MutableInteractionSource() }
                    val allowHop = !reducedMotion && extras.enableComplexAnimations && !extras.isLowPerformance
                    val hopPx = with(LocalDensity.current) { 4.dp.toPx() }
                    val hopOffsetY = remember(tab) { Animatable(0f) }
                    val hopScale = remember(tab) { Animatable(1f) }
                    var wasSelected by remember(tab) { mutableStateOf(isSelected) }

                    LaunchedEffect(isSelected, allowHop, extras.animationSpeed, hopPx) {
                        val becameSelected = !wasSelected && isSelected
                        wasSelected = isSelected
                        if (!allowHop) {
                            hopOffsetY.snapTo(0f)
                            hopScale.snapTo(1f)
                            return@LaunchedEffect
                        }
                        if (becameSelected) {
                            val hopSpec = CreamInkMotion.navHopSpring(extras.animationSpeed)
                            hopOffsetY.snapTo(-hopPx)
                            hopScale.snapTo(1.15f)
                            launch { hopOffsetY.animateTo(0f, hopSpec) }
                            hopScale.animateTo(1f, hopSpec)
                        } else if (!isSelected) {
                            hopOffsetY.snapTo(0f)
                            hopScale.snapTo(1f)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(pillShape)
                            .then(
                                if (interactive) {
                                    Modifier.selectable(
                                        selected = isSelected,
                                        interactionSource = tabInteractionSource,
                                        indication = LocalIndication.current,
                                        onClick = { onSelectTab(tab) },
                                        role = Role.Tab
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .semantics {
                                contentDescription = tabDescription
                            }
                            .testTag("nav_tab_${tab.route}"),
                        contentAlignment = Alignment.Center
                    ) {
                        // Active pill backdrop animated purely via graphicsLayer
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    val p = activeProgress.value.coerceIn(0f, 1f)
                                    alpha = p
                                    val s = if (reducedMotion) 1f else 0.90f + 0.10f * p
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(pillShape)
                                .background(primaryContainer)
                                .border(
                                    width = 0.8.dp,
                                    color = primaryColor.copy(alpha = 0.30f),
                                    shape = pillShape
                                )
                        )

                        Column(
                            modifier = Modifier
                                .yorunePressScale(tabInteractionSource, pressedScale = 0.92f)
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = navIconFor(tab),
                                contentDescription = if (isSelected) null else tabDescription,
                                tint = if (reducedMotion) targetIconTint else iconTint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        if (!reducedMotion) {
                                            val s = (1f + 0.06f * activeProgress.value.coerceIn(0f, 1f)) *
                                                (if (allowHop) hopScale.value else 1f)
                                            scaleX = s
                                            scaleY = s
                                            if (allowHop) {
                                                translationY = hopOffsetY.value
                                            }
                                        }
                                    }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) onPrimaryContainer else onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .graphicsLayer {
                                        val p = activeProgress.value.coerceIn(0f, 1f)
                                        alpha = p
                                        scaleX = if (reducedMotion) 1f else 0.4f + 0.6f * p
                                    }
                            ) {
                                CreamInkBrushStroke(width = 20.dp, height = 2.5.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreamInkNavigationRail(
    tabs: List<NavTab>,
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    Column(
        modifier = Modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(colors.surface)
            .border(1.dp, colors.outlineSubtle)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 16.dp, horizontal = 8.dp)
            .testTag("cream_ink_nav_rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val notchShape = RoundedCornerShape(extras.smallRadius)
            val tabLabel = navLabelFor(tab)
            val tabDescription = navContentDescriptionFor(tab)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(notchShape)
                    .then(
                        if (isSelected) {
                            Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), notchShape)
                        } else Modifier
                    )
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelectTab(tab) },
                        role = Role.Tab
                    )
                    .semantics {
                        contentDescription = tabDescription
                    }
                    .padding(vertical = 8.dp, horizontal = 4.dp)
                    .testTag("rail_tab_${tab.route}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = navIconFor(tab),
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = tabLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isSelected) {
                    Spacer(modifier = Modifier.height(3.dp))
                    CreamInkBrushStroke(width = 24.dp, height = 3.dp)
                }
            }
        }
    }
}

@Composable
private fun GitHubUpdateDialog(
    release: AvailableRelease,
    onDownloadApk: (String) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onRemindLater: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val dialogShape = RoundedCornerShape(extras.modalRadius)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
        shape = dialogShape,
        containerColor = colors.cardSurface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Column {
                Text(
                    text = "Update Available · ${release.versionTag}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (release.publishedAt.isNotBlank()) {
                    Text(
                        text = "Released ${release.publishedAt}" +
                            if (release.apkSizeBytes > 0L) " · APK ${formatFileSize(release.apkSizeBytes)}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = release.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = release.changelog,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.outlineSubtle)

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (release.apkDownloadUrl != null) {
                        Button(
                            onClick = { onDownloadApk(release.apkDownloadUrl) },
                            colors = yoruneButtonColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_update_download_apk")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel(text = "Download APK")
                        }
                        OutlinedButton(
                            onClick = { onOpenReleasePage(release.releasePageUrl) },
                            colors = yoruneOutlinedButtonColors(),
                            border = yoruneOutlinedButtonBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_update_open_release")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel(text = "Open Releases Page")
                        }
                    } else {
                        Button(
                            onClick = { onOpenReleasePage(release.releasePageUrl) },
                            colors = yoruneButtonColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_update_open_release")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel(text = "Open Releases Page")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onRemindLater,
                colors = yoruneTextButtonColors(),
                modifier = Modifier.testTag("btn_update_remind_week")
            ) {
                CreamInkButtonLabel(text = "Remind Later")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = yoruneTextButtonColors()
            ) {
                CreamInkButtonLabel(text = "Close")
            }
        }
    )
}
