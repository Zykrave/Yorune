package com.zykrave.yorune.playback

import android.content.Context
import android.net.Uri
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.zykrave.yorune.YoruneApplication
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.ui.video.shouldStartWithVlc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

enum class VideoEngine {
    EXO,
    VLC
}

/**
 * ViewModel-scoped holder that owns the single video ExoPlayer instance and playback session state.
 * Keeping ExoPlayer here (never inside a Compose remember block) guarantees that device rotation
 * or configuration changes never restart, rebuffer, reset position, or flash black.
 */
@OptIn(UnstableApi::class)
class VideoPlayerHolder(
    private val appContext: Context,
    private val preferences: YorunePreferencesRepository? =
        (appContext.applicationContext as? YoruneApplication)?.preferences
) {
    private var _player: ExoPlayer? = null
    private var _vlcController: LibVlcVideoController? = null
    private var boundSurfaceRef: WeakReference<SurfaceView>? = null
    private val holderScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var noisyPrefJob: Job? = null
    @Volatile
    private var pauseOnHeadphoneDisconnect: Boolean = true

    private val _engine = MutableStateFlow(VideoEngine.EXO)
    val engine: StateFlow<VideoEngine> = _engine.asStateFlow()

    val player: ExoPlayer?
        get() = _player

    val vlcController: LibVlcVideoController?
        get() = _vlcController

    var preferHwDecode: Boolean = true
    var activeDecoderIsHw: Boolean = true
    var activeLoadedUri: String? = null
    var activeLoadedSubUri: Uri? = null
    private var vlcLoadedUri: String? = null
    private var vlcLoadedSubUri: Uri? = null
    private var lastOpenedUri: String? = null
    var autoFallbackForUri: String? = null
    var vlcFallbackForUri: String? = null
    var pendingDecoderSwitchPosMs: Long? = null
    var pendingDecoderSwitchPlayWhenReady: Boolean? = null

    var actualVideoWidth: Int = 0
    var actualVideoHeight: Int = 0
    var actualAspectRatio: Float = 0f

    var playbackSpeed: Float = 1.0f
    var repeatLoop: Boolean = false
    var audioOnlyMode: Boolean = false
    var zoomScale: Float = 1.0f
    var aspectModeOrdinal: Int = 0
    var rotationLocked: Boolean = false

    val orientationState = VideoOrientationSessionState()

    /**
     * Returns the existing ExoPlayer if already initialized with [preferHw], otherwise builds
     * a fresh instance (e.g., on first entry or when toggling HW/SW decoder preference).
     */
    fun getOrCreatePlayer(preferHw: Boolean): ExoPlayer {
        val existing = _player
        if (existing != null && preferHwDecode == preferHw) {
            return existing
        }

        if (existing != null) {
            clearBoundSurface(existing)
            existing.stop()
            existing.release()
            _player = null
            activeLoadedUri = null
            activeLoadedSubUri = null
        }

        preferHwDecode = preferHw
        val built = buildExoPlayer(preferHw)
        _player = built
        return built
    }

    fun getOrCreateVlcController(): LibVlcVideoController {
        return _vlcController ?: LibVlcVideoController(appContext).also { _vlcController = it }
    }

    fun currentPlaybackPositionMs(): Long {
        return if (_engine.value == VideoEngine.VLC) {
            _vlcController?.positionMs?.value?.coerceAtLeast(0L) ?: 0L
        } else {
            _player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        }
    }

    fun prepareEngineForVideo(videoUri: String, title: String?): VideoEngine {
        val targetEngine = when {
            vlcLoadedUri == videoUri && _engine.value == VideoEngine.VLC -> VideoEngine.VLC
            vlcFallbackForUri == videoUri -> VideoEngine.VLC
            shouldStartWithVlc(videoUri, title) -> VideoEngine.VLC
            else -> VideoEngine.EXO
        }
        if (targetEngine == VideoEngine.VLC) {
            releaseExoPlayerOnly()
        } else if (_engine.value == VideoEngine.VLC || vlcLoadedUri != null) {
            releaseVlcControllerOnly()
        }
        _engine.value = targetEngine
        return targetEngine
    }

    fun loadVlcIfNeeded(
        videoUri: String,
        externalSubUri: Uri?,
        defaultStartPositionMs: Long,
        repeatLoop: Boolean,
        playbackSpeed: Float,
        onNewVideoStarted: () -> Unit = {}
    ): Boolean {
        val controller = getOrCreateVlcController()
        if (vlcLoadedUri == videoUri && _vlcController != null) {
            if (externalSubUri != null && vlcLoadedSubUri != externalSubUri) {
                vlcLoadedSubUri = externalSubUri
                controller.addExternalSubtitle(externalSubUri)
            }
            return false
        }
        val isNewVideo = lastOpenedUri != videoUri
        if (isNewVideo) {
            lastOpenedUri = videoUri
            actualVideoWidth = 0
            actualVideoHeight = 0
            actualAspectRatio = 0f
            onNewVideoStarted()
        }
        vlcLoadedUri = videoUri
        vlcLoadedSubUri = externalSubUri
        this.repeatLoop = repeatLoop
        this.playbackSpeed = playbackSpeed
        controller.load(Uri.parse(videoUri), defaultStartPositionMs.coerceAtLeast(0L))
        if (externalSubUri != null) {
            controller.addExternalSubtitle(externalSubUri)
        }
        controller.setRate(playbackSpeed)
        return true
    }

    fun switchToVlcFallback(
        videoUri: String,
        externalSubUri: Uri?,
        startPositionMs: Long,
        shouldPlay: Boolean
    ): LibVlcVideoController {
        vlcFallbackForUri = videoUri
        releaseExoPlayerOnly()
        releaseVlcControllerOnly()
        _engine.value = VideoEngine.VLC
        vlcLoadedUri = videoUri
        vlcLoadedSubUri = externalSubUri
        val controller = getOrCreateVlcController()
        controller.load(Uri.parse(videoUri), startPositionMs.coerceAtLeast(0L))
        if (externalSubUri != null) {
            controller.addExternalSubtitle(externalSubUri)
        }
        controller.setRate(playbackSpeed)
        if (!shouldPlay) {
            controller.pause()
        }
        return controller
    }

    /**
     * Switches between HW and SW decoders while preserving the current playback position and
     * play/pause state so the video resumes smoothly on the newly created player.
     */
    fun switchDecoder(preferHw: Boolean, isAutoFallbackForUri: String? = null): ExoPlayer {
        val current = _player
        if (current != null) {
            pendingDecoderSwitchPosMs = current.currentPosition.coerceAtLeast(0L)
            pendingDecoderSwitchPlayWhenReady = current.playWhenReady
        }
        autoFallbackForUri = isAutoFallbackForUri
        activeDecoderIsHw = preferHw
        return getOrCreatePlayer(preferHw)
    }

    /**
     * Loads [videoUri] (and optional [externalSubUri]) only if not already loaded on the active
     * ExoPlayer instance. Returns true when a media load occurred, or false when the exact same
     * video is already loaded (e.g., after screen rotation) so playback is never interrupted.
     */
    fun loadMediaIfNeeded(
        videoUri: String,
        externalSubUri: Uri?,
        defaultStartPositionMs: Long,
        repeatLoop: Boolean,
        playbackSpeed: Float,
        onNewVideoStarted: () -> Unit = {}
    ): Boolean {
        val activePlayer = _player ?: return false

        val isAlreadyLoaded = activeLoadedUri == videoUri &&
            activeLoadedSubUri == externalSubUri &&
            activePlayer.mediaItemCount > 0
        if (isAlreadyLoaded) {
            return false
        }

        val isSameVideoSubReload = activeLoadedUri == videoUri && activeLoadedSubUri != externalSubUri
        val isNewVideo = lastOpenedUri != videoUri

        val startAt = when {
            pendingDecoderSwitchPosMs != null -> {
                val pos = pendingDecoderSwitchPosMs!!
                pendingDecoderSwitchPosMs = null
                pos
            }
            isSameVideoSubReload -> activePlayer.currentPosition.coerceAtLeast(0L)
            else -> defaultStartPositionMs.coerceAtLeast(0L)
        }
        val shouldPlay = pendingDecoderSwitchPlayWhenReady?.also {
            pendingDecoderSwitchPlayWhenReady = null
        } ?: if (isSameVideoSubReload) activePlayer.playWhenReady else true

        if (isNewVideo) {
            lastOpenedUri = videoUri
            actualVideoWidth = 0
            actualVideoHeight = 0
            actualAspectRatio = 0f
            onNewVideoStarted()
        }

        activeLoadedUri = videoUri
        activeLoadedSubUri = externalSubUri
        this.repeatLoop = repeatLoop
        this.playbackSpeed = playbackSpeed

        activePlayer.setMediaItem(buildVideoMediaItem(videoUri, externalSubUri), startAt)
        activePlayer.repeatMode = if (repeatLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        activePlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        activePlayer.prepare()
        activePlayer.playWhenReady = shouldPlay
        return true
    }

    /**
     * Attaches [surfaceView] to the current ExoPlayer only when the SurfaceView reference
     * actually changed, avoiding redundant re-binding and black flashes during recompositions.
     */
    fun attachSurfaceView(surfaceView: SurfaceView) {
        val activePlayer = _player ?: return
        if (boundSurfaceRef?.get() === surfaceView) return
        boundSurfaceRef = WeakReference(surfaceView)
        activePlayer.setVideoSurfaceView(surfaceView)
    }

    fun detachSurfaceView(surfaceView: SurfaceView?) {
        val activePlayer = _player
        if (surfaceView != null && boundSurfaceRef?.get() === surfaceView) {
            if (activePlayer != null) {
                runCatching { activePlayer.clearVideoSurfaceView(surfaceView) }
            }
            boundSurfaceRef = null
        }
    }

    /**
     * Releases the ExoPlayer and resets all video session state when exiting the video player
     * or when the owning ViewModel is cleared.
     */
    fun releaseSession() {
        noisyPrefJob?.cancel()
        noisyPrefJob = null
        releaseExoPlayerOnly()
        releaseVlcControllerOnly()
        _engine.value = VideoEngine.EXO
        lastOpenedUri = null
        autoFallbackForUri = null
        vlcFallbackForUri = null
        pendingDecoderSwitchPosMs = null
        pendingDecoderSwitchPlayWhenReady = null
        actualVideoWidth = 0
        actualVideoHeight = 0
        actualAspectRatio = 0f
        playbackSpeed = 1.0f
        repeatLoop = false
        audioOnlyMode = false
        zoomScale = 1.0f
        aspectModeOrdinal = 0
        rotationLocked = false
        orientationState.reset()
        VideoPlaybackResourceGate.setVideoPlaying(false)
    }

    private fun releaseExoPlayerOnly() {
        val existing = _player
        if (existing != null) {
            clearBoundSurface(existing)
            runCatching { existing.stop() }
            runCatching { existing.release() }
        }
        _player = null
        boundSurfaceRef = null
        activeLoadedUri = null
        activeLoadedSubUri = null
    }

    private fun releaseVlcControllerOnly() {
        val existing = _vlcController
        _vlcController = null
        vlcLoadedUri = null
        vlcLoadedSubUri = null
        existing?.release()
    }

    private fun clearBoundSurface(targetPlayer: ExoPlayer) {
        val surface = boundSurfaceRef?.get()
        if (surface != null) {
            runCatching { targetPlayer.clearVideoSurfaceView(surface) }
        }
        boundSurfaceRef = null
    }

    private fun buildExoPlayer(preferHw: Boolean): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(appContext).apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            setEnableDecoderFallback(true)
            if (!preferHw) {
                setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType,
                        requiresSecureDecoder,
                        requiresTunnelingDecoder
                    )
                    all.sortedBy { info -> if (info.softwareOnly || !info.hardwareAccelerated) 0 else 1 }
                }
            }
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000,
                45_000,
                1_500,
                2_500
            )
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        startObservingNoisyPreference()
        return ExoPlayer.Builder(appContext, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(pauseOnHeadphoneDisconnect)
            .build()
    }

    private fun startObservingNoisyPreference() {
        val prefs = preferences ?: return
        if (noisyPrefJob?.isActive == true) return
        noisyPrefJob = holderScope.launch {
            prefs.settingsFlow
                .map { it.pauseOnHeadphoneDisconnect }
                .distinctUntilChanged()
                .collect { enabled ->
                    pauseOnHeadphoneDisconnect = enabled
                    _player?.setHandleAudioBecomingNoisy(enabled)
                }
        }
    }

    companion object {
        fun buildVideoMediaItem(videoUriStr: String, subUri: Uri?): MediaItem {
            val builder = MediaItem.Builder().setUri(Uri.parse(videoUriStr))
            if (subUri != null) {
                val path = subUri.toString().lowercase()
                val mime = when {
                    path.endsWith(".vtt") -> MimeTypes.TEXT_VTT
                    path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
                    else -> MimeTypes.APPLICATION_SUBRIP
                }
                val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                    .setMimeType(mime)
                    .setLanguage("und")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                builder.setSubtitleConfigurations(listOf(subConfig))
            }
            return builder.build()
        }
    }
}
