package com.zykrave.yorune.playback

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import androidx.core.content.ContextCompat
import com.zykrave.yorune.YoruneApplication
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
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class VlcTrack(
    val id: Int,
    val label: String,
    val selected: Boolean
)

/**
 * Standalone libVLC wrapper for fallback video playback.
 * Lazily initializes LibVLC and MediaPlayer on a dedicated worker thread while keeping
 * VLCVideoLayout view attachment/detachment on the Android main thread.
 */
class LibVlcVideoController(
    context: Context
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Yorune-LibVLC").apply { isDaemon = true }
    }

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activePfd: ParcelFileDescriptor? = null
    private val cachedSubtitleFiles = mutableListOf<File>()
    private var attachedLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var layoutChangeListener: View.OnLayoutChangeListener? = null

    private val isReleased = AtomicBoolean(false)
    private val noisyScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var noisyPrefJob: Job? = null
    private var noisyReceiverRegistered = false
    @Volatile
    private var pauseOnHeadphoneDisconnect: Boolean = true

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                pauseOnHeadphoneDisconnect &&
                _isPlaying.value
            ) {
                pause()
            }
        }
    }

    init {
        val prefs = (appContext as? YoruneApplication)?.preferences
        if (prefs != null) {
            noisyPrefJob = noisyScope.launch {
                prefs.settingsFlow
                    .map { it.pauseOnHeadphoneDisconnect }
                    .distinctUntilChanged()
                    .collect { enabled ->
                        pauseOnHeadphoneDisconnect = enabled
                    }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    @Volatile
    private var pendingStartPositionMs: Long = 0L

    @Volatile
    private var pendingExternalSubUri: Uri? = null

    @Volatile
    private var currentScaleType: MediaPlayer.ScaleType = MediaPlayer.ScaleType.SURFACE_BEST_FIT

    @Volatile
    private var lastSeekTargetMs: Long = -1L

    @Volatile
    private var lastSeekUptimeMs: Long = 0L

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _videoWidth = MutableStateFlow(0)
    val videoWidth: StateFlow<Int> = _videoWidth.asStateFlow()

    private val _videoHeight = MutableStateFlow(0)
    val videoHeight: StateFlow<Int> = _videoHeight.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _hasEnded = MutableStateFlow(false)
    val hasEnded: StateFlow<Boolean> = _hasEnded.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<VlcTrack>>(emptyList())
    val audioTracks: StateFlow<List<VlcTrack>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<VlcTrack>>(emptyList())
    val subtitleTracks: StateFlow<List<VlcTrack>> = _subtitleTracks.asStateFlow()

    private val eventListener = MediaPlayer.EventListener { event ->
        when (event.type) {
            MediaPlayer.Event.Playing -> {
                _isPlaying.value = true
                _isBuffering.value = false
                _hasEnded.value = false
                _error.value = null
                val startPos = pendingStartPositionMs
                if (startPos > 0L) {
                    pendingStartPositionMs = 0L
                    seekTo(startPos)
                }
                val pendingSub = pendingExternalSubUri
                if (pendingSub != null) {
                    pendingExternalSubUri = null
                    addExternalSubtitle(pendingSub)
                }
                refreshVideoSizeAsync()
                refreshTracksAsync()
                applyScaleTypeOnMainThread()
            }
            MediaPlayer.Event.Paused -> {
                _isPlaying.value = false
                _isBuffering.value = false
            }
            MediaPlayer.Event.Stopped -> {
                _isPlaying.value = false
                _isBuffering.value = false
            }
            MediaPlayer.Event.EndReached -> {
                _isPlaying.value = false
                _isBuffering.value = false
                _hasEnded.value = true
            }
            MediaPlayer.Event.TimeChanged -> {
                val time = event.timeChanged
                if (time >= 0L) {
                    val seekTarget = lastSeekTargetMs
                    if (seekTarget >= 0L) {
                        val elapsed = SystemClock.uptimeMillis() - lastSeekUptimeMs
                        if (elapsed < SEEK_GUARD_WINDOW_MS) {
                            if (abs(time - seekTarget) > SEEK_GUARD_TOLERANCE_MS) {
                                return@EventListener
                            }
                            lastSeekTargetMs = -1L
                        } else {
                            lastSeekTargetMs = -1L
                        }
                    }
                    _positionMs.value = time
                }
            }
            MediaPlayer.Event.LengthChanged -> {
                val length = event.lengthChanged
                if (length > 0L) {
                    _durationMs.value = length
                }
            }
            MediaPlayer.Event.Buffering -> {
                _isBuffering.value = event.buffering < 100f
            }
            MediaPlayer.Event.Vout -> {
                if (event.voutCount > 0) {
                    refreshVideoSizeAsync()
                    refreshTracksAsync()
                    applyScaleTypeOnMainThread()
                }
            }
            MediaPlayer.Event.ESAdded,
            MediaPlayer.Event.ESDeleted,
            MediaPlayer.Event.ESSelected -> {
                refreshTracksAsync()
            }
            MediaPlayer.Event.EncounteredError -> {
                _isPlaying.value = false
                _isBuffering.value = false
                _error.value = "libVLC encountered a playback error"
            }
        }
    }

    /**
     * Attaches [layout] to the libVLC MediaPlayer on the main thread.
     * Safe to call repeatedly; ignores duplicate attachments to the same layout.
     */
    fun attachTo(layout: VLCVideoLayout) {
        if (isReleased.get()) return
        runOnMainThread {
            if (isReleased.get()) return@runOnMainThread
            if (attachedLayoutRef?.get() === layout) return@runOnMainThread

            // Detach any previously bound layout before attaching the new one.
            detachOnMainThread()

            worker.execute {
                if (isReleased.get()) return@execute
                val player = ensurePlayerInitialized() ?: return@execute
                runOnMainThread {
                    if (isReleased.get() || player.isReleased) return@runOnMainThread
                    if (attachedLayoutRef?.get() === layout) return@runOnMainThread
                    attachedLayoutRef = WeakReference(layout)
                    player.attachViews(layout, null, true, false)
                    player.videoScale = currentScaleType

                    val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                        refreshVideoSizeAsync()
                        applyScaleTypeOnMainThread()
                    }
                    layoutChangeListener = listener
                    layout.addOnLayoutChangeListener(listener)
                }
            }
        }
    }

    /**
     * Detaches any attached VLCVideoLayout on the main thread.
     */
    fun detach() {
        runOnMainThread {
            detachOnMainThread()
        }
    }

    /**
     * Loads [uri] into libVLC and starts playback, seeking to [startPositionMs] once playing.
     * Keeps content:// ParcelFileDescriptors open until the next load() or release().
     */
    fun load(uri: Uri, startPositionMs: Long = 0L) {
        if (isReleased.get()) return
        worker.execute {
            if (isReleased.get()) return@execute
            val player = ensurePlayerInitialized() ?: return@execute
            val vlc = libVlc ?: return@execute

            closeActivePfd()
            clearCachedSubtitles()
            pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
            _hasEnded.value = false
            _error.value = null
            _isBuffering.value = true
            _positionMs.value = pendingStartPositionMs
            _durationMs.value = 0L
            _videoWidth.value = 0
            _videoHeight.value = 0
            _audioTracks.value = emptyList()
            _subtitleTracks.value = emptyList()

            val media = runCatching {
                if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                    val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw IllegalStateException("ContentResolver returned null file descriptor")
                    activePfd = pfd
                    Media(vlc, pfd.fileDescriptor)
                } else {
                    Media(vlc, uri)
                }
            }.getOrElse { err ->
                closeActivePfd()
                _isBuffering.value = false
                _error.value = err.message ?: "Failed to open media"
                return@execute
            }

            try {
                media.setHWDecoderEnabled(true, false)
                player.media = media
            } finally {
                // MediaPlayer.setMedia retains its own native reference.
                media.release()
            }
            player.play()
        }
    }

    fun play() {
        if (isReleased.get()) return
        worker.execute {
            val player = mediaPlayer ?: return@execute
            if (!player.isReleased) {
                player.play()
            }
        }
    }

    fun pause() {
        if (isReleased.get()) return
        worker.execute {
            val player = mediaPlayer ?: return@execute
            if (!player.isReleased && player.isPlaying) {
                player.pause()
            }
        }
    }

    fun seekTo(ms: Long) {
        if (isReleased.get()) return
        val targetMs = ms.coerceAtLeast(0L)
        worker.execute {
            val player = mediaPlayer ?: return@execute
            if (!player.isReleased && player.hasMedia()) {
                lastSeekTargetMs = targetMs
                lastSeekUptimeMs = SystemClock.uptimeMillis()
                player.setTime(targetMs, true)
                _positionMs.value = targetMs
            }
        }
    }

    fun setRate(speed: Float) {
        if (isReleased.get()) return
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        worker.execute {
            val player = mediaPlayer ?: return@execute
            if (!player.isReleased) {
                player.rate = safeSpeed
            }
        }
    }

    fun setScaleType(scaleType: MediaPlayer.ScaleType) {
        if (isReleased.get()) return
        currentScaleType = scaleType
        applyScaleTypeOnMainThread()
    }

    fun selectAudioTrack(id: Int) {
        if (isReleased.get()) return
        worker.execute {
            val player = mediaPlayer ?: return@execute
            if (!player.isReleased && player.hasMedia()) {
                player.audioTrack = id
                refreshTracksInternal(player)
            }
        }
    }

    fun selectSubtitleTrack(id: Int) {
        if (isReleased.get()) return
        worker.execute {
            val player = mediaPlayer ?: return@execute
            if (!player.isReleased && player.hasMedia()) {
                player.spuTrack = id
                refreshTracksInternal(player)
            }
        }
    }

    fun addExternalSubtitle(uri: Uri) {
        if (isReleased.get()) return
        worker.execute {
            val player = mediaPlayer
            if (player == null || player.isReleased || !player.hasMedia()) {
                pendingExternalSubUri = uri
                return@execute
            }
            val added = if (uri.scheme == ContentResolver.SCHEME_FILE && !uri.path.isNullOrBlank()) {
                player.addSlave(IMedia.Slave.Type.Subtitle, uri.path, true)
            } else {
                val cached = copySubtitleToCache(uri)
                if (cached != null) {
                    player.addSlave(IMedia.Slave.Type.Subtitle, cached.absolutePath, true)
                } else {
                    player.addSlave(IMedia.Slave.Type.Subtitle, uri, true)
                }
            }
            if (added) {
                refreshTracksInternal(player)
            }
        }
    }

    /**
     * Detaches views on the main thread first, then releases MediaPlayer, LibVLC, and any
     * open ParcelFileDescriptor. Safe to call multiple times.
     */
    fun release() {
        if (!isReleased.compareAndSet(false, true)) return

        noisyPrefJob?.cancel()
        noisyPrefJob = null
        if (noisyReceiverRegistered) {
            noisyReceiverRegistered = false
            runCatching { appContext.unregisterReceiver(becomingNoisyReceiver) }
        }

        // Always detach views on the main thread before releasing native libVLC resources.
        runOnMainThread {
            detachOnMainThread()
            worker.execute {
                val player = mediaPlayer
                mediaPlayer = null
                if (player != null && !player.isReleased) {
                    runCatching { player.setEventListener(null) }
                    runCatching { player.stop() }
                    runCatching { player.media = null }
                    runCatching { player.release() }
                }

                val vlc = libVlc
                libVlc = null
                if (vlc != null && !vlc.isReleased) {
                    runCatching { vlc.release() }
                }

                closeActivePfd()
                clearCachedSubtitles()
                _audioTracks.value = emptyList()
                _subtitleTracks.value = emptyList()
                _isPlaying.value = false
                _isBuffering.value = false
                worker.shutdown()
            }
        }
    }

    private fun ensurePlayerInitialized(): MediaPlayer? {
        val existingPlayer = mediaPlayer
        if (existingPlayer != null && !existingPlayer.isReleased) {
            return existingPlayer
        }
        return runCatching {
            val options = arrayListOf(
                "--file-caching=1500",
                "--network-caching=1500",
                "--drop-late-frames",
                "--skip-frames"
            )
            val vlc = libVlc?.takeIf { !it.isReleased } ?: LibVLC(appContext, options).also { libVlc = it }
            MediaPlayer(vlc).also { player ->
                player.setEventListener(eventListener)
                mediaPlayer = player
            }
        }.getOrElse { err ->
            _error.value = err.message ?: "Failed to initialize libVLC"
            null
        }
    }

    private fun detachOnMainThread() {
        val layout = attachedLayoutRef?.get()
        val listener = layoutChangeListener
        if (layout != null && listener != null) {
            layout.removeOnLayoutChangeListener(listener)
        }
        layoutChangeListener = null
        attachedLayoutRef = null

        val player = mediaPlayer
        if (player != null && !player.isReleased) {
            runCatching { player.detachViews() }
        }
    }

    private fun refreshVideoSizeAsync() {
        if (isReleased.get()) return
        worker.execute {
            if (isReleased.get()) return@execute
            val player = mediaPlayer ?: return@execute
            if (player.isReleased || !player.hasMedia()) return@execute
            val track = runCatching { player.currentVideoTrack }.getOrNull() ?: return@execute
            val swapped = track.orientation == IMedia.VideoTrack.Orientation.LeftBottom ||
                track.orientation == IMedia.VideoTrack.Orientation.RightTop
            val width = if (swapped) track.height else track.width
            val height = if (swapped) track.width else track.height
            if (width > 0 && height > 0) {
                _videoWidth.value = width
                _videoHeight.value = height
            }
        }
    }

    private fun refreshTracksAsync() {
        if (isReleased.get()) return
        worker.execute {
            if (isReleased.get()) return@execute
            val player = mediaPlayer ?: return@execute
            if (player.isReleased || !player.hasMedia()) return@execute
            refreshTracksInternal(player)
        }
    }

    private fun refreshTracksInternal(player: MediaPlayer) {
        val currentAudio = runCatching { player.audioTrack }.getOrDefault(-1)
        val rawAudio = runCatching { player.audioTracks }.getOrNull().orEmpty()
        val mappedAudio = rawAudio
            .filter { it.id != -1 }
            .mapIndexed { idx, td ->
                VlcTrack(
                    id = td.id,
                    label = td.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${idx + 1}",
                    selected = td.id == currentAudio
                )
            }
        _audioTracks.value = mappedAudio

        val currentSpu = runCatching { player.spuTrack }.getOrDefault(-1)
        val rawSpu = runCatching { player.spuTracks }.getOrNull().orEmpty()
        val mappedSpu = rawSpu
            .filter { it.id != -1 }
            .mapIndexed { idx, td ->
                VlcTrack(
                    id = td.id,
                    label = td.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${idx + 1}",
                    selected = td.id == currentSpu
                )
            }
        _subtitleTracks.value = mappedSpu
    }

    private fun copySubtitleToCache(uri: Uri): File? {
        return runCatching {
            val ext = resolveSubExtension(uri)
            val dest = File(appContext.cacheDir, "vlc_sub_${System.currentTimeMillis()}.$ext")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            cachedSubtitleFiles.add(dest)
            dest
        }.getOrNull()
    }

    private fun resolveSubExtension(uri: Uri): String {
        val lower = uri.toString().lowercase()
        return when {
            lower.endsWith(".vtt") -> "vtt"
            lower.endsWith(".ass") -> "ass"
            lower.endsWith(".ssa") -> "ssa"
            else -> "srt"
        }
    }

    private fun clearCachedSubtitles() {
        cachedSubtitleFiles.forEach { file ->
            runCatching { if (file.exists()) file.delete() }
        }
        cachedSubtitleFiles.clear()
    }

    private fun closeActivePfd() {
        val pfd = activePfd
        activePfd = null
        if (pfd != null) {
            runCatching { pfd.close() }
        }
    }

    private fun applyScaleTypeOnMainThread() {
        if (isReleased.get()) return
        runOnMainThread {
            if (isReleased.get()) return@runOnMainThread
            val player = mediaPlayer ?: return@runOnMainThread
            if (!player.isReleased && player.vlcVout.areViewsAttached()) {
                player.videoScale = currentScaleType
            }
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val SEEK_GUARD_WINDOW_MS = 400L
        private const val SEEK_GUARD_TOLERANCE_MS = 1_500L
    }
}
