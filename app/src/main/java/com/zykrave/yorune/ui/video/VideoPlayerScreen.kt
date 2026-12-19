package com.zykrave.yorune.ui.video

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.zykrave.yorune.data.local.VideoGestureAction
import com.zykrave.yorune.data.local.VideoItemEntity
import com.zykrave.yorune.playback.VideoEngine
import com.zykrave.yorune.playback.VideoOrientationController
import com.zykrave.yorune.playback.VideoPlaybackResourceGate
import com.zykrave.yorune.playback.ZeroVolumeMonitor
import com.zykrave.yorune.playback.computeEffectiveVideoDimensions
import org.videolan.libvlc.MediaPlayer as VlcMediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

private class WatchTimeTracker {
    private var playingSinceElapsedMs: Long? = null
    private var accumulatedMs: Long = 0L

    fun onPlayingChanged(playing: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (playing) {
            if (playingSinceElapsedMs == null) {
                playingSinceElapsedMs = now
            }
        } else {
            val started = playingSinceElapsedMs
            if (started != null) {
                accumulatedMs += (now - started).coerceAtLeast(0L)
                playingSinceElapsedMs = null
            }
        }
    }

    fun consumeAccumulatedMs(): Long {
        val now = SystemClock.elapsedRealtime()
        val started = playingSinceElapsedMs
        if (started != null) {
            accumulatedMs += (now - started).coerceAtLeast(0L)
            playingSinceElapsedMs = now
        }
        val out = accumulatedMs
        accumulatedMs = 0L
        return out
    }
}

private class GestureDragSession {
    var startVolumeFraction: Float = 0.5f
    var lastAppliedStreamVolume: Int = -1
    var startBrightness: Float = 0.5f
    var startSeekPosMs: Long = 0L
    var lastScrubTargetMs: Long = 0L
    var lastDispatchedSeekUptimeMs: Long = 0L
    var lastDispatchedSeekTargetMs: Long = -1L
    var speedBeforeLongPress: Float = 1.0f
    var indicatorHideJob: Job? = null
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    video: VideoItemEntity,
    playlistVideos: List<VideoItemEntity>,
    initialPositionOverrideMs: Long?,
    viewModel: YoruneViewModel,
    onSelectSiblingVideo: (VideoItemEntity) -> Unit,
    onExit: () -> Unit,
    isInPipMode: Boolean = false,
    isPlaylistQueue: Boolean = false
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val videoPlayerHolder = viewModel.videoPlayerHolder
    val videoChapters by viewModel.videoChapters.collectAsStateWithLifecycle()
    val currentChapter by viewModel.currentChapter.collectAsStateWithLifecycle()
    val bookmarksFlow = remember(video.uri) { viewModel.observeBookmarksForVideo(video.uri) }
    val bookmarks by bookmarksFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    // Non-Compose refs so playback position & watch time never recompose the overlay
    val watchTracker = remember { WatchTimeTracker() }
    val dragSession = remember { GestureDragSession() }

