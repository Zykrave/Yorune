package com.zykrave.yorune.ui.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.LyricsDisplayMode
import com.zykrave.yorune.data.local.LyricsEntity
import com.zykrave.yorune.data.local.PerformanceMode
import com.zykrave.yorune.data.local.PlayerLayoutStyle
import com.zykrave.yorune.data.media.LrclibClient
import com.zykrave.yorune.data.media.LrclibManualSearchResult
import com.zykrave.yorune.data.media.LrclibSearchEntry
import com.zykrave.yorune.data.media.LyricLine
import com.zykrave.yorune.data.media.LyricsParser
import com.zykrave.yorune.data.media.LyricsSourcePriority
import com.zykrave.yorune.data.media.SuggestedLyricsFolder
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToLong
import com.zykrave.yorune.ui.settings.OnlineLyricsConsentDialog
import com.zykrave.yorune.playback.EqualizerController
import com.zykrave.yorune.playback.RepeatMode
import com.zykrave.yorune.ui.common.CreamInkAudioQualityBadge
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.EqualizerResponseCurveAndFaders
import com.zykrave.yorune.ui.common.EqualizerToneCards
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.common.formatAudioSpecsLabel
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.isHdAudioTrack
import com.zykrave.yorune.ui.theme.CreamInkAdaptiveButtonRow
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkSegmentedButtonBar
import com.zykrave.yorune.ui.theme.CreamInkSegmentedButtonItem
import com.zykrave.yorune.ui.theme.CreamInkChipMinHeight
import com.zykrave.yorune.ui.theme.CreamInkHeroOverlayIconButton
import com.zykrave.yorune.ui.theme.CreamInkHeroStatusBarEffect
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.CreamInkPlayIconPlate
import com.zykrave.yorune.ui.theme.CreamInkSparkleMark
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.CreamInkTopBarIconPlate
import com.zykrave.yorune.ui.theme.CreamInkVerticalEdgeLabel
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneAnimatedRepeatIcon
import com.zykrave.yorune.ui.theme.YoruneAnimatedShuffleIcon
import com.zykrave.yorune.ui.theme.YoruneFavoriteIcon
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkModalBorder
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneFilterChipBorder
import com.zykrave.yorune.ui.theme.yoruneFilterChipColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneMenuItemColors
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yorunePlayerReveal
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneSliderColors
import com.zykrave.yorune.ui.theme.yoruneSwitchColors
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: YoruneViewModel,
    onCollapse: () -> Unit,
    isVisible: Boolean = true,
    isExpandedForStatusBar: Boolean = isVisible,
    handleBack: Boolean = true,
    headerDragModifierProvider: @Composable (canStartCollapse: () -> Boolean) -> Modifier = { Modifier },
    artworkDragModifierProvider: @Composable (canStartCollapse: () -> Boolean) -> Modifier = { Modifier },
    lyricsNestedScrollConnection: NestedScrollConnection? = null,
    sheetProgress: () -> Float = { 1f }
) {
    if (handleBack) {
        BackHandler(onBack = onCollapse)
    }

    val context = LocalContext.current
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val perfTier by viewModel.performanceTier.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val profiles by viewModel.playbackProfiles.collectAsStateWithLifecycle()

    val currentTrack = playbackState.currentTrack
    val liveTrackFlow = remember(currentTrack?.uri) {
        currentTrack?.uri?.let { viewModel.observeTrackByUri(it) }
    }
    val liveTrack = liveTrackFlow?.collectAsStateWithLifecycle(initialValue = currentTrack)?.value ?: currentTrack
    val lyricsFlow = remember(liveTrack?.uri) {
        liveTrack?.uri?.let { viewModel.observeLyrics(it) }
    }
    val lyricsEntity = lyricsFlow?.collectAsStateWithLifecycle(initialValue = null)?.value
    val parsedLyrics = remember(lyricsEntity?.rawLrc) { LyricsParser.parse(lyricsEntity?.rawLrc.orEmpty()) }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var manualSearchTarget by remember { mutableStateOf<AudioTrackEntity?>(null) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showLayoutSheet by remember { mutableStateOf(false) }
    var showAnimationStylesSheet by remember { mutableStateOf(false) }
    var showAudioOutputDialog by remember { mutableStateOf(false) }
    var fallbackLocationPath by remember { mutableStateOf<String?>(null) }
    var pendingCoverTrack by remember { mutableStateOf<AudioTrackEntity?>(null) }
    val customCoverVersion by viewModel.customCoverVersion.collectAsStateWithLifecycle()
    val hasCustomCoverForLiveTrack = remember(liveTrack?.uri, customCoverVersion) {
        liveTrack?.let { viewModel.customCoverStore.hasCustomCover(it) } == true
    }
    val pickCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        val target = pendingCoverTrack
        pendingCoverTrack = null
        if (pickedUri != null && target != null) {
            viewModel.setCustomCover(target, pickedUri)
        }
    }

    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val playerMotionOn = extras.motionPlayerOn
    val topBarRevealModifier = if (playerMotionOn) {
        Modifier.yorunePlayerReveal(progress = sheetProgress, start = 0.20f, end = 0.50f, rise = 8.dp)
    } else {
        Modifier
    }
    val artworkRevealModifier = if (playerMotionOn) {
        Modifier.yorunePlayerReveal(progress = sheetProgress, start = 0.15f, end = 0.60f, rise = 20.dp, startScale = 0.88f)
    } else {
        Modifier
    }
    val titleRevealModifier = if (playerMotionOn) {
        Modifier.yorunePlayerReveal(progress = sheetProgress, start = 0.30f, end = 0.65f, rise = 14.dp)
    } else {
        Modifier
    }
    val progressRevealModifier = if (playerMotionOn) {
        Modifier.yorunePlayerReveal(progress = sheetProgress, start = 0.38f, end = 0.72f, rise = 12.dp)
    } else {
        Modifier
    }
    val controlRevealModifier = if (playerMotionOn) {
        Modifier.yorunePlayerReveal(progress = sheetProgress, start = 0.45f, end = 0.80f, rise = 14.dp)
    } else {
        Modifier
    }
    val bottomActionsRevealModifier = if (playerMotionOn) {
        Modifier.yorunePlayerReveal(progress = sheetProgress, start = 0.55f, end = 0.90f, rise = 10.dp)
    } else {
        Modifier
    }
    val triggerHaptic = rememberCreamInkHaptic()
    val accent = MaterialTheme.colorScheme.primary
    val ambientGlowColor by viewModel.ambientGlowColor.collectAsStateWithLifecycle()
    val isLowPerformance = perfTier.tier == PerformanceMode.LOW || settings.lowRamMode
    val resolvedDurationMs = playbackState.durationMs.takeIf { it > 0L } ?: liveTrack?.durationMs ?: 0L
    val isLyricsFirstMode = settings.playerLayout == PlayerLayoutStyle.LYRICS_FIRST && parsedLyrics.isNotEmpty()
    val isSidePeekMode = settings.playerLayout == PlayerLayoutStyle.SIDE_PEEK
    val isVinylNightMode = settings.playerLayout == PlayerLayoutStyle.VINYL_NIGHT
    val isFullBleedMode = settings.playerLayout == PlayerLayoutStyle.FULL_BLEED
    val isJapanesePosterMode = settings.playerLayout == PlayerLayoutStyle.JAPANESE_POSTER
    val isStackedCardsMode = settings.playerLayout == PlayerLayoutStyle.STACKED_CARDS
    val isCurvedPillMode = settings.playerLayout == PlayerLayoutStyle.CURVED_PILL

    // Ensure status bar icons stay light & legible over the dark top hero scrim on any artwork
    CreamInkHeroStatusBarEffect(active = isExpandedForStatusBar && !isLyricsFirstMode && !isSidePeekMode && !isVinylNightMode && !isJapanesePosterMode)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullBleedMode) Color(0xFF080A12) else colors.background)
            .then(if (!isFullBleedMode) Modifier.navigationBarsPadding() else Modifier)
            .testTag("now_playing_screen")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerMaxHeight = maxHeight
            val isCompactHeight = containerMaxHeight < 680.dp
            val artHeightRatio = when (settings.playerLayout) {
                PlayerLayoutStyle.ARTWORK_FOCUS -> if (isCompactHeight) 0.48f else 0.52f
                PlayerLayoutStyle.COMPACT_STUDIO -> if (isCompactHeight) 0.36f else 0.40f
                PlayerLayoutStyle.SIDE_PEEK -> if (isCompactHeight) 0.36f else 0.43f
                PlayerLayoutStyle.VINYL_NIGHT -> if (isCompactHeight) 0.36f else 0.44f
                PlayerLayoutStyle.JAPANESE_POSTER -> if (isCompactHeight) 0.36f else 0.44f
                PlayerLayoutStyle.CURVED_PILL -> if (isCompactHeight) 0.48f else 0.54f
                else -> if (isCompactHeight) 0.43f else 0.47f
            }
            val heroArtHeight = when {
                isJapanesePosterMode -> (maxHeight * artHeightRatio).coerceIn(200.dp, 360.dp)
                isSidePeekMode || isVinylNightMode -> (maxHeight * artHeightRatio).coerceIn(210.dp, 360.dp)
                isCurvedPillMode -> (maxHeight * artHeightRatio).coerceIn(280.dp, 470.dp)
                else -> (maxHeight * artHeightRatio).coerceIn(250.dp, 430.dp)
            }
            val sectionGap = if (isCompactHeight) 12.dp else 16.dp
            val contentWidthModifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 24.dp)

            val scrollState = rememberScrollState()
            val anySubSheetOpen = showQueueSheet || showEqSheet || showLyricsSheet || manualSearchTarget != null ||
                showSpeedSheet || showSleepSheet || showLayoutSheet || showAnimationStylesSheet || showAudioOutputDialog || showMoreMenu
            val canStartCollapse = { scrollState.value == 0 && !anySubSheetOpen }
            val headerDragModifier = headerDragModifierProvider(canStartCollapse)
            val artworkDragModifier = artworkDragModifierProvider(canStartCollapse)
            val dragHandleCd = stringResource(id = R.string.cd_player_drag_handle)

            val bodyPrimaryColor = if (isFullBleedMode) Color.White else MaterialTheme.colorScheme.onBackground
            val bodySecondaryColor = if (isFullBleedMode) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
            val bodyMutedColor = if (isFullBleedMode) Color.White.copy(alpha = 0.74f) else colors.mutedText
            val bodyActionIconColor = if (isFullBleedMode) Color.White else colors.onSurface
            val bodyTrackColorOverride = if (isFullBleedMode) Color.White.copy(alpha = 0.28f) else null
            val bodyLabelColorOverride = if (isFullBleedMode) Color.White.copy(alpha = 0.78f) else null

            if (isFullBleedMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(artworkDragModifier)
                        .testTag("now_playing_artwork_drag_zone")
                ) {
                    Box(modifier = Modifier.fillMaxSize().then(artworkRevealModifier)) {
                        NowPlayingArtworkPager(
                            previousTrack = playbackState.previousTrack,
                            currentTrack = liveTrack,
                            nextTrack = playbackState.nextTrack,
                            currentQueueIndex = playbackState.currentIndex,
                            isPlaying = playbackState.isPlaying,
                            isVisible = isVisible,
                            playerLayout = settings.playerLayout,
                            artworkRotation = false,
                            reducedMotion = settings.reducedMotion,
                            isLowPerformance = isLowPerformance,
                            enableBlur = perfTier.enableBlur,
                            maxArtworkPx = perfTier.maxArtworkPx,
                            maxArtHeightDp = containerMaxHeight,
                            immersiveHero = true,
                            parallaxEnabled = false,
                            swipeToSkipEnabled = settings.swipeArtworkToSkip,
                            parallaxOffsetPx = { 0f },
                            onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                            onSeekBy = { deltaMs -> viewModel.playback.seekBy(deltaMs) },
                            onSwipeToNext = { viewModel.playback.skipToNextTrack() },
                            onSwipeToPrevious = { viewModel.playback.skipToPreviousTrack() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Short top scrim so header controls stay readable on bright covers
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .align(Alignment.TopCenter)
                            .drawWithCache {
                                val brush = Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.58f),
                                    0.6f to Color.Black.copy(alpha = 0.24f),
                                    1.0f to Color.Transparent
                                )
                                onDrawBehind { drawRect(brush = brush) }
                            }
                    )

                    // Strong bottom gradient scrim covering the lower half where text and controls sit
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.64f)
                            .align(Alignment.BottomCenter)
                            .drawWithCache {
                                val brush = Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.35f to Color.Black.copy(alpha = 0.62f),
                                    0.72f to Color.Black.copy(alpha = 0.86f),
                                    1.0f to Color.Black.copy(alpha = 0.94f)
                                )
                                onDrawBehind { drawRect(brush = brush) }
                            }
                    )
                }
            }

            val navBarBottomPadding = if (isFullBleedMode) {
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            } else {
                0.dp
            }
            val scrollContentMinHeight = (containerMaxHeight - navBarBottomPadding).coerceAtLeast(0.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isFullBleedMode) Modifier.navigationBarsPadding() else Modifier)
                    .then(
                        if (!anySubSheetOpen && lyricsNestedScrollConnection != null) {
                            Modifier.nestedScroll(lyricsNestedScrollConnection)
                        } else {
                            Modifier
                        }
                    )
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = scrollContentMinHeight)
                        .padding(bottom = if (isCompactHeight) 8.dp else 16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Group 1: Header + Artwork + optional LyricsBelowArtworkStrip
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                if (isFullBleedMode) {
                    Column(
                        modifier = topBarRevealModifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 4.dp)
                            .then(headerDragModifier)
                            .testTag("now_playing_header_drag_zone"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(extras.smallRadius))
                                .background(Color.White.copy(alpha = 0.45f))
                                .semantics { contentDescription = dragHandleCd }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp)
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CreamInkHeroOverlayIconButton(
                                icon = YoruneIcons.KeyboardArrowDown,
                                contentDescription = "Collapse player",
                                onClick = onCollapse,
                                motion = YoruneIconMotion.BOUNCE,
                                modifier = Modifier.testTag("now_playing_collapse")
                            )
                            Text(
                                text = playbackState.activeAudioOutput,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Box {
                                CreamInkHeroOverlayIconButton(
                                    icon = YoruneIcons.MoreVert,
                                    contentDescription = "More options",
                                    onClick = { showMoreMenu = true },
                                    motion = YoruneIconMotion.BOUNCE,
                                    modifier = Modifier.testTag("now_playing_more")
                                )
                                NowPlayingOverflowMenu(
                                    expanded = showMoreMenu,
                                    onDismiss = { showMoreMenu = false },
                                    currentLayout = settings.playerLayout,
                                    liveTrack = liveTrack,
                                    hasCustomCover = hasCustomCoverForLiveTrack,
                                    showOpenFileLocation = settings.showOpenFileLocation,
                                    onOpenLayoutPicker = { showLayoutSheet = true },
                                    onOpenAnimationStyles = { showAnimationStylesSheet = true },
                                    onOpenAudioOutput = { showAudioOutputDialog = true },
                                    onShareTrack = { track ->
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    viewModel.fileManager.buildShareIntent(Uri.parse(track.uri), track.mimeType),
                                                    "Share Track"
                                                )
                                            )
                                        }
                                    },
                                    onChangeCover = { track ->
                                        pendingCoverTrack = track
                                        pickCoverLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveCustomCover = { track ->
                                        viewModel.removeCustomCover(track)
                                    },
                                    onOpenFileLocation = { track ->
                                        openTrackFolderOrFallback(
                                            context = context,
                                            viewModel = viewModel,
                                            track = track,
                                            onFallback = { fallbackLocationPath = it }
                                        )
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f, fill = true))
                } else if (isLyricsFirstMode) {
                    // Lyrics-First Layout: status-bar-padded solid header + scrollable lyrics card
                    Column(
                        modifier = topBarRevealModifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 4.dp)
                            .then(headerDragModifier)
                            .testTag("now_playing_header_drag_zone"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(extras.smallRadius))
                                .background(colors.hairline)
                                .semantics { contentDescription = dragHandleCd }
                        )
                        Row(
                            modifier = contentWidthModifier,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CreamInkBackIconPlate(
                                onClick = onCollapse,
                                icon = YoruneIcons.KeyboardArrowDown,
                                contentDescription = "Collapse player",
                                motion = YoruneIconMotion.BOUNCE,
                                modifier = Modifier.testTag("now_playing_collapse")
                            )
                            Text(
                                text = playbackState.activeAudioOutput,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box {
                                CreamInkTopBarIconPlate(
                                    icon = YoruneIcons.MoreVert,
                                    contentDescription = "More options",
                                    onClick = { showMoreMenu = true },
                                    tint = colors.onBackground,
                                    motion = YoruneIconMotion.BOUNCE,
                                    modifier = Modifier.testTag("now_playing_more")
                                )
                                NowPlayingOverflowMenu(
                                    expanded = showMoreMenu,
                                    onDismiss = { showMoreMenu = false },
                                    currentLayout = settings.playerLayout,
                                    liveTrack = liveTrack,
                                    hasCustomCover = hasCustomCoverForLiveTrack,
                                    showOpenFileLocation = settings.showOpenFileLocation,
                                    onOpenLayoutPicker = { showLayoutSheet = true },
                                    onOpenAnimationStyles = { showAnimationStylesSheet = true },
                                    onOpenAudioOutput = { showAudioOutputDialog = true },
                                    onShareTrack = { track ->
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    viewModel.fileManager.buildShareIntent(Uri.parse(track.uri), track.mimeType),
                                                    "Share Track"
                                                )
                                            )
                                        }
                                    },
                                    onChangeCover = { track ->
                                        pendingCoverTrack = track
                                        pickCoverLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveCustomCover = { track ->
                                        viewModel.removeCustomCover(track)
                                    },
                                    onOpenFileLocation = { track ->
                                        openTrackFolderOrFallback(
                                            context = context,
                                            viewModel = viewModel,
                                            track = track,
                                            onFallback = { fallbackLocationPath = it }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

                    Box(modifier = Modifier.fillMaxWidth()) {
                        LyricsFirstCard(
                            parsedLyrics = parsedLyrics,
                            positionMsFlow = viewModel.playbackPositionMs,
                            isVisible = isVisible,
                            offsetMs = lyricsEntity?.offsetMs ?: 0L,
                            accent = accent,
                            cardHeight = heroArtHeight - 40.dp,
                            nestedScrollConnection = null,
                            onSeekTo = { ms ->
                                triggerHaptic()
                                viewModel.playback.seekTo(ms)
                            },
                            modifier = contentWidthModifier.align(Alignment.Center)
                        )
                        CreamInkVerticalEdgeLabel(
                            text = "NOW PLAYING",
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 6.dp)
                        )
                    }
                } else if (isSidePeekMode || isVinylNightMode || isJapanesePosterMode) {
                    Column(
                        modifier = topBarRevealModifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 4.dp)
                            .then(headerDragModifier)
                            .testTag("now_playing_header_drag_zone"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(extras.smallRadius))
                                .background(colors.hairline)
                                .semantics { contentDescription = dragHandleCd }
                        )
                        Row(
                            modifier = contentWidthModifier,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CreamInkBackIconPlate(
                                onClick = onCollapse,
                                icon = YoruneIcons.KeyboardArrowDown,
                                contentDescription = "Collapse player",
                                motion = YoruneIconMotion.BOUNCE,
                                modifier = Modifier.testTag("now_playing_collapse")
                            )
                            Text(
                                text = playbackState.activeAudioOutput,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box {
                                CreamInkTopBarIconPlate(
                                    icon = YoruneIcons.MoreVert,
                                    contentDescription = "More options",
                                    onClick = { showMoreMenu = true },
                                    tint = colors.onBackground,
                                    motion = YoruneIconMotion.BOUNCE,
                                    modifier = Modifier.testTag("now_playing_more")
                                )
                                NowPlayingOverflowMenu(
                                    expanded = showMoreMenu,
                                    onDismiss = { showMoreMenu = false },
                                    currentLayout = settings.playerLayout,
                                    liveTrack = liveTrack,
                                    hasCustomCover = hasCustomCoverForLiveTrack,
                                    showOpenFileLocation = settings.showOpenFileLocation,
                                    onOpenLayoutPicker = { showLayoutSheet = true },
                                    onOpenAnimationStyles = { showAnimationStylesSheet = true },
                                    onOpenAudioOutput = { showAudioOutputDialog = true },
                                    onShareTrack = { track ->
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    viewModel.fileManager.buildShareIntent(Uri.parse(track.uri), track.mimeType),
                                                    "Share Track"
                                                )
                                            )
                                        }
                                    },
                                    onChangeCover = { track ->
                                        pendingCoverTrack = track
                                        pickCoverLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveCustomCover = { track ->
                                        viewModel.removeCustomCover(track)
                                    },
                                    onOpenFileLocation = { track ->
                                        openTrackFolderOrFallback(
                                            context = context,
                                            viewModel = viewModel,
                                            track = track,
                                            onFallback = { fallbackLocationPath = it }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 14.dp))

                    if (isJapanesePosterMode) {
                        val frameShape = RoundedCornerShape(extras.cardRadius)
                        val innerArtHeight = (heroArtHeight - 24.dp).coerceAtLeast(150.dp)
                        Column(
                            modifier = artworkRevealModifier
                                .fillMaxWidth(0.82f)
                                .widthIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (settings.ambientGlow) {
                                    AmbientWaveGlow(
                                        enabled = true,
                                        isPlaying = playbackState.isPlaying,
                                        isVisible = isVisible,
                                        shape = AmbientGlowShape.ROUNDED_RECT,
                                        cornerRadius = extras.cardRadius,
                                        glowColor = ambientGlowColor ?: accent,
                                        reducedMotion = settings.reducedMotion,
                                        isLowPerformance = isLowPerformance || !extras.enableComplexAnimations,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(frameShape)
                                        .background(colors.cardSurface)
                                        .border(1.dp, colors.outlineStrong.copy(alpha = 0.45f), frameShape)
                                        .padding(12.dp)
                                ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(innerArtHeight),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = (liveTrack?.title ?: "No Track Selected").uppercase(),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                letterSpacing = 2.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .clearAndSetSemantics {}
                                                .layout { measurable, constraints ->
                                                    val swapped = constraints.copy(
                                                        minWidth = constraints.minHeight,
                                                        maxWidth = constraints.maxHeight,
                                                        minHeight = constraints.minWidth,
                                                        maxHeight = constraints.maxWidth
                                                    )
                                                    val placeable = measurable.measure(swapped)
                                                    layout(placeable.height, placeable.width) {
                                                        placeable.placeRelative(
                                                            x = (placeable.height - placeable.width) / 2,
                                                            y = (placeable.width - placeable.height) / 2
                                                        )
                                                    }
                                                }
                                                .graphicsLayer { rotationZ = -90f }
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(innerArtHeight)
                                            .then(artworkDragModifier)
                                            .testTag("now_playing_artwork_drag_zone")
                                    ) {
                                        NowPlayingArtworkPager(
                                            previousTrack = playbackState.previousTrack,
                                            currentTrack = liveTrack,
                                            nextTrack = playbackState.nextTrack,
                                            currentQueueIndex = playbackState.currentIndex,
                                            isPlaying = playbackState.isPlaying,
                                            isVisible = isVisible,
                                            playerLayout = settings.playerLayout,
                                            artworkRotation = false,
                                            reducedMotion = settings.reducedMotion,
                                            isLowPerformance = isLowPerformance,
                                            enableBlur = perfTier.enableBlur,
                                            maxArtworkPx = perfTier.maxArtworkPx,
                                            maxArtHeightDp = innerArtHeight,
                                            immersiveHero = false,
                                            parallaxEnabled = false,
                                            swipeToSkipEnabled = settings.swipeArtworkToSkip,
                                            parallaxOffsetPx = { 0f },
                                            onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                                            onSeekBy = { deltaMs -> viewModel.playback.seekBy(deltaMs) },
                                            onSwipeToNext = { viewModel.playback.skipToNextTrack() },
                                            onSwipeToPrevious = { viewModel.playback.skipToPreviousTrack() },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                }
                            }

                            Text(
                                text = liveTrack?.artist ?: "Unknown Artist",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(artworkDragModifier)
                                .testTag("now_playing_artwork_drag_zone"),
                            contentAlignment = Alignment.Center
                        ) {
                            val artBoxMaxWidth = maxWidth
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(artworkRevealModifier),
                                contentAlignment = Alignment.Center
                            ) {
                                if (settings.ambientGlow) {
                                    val glowShape = if (isVinylNightMode) {
                                        AmbientGlowShape.CIRCLE
                                    } else {
                                        AmbientGlowShape.ROUNDED_RECT
                                    }
                                    val glowSize = if (isVinylNightMode) {
                                        minOf(artBoxMaxWidth * 0.80f, heroArtHeight, 360.dp).coerceAtLeast(180.dp)
                                    } else {
                                        minOf(artBoxMaxWidth * 0.72f, heroArtHeight, 360.dp).coerceAtLeast(180.dp)
                                    }
                                    val glowCornerRadius = if (isVinylNightMode) {
                                        glowSize / 2
                                    } else {
                                        extras.modalRadius
                                    }
                                    AmbientWaveGlow(
                                        enabled = true,
                                        isPlaying = playbackState.isPlaying,
                                        isVisible = isVisible,
                                        shape = glowShape,
                                        cornerRadius = glowCornerRadius,
                                        glowColor = ambientGlowColor ?: accent,
                                        reducedMotion = settings.reducedMotion,
                                        isLowPerformance = isLowPerformance || !extras.enableComplexAnimations,
                                        modifier = Modifier.size(glowSize)
                                    )
                                }
                                NowPlayingArtworkPager(
                                    previousTrack = playbackState.previousTrack,
                                    currentTrack = liveTrack,
                                    nextTrack = playbackState.nextTrack,
                                    currentQueueIndex = playbackState.currentIndex,
                                    isPlaying = playbackState.isPlaying,
                                    isVisible = isVisible,
                                    playerLayout = settings.playerLayout,
                                    artworkRotation = false,
                                    reducedMotion = settings.reducedMotion,
                                    isLowPerformance = isLowPerformance,
                                    enableBlur = perfTier.enableBlur,
                                    maxArtworkPx = perfTier.maxArtworkPx,
                                    maxArtHeightDp = heroArtHeight,
                                    immersiveHero = false,
                                    parallaxEnabled = false,
                                    swipeToSkipEnabled = settings.swipeArtworkToSkip,
                                    parallaxOffsetPx = { 0f },
                                    onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                                    onSeekBy = { deltaMs -> viewModel.playback.seekBy(deltaMs) },
                                    onSwipeToNext = { viewModel.playback.skipToNextTrack() },
                                    onSwipeToPrevious = { viewModel.playback.skipToPreviousTrack() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (isVinylNightMode) {
                                    VinylTonearm(
                                        isPlaying = playbackState.isPlaying,
                                        reducedMotion = settings.reducedMotion,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(end = 20.dp)
                                            .size(width = 112.dp, height = 140.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroArtHeight)
                            .clipToBounds()
                            .then(if (!isStackedCardsMode) artworkDragModifier else Modifier)
                            .testTag("now_playing_artwork_drag_zone")
                    ) {
                        Box(modifier = Modifier.fillMaxSize().then(artworkRevealModifier)) {
                            if (isStackedCardsMode) {
                                NowPlayingStackedArtwork(
                                    queue = playbackState.queue,
                                    currentIndex = playbackState.currentIndex,
                                    currentTrack = liveTrack,
                                    repeatMode = playbackState.repeatMode,
                                    reducedMotion = settings.reducedMotion,
                                    maxArtworkPx = perfTier.maxArtworkPx,
                                    maxArtHeightDp = heroArtHeight - 48.dp,
                                    onSkipPrevious = { viewModel.playback.skipToPreviousTrack() },
                                    onSkipNext = { viewModel.playback.skipToNextTrack() },
                                    swipeToSkipEnabled = settings.swipeArtworkToSkip,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 48.dp)
                                )
                            } else if (isCurvedPillMode) {
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val pillMaxArtHeight = (heroArtHeight - 44.dp).coerceAtLeast(180.dp)
                                    val pillWidth = (maxWidth * 0.78f).coerceAtMost(320.dp)
                                    val pillHeight = (pillWidth * 1.5f).coerceAtMost(pillMaxArtHeight)
                                    NowPlayingPillArtwork(
                                        previousTrack = playbackState.previousTrack,
                                        currentTrack = liveTrack,
                                        nextTrack = playbackState.nextTrack,
                                        currentQueueIndex = playbackState.currentIndex,
                                        maxArtworkPx = perfTier.maxArtworkPx,
                                        maxArtHeightDp = pillMaxArtHeight,
                                        onSwipeToNext = { viewModel.playback.skipToNextTrack() },
                                        onSwipeToPrevious = { viewModel.playback.skipToPreviousTrack() },
                                        swipeToSkipEnabled = settings.swipeArtworkToSkip,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    NowPlayingArcSeekBar(
                                        positionMsFlow = viewModel.playbackPositionMs,
                                        durationMs = resolvedDurationMs,
                                        isVisible = isVisible,
                                        reducedMotion = settings.reducedMotion,
                                        pillWidth = pillWidth,
                                        pillHeight = pillHeight,
                                        onSeekCommit = { targetMs -> viewModel.playback.seekTo(targetMs) },
                                        modifier = Modifier.align(Alignment.TopCenter)
                                    )
                                }
                            } else {
                                NowPlayingArtworkPager(
                                    previousTrack = playbackState.previousTrack,
                                    currentTrack = liveTrack,
                                    nextTrack = playbackState.nextTrack,
                                    currentQueueIndex = playbackState.currentIndex,
                                    isPlaying = playbackState.isPlaying,
                                    isVisible = isVisible,
                                    playerLayout = settings.playerLayout,
                                    artworkRotation = settings.artworkRotation,
                                    reducedMotion = settings.reducedMotion,
                                    isLowPerformance = isLowPerformance,
                                    enableBlur = perfTier.enableBlur,
                                    maxArtworkPx = perfTier.maxArtworkPx,
                                    maxArtHeightDp = heroArtHeight,
                                    immersiveHero = true,
                                    parallaxEnabled = settings.artworkParallax,
                                    swipeToSkipEnabled = settings.swipeArtworkToSkip,
                                    parallaxOffsetPx = { scrollState.value.toFloat() },
                                    onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                                    onSeekBy = { deltaMs -> viewModel.playback.seekBy(deltaMs) },
                                    onSwipeToNext = { viewModel.playback.skipToNextTrack() },
                                    onSwipeToPrevious = { viewModel.playback.skipToPreviousTrack() },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroArtHeight * 0.42f)
                                .align(Alignment.TopCenter)
                                .drawWithCache {
                                    val brush = Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.64f),
                                        0.60f to Color.Black.copy(alpha = 0.28f),
                                        1.0f to Color.Transparent
                                    )
                                    onDrawBehind { drawRect(brush = brush) }
                                }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroArtHeight * 0.34f)
                                .align(Alignment.BottomCenter)
                                .drawWithCache {
                                    val brush = Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.55f to Color.Black.copy(alpha = 0.28f),
                                        1.0f to Color.Black.copy(alpha = 0.66f)
                                    )
                                    onDrawBehind { drawRect(brush = brush) }
                                }
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .then(topBarRevealModifier)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(top = 4.dp)
                                .then(headerDragModifier)
                                .testTag("now_playing_header_drag_zone"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(vertical = 4.dp)
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(RoundedCornerShape(extras.smallRadius))
                                    .background(Color.White.copy(alpha = 0.45f))
                                    .semantics { contentDescription = dragHandleCd }
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 520.dp)
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CreamInkHeroOverlayIconButton(
                                    icon = YoruneIcons.KeyboardArrowDown,
                                    contentDescription = "Collapse player",
                                    onClick = onCollapse,
                                    motion = YoruneIconMotion.BOUNCE,
                                    modifier = Modifier.testTag("now_playing_collapse")
                                )
                                Text(
                                    text = playbackState.activeAudioOutput,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.90f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Box {
                                    CreamInkHeroOverlayIconButton(
                                        icon = YoruneIcons.MoreVert,
                                        contentDescription = "More options",
                                        onClick = { showMoreMenu = true },
                                        motion = YoruneIconMotion.BOUNCE,
                                        modifier = Modifier.testTag("now_playing_more")
                                    )
                                    NowPlayingOverflowMenu(
                                        expanded = showMoreMenu,
                                        onDismiss = { showMoreMenu = false },
                                        currentLayout = settings.playerLayout,
                                        liveTrack = liveTrack,
                                        hasCustomCover = hasCustomCoverForLiveTrack,
                                        showOpenFileLocation = settings.showOpenFileLocation,
                                        onOpenLayoutPicker = { showLayoutSheet = true },
                                    onOpenAnimationStyles = { showAnimationStylesSheet = true },
                                        onOpenAudioOutput = { showAudioOutputDialog = true },
                                        onShareTrack = { track ->
                                            runCatching {
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        viewModel.fileManager.buildShareIntent(Uri.parse(track.uri), track.mimeType),
                                                        "Share Track"
                                                    )
                                                )
                                            }
                                        },
                                        onChangeCover = { track ->
                                            pendingCoverTrack = track
                                            pickCoverLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onRemoveCustomCover = { track ->
                                            viewModel.removeCustomCover(track)
                                        },
                                        onOpenFileLocation = { track ->
                                            openTrackFolderOrFallback(
                                                context = context,
                                                viewModel = viewModel,
                                                track = track,
                                                onFallback = { fallbackLocationPath = it }
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        CreamInkVerticalEdgeLabel(
                            text = "NOW PLAYING",
                            color = Color.White.copy(alpha = 0.80f),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp)
                        )
                    }
                }

                if (playbackState.pausedByZeroVolume) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(extras.smallRadius))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Auto-paused at zero volume · Raise volume to resume",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Optional Lyrics Below Artwork preview (isolated from parent recomposition)
                if (settings.lyricsDisplayMode == LyricsDisplayMode.BELOW_ARTWORK && parsedLyrics.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LyricsBelowArtworkStrip(
                        parsedLyrics = parsedLyrics,
                        positionMsFlow = viewModel.playbackPositionMs,
                        isVisible = isVisible,
                        offsetMs = lyricsEntity?.offsetMs ?: 0L,
                        accent = accent,
                        onClick = { showLyricsSheet = true },
                        modifier = contentWidthModifier
                    )
                }
                }

                // Group 2: Title/Artist/Favorite + Scrubber + Transport + Shuffle/Repeat
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                if (!isJapanesePosterMode && !isCurvedPillMode) {
                    Spacer(modifier = Modifier.height(sectionGap))

                    Row(
                        modifier = titleRevealModifier.then(contentWidthModifier),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = liveTrack?.title ?: "No Track Selected",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = bodyPrimaryColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                CreamInkSparkleMark(size = 12.dp)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = liveTrack?.let { "${it.artist} · ${it.album}" } ?: "Choose music from your library",
                                style = MaterialTheme.typography.bodyMedium,
                                color = bodySecondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                liveTrack?.let {
                                    triggerHaptic()
                                    viewModel.toggleTrackFavorite(it)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("now_playing_favorite")
                        ) {
                            YoruneFavoriteIcon(
                                isFavorite = liveTrack?.isFavorite == true,
                                tintOff = bodySecondaryColor,
                                contentDescription = "Favorite",
                                itemKey = liveTrack?.uri,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                if (!isCurvedPillMode) {
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 16.dp))

                    val nowPlayingTrack = liveTrack
                    if (settings.showNowPlayingAudioSpecs && nowPlayingTrack != null) {
                        val specsLabel = remember(nowPlayingTrack.mimeType, nowPlayingTrack.displayName, nowPlayingTrack.bitrateKbps) {
                            formatAudioSpecsLabel(nowPlayingTrack)
                        }
                        val isHd = remember(nowPlayingTrack.mimeType, nowPlayingTrack.displayName, nowPlayingTrack.bitrateKbps) {
                            isHdAudioTrack(nowPlayingTrack)
                        }
                        if (specsLabel != null || isHd) {
                            Box(
                                modifier = contentWidthModifier.padding(bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isFullBleedMode) Color.White.copy(alpha = 0.14f) else creamInkTonalPlateColor(),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isFullBleedMode) Color.White.copy(alpha = 0.25f) else colors.outlineSubtle
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isHd) {
                                            CreamInkAudioQualityBadge(label = "HQ")
                                        }
                                        if (specsLabel != null) {
                                            Text(
                                                text = specsLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isFullBleedMode) Color.White.copy(alpha = 0.9f) else bodySecondaryColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = progressRevealModifier) {
                        WavyProgressSection(
                            positionMsFlow = viewModel.playbackPositionMs,
                            durationMs = resolvedDurationMs,
                            isPlaying = playbackState.isPlaying,
                            isVisible = isVisible,
                            reducedMotion = settings.reducedMotion,
                            isLowPerformance = isLowPerformance,
                            onSeekCommit = { targetMs -> viewModel.playback.seekTo(targetMs) },
                            modifier = contentWidthModifier,
                            trackColorOverride = bodyTrackColorOverride,
                            labelColorOverride = bodyLabelColorOverride,
                            progressBarStyle = settings.progressBarStyle,
                            trackSeedKey = liveTrack?.uri ?: liveTrack?.title.orEmpty()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(sectionGap))

                Row(
                    modifier = controlRevealModifier.then(contentWidthModifier),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val prevInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { viewModel.playback.skipPrevious() },
                        interactionSource = prevInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(prevInteractionSource, pressedScale = 0.92f)
                            .size(56.dp)
                            .testTag("now_playing_prev")
                    ) {
                        Icon(
                            YoruneIcons.SkipPrevious,
                            contentDescription = "Previous",
                            tint = bodyPrimaryColor,
                            modifier = Modifier
                                .size(32.dp)
                                .yoruneIconMotion(prevInteractionSource, YoruneIconMotion.NUDGE_LEFT)
                        )
                    }
                    CreamInkPlayIconPlate(
                        isPlaying = playbackState.isPlaying,
                        onClick = {
                            triggerHaptic()
                            viewModel.playback.togglePlayPause()
                        },
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        plateSize = 72.dp,
                        iconSize = 36.dp,
                        cornerRadius = 14.dp,
                        emphasized = true,
                        modifier = Modifier.testTag("now_playing_play_pause")
                    )
                    val nextInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { viewModel.playback.skipNext() },
                        interactionSource = nextInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(nextInteractionSource, pressedScale = 0.92f)
                            .size(56.dp)
                            .testTag("now_playing_next")
                    ) {
                        Icon(
                            YoruneIcons.SkipNext,
                            contentDescription = "Next",
                            tint = bodyPrimaryColor,
                            modifier = Modifier
                                .size(32.dp)
                                .yoruneIconMotion(nextInteractionSource, YoruneIconMotion.NUDGE_RIGHT)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 16.dp))

                Row(
                    modifier = controlRevealModifier.then(contentWidthModifier),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val shuffleInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { viewModel.playback.toggleShuffle() },
                        interactionSource = shuffleInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(shuffleInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("now_playing_shuffle")
                    ) {
                        YoruneAnimatedShuffleIcon(
                            shuffleEnabled = playbackState.shuffleEnabled,
                            activeColor = accent,
                            inactiveColor = bodyMutedColor,
                            contentDescription = "Shuffle",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(48.dp))
                    val repeatInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { viewModel.playback.cycleRepeatMode() },
                        interactionSource = repeatInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(repeatInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("now_playing_repeat")
                    ) {
                        YoruneAnimatedRepeatIcon(
                            isRepeatOne = playbackState.repeatMode == RepeatMode.ONE,
                            isRepeatActive = playbackState.repeatMode != RepeatMode.OFF,
                            activeColor = accent,
                            inactiveColor = bodyMutedColor,
                            contentDescription = playbackState.repeatMode.label,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                }

                // Group 3: Bottom rounded pill Action Dock
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 16.dp))

                val actionBarShape = RoundedCornerShape(extras.cardRadius)
                val actionBarModifier = if (isFullBleedMode) {
                    contentWidthModifier
                        .clip(actionBarShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), actionBarShape)
                        .padding(vertical = 8.dp)
                } else {
                    contentWidthModifier
                        .creamInkCard(actionBarShape)
                        .padding(vertical = 8.dp)
                }
                Row(
                    modifier = bottomActionsRevealModifier.then(actionBarModifier),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val queueInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { showQueueSheet = true },
                        interactionSource = queueInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(queueInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("np_queue_btn")
                    ) {
                        Icon(
                            YoruneIcons.QueueMusic,
                            contentDescription = "Queue",
                            tint = bodyActionIconColor,
                            modifier = Modifier
                                .size(24.dp)
                                .yoruneIconMotion(queueInteractionSource, YoruneIconMotion.NUDGE_RIGHT)
                        )
                    }
                    val lyricsInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { showLyricsSheet = true },
                        interactionSource = lyricsInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(lyricsInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("np_lyrics_btn")
                    ) {
                        Icon(
                            YoruneIcons.Lyrics,
                            contentDescription = "Lyrics",
                            tint = bodyActionIconColor,
                            modifier = Modifier
                                .size(24.dp)
                                .yoruneIconMotion(lyricsInteractionSource, YoruneIconMotion.TILT)
                        )
                    }
                    val eqInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { showEqSheet = true },
                        interactionSource = eqInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(eqInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("np_eq_btn")
                    ) {
                        Icon(
                            YoruneIcons.Equalizer,
                            contentDescription = "Equalizer",
                            tint = if (eqState.enabled) accent else bodyActionIconColor,
                            modifier = Modifier
                                .size(24.dp)
                                .yoruneIconMotion(eqInteractionSource, YoruneIconMotion.GEAR)
                        )
                    }
                    val speedInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { showSpeedSheet = true },
                        interactionSource = speedInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(speedInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("np_speed_btn")
                    ) {
                        Icon(
                            YoruneIcons.Speed,
                            contentDescription = "Playback speed",
                            tint = if (playbackState.playbackSpeed != 1f) accent else bodyActionIconColor,
                            modifier = Modifier
                                .size(24.dp)
                                .yoruneIconMotion(speedInteractionSource, YoruneIconMotion.BOUNCE)
                        )
                    }
                    val sleepInteractionSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { showSleepSheet = true },
                        interactionSource = sleepInteractionSource,
                        modifier = Modifier
                            .yorunePressScale(sleepInteractionSource, pressedScale = 0.92f)
                            .size(48.dp)
                            .testTag("np_sleep_btn")
                    ) {
                        Icon(
                            YoruneIcons.Bedtime,
                            contentDescription = "Sleep timer",
                            tint = if (playbackState.sleepTimerRemainingMs > 0L) accent else bodyActionIconColor,
                            modifier = Modifier
                                .size(24.dp)
                                .yoruneIconMotion(sleepInteractionSource, YoruneIconMotion.WIGGLE)
                        )
                    }
                    if (isJapanesePosterMode) {
                        IconButton(
                            onClick = {
                                liveTrack?.let {
                                    triggerHaptic()
                                    viewModel.toggleTrackFavorite(it)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("now_playing_favorite")
                        ) {
                            YoruneFavoriteIcon(
                                isFavorite = liveTrack?.isFavorite == true,
                                tintOff = bodyActionIconColor,
                                contentDescription = "Favorite",
                                itemKey = liveTrack?.uri,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                }
                }
            }
        }
    }

    if (showQueueSheet) {
        var savePlaylistName by remember { mutableStateOf("") }
        var showSaveDialog by remember { mutableStateOf(false) }
        val queueSheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            shape = queueSheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                val hasQueue = playbackState.queue.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Queue (${playbackState.queue.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    CreamInkSegmentedButtonBar(
                        items = listOf(
                            CreamInkSegmentedButtonItem(
                                label = "Save",
                                isPrimary = false,
                                enabled = hasQueue,
                                onClick = { showSaveDialog = true }
                            ),
                            CreamInkSegmentedButtonItem(
                                label = "Clear",
                                isPrimary = false,
                                enabled = hasQueue,
                                onClick = { viewModel.playback.clearQueue() }
                            )
                        ),
                        outerRadius = 20.dp,
                        innerRadius = 6.dp,
                        horizontalSpacing = 2.dp,
                        minHeight = 40.dp,
                        onCard = true,
                        fillMaxWidth = false,
                        horizontalPadding = 14.dp
                    )
                }
                val queueListState = rememberLazyListState()
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier.height(340.dp)
                ) {
                    itemsIndexed(
                        items = playbackState.queue,
                        key = { idx, t -> "${t.uri}_$idx" },
                        contentType = { _, _ -> "queue_track" }
                    ) { idx, track ->
                        val isCurrent = idx == playbackState.currentIndex
                        Row(
                            modifier = Modifier
                                .yoruneEdgeFade("${track.uri}_$idx", queueListState)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(extras.smallRadius))
                                .then(
                                    if (isCurrent) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                                    else Modifier
                                )
                                .clickable { viewModel.playback.jumpToQueueIndex(idx) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MediaArtworkBox(track.artworkUri, track.title, cornerRadius = extras.smallRadius, decodeSizePx = 128, audioTrackUri = track.uri, audioSizeBytes = track.sizeBytes, audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track), modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    track.artist,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val moveUpInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                enabled = idx > 0,
                                interactionSource = moveUpInteraction,
                                onClick = { viewModel.playback.reorderQueue(idx, idx - 1) },
                                modifier = Modifier.yorunePressScale(moveUpInteraction, pressedScale = 0.92f)
                            ) {
                                Icon(
                                    YoruneIcons.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (idx > 0) colors.onSurface else colors.mutedText.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .yoruneIconMotion(moveUpInteraction, YoruneIconMotion.BOUNCE)
                                )
                            }
                            val moveDownInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                enabled = idx < playbackState.queue.lastIndex,
                                interactionSource = moveDownInteraction,
                                onClick = { viewModel.playback.reorderQueue(idx, idx + 1) },
                                modifier = Modifier.yorunePressScale(moveDownInteraction, pressedScale = 0.92f)
                            ) {
                                Icon(
                                    YoruneIcons.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (idx < playbackState.queue.lastIndex) colors.onSurface else colors.mutedText.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .yoruneIconMotion(moveDownInteraction, YoruneIconMotion.BOUNCE)
                                )
                            }
                            val removeQueueInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                interactionSource = removeQueueInteraction,
                                onClick = { viewModel.playback.removeFromQueue(idx) },
                                modifier = Modifier.yorunePressScale(removeQueueInteraction, pressedScale = 0.92f)
                            ) {
                                Icon(
                                    YoruneIcons.Close,
                                    contentDescription = "Remove",
                                    tint = colors.mutedText,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .yoruneIconMotion(removeQueueInteraction, YoruneIconMotion.WIGGLE)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showSaveDialog) {
            val saveDialogShape = RoundedCornerShape(extras.modalRadius)
            AlertDialog(
                onDismissRequest = { showSaveDialog = false },
                modifier = Modifier.creamInkModalEdgeBorder(saveDialogShape),
                shape = saveDialogShape,
                containerColor = colors.cardSurface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurface,
                title = { Text("Save Queue as Playlist") },
                text = { CreamInkTextField(value = savePlaylistName, onValueChange = { savePlaylistName = it }, label = { Text("Playlist name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
                confirmButton = {
                    Button(
                        enabled = savePlaylistName.isNotBlank(),
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneButtonColors(),
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            viewModel.saveQueueAsPlaylist(savePlaylistName)
                            showSaveDialog = false
                        }
                    ) { CreamInkButtonLabel("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveDialog = false }, colors = yoruneTextButtonColors()) {
                        CreamInkButtonLabel("Cancel")
                    }
                }
            )
        }
    }

    // 10-Band Equalizer & Playback Profiles Sheet
    if (showEqSheet) {
        var newProfileName by remember { mutableStateOf("") }
        var showSaveProfileDialog by remember { mutableStateOf(false) }
        val eqSheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { showEqSheet = false },
            shape = eqSheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Equalizer",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            eqState.engineName,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = eqState.enabled,
                        enabled = eqState.isSupported,
                        onCheckedChange = { viewModel.equalizer.setEnabled(it) },
                        colors = yoruneSwitchColors()
                    )
                }
                if (eqState.capabilityNote.isNotBlank()) {
                    Text(eqState.capabilityNote, style = MaterialTheme.typography.bodySmall, color = colors.mutedText)
                }
                Spacer(modifier = Modifier.height(12.dp))

                val builtInPresets = remember { EqualizerController.BUILT_IN_PRESETS.entries.toList() }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(
                        items = builtInPresets,
                        key = { it.key },
                        contentType = { "eq_preset" }
                    ) { (name, levels) ->
                        val isSelected = eqState.activePresetName == name
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.equalizer.applyPreset(name, levels) },
                            label = { Text(name, maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                EqualizerResponseCurveAndFaders(
                    eqState = eqState,
                    onBandLevelChange = { idx, level -> viewModel.equalizer.setBandLevel(idx, level) }
                )

                Spacer(modifier = Modifier.height(14.dp))
                EqualizerToneCards(
                    eqState = eqState,
                    onBassBoostChange = { viewModel.equalizer.setBassBoost(it) },
                    onTrebleBoostChange = { viewModel.equalizer.setTrebleBoost(it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Volume Normalization",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(
                        checked = eqState.loudnessNormalizeEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.equalizer.setLoudnessNormalization(enabled)
                            viewModel.updateSettings { it.copy(volumeNormalization = enabled) }
                        },
                        colors = yoruneSwitchColors()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Playback Profiles", style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(
                        items = profiles,
                        key = { it.id },
                        contentType = { "playback_profile" }
                    ) { prof ->
                        val isSelected = settings.activeProfileId == prof.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.applyPlaybackProfile(prof) },
                            label = { Text(prof.name, maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                CreamInkSegmentedButtonBar(
                    items = listOf(
                        CreamInkSegmentedButtonItem(
                            label = "Reset",
                            isPrimary = false,
                            onClick = { viewModel.equalizer.reset() }
                        ),
                        CreamInkSegmentedButtonItem(
                            label = "Save Profile",
                            icon = YoruneIcons.Save,
                            isPrimary = true,
                            onClick = { showSaveProfileDialog = true }
                        )
                    ),
                    onCard = true
                )
            }
        }
        if (showSaveProfileDialog) {
            val saveProfileDialogShape = RoundedCornerShape(extras.modalRadius)
            AlertDialog(
                onDismissRequest = { showSaveProfileDialog = false },
                modifier = Modifier.creamInkModalEdgeBorder(saveProfileDialogShape),
                shape = saveProfileDialogShape,
                containerColor = colors.cardSurface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurface,
                title = { Text("Save Playback Profile") },
                text = { CreamInkTextField(value = newProfileName, onValueChange = { newProfileName = it }, label = { Text("Profile name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
                confirmButton = {
                    Button(
                        enabled = newProfileName.isNotBlank(),
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneButtonColors(),
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            viewModel.saveCurrentAsProfile(newProfileName)
                            showSaveProfileDialog = false
                        }
                    ) { CreamInkButtonLabel("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveProfileDialog = false }, colors = yoruneTextButtonColors()) {
                        CreamInkButtonLabel("Cancel")
                    }
                }
            )
        }
    }

    // Lyrics Viewer & Built-in LRC Timestamp Editor Sheet (isolated position collection)
    if (showLyricsSheet && liveTrack != null) {
        val suggestedLyricsFolder by viewModel.suggestedLyricsFolder.collectAsStateWithLifecycle()
        val showLyricsFolderPrompt = settings.autoDetectLyrics &&
            settings.lyricsFolderUri.isNullOrBlank() &&
            !settings.lyricsFolderPromptDismissed
        LyricsBottomSheet(
            liveTrack = liveTrack,
            lyricsEntity = lyricsEntity,
            parsedLyrics = parsedLyrics,
            positionMsFlow = viewModel.playbackPositionMs,
            accent = accent,
            showFolderPrompt = showLyricsFolderPrompt,
            suggestedLyricsFolder = suggestedLyricsFolder,
            onlineLyricsEnabled = settings.onlineLyricsEnabled,
            onlineLyricsPromptDismissed = settings.onlineLyricsPromptDismissed,
            onTurnOnOnlineLyrics = {
                viewModel.updateSettings {
                    it.copy(
                        onlineLyricsEnabled = true,
                        onlineLyricsPromptDismissed = true
                    )
                }
            },
            onTurnOffOnlineLyrics = {
                viewModel.updateSettings { it.copy(onlineLyricsEnabled = false) }
            },
            onDismissOnlineLyricsPrompt = {
                viewModel.updateSettings { it.copy(onlineLyricsPromptDismissed = true) }
            },
            onChooseLyricsFolder = { uri -> viewModel.setLyricsFolder(uri) },
            onDismissFolderPrompt = { viewModel.dismissLyricsFolderPrompt() },
            onSaveLyrics = { uri, raw, offset, source -> viewModel.saveLyrics(uri, raw, offset, source) },
            onShowMessage = { msg -> viewModel.showToast(msg) },
            onSeekTo = { ms -> viewModel.playback.seekTo(ms) },
            onOpenManualSearch = { manualSearchTarget = liveTrack },
            onDismiss = { showLyricsSheet = false }
        )
    }

    manualSearchTarget?.let { target ->
        val targetLyricsFlow = remember(target.uri) { viewModel.observeLyrics(target.uri) }
        ManualLyricsSearchSheet(
            target = target,
            lrclibClient = viewModel.lrclibClient,
            existingLyricsFlow = targetLyricsFlow,
            accent = accent,
            onUseLyrics = { raw ->
                viewModel.saveLyrics(
                    trackUri = target.uri,
                    rawLrc = raw,
                    offsetMs = 0L,
                    source = LyricsSourcePriority.SOURCE_LRCLIB_MANUAL
                )
            },
            onShowMessage = { msg -> viewModel.showToast(msg) },
            onDismiss = { manualSearchTarget = null }
        )
    }

    if (showLayoutSheet) {
        LayoutPickerSheet(
            selectedLayout = settings.playerLayout,
            onSelectLayout = { style ->
                viewModel.updateSettings { it.copy(playerLayout = style) }
                showLayoutSheet = false
            },
            accent = accent,
            onDismiss = { showLayoutSheet = false }
        )
    }

    if (showAnimationStylesSheet) {
        AnimationStylesSheet(
            selectedFlowStyle = settings.miniPlayerFlowStyle,
            selectedProgressStyle = settings.progressBarStyle,
            onSelectFlowStyle = { style ->
                viewModel.updateSettings { it.copy(miniPlayerFlowStyle = style) }
            },
            onSelectProgressStyle = { style ->
                viewModel.updateSettings { it.copy(progressBarStyle = style) }
            },
            onDismiss = { showAnimationStylesSheet = false }
        )
    }

    // Playback Speed Sheet
    if (showSpeedSheet) {
        var speed by remember(playbackState.playbackSpeed) { mutableFloatStateOf(playbackState.playbackSpeed) }
        val speedSheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            shape = speedSheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                Text(
                    "Playback Speed · %.2fx".format(speed),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))
                Slider(
                    value = speed,
                    onValueChange = {
                        speed = it
                        viewModel.playback.setPlaybackSpeed(it)
                    },
                    valueRange = 0.5f..2.0f,
                    colors = yoruneSliderColors()
                )
                val speedPresets = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(
                        items = speedPresets,
                        key = { it },
                        contentType = { "speed_preset" }
                    ) { preset ->
                        val isSelected = kotlin.math.abs(speed - preset) < 0.04f
                        FilterChip(
                            selected = isSelected,
                            onClick = { speed = preset; viewModel.playback.setPlaybackSpeed(preset) },
                            label = { Text("${preset}x", maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
            }
        }
    }

    // Sleep Timer Sheet
    if (showSleepSheet) {
        val sleepSheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { showSleepSheet = false },
            shape = sleepSheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                Text("Sleep Timer", style = MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (playbackState.sleepTimerRemainingMs > 0L) {
                    Text(
                        "Pausing in ${formatDuration(playbackState.sleepTimerRemainingMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                val sleepPresets = remember { listOf(0, 5, 10, 15, 30, 45, 60, 90) }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(
                        items = sleepPresets,
                        key = { it },
                        contentType = { "sleep_preset" }
                    ) { mins ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.playback.setSleepTimer(mins)
                                viewModel.showToast(if (mins == 0) "Sleep timer turned off" else "Sleep timer set for $mins min")
                                showSleepSheet = false
                            },
                            label = { Text(if (mins == 0) "Off" else "${mins}m", maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = false),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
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

    // Audio Output Dialog
    if (showAudioOutputDialog) {
        val outputs = remember { viewModel.playback.getAvailableAudioOutputs() }
        val audioOutputShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { showAudioOutputDialog = false },
            modifier = Modifier.creamInkModalEdgeBorder(audioOutputShape),
            shape = audioOutputShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Audio Output Devices") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Connected audio outputs detected on this device:", style = MaterialTheme.typography.bodySmall, color = colors.mutedText)
                    outputs.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(extras.smallRadius))
                                .background(creamInkTonalPlateColor(onCard = true))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(YoruneIcons.GraphicEq, contentDescription = null, tint = accent)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(dev.typeLabel, style = MaterialTheme.typography.labelSmall, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.playback.refreshAudioOutputs(); showAudioOutputDialog = false },
                    colors = yoruneTextButtonColors()
                ) { CreamInkButtonLabel("Done") }
            }
        )
    }
}

@Composable
private fun LyricsFirstCard(
    parsedLyrics: List<LyricLine>,
    positionMsFlow: StateFlow<Long>,
    isVisible: Boolean,
    offsetMs: Long,
    accent: Color,
    cardHeight: androidx.compose.ui.unit.Dp,
    nestedScrollConnection: NestedScrollConnection?,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val activeFlow = remember(positionMsFlow, isVisible) {
        if (isVisible) positionMsFlow else MutableStateFlow(positionMsFlow.value)
    }
    val positionMs by activeFlow.collectAsStateWithLifecycle()
    val activeIndex = LyricsParser.activeLineIndex(parsedLyrics, positionMs, offsetMs)
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .height(cardHeight)
            .creamInkCard(RoundedCornerShape(extras.cardRadius))
            .then(
                if (nestedScrollConnection != null) {
                    Modifier.nestedScroll(nestedScrollConnection)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("now_playing_lyrics_first_list"),
        contentAlignment = Alignment.Center
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            itemsIndexed(
                items = parsedLyrics,
                key = { idx, line -> "${idx}_${line.timestampMs ?: -1L}" },
                contentType = { _, _ -> "lyric_line" }
            ) { idx, line ->
                val isActive = idx == activeIndex
                Text(
                    text = line.text,
                    style = if (isActive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                    color = if (isActive) accent else colors.mutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = line.timestampMs != null) {
                            line.timestampMs?.let(onSeekTo)
                        }
                        .padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LyricsBelowArtworkStrip(
    parsedLyrics: List<LyricLine>,
    positionMsFlow: StateFlow<Long>,
    isVisible: Boolean,
    offsetMs: Long,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFlow = remember(positionMsFlow, isVisible) {
        if (isVisible) positionMsFlow else MutableStateFlow(positionMsFlow.value)
    }
    val positionMs by activeFlow.collectAsStateWithLifecycle()
    val activeIndex = LyricsParser.activeLineIndex(parsedLyrics, positionMs, offsetMs)
    Text(
        text = parsedLyrics.getOrNull(activeIndex.coerceAtLeast(0))?.text.orEmpty(),
        style = MaterialTheme.typography.titleMedium,
        color = accent,
        maxLines = 2,
        textAlign = TextAlign.Center,
        modifier = modifier.clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LyricsBottomSheet(
    liveTrack: AudioTrackEntity,
    lyricsEntity: LyricsEntity?,
    parsedLyrics: List<LyricLine>,
    positionMsFlow: StateFlow<Long>,
    accent: Color,
    showFolderPrompt: Boolean,
    suggestedLyricsFolder: SuggestedLyricsFolder?,
    onlineLyricsEnabled: Boolean,
    onlineLyricsPromptDismissed: Boolean,
    onTurnOnOnlineLyrics: () -> Unit,
    onTurnOffOnlineLyrics: () -> Unit,
    onDismissOnlineLyricsPrompt: () -> Unit,
    onChooseLyricsFolder: (Uri) -> Unit,
    onDismissFolderPrompt: () -> Unit,
    onSaveLyrics: (String, String, Long, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenManualSearch: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    var isEditing by remember { mutableStateOf(false) }
    var draftLrc by remember(liveTrack.uri) { mutableStateOf(lyricsEntity?.rawLrc.orEmpty()) }
    var offsetMs by remember(liveTrack.uri, lyricsEntity?.offsetMs) { mutableLongStateOf(lyricsEntity?.offsetMs ?: 0L) }
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    var showOnlineLyricsDialog by remember { mutableStateOf(false) }
    var onlineLyricsDialogFromAutoPrompt by remember { mutableStateOf(false) }
    var didAutoPromptOnline by remember(liveTrack.uri) { mutableStateOf(false) }
    val activeLyricIndex = LyricsParser.activeLineIndex(parsedLyrics, positionMs, offsetMs)

    LaunchedEffect(liveTrack.uri, onlineLyricsEnabled, onlineLyricsPromptDismissed, parsedLyrics.isEmpty()) {
        if (!didAutoPromptOnline && !onlineLyricsEnabled && !onlineLyricsPromptDismissed && parsedLyrics.isEmpty()) {
            kotlinx.coroutines.delay(250L)
            didAutoPromptOnline = true
            onlineLyricsDialogFromAutoPrompt = true
            showOnlineLyricsDialog = true
        }
    }

    LaunchedEffect(lyricsEntity?.rawLrc) {
        if (!isEditing) {
            draftLrc = lyricsEntity?.rawLrc.orEmpty()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val result = readImportedLyricsFile(context, uri)
            withContext(Dispatchers.Main) {
                result.onSuccess { text ->
                    if (!lyricsEntity?.rawLrc.isNullOrBlank()) {
                        pendingImportText = text
                    } else {
                        val existingOffset = lyricsEntity?.offsetMs ?: 0L
                        onSaveLyrics(liveTrack.uri, text, existingOffset, "imported")
                        draftLrc = text
                    }
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Unable to import lyrics file")
                }
            }
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            onChooseLyricsFolder(treeUri)
        }
    }

    val triggerImport: () -> Unit = {
        if (isEditing) {
            onShowMessage("Close editor before importing lyrics")
        } else {
            importLauncher.launch(arrayOf("*/*"))
        }
    }

    val lyricsSheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = lyricsSheetShape,
        containerColor = colors.cardSurface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Lyrics", style = MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(liveTrack.title, style = MaterialTheme.typography.labelMedium, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row {
                    val importInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = triggerImport,
                        interactionSource = importInteraction,
                        modifier = Modifier.yorunePressScale(importInteraction, pressedScale = 0.92f)
                    ) {
                        Icon(
                            YoruneIcons.InsertDriveFile,
                            contentDescription = "Import from file",
                            tint = colors.onSurface,
                            modifier = Modifier.yoruneIconMotion(importInteraction, YoruneIconMotion.BOUNCE)
                        )
                    }
                    val editLyricsInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { isEditing = !isEditing },
                        interactionSource = editLyricsInteraction,
                        modifier = Modifier.yorunePressScale(editLyricsInteraction, pressedScale = 0.92f)
                    ) {
                        Icon(
                            if (isEditing) YoruneIcons.Close else YoruneIcons.Edit,
                            contentDescription = "Edit lyrics",
                            tint = colors.onSurface,
                            modifier = Modifier.yoruneIconMotion(editLyricsInteraction, YoruneIconMotion.TILT)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Sync offset: ${offsetMs}ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val canAdjustOffset = lyricsEntity != null && lyricsEntity.rawLrc.isNotBlank()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        enabled = canAdjustOffset,
                        onClick = {
                            val entity = lyricsEntity ?: return@TextButton
                            val nextOffset = offsetMs - 250L
                            offsetMs = nextOffset
                            onSaveLyrics(liveTrack.uri, entity.rawLrc, nextOffset, entity.source)
                        },
                        colors = yoruneTextButtonColors()
                    ) { CreamInkButtonLabel("-250ms") }
                    TextButton(
                        enabled = canAdjustOffset,
                        onClick = {
                            val entity = lyricsEntity ?: return@TextButton
                            val nextOffset = offsetMs + 250L
                            offsetMs = nextOffset
                            onSaveLyrics(liveTrack.uri, entity.rawLrc, nextOffset, entity.source)
                        },
                        colors = yoruneTextButtonColors()
                    ) { CreamInkButtonLabel("+250ms") }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Fetch lyrics online",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = onlineLyricsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            onlineLyricsDialogFromAutoPrompt = false
                            showOnlineLyricsDialog = true
                        } else {
                            onTurnOffOnlineLyrics()
                        }
                    },
                    colors = yoruneSwitchColors()
                )
            }

            OutlinedButton(
                onClick = onOpenManualSearch,
                shape = RoundedCornerShape(999.dp),
                colors = yoruneOutlinedButtonColors(),
                border = yoruneOutlinedButtonBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .heightIn(min = 44.dp)
            ) {
                Icon(YoruneIcons.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                CreamInkButtonLabel("Search lyrics")
            }

            if (isEditing) {
                CreamInkTextField(
                    value = draftLrc,
                    onValueChange = { draftLrc = it },
                    label = { Text("LRC / Plain Lyrics") },
                    placeholder = { Text("[00:12.50]First synchronized line...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                CreamInkSegmentedButtonBar(
                    items = listOf(
                        CreamInkSegmentedButtonItem(
                            label = "Stamp ${formatDuration(positionMs)}",
                            icon = YoruneIcons.Add,
                            isPrimary = false,
                            onClick = {
                                val stamp = LyricsParser.formatTimestamp(positionMs)
                                draftLrc = if (draftLrc.isBlank()) "$stamp " else "$draftLrc\n$stamp "
                            }
                        ),
                        CreamInkSegmentedButtonItem(
                            label = "Save LRC",
                            isPrimary = true,
                            onClick = {
                                onSaveLyrics(liveTrack.uri, draftLrc, offsetMs, "editor")
                                isEditing = false
                            }
                        )
                    ),
                    onCard = true
                )
            } else {
                if (parsedLyrics.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showFolderPrompt) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .creamInkCard(RoundedCornerShape(extras.cardRadius))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Find lyrics automatically",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = buildString {
                                        append("Allow Yorune to look for .lrc files in your Music folder. You only need to do this once.")
                                        if (suggestedLyricsFolder != null) {
                                            append(" Suggested: ${suggestedLyricsFolder.displayName}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.mutedText
                                )
                                CreamInkAdaptiveButtonRow(
                                    horizontalSpacing = 8.dp,
                                    verticalSpacing = 8.dp,
                                    primaryButton = {
                                        Button(
                                            onClick = { folderLauncher.launch(suggestedLyricsFolder?.initialUri) },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = yoruneButtonColors(),
                                            modifier = Modifier.heightIn(min = 44.dp)
                                        ) {
                                            CreamInkButtonLabel("Choose folder")
                                        }
                                    },
                                    secondaryButton = {
                                        TextButton(
                                            onClick = onDismissFolderPrompt,
                                            colors = yoruneTextButtonColors(),
                                            modifier = Modifier.heightIn(min = 44.dp)
                                        ) {
                                            CreamInkButtonLabel("Not now")
                                        }
                                    }
                                )
                                Text(
                                    text = "If Android does not allow the folder, pick a subfolder.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedText
                                )
                            }
                        }
                        CreamInkEmptyState(
                            message = "No lyrics saved for this track yet.",
                            actionLabel = "Create Lyrics",
                            onAction = { isEditing = true }
                        )
                        OutlinedButton(
                            onClick = triggerImport,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneOutlinedButtonColors(),
                            border = yoruneOutlinedButtonBorder(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(YoruneIcons.InsertDriveFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkButtonLabel("Import from file")
                        }
                    }
                } else {
                    val lyricsListState = rememberLazyListState()
                    LaunchedEffect(activeLyricIndex) {
                        if (activeLyricIndex >= 0 && !lyricsListState.isScrollInProgress) {
                            lyricsListState.animateScrollToItem((activeLyricIndex - 1).coerceAtLeast(0))
                        }
                    }
                    LazyColumn(
                        state = lyricsListState,
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = parsedLyrics,
                            key = { idx, line -> "${idx}_${line.timestampMs ?: -1L}" },
                            contentType = { _, _ -> "lyric_line" }
                        ) { idx, line ->
                            val isActive = idx == activeLyricIndex
                            Text(
                                text = line.text,
                                style = if (isActive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                                color = if (isActive) accent else colors.mutedText,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = line.timestampMs != null) {
                                        line.timestampMs?.let { onSeekTo(it) }
                                    }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingImportText?.let { importedText ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { pendingImportText = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Replace existing lyrics?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("This track already has saved lyrics. Replace them with the imported file?") },
            confirmButton = {
                Button(
                    onClick = {
                        val existingOffset = lyricsEntity?.offsetMs ?: 0L
                        onSaveLyrics(liveTrack.uri, importedText, existingOffset, "imported")
                        draftLrc = importedText
                        pendingImportText = null
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors()
                ) {
                    CreamInkButtonLabel("Replace")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingImportText = null },
                    colors = yoruneTextButtonColors()
                ) {
                    CreamInkButtonLabel("Cancel")
                }
            }
        )
    }

    if (showOnlineLyricsDialog) {
        OnlineLyricsConsentDialog(
            onConfirm = {
                showOnlineLyricsDialog = false
                onlineLyricsDialogFromAutoPrompt = false
                onTurnOnOnlineLyrics()
            },
            onDismiss = {
                val fromAuto = onlineLyricsDialogFromAutoPrompt
                showOnlineLyricsDialog = false
                onlineLyricsDialogFromAutoPrompt = false
                if (fromAuto) {
                    onDismissOnlineLyricsPrompt()
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualLyricsSearchSheet(
    target: AudioTrackEntity,
    lrclibClient: LrclibClient,
    existingLyricsFlow: kotlinx.coroutines.flow.Flow<LyricsEntity?>,
    accent: Color,
    onUseLyrics: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val existingLyrics by existingLyricsFlow.collectAsStateWithLifecycle(initialValue = null)

    val initialQuery = remember(target.uri) {
        LrclibClient.resolveSearchQuery(
            title = target.title,
            artist = target.artist,
            album = target.album,
            displayName = target.displayName
        )
    }
    var songQuery by remember(target.uri) { mutableStateOf(initialQuery.searchTitle) }
    var artistQuery by remember(target.uri) { mutableStateOf(initialQuery.searchArtist.orEmpty()) }
    var isLoading by remember(target.uri) { mutableStateOf(false) }
    var searchState by remember(target.uri) { mutableStateOf<LrclibManualSearchResult?>(null) }
    var selectedEntry by remember(target.uri) { mutableStateOf<LrclibSearchEntry?>(null) }
    var pendingReplaceEntry by remember(target.uri) { mutableStateOf<LrclibSearchEntry?>(null) }

    val runSearch: () -> Unit = {
        val title = songQuery.trim()
        val artist = artistQuery.trim().takeIf { it.isNotEmpty() }
        if (title.isNotEmpty() || artist != null) {
            isLoading = true
            selectedEntry = null
            searchState = null
            scope.launch {
                try {
                    searchState = lrclibClient.searchAllVersions(
                        trackName = title,
                        artistName = artist,
                        referenceDurationMs = target.durationMs
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } finally {
                    isLoading = false
                }
            }
        }
    }

    val applyEntry: (LrclibSearchEntry) -> Unit = { entry ->
        if (!existingLyrics?.rawLrc.isNullOrBlank()) {
            pendingReplaceEntry = entry
        } else {
            onUseLyrics(entry.rawLyrics)
            onShowMessage("Lyrics saved")
            onDismiss()
        }
    }

    val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = sheetShape,
        containerColor = colors.cardSurface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val previewEntry = selectedEntry
            if (previewEntry != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { selectedEntry = null }) {
                        Icon(
                            YoruneIcons.ArrowBack,
                            contentDescription = "Back to results",
                            tint = colors.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = previewEntry.trackName,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(previewEntry.artistName)
                            if (previewEntry.albumName.isNotBlank()) {
                                append(" · ")
                                append(previewEntry.albumName)
                            }
                            previewEntry.durationSeconds?.takeIf { it > 0.0 }?.let { sec ->
                                append(" · ")
                                append(formatDuration((sec * 1000.0).roundToLong()))
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ManualLyricsSyncBadge(isSynced = previewEntry.isSynced, accent = accent)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .creamInkCard(RoundedCornerShape(extras.cardRadius))
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = previewEntry.rawLyrics,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface
                    )
                }

                Button(
                    onClick = { applyEntry(previewEntry) },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    CreamInkButtonLabel("Use these lyrics")
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Search lyrics",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface
                    )
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "Only the song and artist you enter here are sent to LRCLIB, even when Fetch lyrics online is off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )

                CreamInkTextField(
                    value = songQuery,
                    onValueChange = { songQuery = it },
                    label = { Text("Song") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                CreamInkTextField(
                    value = artistQuery,
                    onValueChange = { artistQuery = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = runSearch,
                    enabled = !isLoading && (songQuery.isNotBlank() || artistQuery.isNotBlank()),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(YoruneIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    CreamInkButtonLabel("Search")
                }

                when {
                    isLoading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Searching LRCLIB...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.mutedText
                            )
                        }
                    }

                    searchState is LrclibManualSearchResult.Empty -> {
                        Text(
                            text = "No matching lyrics found. Try adjusting the song or artist.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }

                    searchState is LrclibManualSearchResult.Error -> {
                        val err = searchState as LrclibManualSearchResult.Error
                        Text(
                            text = err.message.ifBlank { "Unable to search LRCLIB right now." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }

                    searchState is LrclibManualSearchResult.Results -> {
                        val entries = (searchState as LrclibManualSearchResult.Results).entries
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = entries,
                                key = { "${it.id}_${it.isSynced}_${it.durationSeconds ?: -1.0}" }
                            ) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .creamInkCard(RoundedCornerShape(extras.cardRadius))
                                        .clickable { selectedEntry = entry }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = entry.trackName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = entry.artistName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val details = buildString {
                                            if (entry.albumName.isNotBlank()) {
                                                append(entry.albumName)
                                            }
                                            entry.durationSeconds?.takeIf { it > 0.0 }?.let { sec ->
                                                if (isNotEmpty()) append(" · ")
                                                append(formatDuration((sec * 1000.0).roundToLong()))
                                            }
                                        }
                                        if (details.isNotEmpty()) {
                                            Text(
                                                text = details,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.mutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    ManualLyricsSyncBadge(isSynced = entry.isSynced, accent = accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingReplaceEntry?.let { entry ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { pendingReplaceEntry = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Replace existing lyrics?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text("This track already has saved lyrics. Replace them with the selected lyrics?") },
            confirmButton = {
                Button(
                    onClick = {
                        onUseLyrics(entry.rawLyrics)
                        pendingReplaceEntry = null
                        onShowMessage("Lyrics saved")
                        onDismiss()
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors()
                ) {
                    CreamInkButtonLabel("Replace")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingReplaceEntry = null },
                    colors = yoruneTextButtonColors()
                ) {
                    CreamInkButtonLabel("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ManualLyricsSyncBadge(
    isSynced: Boolean,
    accent: Color
) {
    val colors = LocalYoruneColors.current
    val bgColor = if (isSynced) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val fgColor = if (isSynced) MaterialTheme.colorScheme.onPrimaryContainer else colors.mutedText
    val borderColor = if (isSynced) accent.copy(alpha = 0.35f) else colors.outlineSubtle
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (isSynced) "Synced" else "Text only",
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            maxLines = 1
        )
    }
}

private const val MAX_LYRICS_IMPORT_BYTES = 1_048_576

private fun readImportedLyricsFile(context: Context, uri: Uri): Result<String> = runCatching {
    val displayName = context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
        } else {
            null
        }
    } ?: uri.lastPathSegment.orEmpty()

    val lowerName = displayName.lowercase()
    require(lowerName.endsWith(".lrc") || lowerName.endsWith(".txt")) {
        "Only .lrc or .txt files are supported"
    }

    val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= MAX_LYRICS_IMPORT_BYTES) {
                "Lyrics file is too large (max 1 MB)"
            }
            out.write(buf, 0, n)
        }
        out.toByteArray()
    } ?: error("Unable to open selected file")

    val hasBom = rawBytes.size >= 3 &&
        rawBytes[0] == 0xEF.toByte() &&
        rawBytes[1] == 0xBB.toByte() &&
        rawBytes[2] == 0xBF.toByte()
    val payload = if (hasBom) rawBytes.copyOfRange(3, rawBytes.size) else rawBytes

    val utf8Text = String(payload, Charsets.UTF_8)
    val decoded = if ('\uFFFD' in utf8Text) {
        String(payload, Charsets.ISO_8859_1)
    } else {
        utf8Text
    }
    val normalized = decoded.replace("\r\n", "\n").replace("\r", "\n").trim()
    require(normalized.isNotEmpty()) { "Selected file is empty" }
    normalized
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayoutPickerSheet(
    selectedLayout: PlayerLayoutStyle,
    accent: Color,
    onSelectLayout: (PlayerLayoutStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val rows = remember { PlayerLayoutStyle.entries.chunked(2) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = sheetShape,
        containerColor = colors.cardSurface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Now Playing layout",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { style ->
                        val isSelected = style == selectedLayout
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(cardShape)
                                .background(creamInkTonalPlateColor(onCard = true))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) accent else colors.outlineSubtle,
                                    shape = cardShape
                                )
                                .clickable { onSelectLayout(style) }
                                .padding(12.dp)
                                .testTag("layout_picker_${style.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(108.dp)
                                    .clip(RoundedCornerShape(extras.smallRadius))
                                    .background(colors.background)
                                    .padding(8.dp)
                            ) {
                                LayoutSchematicPreview(
                                    style = style,
                                    accent = accent,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = YoruneIcons.Check,
                                            contentDescription = style.label,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) accent else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnimationStylesSheet(
    selectedFlowStyle: com.zykrave.yorune.data.local.MiniPlayerFlowStyle,
    selectedProgressStyle: com.zykrave.yorune.data.local.ProgressBarStyle,
    onSelectFlowStyle: (com.zykrave.yorune.data.local.MiniPlayerFlowStyle) -> Unit,
    onSelectProgressStyle: (com.zykrave.yorune.data.local.ProgressBarStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = sheetShape,
        containerColor = colors.cardSurface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Progress & Flow Styles",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Progress Bar Style",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = "Choose how the Now Playing scrubber animates during playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        items = com.zykrave.yorune.data.local.ProgressBarStyle.entries,
                        key = { it.name },
                        contentType = { "progress_style_chip" }
                    ) { style ->
                        val isSelected = style == selectedProgressStyle
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectProgressStyle(style) },
                            label = { Text(style.label, maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.outlineSubtle)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mini Player Flow Style",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = "Pick the animated backdrop style drawn behind the mini player.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        items = com.zykrave.yorune.data.local.MiniPlayerFlowStyle.entries,
                        key = { it.name },
                        contentType = { "flow_style_chip" }
                    ) { style ->
                        val isSelected = style == selectedFlowStyle
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectFlowStyle(style) },
                            label = { Text(style.label, maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneFilterChipColors(),
                            border = yoruneFilterChipBorder(selected = isSelected),
                            modifier = Modifier.heightIn(min = CreamInkChipMinHeight)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoutSchematicPreview(
    style: PlayerLayoutStyle,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val blockColor = colors.onSurface.copy(alpha = 0.14f)
    val lineColor = colors.onSurface.copy(alpha = 0.24f)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (style) {
            PlayerLayoutStyle.LYRICS_FIRST -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(lineColor)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(RoundedCornerShape(999.dp)).background(lineColor))
                    Box(Modifier.fillMaxWidth(0.90f).height(5.dp).clip(RoundedCornerShape(999.dp)).background(accent))
                    Box(Modifier.fillMaxWidth(0.65f).height(4.dp).clip(RoundedCornerShape(999.dp)).background(lineColor))
                }
            }
            PlayerLayoutStyle.ARTWORK_FOCUS -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor)
                )
            }
            PlayerLayoutStyle.COMPACT_STUDIO -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            PlayerLayoutStyle.CREAM_BALANCED -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor)
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            PlayerLayoutStyle.SIDE_PEEK -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor.copy(alpha = 0.08f))
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(blockColor)
                    )
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor.copy(alpha = 0.08f))
                    )
                }
            }
            PlayerLayoutStyle.VINYL_NIGHT -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(blockColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(lineColor)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 14.dp, top = 2.dp)
                            .width(3.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent.copy(alpha = 0.8f))
                    )
                }
            }
            PlayerLayoutStyle.FULL_BLEED -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.65f)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.fillMaxWidth(0.72f).height(4.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.85f)))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp)).background(accent.copy(alpha = 0.85f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.7f)))
                            Box(Modifier.size(9.dp).clip(RoundedCornerShape(999.dp)).background(accent))
                            Box(Modifier.size(5.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.7f)))
                        }
                    }
                }
            }
            PlayerLayoutStyle.JAPANESE_POSTER -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, lineColor, RoundedCornerShape(6.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight(0.75f)
                                .clip(RoundedCornerShape(999.dp))
                                .background(lineColor)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(blockColor)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(lineColor)
                    )
                }
            }
            PlayerLayoutStyle.STACKED_CARDS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.56f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(blockColor)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.28f))
                            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.56f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(blockColor)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(lineColor)
                    )
                }
            }
            PlayerLayoutStyle.CURVED_PILL -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .fillMaxHeight(0.88f)
                            .clip(
                                RoundedCornerShape(
                                    topStartPercent = 0,
                                    topEndPercent = 0,
                                    bottomStartPercent = 50,
                                    bottomEndPercent = 50
                                )
                            )
                            .background(accent.copy(alpha = 0.28f))
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(blockColor)
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(lineColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent.copy(alpha = 0.7f))
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(999.dp)).background(lineColor))
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(999.dp)).background(accent))
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(999.dp)).background(lineColor))
            }
        }
    }
}

@Composable
private fun NowPlayingOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    currentLayout: PlayerLayoutStyle,
    liveTrack: AudioTrackEntity?,
    hasCustomCover: Boolean,
    showOpenFileLocation: Boolean,
    onOpenLayoutPicker: () -> Unit,
    onOpenAnimationStyles: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onShareTrack: (AudioTrackEntity) -> Unit,
    onChangeCover: (AudioTrackEntity) -> Unit,
    onRemoveCustomCover: (AudioTrackEntity) -> Unit,
    onOpenFileLocation: (AudioTrackEntity) -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val menuShape = RoundedCornerShape(22.dp)
    val borderColor = if (extras.isDark) colors.outlineStrong else colors.outlineSubtle

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp),
        shape = menuShape,
        containerColor = colors.cardSurface,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(min = 248.dp, max = 300.dp)
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            NowPlayingOverflowRow(
                icon = YoruneIcons.GridView,
                title = "Layout",
                subtitle = currentLayout.label,
                onClick = {
                    onDismiss()
                    onOpenLayoutPicker()
                }
            )
            NowPlayingOverflowRow(
                icon = YoruneIcons.Equalizer,
                title = "Progress & Flow Styles",
                onClick = {
                    onDismiss()
                    onOpenAnimationStyles()
                }
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                thickness = 1.dp,
                color = colors.outlineSubtle.copy(alpha = 0.7f)
            )

            NowPlayingOverflowRow(
                icon = YoruneIcons.Speaker,
                title = "Audio Output",
                onClick = {
                    onOpenAudioOutput()
                    onDismiss()
                }
            )
            if (liveTrack != null) {
                NowPlayingOverflowRow(
                    icon = YoruneIcons.Share,
                    title = "Share Track",
                    onClick = {
                        onShareTrack(liveTrack)
                        onDismiss()
                    }
                )
                NowPlayingOverflowRow(
                    icon = YoruneIcons.Image,
                    title = "Change cover",
                    onClick = {
                        onChangeCover(liveTrack)
                        onDismiss()
                    }
                )
                if (hasCustomCover) {
                    NowPlayingOverflowRow(
                        icon = YoruneIcons.Delete,
                        title = "Remove custom cover",
                        iconTint = MaterialTheme.colorScheme.error,
                        titleColor = MaterialTheme.colorScheme.error,
                        onClick = {
                            onRemoveCustomCover(liveTrack)
                            onDismiss()
                        }
                    )
                }
                if (showOpenFileLocation) {
                    NowPlayingOverflowRow(
                        icon = YoruneIcons.Folder,
                        title = "Open file location",
                        onClick = {
                            onOpenFileLocation(liveTrack)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingOverflowRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    titleColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val colors = LocalYoruneColors.current
    val rowShape = RoundedCornerShape(14.dp)
    val iconBoxShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(iconBoxShape)
                .background(creamInkTonalPlateColor(onCard = true)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

