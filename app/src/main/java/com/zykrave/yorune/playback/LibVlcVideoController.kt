package com.zykrave.yorune.playback

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.View
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
    private var attachedLayoutRef: WeakReference<VLCVideoLayout>? = null
    private var layoutChangeListener: View.OnLayoutChangeListener? = null

    private val isReleased = AtomicBoolean(false)

    @Volatile
    private var pendingStartPositionMs: Long = 0L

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
                refreshVideoSizeAsync()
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
                }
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

                    val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                        refreshVideoSizeAsync()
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
            pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
            _hasEnded.value = false
            _error.value = null
            _isBuffering.value = true
            _positionMs.value = pendingStartPositionMs
            _durationMs.value = 0L
            _videoWidth.value = 0
            _videoHeight.value = 0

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
                player.time = targetMs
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

    /**
     * Detaches views on the main thread first, then releases MediaPlayer, LibVLC, and any
     * open ParcelFileDescriptor. Safe to call multiple times.
     */
    fun release() {
        if (!isReleased.compareAndSet(false, true)) return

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
            val vlc = libVlc?.takeIf { !it.isReleased } ?: LibVLC(appContext).also { libVlc = it }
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

    private fun closeActivePfd() {
        val pfd = activePfd
        activePfd = null
        if (pfd != null) {
            runCatching { pfd.close() }
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