    // Original window brightness captured once on entry and restored on exit / PiP
    val originalWindowBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }
    var currentBrightness by remember {
        mutableFloatStateOf(readInitialWindowBrightness(context, activity))
    }
    var hasAdjustedBrightness by remember { mutableStateOf(false) }

    // Playback & UI state mirrored from ViewModel-owned VideoPlayerHolder so rotation/config changes stay seamless
    var isPlaying by remember { mutableStateOf(videoPlayerHolder.player?.isPlaying ?: true) }
    var isInForeground by remember { mutableStateOf(true) }
    var durationMs by remember(video.uri) {
        val existingDur = if (videoPlayerHolder.activeLoadedUri == video.uri) {
            videoPlayerHolder.player?.duration?.takeIf { it > 0L }
        } else {
            null
        }
        mutableLongStateOf((existingDur ?: video.durationMs).coerceAtLeast(1L))
    }
    var actualVideoWidth by remember(video.uri) {
        val existingW = if (videoPlayerHolder.activeLoadedUri == video.uri && videoPlayerHolder.actualVideoWidth > 0) {
            videoPlayerHolder.actualVideoWidth
        } else {
            video.width
        }
        mutableIntStateOf(existingW)
    }
    var actualVideoHeight by remember(video.uri) {
        val existingH = if (videoPlayerHolder.activeLoadedUri == video.uri && videoPlayerHolder.actualVideoHeight > 0) {
            videoPlayerHolder.actualVideoHeight
        } else {
            video.height
        }
        mutableIntStateOf(existingH)
    }
    var preferHwDecode by remember {
        mutableStateOf(
            if (videoPlayerHolder.player != null) videoPlayerHolder.preferHwDecode else settings.videoDefaultHwDecode
        )
    }
    var activeDecoderIsHw by remember {
        mutableStateOf(
            if (videoPlayerHolder.player != null) videoPlayerHolder.activeDecoderIsHw else settings.videoDefaultHwDecode
        )
    }
    var playbackSpeed by remember { mutableFloatStateOf(videoPlayerHolder.playbackSpeed) }
    var repeatLoop by remember { mutableStateOf(videoPlayerHolder.repeatLoop) }
    var audioOnlyMode by remember { mutableStateOf(videoPlayerHolder.audioOnlyMode) }
    var screenLocked by remember { mutableStateOf(false) }
    var rotationLocked by remember { mutableStateOf(videoPlayerHolder.rotationLocked) }
    var hasManualOrientationOverride by remember {
        mutableStateOf(videoPlayerHolder.orientationState.manualOverrideOrientation != null)
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    val seekSignalState = remember { mutableIntStateOf(0) }
    var seekSignal by seekSignalState
    var zoomScale by remember { mutableFloatStateOf(videoPlayerHolder.zoomScale) }
    var aspectMode by remember {
        mutableStateOf(
            VideoAspectMode.entries.getOrElse(videoPlayerHolder.aspectModeOrdinal) { VideoAspectMode.FIT }
        )
    }
    var abPointAMs by remember(video.uri) { mutableStateOf<Long?>(null) }
    var abPointBMs by remember(video.uri) { mutableStateOf<Long?>(null) }
    val gestureHudTextState = remember { mutableStateOf<String?>(null) }
    var gestureHudText by gestureHudTextState
    val scrubPreviewTextState = remember { mutableStateOf<String?>(null) }
    var scrubPreviewText by scrubPreviewTextState
    var isLongPressSpeedActive by remember { mutableStateOf(false) }
    var verticalIndicatorState by remember { mutableStateOf<VerticalLevelIndicatorState?>(null) }
    var verticalIndicatorVisible by remember { mutableStateOf(false) }
    var sleepTimerMins by remember { mutableIntStateOf(0) }
    var externalSubUri by remember(video.uri) {
        mutableStateOf(
            if (videoPlayerHolder.activeLoadedUri == video.uri) videoPlayerHolder.activeLoadedSubUri else null
        )
    }
    var videoSourceRect by remember { mutableStateOf<Rect?>(null) }
    var wasInPipMode by remember { mutableStateOf(isInPipMode) }

    // Track lists discovered from ExoPlayer
    var audioTracks by remember { mutableStateOf<List<SelectableTrack>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<SelectableTrack>>(emptyList()) }

    // Sheets & Dialogs
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSubSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var showControlCustomizer by remember { mutableStateOf(false) }
    var showChaptersSection by rememberSaveable { mutableStateOf(false) }
    var skipUndoSnackbar by remember { mutableStateOf<AutoSkipUndoState?>(null) }

    // ExoPlayer lives inside viewModel.videoPlayerHolder (never created/destroyed in remember!)
    val engine by videoPlayerHolder.engine.collectAsStateWithLifecycle()
    var activePlayer by remember(videoPlayerHolder) { mutableStateOf<ExoPlayer?>(videoPlayerHolder.player) }
    val surfaceViewRef = remember { mutableStateOf<SurfaceView?>(null) }
    val aspectLayoutRef = remember { mutableStateOf<AspectRatioFrameLayout?>(null) }
    val subtitleViewRef = remember { mutableStateOf<SubtitleView?>(null) }
    val vlcLayoutRef = remember { mutableStateOf<VLCVideoLayout?>(null) }

    val activeVlcController = if (engine == VideoEngine.VLC) videoPlayerHolder.vlcController else null
    val vlcIsPlaying by (activeVlcController?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsStateWithLifecycle()
    val vlcDurationMs by (activeVlcController?.durationMs ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0L) }).collectAsStateWithLifecycle()
    val vlcVideoWidth by (activeVlcController?.videoWidth ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsStateWithLifecycle()
    val vlcVideoHeight by (activeVlcController?.videoHeight ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsStateWithLifecycle()
    val vlcHasEnded by (activeVlcController?.hasEnded ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsStateWithLifecycle()
    val vlcError by (activeVlcController?.error ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }).collectAsStateWithLifecycle()
    val vlcAudioTracks by (activeVlcController?.audioTracks ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) }).collectAsStateWithLifecycle()
    val vlcSubtitleTracks by (activeVlcController?.subtitleTracks ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) }).collectAsStateWithLifecycle()

    // Latest state snapshots for listeners & PiP BroadcastReceiver
    val latestVideo by rememberUpdatedState(video)
    val latestPlaylist by rememberUpdatedState(playlistVideos)
    val latestIsPlaylistQueue by rememberUpdatedState(isPlaylistQueue)
    val latestSettings by rememberUpdatedState(settings)
    val latestIsInPipMode by rememberUpdatedState(isInPipMode)
    val latestAudioOnly by rememberUpdatedState(audioOnlyMode)
    val latestRepeatLoop by rememberUpdatedState(repeatLoop)
    val latestSelectSibling by rememberUpdatedState(onSelectSiblingVideo)

    val currentIdx = remember(video.uri, playlistVideos) {
        playlistVideos.indexOfFirst { it.uri == video.uri }
    }
    val hasPrevious = currentIdx > 0
    val hasNext = currentIdx in 0 until playlistVideos.lastIndex

    val skipSettings = remember(
        settings.videoSkipOpening,
        settings.videoSkipEnding,
        settings.videoSkipPreview
    ) { ChapterSkipSettings.from(settings) }

    val activeSkipPrompt = remember(videoChapters, currentChapter, hasNext, skipSettings) {
        ChapterSkipDetector.resolveSkipPrompt(
            chapters = videoChapters,
            currentChapter = currentChapter,
            hasNextVideo = hasNext,
            skipSettings = skipSettings
        )
    }

    fun applyWindowBrightness(value: Float) {
        val win = activity?.window ?: return
        val attrs = win.attributes
        attrs.screenBrightness = value
        win.attributes = attrs
    }

    fun applyImmersiveSystemBars(hide: Boolean) {
        val win = activity?.window ?: return
        val ctrl = WindowCompat.getInsetsController(win, view)
        if (hide) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (win.attributes.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
                    win.attributes = win.attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    }
                }
            } else {
                if (win.attributes.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                    win.attributes = win.attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
            ctrl.isAppearanceLightStatusBars = !extras.isDark
            ctrl.isAppearanceLightNavigationBars = !extras.isDark
        }
    }

    fun touchHud() {
        hudInteractionTick++
    }

    fun persistCurrentProgress(targetVideo: VideoItemEntity = latestVideo, explicitPositionMs: Long? = null) {
        val pos = explicitPositionMs ?: videoPlayerHolder.currentPlaybackPositionMs().takeIf { it > 0L } ?: targetVideo.lastPositionMs
        val watchedMs = watchTracker.consumeAccumulatedMs()
        viewModel.saveVideoProgress(targetVideo, pos, watchedMs)
    }

    fun switchToVideoAtIndex(targetIndex: Int) {
        val list = latestPlaylist
        if (targetIndex !in list.indices) return
        val nextVideo = list[targetIndex]
        if (nextVideo.uri == latestVideo.uri) return
        persistCurrentProgress(latestVideo)
        latestSelectSibling(nextVideo)
    }

    fun handlePreviousAction() {
        touchHud()
        val list = latestPlaylist
        val idx = list.indexOfFirst { it.uri == latestVideo.uri }
        val pos = videoPlayerHolder.currentPlaybackPositionMs()
        when (val action = resolvePreviousVideoAction(idx, list.size, pos, latestIsPlaylistQueue)) {
            is VideoNavAction.RestartCurrent -> {
                viewModel.chapterSkipTracker.onManualSeek(0L, videoChapters)
                if (engine == VideoEngine.VLC) {
                    videoPlayerHolder.vlcController?.seekTo(0L)
                } else {
                    activePlayer?.seekTo(0L)
                }
                seekSignal++
                if (!latestIsInPipMode) gestureHudText = "Restarted"
            }
            is VideoNavAction.SwitchToIndex -> {
                switchToVideoAtIndex(action.targetIndex)
            }
            is VideoNavAction.Unavailable -> {
                if (!latestIsInPipMode) gestureHudText = action.hint
            }
        }
    }

    fun handleNextAction() {
        touchHud()
        val list = latestPlaylist
        val idx = list.indexOfFirst { it.uri == latestVideo.uri }
        when (val action = resolveNextVideoAction(idx, list.size, latestIsPlaylistQueue)) {
            is VideoNavAction.SwitchToIndex -> {
                switchToVideoAtIndex(action.targetIndex)
            }
            is VideoNavAction.Unavailable -> {
                if (!latestIsInPipMode) gestureHudText = action.hint
            }
            is VideoNavAction.RestartCurrent -> Unit
        }
    }

    val videoZeroVolumeMonitor = remember {
        ZeroVolumeMonitor(
            context = context,
            isPlayingProvider = { videoPlayerHolder.player?.isPlaying == true },
            onAutoPause = {
                videoPlayerHolder.player?.pause()
                isPlaying = false
                if (!latestIsInPipMode) gestureHudText = "Paused · Volume at 0"
            },
            onAutoResume = {
                videoPlayerHolder.player?.play()
                isPlaying = true
                if (!latestIsInPipMode) gestureHudText = "Resumed"
            }
        )
    }

    val orientationController = remember(activity, videoPlayerHolder) {
        activity?.let {
            VideoOrientationController(
                activity = it,
                autoOrientationEnabled = { latestSettings.videoAutoOrientation },
                isRotationLocked = { rotationLocked },
                state = videoPlayerHolder.orientationState
            )
        }
    }

    fun togglePlayPause() {
        videoZeroVolumeMonitor.notifyManualUserAction()
        touchHud()
        if (engine == VideoEngine.VLC) {
            val vlc = videoPlayerHolder.vlcController ?: return
            if (vlc.isPlaying.value) {
                vlc.pause()
                isPlaying = false
            } else {
                if (vlc.hasEnded.value) {
                    vlc.seekTo(0L)
                    seekSignal++
                }
                vlc.play()
                isPlaying = true
            }
            return
        }
        val player = activePlayer
        if (player != null) {
            if (player.isPlaying) {
                player.pause()
                isPlaying = false
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    viewModel.chapterSkipTracker.onManualSeek(0L, videoChapters)
                    player.seekTo(0L)
                    seekSignal++
                }
                player.play()
                isPlaying = true
            }
        } else {
            isPlaying = !isPlaying
        }
    }

    fun seekBy(deltaMs: Long) {
        touchHud()
        val cur = videoPlayerHolder.currentPlaybackPositionMs()
        val target = (cur + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
        if (engine == VideoEngine.VLC) {
            val vlc = videoPlayerHolder.vlcController ?: return
            viewModel.chapterSkipTracker.onManualSeek(target, videoChapters)
            vlc.seekTo(target)
            viewModel.updateCurrentChapterForPosition(target, force = true)
            seekSignal++
            if (!latestIsInPipMode) {
                gestureHudText = if (deltaMs >= 0) {
                    "+${deltaMs / 1000}s · ${formatDuration(target)}"
                } else {
                    "${deltaMs / 1000}s · ${formatDuration(target)}"
                }
            }
            return
        }
        val player = activePlayer ?: return
        viewModel.chapterSkipTracker.onManualSeek(target, videoChapters)
        player.setSeekParameters(SeekParameters.DEFAULT)
        player.seekTo(target)
        viewModel.updateCurrentChapterForPosition(target, force = true)
        seekSignal++
        if (!latestIsInPipMode) {
            gestureHudText = if (deltaMs >= 0) {
                "+${deltaMs / 1000}s · ${formatDuration(target)}"
            } else {
                "${deltaMs / 1000}s · ${formatDuration(target)}"
            }
        }
    }

    fun executeSkipPrompt(prompt: ActiveSkipPrompt, isAutoSkip: Boolean) {
        if (!isAutoSkip) {
            performCreamInkLightHaptic(view, latestSettings.hapticFeedback)
            videoZeroVolumeMonitor.notifyManualUserAction()
        }
        val list = latestPlaylist
        val idx = list.indexOfFirst { it.uri == latestVideo.uri }
        val canAdvanceNext = idx in 0 until list.lastIndex

        if (prompt.action == SkipTriggerAction.PLAY_NEXT_EPISODE && canAdvanceNext) {
            skipUndoSnackbar = if (isAutoSkip) {
                AutoSkipUndoState(
                    id = SystemClock.elapsedRealtime(),
                    sourceVideoUri = latestVideo.uri,
                    sourceVideo = latestVideo,
                    chapterIndex = prompt.chapter.index,
                    chapterStartMs = prompt.chapter.startMs,
                    type = prompt.type,
                    message = prompt.type.skippedSnackbarText,
                    switchedToNextEpisode = true
                )
            } else {
                null
            }
            switchToVideoAtIndex(idx + 1)
            return
        }

        val safeEnd = prompt.chapter.endMs.coerceIn(0L, durationMs.coerceAtLeast(prompt.chapter.endMs))
        if (engine == VideoEngine.VLC) {
            val vlc = videoPlayerHolder.vlcController ?: return
            viewModel.chapterSkipTracker.onSkipExecuted(prompt.chapter.index, SystemClock.elapsedRealtime())
            vlc.seekTo(safeEnd)
            if (!vlc.isPlaying.value) {
                vlc.play()
                isPlaying = true
            }
        } else {
            val player = activePlayer ?: return
            viewModel.chapterSkipTracker.onSkipExecuted(prompt.chapter.index, SystemClock.elapsedRealtime())
            player.setSeekParameters(SeekParameters.EXACT)
            player.seekTo(safeEnd)
            if (!player.isPlaying) {
                player.play()
                isPlaying = true
            }
        }
        viewModel.updateCurrentChapterForPosition(safeEnd, force = true)
        seekSignal++

        skipUndoSnackbar = if (isAutoSkip) {
            AutoSkipUndoState(
                id = SystemClock.elapsedRealtime(),
                sourceVideoUri = latestVideo.uri,
                sourceVideo = latestVideo,
                chapterIndex = prompt.chapter.index,
                chapterStartMs = prompt.chapter.startMs,
                type = prompt.type,
                message = prompt.type.skippedSnackbarText,
                switchedToNextEpisode = false
            )
        } else {
            null
        }
    }

    fun handleUndoAutoSkip(undo: AutoSkipUndoState) {
        performCreamInkLightHaptic(view, latestSettings.hapticFeedback)
        skipUndoSnackbar = null
        viewModel.chapterSkipTracker.onUndoAutoSkip(undo.sourceVideoUri, undo.chapterIndex)
        if (undo.switchedToNextEpisode && undo.sourceVideo != null && undo.sourceVideoUri != latestVideo.uri) {
            persistCurrentProgress(latestVideo)
            viewModel.selectSiblingVideoInSession(
                sibling = undo.sourceVideo,
                initialPositionOverrideMs = undo.chapterStartMs
            )
            return
        }
        if (engine == VideoEngine.VLC) {
            val vlc = videoPlayerHolder.vlcController ?: return
            vlc.seekTo(undo.chapterStartMs)
            if (!vlc.isPlaying.value) {
                vlc.play()
                isPlaying = true
            }
        } else {
            val player = activePlayer ?: return
            player.setSeekParameters(SeekParameters.EXACT)
            player.seekTo(undo.chapterStartMs)
            if (!player.isPlaying) {
                player.play()
                isPlaying = true
            }
        }
        viewModel.updateCurrentChapterForPosition(undo.chapterStartMs, force = true)
        seekSignal++
    }

    fun enterPipModeNow() {
        if (activity == null) return
        val params = buildVideoPipParams(
            context = context,
            isPlaying = isPlaying,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            videoWidth = actualVideoWidth,
            videoHeight = actualVideoHeight,
            sourceRectHint = videoSourceRect,
            autoEnterEnabled = isPlaying && !audioOnlyMode
        )
        runCatching { activity.enterPictureInPictureMode(params) }
    }

    fun exitAndPersist() {
        if (engine == VideoEngine.VLC) {
            videoPlayerHolder.vlcController?.let { vlc ->
                vlc.pause()
                persistCurrentProgress(latestVideo, vlc.positionMs.value.coerceAtLeast(0L))
            } ?: persistCurrentProgress(latestVideo)
        } else {
            videoPlayerHolder.player?.let { p ->
                p.playWhenReady = false
                p.pause()
                persistCurrentProgress(latestVideo, p.currentPosition.coerceAtLeast(0L))
            } ?: persistCurrentProgress(latestVideo)
        }
        VideoPlaybackResourceGate.setVideoPlaying(false)
        applyWindowBrightness(originalWindowBrightness)
        orientationController?.restoreUnspecified()
        applyImmersiveSystemBars(hide = false)
        onExit()
    }

    val externalSubLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            externalSubUri = uri
            viewModel.showToast("External subtitle loaded")
        }
    }

    fun captureScreenshot() {
        val surface = surfaceViewRef.value
        if (surface == null || surface.width <= 0 || surface.height <= 0) {
            viewModel.showToast("Video surface not ready for screenshot")
            return
        }
        val bmp = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
        runCatching {
            PixelCopy.request(surface, bmp, { result ->
                if (result == PixelCopy.SUCCESS) {
                    val outDir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
                    val outFile = File(outDir, "yorune_${System.currentTimeMillis()}.png")
                    FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    viewModel.showToast("Screenshot saved: ${outFile.name}")
                } else {
                    viewModel.showToast("Screenshot capture unavailable on this decoder")
                }
            }, Handler(Looper.getMainLooper()))
        }.onFailure {
            viewModel.showToast("Screenshot not supported in current mode")
        }
    }

    BackHandler(enabled = !isInPipMode) { exitAndPersist() }

    DisposableEffect(Unit) {
        viewModel.playback.pauseForVideoPlayback()
        videoZeroVolumeMonitor.setEnabled(latestSettings.zeroVolumeAutoPause)
        videoZeroVolumeMonitor.start()
        if (latestIsInPipMode) {
            orientationController?.onEnterPip()
        } else {
            applyImmersiveSystemBars(hide = true)
        }

        val lcObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isInForeground = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    isInForeground = true
                    if (!latestIsInPipMode) {
                        applyImmersiveSystemBars(hide = true)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    isInForeground = false
                    // Fires on backgrounding without PiP AND when PiP window is dismissed via X button
                    if (!latestAudioOnly && activity?.isChangingConfigurations != true) {
                        if (videoPlayerHolder.engine.value == VideoEngine.VLC) {
                            val vlc = videoPlayerHolder.vlcController
                            if (vlc != null) {
                                val pos = vlc.positionMs.value.coerceAtLeast(0L)
                                vlc.pause()
                                isPlaying = false
                                watchTracker.onPlayingChanged(false)
                                VideoPlaybackResourceGate.setVideoPlaying(false)
                                persistCurrentProgress(latestVideo, pos)
                            }
                        } else {
                            val player = videoPlayerHolder.player
                            if (player != null) {
                                val pos = player.currentPosition.coerceAtLeast(0L)
                                player.playWhenReady = false
                                player.pause()
                                isPlaying = false
                                watchTracker.onPlayingChanged(false)
                                VideoPlaybackResourceGate.setVideoPlaying(false)
                                persistCurrentProgress(latestVideo, pos)
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lcObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lcObserver)
            dragSession.indicatorHideJob?.cancel()
            videoZeroVolumeMonitor.stop()
            videoPlayerHolder.detachSurfaceView(surfaceViewRef.value)
            videoPlayerHolder.vlcController?.detach()

            val isConfigChange = activity?.isChangingConfigurations == true
            if (!isConfigChange) {
                val finalPos = videoPlayerHolder.currentPlaybackPositionMs()
                persistCurrentProgress(latestVideo, finalPos)
                watchTracker.onPlayingChanged(false)
                videoPlayerHolder.releaseSession()
                applyWindowBrightness(originalWindowBrightness)
                orientationController?.restoreUnspecified()
                applyImmersiveSystemBars(hide = false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null) {
                    runCatching { activity.setPictureInPictureParams(buildDisabledAutoPipParams()) }
                }
            }
        }
    }

    // Keep immersive mode active across orientation changes, PiP exit, and sheet dismissals
    val anyModalOpen = showAudioSheet || showSubSheet || showSpeedSheet || showMoreSheet || showBookmarkDialog || showControlCustomizer || showChaptersSection
    LaunchedEffect(configuration.orientation, isInPipMode, anyModalOpen) {
        if (!isInPipMode && !anyModalOpen) {
            applyImmersiveSystemBars(hide = true)
        }
    }

    LaunchedEffect(settings.zeroVolumeAutoPause) {
        videoZeroVolumeMonitor.setEnabled(settings.zeroVolumeAutoPause)
    }

    // ViewModel-scoped ExoPlayer survives rotation and video switches
    DisposableEffect(videoPlayerHolder, preferHwDecode, engine) {
        if (engine == VideoEngine.VLC) {
            activePlayer = null
            return@DisposableEffect onDispose {}
        }
        val player = videoPlayerHolder.getOrCreatePlayer(preferHwDecode)
        activePlayer = player
        isPlaying = player.isPlaying || player.playWhenReady
        val existingDur = player.duration
        if (existingDur > 0L) durationMs = existingDur

        val applyDetectedDims: (com.zykrave.yorune.playback.EffectiveVideoDimensions) -> Unit = { dims ->
            val effW = dims.width.roundToInt().coerceAtLeast(1)
            val effH = dims.height.roundToInt().coerceAtLeast(1)
            actualVideoWidth = effW
            actualVideoHeight = effH
            videoPlayerHolder.actualVideoWidth = effW
            videoPlayerHolder.actualVideoHeight = effH
            val aspect = dims.aspectRatio
            if (aspect.isFinite() && aspect > 0f) {
                videoPlayerHolder.actualAspectRatio = aspect
                aspectLayoutRef.value?.setAspectRatio(aspect)
            }
        }

        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                watchTracker.onPlayingChanged(playing)
                VideoPlaybackResourceGate.setVideoPlaying(playing)
                val d = player.duration
                if (d > 0L) durationMs = d
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = player.duration
                if (d > 0L) durationMs = d
                if (playbackState == Player.STATE_ENDED && !latestRepeatLoop) {
                    val endPos = player.duration.takeIf { it > 0L } ?: latestVideo.durationMs
                    persistCurrentProgress(latestVideo, endPos)
                    if (latestSettings.videoAutoPlayNext) {
                        val list = latestPlaylist
                        val idx = list.indexOfFirst { it.uri == latestVideo.uri }
                        if (idx in 0 until list.lastIndex) {
                            switchToVideoAtIndex(idx + 1)
                        }
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val dims = orientationController?.onVideoSizeChanged(videoSize)
                    ?: computeEffectiveVideoDimensions(videoSize)
                if (dims != null) {
                    applyDetectedDims(dims)
                }
            }

            override fun onRenderedFirstFrame() {
                val dims = orientationController?.onRenderedFirstFrame(player.videoSize)
                    ?: computeEffectiveVideoDimensions(player.videoSize)
                if (dims != null) {
                    applyDetectedDims(dims)
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                subtitleViewRef.value?.setCues(cueGroup.cues)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val aList = mutableListOf<SelectableTrack>()
                val sList = mutableListOf(
                    SelectableTrack("off", "Off", null, -1, selected = false)
                )
                var anySubSelected = false
                tracks.groups.forEachIndexed { gIdx, group ->
                    when (group.type) {
                        C.TRACK_TYPE_AUDIO -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val label = listOfNotNull(
                                    fmt.label,
                                    fmt.language?.uppercase(),
                                    fmt.codecs
                                ).joinToString(" · ").ifBlank { "Audio Track ${aList.size + 1}" }
                                aList.add(
                                    SelectableTrack(
                                        id = "a_${gIdx}_$i",
                                        label = label,
                                        group = group.mediaTrackGroup,
                                        trackIndex = i,
                                        selected = group.isTrackSelected(i)
                                    )
                                )
                            }
                        }
                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                val fmt = group.getTrackFormat(i)
                                val label = listOfNotNull(
                                    fmt.label,
                                    fmt.language?.uppercase()
                                ).joinToString(" · ").ifBlank { "Subtitle ${sList.size}" }
                                val sel = group.isTrackSelected(i)
                                if (sel) anySubSelected = true
                                sList.add(
                                    SelectableTrack(
                                        id = "s_${gIdx}_$i",
                                        label = label,
                                        group = group.mediaTrackGroup,
                                        trackIndex = i,
                                        selected = sel
                                    )
                                )
                            }
                        }
                    }
                }
                if (!anySubSelected) {
                    sList[0] = sList[0].copy(selected = true)
                }
                audioTracks = aList
                subtitleTracks = sList
            }

            override fun onPlayerError(error: PlaybackException) {
                if (shouldAutoFallbackToSoftware(
                        preferHwDecode = preferHwDecode,
                        alreadyFellBackForCurrentVideo = videoPlayerHolder.autoFallbackForUri == latestVideo.uri,
                        errorCode = error.errorCode
                    )
                ) {
                    videoPlayerHolder.switchDecoder(preferHw = false, isAutoFallbackForUri = latestVideo.uri)
                    preferHwDecode = false
                    activeDecoderIsHw = false
                    if (!latestIsInPipMode) gestureHudText = "HW decode failed · Switched to SW"
                } else if (videoPlayerHolder.vlcFallbackForUri != latestVideo.uri && shouldFallbackToVlc(error.errorCode)) {
                    val resumePos = player.currentPosition.coerceAtLeast(0L)
                    val shouldPlay = player.playWhenReady
                    activePlayer = null
                    audioTracks = emptyList()
                    subtitleTracks = emptyList()
                    showChaptersSection = false
                    videoPlayerHolder.switchToVlcFallback(
                        videoUri = latestVideo.uri,
                        externalSubUri = externalSubUri,
                        startPositionMs = resumePos,
                        shouldPlay = shouldPlay
                    )
                } else if (!latestIsInPipMode) {
                    gestureHudText = "Playback error (${error.errorCodeName})"
                }
            }
        }

        val analyticsListener = object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                val isHw = !isSoftwareVideoDecoder(decoderName)
                activeDecoderIsHw = isHw
                videoPlayerHolder.activeDecoderIsHw = isHw
            }
        }

        player.addListener(playerListener)
        player.addAnalyticsListener(analyticsListener)
        if (!latestAudioOnly) {
            surfaceViewRef.value?.let { videoPlayerHolder.attachSurfaceView(it) }
        }
        player.repeatMode = if (repeatLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.playbackParameters = PlaybackParameters(playbackSpeed)

        // If re-attaching to an already-playing video after a configuration change, sync existing dimensions
        computeEffectiveVideoDimensions(player.videoSize)?.let { applyDetectedDims(it) }

        onDispose {
            player.removeListener(playerListener)
            player.removeAnalyticsListener(analyticsListener)
        }
    }

    LaunchedEffect(engine, vlcIsPlaying) {
        if (engine == VideoEngine.VLC) {
            isPlaying = vlcIsPlaying
            watchTracker.onPlayingChanged(vlcIsPlaying)
            VideoPlaybackResourceGate.setVideoPlaying(vlcIsPlaying)
        }
    }

    LaunchedEffect(engine, vlcDurationMs) {
        if (engine == VideoEngine.VLC && vlcDurationMs > 0L) {
            durationMs = vlcDurationMs
        }
    }

    LaunchedEffect(engine, vlcVideoWidth, vlcVideoHeight) {
        if (engine == VideoEngine.VLC && vlcVideoWidth > 0 && vlcVideoHeight > 0) {
            actualVideoWidth = vlcVideoWidth
            actualVideoHeight = vlcVideoHeight
            videoPlayerHolder.actualVideoWidth = vlcVideoWidth
            videoPlayerHolder.actualVideoHeight = vlcVideoHeight
            videoPlayerHolder.actualAspectRatio = vlcVideoWidth.toFloat() / vlcVideoHeight.toFloat()
            orientationController?.onVideoSizeChanged(vlcVideoWidth, vlcVideoHeight, 1f, 0)
        }
    }

    LaunchedEffect(engine, vlcHasEnded) {
        if (engine == VideoEngine.VLC && vlcHasEnded) {
            val vlc = videoPlayerHolder.vlcController
            if (latestRepeatLoop && vlc != null) {
                vlc.seekTo(0L)
                vlc.play()
                seekSignal++
            } else {
                val list = latestPlaylist
                val idx = list.indexOfFirst { it.uri == latestVideo.uri }
                if (idx in 0 until list.lastIndex && latestSettings.videoAutoPlayNext) {
                    switchToVideoAtIndex(idx + 1)
                }
            }
        }
    }

    LaunchedEffect(engine, vlcError) {
        if (engine == VideoEngine.VLC && vlcError != null && !latestIsInPipMode) {
            gestureHudText = "Playback error"
        }
    }

    LaunchedEffect(engine, vlcAudioTracks, vlcSubtitleTracks) {
        if (engine == VideoEngine.VLC) {
            audioTracks = vlcAudioTracks.map { t ->
                SelectableTrack(
                    id = "vlc_a_${t.id}",
                    label = t.label,
                    group = null,
                    trackIndex = t.id,
                    selected = t.selected
                )
            }
            val anySubSelected = vlcSubtitleTracks.any { it.selected }
            subtitleTracks = buildList {
                add(SelectableTrack("off", "Off", null, -1, selected = !anySubSelected))
                vlcSubtitleTracks.forEach { t ->
                    add(
                        SelectableTrack(
                            id = "vlc_s_${t.id}",
                            label = t.label,
                            group = null,
                            trackIndex = t.id,
                            selected = t.selected
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(video.uri, externalSubUri, activePlayer, engine) {
        val targetEngine = videoPlayerHolder.prepareEngineForVideo(video.uri, video.title)
        val defaultStartMs = (initialPositionOverrideMs ?: video.lastPositionMs).coerceAtLeast(0L)

        if (targetEngine == VideoEngine.VLC) {
            showChaptersSection = false
            viewModel.chapterSkipTracker.onVideoStarted(video.uri, defaultStartMs)
            val loaded = videoPlayerHolder.loadVlcIfNeeded(
                videoUri = video.uri,
                externalSubUri = externalSubUri,
                defaultStartPositionMs = defaultStartMs,
                repeatLoop = repeatLoop,
                playbackSpeed = playbackSpeed,
                onNewVideoStarted = {
                    orientationController?.onVideoChanged(video.uri)
                    hasManualOrientationOverride = orientationController?.hasManualOverride == true
                    viewModel.recordVideoOpened(video)
                }
            )
            viewModel.loadChaptersForVideo(
                videoUri = video.uri,
                knownDurationMs = durationMs.takeIf { it > 1L } ?: video.durationMs
            )
            if (loaded) {
                seekSignal++
            }
            return@LaunchedEffect
        }

        if (activePlayer == null) return@LaunchedEffect

        // If the previous video auto-fell back to SW, restore default HW for the next video
        val prevFallbackUri = videoPlayerHolder.autoFallbackForUri
        if (prevFallbackUri != null && prevFallbackUri != video.uri) {
            videoPlayerHolder.autoFallbackForUri = null
            if (!preferHwDecode && settings.videoDefaultHwDecode) {
                videoPlayerHolder.pendingDecoderSwitchPosMs = null
                videoPlayerHolder.pendingDecoderSwitchPlayWhenReady = null
                preferHwDecode = true
                return@LaunchedEffect
            }
        }

        viewModel.chapterSkipTracker.onVideoStarted(video.uri, defaultStartMs)
        val loaded = videoPlayerHolder.loadMediaIfNeeded(
            videoUri = video.uri,
            externalSubUri = externalSubUri,
            defaultStartPositionMs = defaultStartMs,
            repeatLoop = repeatLoop,
            playbackSpeed = playbackSpeed,
            onNewVideoStarted = {
                orientationController?.onVideoChanged(video.uri)
                hasManualOrientationOverride = orientationController?.hasManualOverride == true
                viewModel.recordVideoOpened(video)
            }
        )
        viewModel.loadChaptersForVideo(
            videoUri = video.uri,
            knownDurationMs = durationMs.takeIf { it > 1L } ?: video.durationMs
        )
        if (loaded) {
            seekSignal++
        }
    }

    // Clear stale same-video undo snackbar if the user manually switched to another video
    LaunchedEffect(video.uri) {
        val activeUndo = skipUndoSnackbar
        if (activeUndo != null && !activeUndo.switchedToNextEpisode && activeUndo.sourceVideoUri != video.uri) {
            skipUndoSnackbar = null
        }
    }

    LaunchedEffect(skipUndoSnackbar?.id) {
        val activeId = skipUndoSnackbar?.id ?: return@LaunchedEffect
        delay(SKIP_UNDO_SNACKBAR_DURATION_MS)
        if (skipUndoSnackbar?.id == activeId) {
            skipUndoSnackbar = null
        }
    }

    // Evaluate Auto-Skip on natural chapter entry (runs in fullscreen AND Picture-in-Picture)
    LaunchedEffect(video.uri, videoChapters, currentChapter, isPlaying, hasNext, skipSettings, activePlayer, engine) {
        if (engine == VideoEngine.EXO && activePlayer == null) return@LaunchedEffect
        val decision = viewModel.chapterSkipTracker.evaluateAutoSkip(
            videoUri = video.uri,
            positionMs = videoPlayerHolder.currentPlaybackPositionMs(),
            chapters = videoChapters,
            currentChapter = currentChapter,
            hasNextVideo = hasNext,
            skipSettings = skipSettings,
            isPlaying = isPlaying,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )
        if (decision != null) {
            executeSkipPrompt(decision, isAutoSkip = true)
        }
    }

    // Keep chapter bounds synced once ExoPlayer/VLC reports the true video duration
    LaunchedEffect(video.uri, durationMs) {
        if (durationMs > 1L) {
            viewModel.updateVideoDurationForChapters(video.uri, durationMs)
        }
    }

    // Track currentChapter at ~4 Hz while playing (and immediately on manual seek), zero work when fewer than 2 chapters exist
    val hasChapters = videoChapters.size >= 2
    LaunchedEffect(hasChapters) {
        if (!hasChapters) {
            showChaptersSection = false
            scrubPreviewText = null
        }
    }
    LaunchedEffect(activePlayer, engine, isPlaying, hasChapters) {
        if (!hasChapters) return@LaunchedEffect
        if (engine == VideoEngine.EXO && activePlayer == null) return@LaunchedEffect
        viewModel.updateCurrentChapterForPosition(
            positionMs = videoPlayerHolder.currentPlaybackPositionMs(),
            force = true
        )
        launch {
            snapshotFlow { seekSignalState.intValue }.collect {
                viewModel.updateCurrentChapterForPosition(
                    positionMs = videoPlayerHolder.currentPlaybackPositionMs(),
                    force = true
                )
            }
        }
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            delay(250L)
            viewModel.updateCurrentChapterForPosition(
                positionMs = videoPlayerHolder.currentPlaybackPositionMs(),
                force = false
            )
        }
    }

    LaunchedEffect(repeatLoop, activePlayer) {
        videoPlayerHolder.repeatLoop = repeatLoop
        activePlayer?.repeatMode = if (repeatLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(engine, aspectMode) {
        if (engine == VideoEngine.VLC) {
            videoPlayerHolder.vlcController?.setScaleType(aspectMode.toVlcScaleType())
        }
    }

    LaunchedEffect(audioOnlyMode, activePlayer, engine) {
        videoPlayerHolder.audioOnlyMode = audioOnlyMode
        if (engine == VideoEngine.VLC) {
            val vlcLayout = vlcLayoutRef.value
            val vlc = videoPlayerHolder.vlcController
            if (audioOnlyMode) {
                vlc?.detach()
            } else if (vlcLayout != null) {
                vlc?.attachTo(vlcLayout)
            }
            return@LaunchedEffect
        }
        val surface = surfaceViewRef.value
        if (audioOnlyMode) {
            videoPlayerHolder.detachSurfaceView(surface)
        } else if (surface != null) {
            videoPlayerHolder.attachSurfaceView(surface)
        }
    }

    LaunchedEffect(
        isPlaying,
        hasPrevious,
        hasNext,
        actualVideoWidth,
        actualVideoHeight,
        videoSourceRect,
        audioOnlyMode,
        isInPipMode
    ) {
        if (activity != null) {
            val params = buildVideoPipParams(
                context = context,
                isPlaying = isPlaying,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                videoWidth = actualVideoWidth,
                videoHeight = actualVideoHeight,
                sourceRectHint = videoSourceRect,
                autoEnterEnabled = isPlaying && !audioOnlyMode
            )
            runCatching { activity.setPictureInPictureParams(params) }
        }
    }

    DisposableEffect(isInPipMode) {
        if (!isInPipMode) {
            return@DisposableEffect onDispose {}
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    VideoPipActions.ACTION_PREVIOUS -> handlePreviousAction()
                    VideoPipActions.ACTION_PLAY_PAUSE -> togglePlayPause()
                    VideoPipActions.ACTION_NEXT -> handleNextAction()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(VideoPipActions.ACTION_PREVIOUS)
            addAction(VideoPipActions.ACTION_PLAY_PAUSE)
            addAction(VideoPipActions.ACTION_NEXT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            wasInPipMode = true
            controlsVisible = false
            gestureHudText = null
            scrubPreviewText = null
            verticalIndicatorVisible = false
            showAudioSheet = false
            showSubSheet = false
            showSpeedSheet = false
            showMoreSheet = false
            showBookmarkDialog = false
            showControlCustomizer = false
            showChaptersSection = false
            orientationController?.onEnterPip()
            applyWindowBrightness(originalWindowBrightness)
        } else if (wasInPipMode) {
            wasInPipMode = false
            val isExpanded = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isExpanded) {
                // Expanded back from PiP -> restore full UI & re-apply orientation at the same playback position
                controlsVisible = true
                touchHud()
                applyImmersiveSystemBars(hide = true)
                if (hasAdjustedBrightness) {
                    applyWindowBrightness(currentBrightness)
                }
                orientationController?.onExitPipToFullscreen()
                hasManualOrientationOverride = orientationController?.hasManualOverride == true
            } else {
                // Closed via PiP X button -> ensure paused, saved, and silent
                if (videoPlayerHolder.engine.value == VideoEngine.VLC) {
                    val vlc = videoPlayerHolder.vlcController
                    if (vlc != null) {
                        val pos = vlc.positionMs.value.coerceAtLeast(0L)
                        vlc.pause()
                        isPlaying = false
                        watchTracker.onPlayingChanged(false)
                        VideoPlaybackResourceGate.setVideoPlaying(false)
                        persistCurrentProgress(latestVideo, pos)
                    }
                } else {
                    val player = videoPlayerHolder.player
                    if (player != null) {
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        player.playWhenReady = false
                        player.pause()
                        isPlaying = false
                        watchTracker.onPlayingChanged(false)
                        VideoPlaybackResourceGate.setVideoPlaying(false)
                        persistCurrentProgress(latestVideo, pos)
                    }
                }
            }
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, screenLocked, hudInteractionTick, isInPipMode, showChaptersSection) {
        if (controlsVisible && isPlaying && !screenLocked && !isInPipMode && !showChaptersSection) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(isPlaying, abPointAMs, abPointBMs, activePlayer, engine) {
        val a = abPointAMs
        val b = abPointBMs
        if (!isPlaying || a == null || b == null) return@LaunchedEffect
        if (engine == VideoEngine.VLC) {
            val vlc = videoPlayerHolder.vlcController ?: return@LaunchedEffect
            while (true) {
                if (vlc.positionMs.value >= b) {
                    vlc.seekTo(a)
                    seekSignal++
                }
                delay(150L)
            }
        } else {
            val player = activePlayer ?: return@LaunchedEffect
            while (true) {
                if (player.currentPosition >= b) {
                    player.seekTo(a)
                    seekSignal++
                }
                delay(150L)
            }
        }
    }

    LaunchedEffect(sleepTimerMins) {
        if (sleepTimerMins > 0) {
            delay(sleepTimerMins * 60_000L)
            activePlayer?.pause()
            isPlaying = false
            sleepTimerMins = 0
            if (!latestIsInPipMode) gestureHudText = "Sleep timer paused video"
        }
    }

    val hiddenCtrls = settings.hiddenVideoControls

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.playerCanvas)
            .testTag("video_player_screen")
            .videoPlayerGestures(
                isInPipMode = isInPipMode || showChaptersSection,
                screenLocked = screenLocked,
                pinchZoomEnabled = settings.videoPinchZoom,
                longPressEnabled = settings.videoLongPress == VideoGestureAction.SPEED_BOOST,
                onSingleTap = {
                    controlsVisible = !controlsVisible
                    touchHud()
                },
                onDoubleTap = { isLeftHalf ->
                    val action = if (isLeftHalf) settings.videoDoubleTapLeft else settings.videoDoubleTapRight
                    when (action) {
                        VideoGestureAction.SEEK_BACKWARD -> seekBy(-10_000L)
                        VideoGestureAction.SEEK_FORWARD -> seekBy(10_000L)
                        VideoGestureAction.PLAY_PAUSE -> togglePlayPause()
                        else -> Unit
                    }
                },
                onLongPressStart = {
                    dragSession.speedBeforeLongPress = playbackSpeed
                    isLongPressSpeedActive = true
                    if (engine == VideoEngine.VLC) {
                        videoPlayerHolder.vlcController?.setRate(2.0f)
                    } else {
                        activePlayer?.playbackParameters = PlaybackParameters(2.0f)
                    }
                    gestureHudText = "2.0x Speed"
                },
                onLongPressEnd = {
                    isLongPressSpeedActive = false
                    if (engine == VideoEngine.VLC) {
                        videoPlayerHolder.vlcController?.setRate(dragSession.speedBeforeLongPress)
                    } else {
                        activePlayer?.playbackParameters = PlaybackParameters(dragSession.speedBeforeLongPress)
                    }
                    gestureHudText = null
                },
                onDragStart = { axis ->
                    when (axis) {
                        LockedGestureAxis.HORIZONTAL_SEEK -> {
                            if (settings.videoHorizontalSwipe == VideoGestureAction.SEEK_SCRUB) {
                                viewModel.chapterSkipTracker.onScrubbingChanged(true)
                                val startPos = videoPlayerHolder.currentPlaybackPositionMs()
                                dragSession.startSeekPosMs = startPos
                                dragSession.lastScrubTargetMs = startPos
                                dragSession.lastDispatchedSeekUptimeMs = 0L
                                dragSession.lastDispatchedSeekTargetMs = startPos
                                activePlayer?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                            }
                        }
                        LockedGestureAxis.VERTICAL_LEFT, LockedGestureAxis.VERTICAL_RIGHT -> {
                            val action = if (axis == LockedGestureAxis.VERTICAL_LEFT) {
                                settings.videoLeftVerticalSwipe
                            } else {
                                settings.videoRightVerticalSwipe
                            }
                            when (action) {
                                VideoGestureAction.VOLUME -> {
                                    dragSession.indicatorHideJob?.cancel()
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    dragSession.startVolumeFraction = curVol.toFloat() / maxVolume.toFloat()
                                    dragSession.lastAppliedStreamVolume = curVol
                                    val pct = if (curVol == 0) 0 else ((curVol.toFloat() / maxVolume) * 100f).roundToInt().coerceIn(1, 100)
                                    verticalIndicatorState = VerticalLevelIndicatorState(
                                        kind = VerticalIndicatorKind.VOLUME,
                                        fraction = if (curVol == 0) 0f else dragSession.startVolumeFraction,
                                        percent = pct,
                                        isMuted = curVol == 0
                                    )
                                    verticalIndicatorVisible = true
                                }
                                VideoGestureAction.BRIGHTNESS -> {
                                    dragSession.indicatorHideJob?.cancel()
                                    val initialB = if (hasAdjustedBrightness) {
                                        currentBrightness
                                    } else {
                                        readInitialWindowBrightness(context, activity).also { currentBrightness = it }
                                    }
                                    dragSession.startBrightness = initialB
                                    verticalIndicatorState = VerticalLevelIndicatorState(
                                        kind = VerticalIndicatorKind.BRIGHTNESS,
                                        fraction = initialB,
                                        percent = (initialB * 100f).roundToInt().coerceIn(1, 100),
                                        isMuted = false
                                    )
                                    verticalIndicatorVisible = true
                                }
                                else -> Unit
                            }
                        }
                    }
                },
                onDragUpdate = { axis, cumulativeDx, cumulativeDy, widthPx, heightPx ->
                    when (axis) {
                        LockedGestureAxis.HORIZONTAL_SEEK -> {
                            if (settings.videoHorizontalSwipe == VideoGestureAction.SEEK_SCRUB) {
                                val target = computeHorizontalSeekTarget(
                                    startPositionMs = dragSession.startSeekPosMs,
                                    cumulativeDxPx = cumulativeDx,
                                    containerWidthPx = widthPx,
                                    durationMs = durationMs
                                )
                                dragSession.lastScrubTargetMs = target
                                viewModel.chapterSkipTracker.onManualSeek(target, videoChapters)
                                val nowUptimeMs = SystemClock.uptimeMillis()
                                val minIntervalMs = if (engine == VideoEngine.VLC) 150L else 100L
                                val timeElapsedOk = nowUptimeMs - dragSession.lastDispatchedSeekUptimeMs >= minIntervalMs
                                val targetDeltaOk = kotlin.math.abs(target - dragSession.lastDispatchedSeekTargetMs) >= 250L
                                if (target != dragSession.lastDispatchedSeekTargetMs && timeElapsedOk && targetDeltaOk) {
                                    dragSession.lastDispatchedSeekUptimeMs = nowUptimeMs
                                    dragSession.lastDispatchedSeekTargetMs = target
                                    if (engine == VideoEngine.VLC) {
                                        videoPlayerHolder.vlcController?.seekTo(target)
                                    } else {
                                        activePlayer?.seekTo(target)
                                    }
                                }
                                seekSignal++
                                gestureHudText = formatScrubPreviewLabel(target, videoChapters)
                            }
                        }
                        LockedGestureAxis.VERTICAL_LEFT, LockedGestureAxis.VERTICAL_RIGHT -> {
                            val action = if (axis == LockedGestureAxis.VERTICAL_LEFT) {
                                settings.videoLeftVerticalSwipe
                            } else {
                                settings.videoRightVerticalSwipe
                            }
                            when (action) {
                                VideoGestureAction.VOLUME -> {
                                    val res = computeVolumeForDrag(
                                        startFraction = dragSession.startVolumeFraction,
                                        cumulativeDyPx = cumulativeDy,
                                        containerHeightPx = heightPx,
                                        maxVolume = maxVolume
                                    )
                                    if (res.streamVolume != dragSession.lastAppliedStreamVolume) {
                                        dragSession.lastAppliedStreamVolume = res.streamVolume
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, res.streamVolume, 0)
                                        videoZeroVolumeMonitor.checkCurrentVolume()
                                    }
                                    verticalIndicatorState = VerticalLevelIndicatorState(
                                        kind = VerticalIndicatorKind.VOLUME,
                                        fraction = res.visualFraction,
                                        percent = res.percent,
                                        isMuted = res.isMuted
                                    )
                                    verticalIndicatorVisible = true
                                }
                                VideoGestureAction.BRIGHTNESS -> {
                                    val nextBrightness = computeBrightnessForDrag(
                                        startBrightness = dragSession.startBrightness,
                                        cumulativeDyPx = cumulativeDy,
                                        containerHeightPx = heightPx,
                                        minBrightness = VIDEO_MIN_BRIGHTNESS
                                    )
                                    currentBrightness = nextBrightness
                                    hasAdjustedBrightness = true
                                    applyWindowBrightness(nextBrightness)
                                    verticalIndicatorState = VerticalLevelIndicatorState(
                                        kind = VerticalIndicatorKind.BRIGHTNESS,
                                        fraction = nextBrightness,
                                        percent = (nextBrightness * 100f).roundToInt().coerceIn(1, 100),
                                        isMuted = false
                                    )
                                    verticalIndicatorVisible = true
                                }
                                else -> Unit
                            }
                        }
                    }
                },
                onDragEnd = { axis ->
                    when (axis) {
                        LockedGestureAxis.HORIZONTAL_SEEK -> {
                            if (settings.videoHorizontalSwipe == VideoGestureAction.SEEK_SCRUB) {
                                viewModel.chapterSkipTracker.onManualSeek(dragSession.lastScrubTargetMs, videoChapters)
                                viewModel.chapterSkipTracker.onScrubbingChanged(false)
                                if (engine == VideoEngine.VLC) {
                                    videoPlayerHolder.vlcController?.seekTo(dragSession.lastScrubTargetMs)
                                } else {
                                    activePlayer?.setSeekParameters(SeekParameters.DEFAULT)
                                    activePlayer?.seekTo(dragSession.lastScrubTargetMs)
                                }
                                viewModel.updateCurrentChapterForPosition(dragSession.lastScrubTargetMs, force = true)
                                seekSignal++
                            }
                        }
                        LockedGestureAxis.VERTICAL_LEFT, LockedGestureAxis.VERTICAL_RIGHT -> {
                            dragSession.indicatorHideJob?.cancel()
                            dragSession.indicatorHideJob = scope.launch {
                                delay(VIDEO_GESTURE_INDICATOR_FADE_DELAY_MS)
                                verticalIndicatorVisible = false
                            }
                        }
                    }
                },
                onPinchZoom = { zoomFactor ->
                    zoomScale = (zoomScale * zoomFactor).coerceIn(0.6f, 3.0f)
                    videoPlayerHolder.zoomScale = zoomScale
                    gestureHudText = "Zoom ${(zoomScale * 100f).roundToInt()}%"
                }
            )
    ) {
        // Explicit SurfaceView inside AspectRatioFrameLayout + SubtitleView (no TextureView, no PlayerView)
        if (!audioOnlyMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        val rect = Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt())
                        if (rect.width() > 0 && rect.height() > 0 && rect != videoSourceRect) {
                            videoSourceRect = rect
                        }
                    }
            ) {
                val fallbackTextCol = colors.onOverlay.toArgb()
                val canvasArgb = colors.playerCanvas.toArgb()
                val subBgArgb = colors.playerCanvas.copy(alpha = settings.subtitleBgOpacity.coerceIn(0f, 1f)).toArgb()
                val subTextArgb = remember(settings.subtitleColorHex, fallbackTextCol) {
                    runCatching { AndroidColor.parseColor(settings.subtitleColorHex) }.getOrDefault(fallbackTextCol)
                }

                if (engine == VideoEngine.VLC) {
                    AndroidView(
                        factory = { ctx ->
                            VLCVideoLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                keepScreenOn = true
                                vlcLayoutRef.value = this
                                val vlcLayout = this
                                videoPlayerHolder.getOrCreateVlcController().apply {
                                    setScaleType(aspectMode.toVlcScaleType())
                                    attachTo(vlcLayout)
                                }
                            }
                        },
                        update = { layout ->
                            layout.keepScreenOn = isPlaying
                            vlcLayoutRef.value = layout
                            videoPlayerHolder.vlcController?.apply {
                                setScaleType(aspectMode.toVlcScaleType())
                                attachTo(layout)
                            }
                        },
                        onRelease = {
                            videoPlayerHolder.vlcController?.detach()
                            vlcLayoutRef.value = null
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                            }
                            .testTag("video_vlc_surface_view")
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            val root = FrameLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                keepScreenOn = true
                            }
                            val aspectLayout = AspectRatioFrameLayout(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    Gravity.CENTER
                                )
                                resizeMode = aspectMode.resizeMode
                                if (videoPlayerHolder.actualAspectRatio > 0f) {
                                    setAspectRatio(videoPlayerHolder.actualAspectRatio)
                                }
                            }
                            val surfaceView = SurfaceView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                            val subtitleView = SubtitleView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                            aspectLayout.addView(surfaceView)
                            root.addView(aspectLayout)
                            root.addView(subtitleView)

                            aspectLayoutRef.value = aspectLayout
                            surfaceViewRef.value = surfaceView
                            subtitleViewRef.value = subtitleView
                            videoPlayerHolder.attachSurfaceView(surfaceView)
                            root
                        },
                        update = { root ->
                            val aspectLayout = aspectLayoutRef.value
                            val surfaceView = surfaceViewRef.value
                            val subtitleView = subtitleViewRef.value

                            root.keepScreenOn = isPlaying
                            aspectLayout?.let { al ->
                                if (al.resizeMode != aspectMode.resizeMode) {
                                    al.resizeMode = aspectMode.resizeMode
                                }
                                if (al.scaleX != zoomScale) al.scaleX = zoomScale
                                if (al.scaleY != zoomScale) al.scaleY = zoomScale
                            }
                            if (surfaceView != null && activePlayer != null) {
                                videoPlayerHolder.attachSurfaceView(surfaceView)
                            }
                            subtitleView?.let { sv ->
                                sv.setStyle(
                                    CaptionStyleCompat(
                                        subTextArgb,
                                        subBgArgb,
                                        0,
                                        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                        canvasArgb,
                                        null
                                    )
                                )
                                sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, settings.subtitleFontSizeSp.toFloat())
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("video_surface_view")
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = colors.onOverlay,
                        modifier = Modifier.size(56.dp)
                    )
                    if (!isInPipMode) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Audio-Only Video Mode",
                            color = colors.onOverlay,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        // In Picture-in-Picture mode, hide ALL overlays, HUD badges, indicators, and sheets
        if (!isInPipMode) {
            val safeHudInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

            // Vertical Brightness (LEFT) and Volume (RIGHT) level indicator (respects display cutouts)
            val indicator = verticalIndicatorState
            if (indicator != null) {
                val align = if (indicator.kind == VerticalIndicatorKind.VOLUME) {
                    Alignment.CenterEnd
                } else {
                    Alignment.CenterStart
                }
                VerticalGestureLevelIndicator(
                    state = indicator,
                    visible = verticalIndicatorVisible,
                    modifier = Modifier
                        .align(align)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(horizontal = 24.dp)
                )
            }

            // Transient Gesture / Scrub Preview HUD pill (isolated so HUD updates never recompose VideoPlayerScreen)
            VideoGestureHudPill(
                gestureHudTextProvider = { gestureHudTextState.value },
                scrubPreviewTextProvider = { scrubPreviewTextState.value },
                isLongPressSpeedActive = isLongPressSpeedActive,
                onClearGestureHud = { gestureHudTextState.value = null },
                safeHudInsets = safeHudInsets,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Full Controls Overlay (animated via graphicsLayer alpha, isolated 4Hz timeline bar)
            VideoControlsOverlay(
                video = video,
                player = activePlayer,
                durationMs = durationMs,
                isPlaying = isPlaying,
                controlsVisible = controlsVisible,
                isInForeground = isInForeground,
                isInPipMode = isInPipMode,
                screenLocked = screenLocked,
                activeDecoderIsHw = activeDecoderIsHw,
                audioOnlyMode = audioOnlyMode,
                orientationOverridden = hasManualOrientationOverride,
                playbackSpeed = playbackSpeed,
                repeatLoop = repeatLoop,
                abActive = abPointAMs != null,
                zoomScale = zoomScale,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                hiddenCtrls = hiddenCtrls,
                seekSignalProvider = { seekSignalState.intValue },
                chapters = videoChapters,
                currentChapter = currentChapter,
                chaptersSheetOpen = showChaptersSection,
                onExit = { exitAndPersist() },
                onToggleDecoder = {
                    val nextHw = !preferHwDecode
                    videoPlayerHolder.switchDecoder(preferHw = nextHw, isAutoFallbackForUri = null)
                    preferHwDecode = nextHw
                    activeDecoderIsHw = nextHw
                    touchHud()
                    gestureHudText = if (nextHw) "HW Hardware Decoding" else "SW Software Decoding"
                },
                onOpenAudioSheet = { showAudioSheet = true; touchHud() },
                onOpenSubSheet = { showSubSheet = true; touchHud() },
                onOpenMoreSheet = { showMoreSheet = true; touchHud() },
                onOpenChapters = {
                    if (hasChapters) {
                        controlsVisible = true
                        showChaptersSection = true
                        touchHud()
                    }
                },
                onPrevious = { handlePreviousAction() },
                onTogglePlayPause = { togglePlayPause() },
                onNext = { handleNextAction() },
                onToggleAudioOnly = { audioOnlyMode = !audioOnlyMode; touchHud() },
                onLockScreen = { screenLocked = true; touchHud() },
                onUnlockScreen = { screenLocked = false; touchHud() },
                onRotateScreen = {
                    val target = orientationController?.toggleManualOrientation()
                    hasManualOrientationOverride = orientationController?.hasManualOverride == true
                    if (target != null && !latestIsInPipMode) {
                        gestureHudText = if (target == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                            "Landscape"
                        } else {
                            "Portrait"
                        }
                    }
                    touchHud()
                },
                onOpenSpeedSheet = { showSpeedSheet = true; touchHud() },
                onToggleRepeat = {
                    repeatLoop = !repeatLoop
                    gestureHudText = if (repeatLoop) "Loop On" else "Loop Off"
                    touchHud()
                },
                onCycleAbRepeat = {
                    val curPos = videoPlayerHolder.currentPlaybackPositionMs()
                    when {
                        abPointAMs == null -> {
                            abPointAMs = curPos
                            gestureHudText = "A-B Loop: Point A set"
                        }
                        abPointBMs == null -> {
                            abPointBMs = curPos.coerceAtLeast((abPointAMs ?: 0L) + 1_000L)
                            gestureHudText = "A-B Loop active"
                        }
                        else -> {
                            abPointAMs = null
                            abPointBMs = null
                            gestureHudText = "A-B Loop cleared"
                        }
                    }
                    touchHud()
                },
                onScreenshot = { captureScreenshot(); touchHud() },
                onCycleZoom = {
                    zoomScale = when {
                        zoomScale < 1.2f -> 1.35f
                        zoomScale < 1.7f -> 1.75f
                        else -> 1.0f
                    }
                    videoPlayerHolder.zoomScale = zoomScale
                    gestureHudText = "Zoom ${(zoomScale * 100f).roundToInt()}%"
                    touchHud()
                },
                onEnterPip = { enterPipModeNow() },
                onCycleAspect = {
                    aspectMode = VideoAspectMode.entries[(aspectMode.ordinal + 1) % VideoAspectMode.entries.size]
                    videoPlayerHolder.aspectModeOrdinal = aspectMode.ordinal
                    gestureHudText = "Aspect: ${aspectMode.label}"
                    touchHud()
                },
                onPositionSeeked = { targetMs ->
                    viewModel.chapterSkipTracker.onManualSeek(targetMs, videoChapters)
                    seekSignal++
                    viewModel.updateCurrentChapterForPosition(targetMs, force = true)
                },
                onScrubPreviewChanged = { preview ->
                    scrubPreviewText = preview
                },
                onTouchHud = { touchHud() },
                onScrubbingChanged = { scrubbing ->
                    viewModel.chapterSkipTracker.onScrubbingChanged(scrubbing)
                },
                externalPositionMsFlow = if (engine == VideoEngine.VLC) activeVlcController?.positionMs else null,
                onExternalSeekTo = if (engine == VideoEngine.VLC) {
                    { targetMs ->
                        videoPlayerHolder.vlcController?.seekTo(targetMs)
                        seekSignal++
                    }
                } else {
                    null
                }
            )

            // Skip Opening / Ending / Preview / Next Episode floating pill & Auto-Skip Undo snackbar
            // Hidden in PiP mode (outside this block), hidden when chapters sheet or screen lock is active
            VideoChapterSkipOverlay(
                videoUri = video.uri,
                skipPrompt = activeSkipPrompt,
                controlsVisible = controlsVisible,
                suppressPill = screenLocked || showChaptersSection,
                undoState = skipUndoSnackbar,
                onSkipClick = { prompt -> executeSkipPrompt(prompt, isAutoSkip = false) },
                onUndoClick = { undo -> handleUndoAutoSkip(undo) }
            )

            // Chapters bottom sheet (portrait) / right side panel (landscape) — hidden in PiP and when < 2 chapters
            if (hasChapters) {
                VideoChaptersOverlay(
                    visible = showChaptersSection,
                    videoUri = video.uri,
                    chapters = videoChapters,
                    currentChapter = currentChapter,
                    onSelectChapter = { chapter ->
                        viewModel.chapterSkipTracker.onManualSeek(chapter.startMs, videoChapters)
                        if (viewModel.seekToChapter(chapter.index)) {
                            videoZeroVolumeMonitor.notifyManualUserAction()
                            if (engine == VideoEngine.VLC) {
                                videoPlayerHolder.vlcController?.let { vlc ->
                                    if (!vlc.isPlaying.value) {
                                        vlc.play()
                                        isPlaying = true
                                    }
                                }
                            } else {
                                activePlayer?.let { p ->
                                    if (!p.isPlaying) {
                                        p.play()
                                        isPlaying = true
                                    }
                                }
                            }
                            seekSignal++
                        }
                        showChaptersSection = false
                        touchHud()
                    },
                    onPreviousChapter = {
                        val pos = videoPlayerHolder.currentPlaybackPositionMs()
                        val targetIdx = com.zykrave.yorune.data.media.ChapterNavigation.resolvePreviousChapterIndex(videoChapters, pos)
                        if (targetIdx != null) {
                            videoChapters.getOrNull(targetIdx)?.let {
                                viewModel.chapterSkipTracker.onManualSeek(it.startMs, videoChapters)
                            }
                        }
                        if (viewModel.previousChapter()) {
                            seekSignal++
                            touchHud()
                        }
                    },
                    onNextChapter = {
                        val pos = videoPlayerHolder.currentPlaybackPositionMs()
                        val targetIdx = com.zykrave.yorune.data.media.ChapterNavigation.resolveNextChapterIndex(videoChapters, pos)
                        if (targetIdx != null) {
                            videoChapters.getOrNull(targetIdx)?.let {
                                viewModel.chapterSkipTracker.onManualSeek(it.startMs, videoChapters)
                            }
                        }
                        if (viewModel.nextChapter()) {
                            seekSignal++
                            touchHud()
                        }
                    },
                    onDismiss = {
                        showChaptersSection = false
                        touchHud()
                    }
                )
            }
        }
    }

    // Modal sheets & dialogs (suppressed automatically in PiP mode)
    if (!isInPipMode) {
        VideoPlayerSheets(
            context = context,
            video = video,
            player = activePlayer,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            bookmarks = bookmarks,
            hiddenCtrls = hiddenCtrls,
            playbackSpeed = playbackSpeed,
            rotationLocked = rotationLocked,
            sleepTimerMins = sleepTimerMins,
            showAudioSheet = showAudioSheet,
            showSubSheet = showSubSheet,
            showSpeedSheet = showSpeedSheet,
            showMoreSheet = showMoreSheet,
            showBookmarkDialog = showBookmarkDialog,
            showControlCustomizer = showControlCustomizer,
            onDismissAudioSheet = { showAudioSheet = false },
            onDismissSubSheet = { showSubSheet = false },
            onDismissSpeedSheet = { showSpeedSheet = false },
            onDismissMoreSheet = { showMoreSheet = false },
            onDismissBookmarkDialog = { showBookmarkDialog = false },
            onDismissControlCustomizer = { showControlCustomizer = false },
            onLoadExternalSubtitle = { externalSubLauncher.launch(arrayOf("*/*")) },
            onSpeedChanged = {
                playbackSpeed = it
                videoPlayerHolder.playbackSpeed = it
                if (engine == VideoEngine.VLC) {
                    videoPlayerHolder.vlcController?.setRate(it)
                }
            },
            onFrameStep = { seekBy(42L) },
            onOpenBookmarkDialog = {
                showBookmarkDialog = true
                showMoreSheet = false
            },
            onRotationLockChanged = {
                rotationLocked = it
                videoPlayerHolder.rotationLocked = it
            },
            onSleepTimerChanged = { m ->
                sleepTimerMins = m
                gestureHudText = if (m == 0) "Sleep Timer Off" else "Sleep in ${m}m"
            },
            onJumpToBookmark = { ts ->
                viewModel.chapterSkipTracker.onManualSeek(ts, videoChapters)
                activePlayer?.seekTo(ts)
                viewModel.updateCurrentChapterForPosition(ts, force = true)
                seekSignal++
                showMoreSheet = false
            },
            onOpenControlCustomizer = {
                showControlCustomizer = true
                showMoreSheet = false
            },
            onSaveBookmark = { ts, label ->
                viewModel.addVideoBookmark(video.uri, ts, label)
                showBookmarkDialog = false
            },
            onToggleControlVisibility = { key, show ->
                val next = hiddenCtrls.toMutableSet()
                if (show) next.remove(key) else next.add(key)
                viewModel.updateSettings { it.copy(videoHiddenControlsCsv = next.joinToString(",")) }
            },
            onSelectAudioTrack = if (engine == VideoEngine.VLC) {
                { track -> videoPlayerHolder.vlcController?.selectAudioTrack(track.trackIndex) }
            } else {
                null
            },
            onSelectSubtitleTrack = if (engine == VideoEngine.VLC) {
                { track -> videoPlayerHolder.vlcController?.selectSubtitleTrack(track.trackIndex) }
            } else {
                null
            }
        )
    }
}

private fun VideoAspectMode.toVlcScaleType(): VlcMediaPlayer.ScaleType {
    return when (this) {
        VideoAspectMode.FIT -> VlcMediaPlayer.ScaleType.SURFACE_BEST_FIT
        VideoAspectMode.FILL -> VlcMediaPlayer.ScaleType.SURFACE_FILL
        VideoAspectMode.CROP -> VlcMediaPlayer.ScaleType.SURFACE_FIT_SCREEN
        VideoAspectMode.FIXED_WIDTH -> VlcMediaPlayer.ScaleType.SURFACE_FIT_SCREEN
        VideoAspectMode.FIXED_HEIGHT -> VlcMediaPlayer.ScaleType.SURFACE_BEST_FIT
    }
}

private fun readInitialWindowBrightness(context: Context, activity: Activity?): Float {
    val winBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
    if (winBrightness in 0.01f..1.0f) {
        return winBrightness.coerceIn(VIDEO_MIN_BRIGHTNESS, 1f)
    }
    val sysInt = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrDefault(128)
    val maxScale = if (sysInt > 255) 1023f else 255f
    return (sysInt / maxScale).coerceIn(VIDEO_MIN_BRIGHTNESS, 1f)
}

@Composable
private fun VideoGestureHudPill(
    gestureHudTextProvider: () -> String?,
    scrubPreviewTextProvider: () -> String?,
    isLongPressSpeedActive: Boolean,
    onClearGestureHud: () -> Unit,
    safeHudInsets: WindowInsets,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val latestOnClear by rememberUpdatedState(onClearGestureHud)

    val gestureText = gestureHudTextProvider()
    LaunchedEffect(gestureText, isLongPressSpeedActive) {
        if (gestureText != null && !isLongPressSpeedActive) {
            delay(1_100L)
            latestOnClear()
        }
    }

    val scrubPreview = scrubPreviewTextProvider()
    val displayedHudText = scrubPreview ?: gestureText
    val hudAlpha by animateFloatAsState(
        targetValue = if (displayedHudText != null) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "video_hud_alpha"
    )
    if (displayedHudText != null && hudAlpha > 0.01f) {
        Box(
            modifier = modifier
                .windowInsetsPadding(safeHudInsets)
                .padding(top = 74.dp, start = 20.dp, end = 20.dp)
                .widthIn(max = 340.dp)
                .graphicsLayer { alpha = hudAlpha }
                .clip(RoundedCornerShape(999.dp))
                .background(colors.overlay)
                .border(1.dp, colors.overlayBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag(if (scrubPreview != null) "video_scrub_preview" else "video_gesture_hud")
        ) {
            Text(
                text = displayedHudText,
                color = colors.onOverlay,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
