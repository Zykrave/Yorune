package com.zykrave.yorune.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.io.File
import com.zykrave.yorune.data.local.AudioTrackEntity
import com.zykrave.yorune.data.local.PlaybackHistoryEntity
import com.zykrave.yorune.data.local.YoruneDatabase
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.widget.WidgetArtworkLoader
import com.zykrave.yorune.widget.YoruneMusicWidgetProvider
import com.zykrave.yorune.widget.YoruneWidgetUpdater
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RepeatMode(val label: String) {
    OFF("Repeat Off"),
    ALL("Repeat All"),
    ONE("Repeat One")
}

@Immutable
data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val typeLabel: String
)

@Immutable
data class PlaybackUiState(
    val currentTrack: AudioTrackEntity? = null,
    val previousTrack: AudioTrackEntity? = null,
    val nextTrack: AudioTrackEntity? = null,
    val queue: List<AudioTrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingMs: Long = 0L,
    val pausedByZeroVolume: Boolean = false,
    val activeAudioOutput: String = "Phone Speaker"
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Snapshot captured when playback is stopped via mini-player swipe-down dismissal,
 * enabling immediate Undo restoration or later resume at the exact queue & position.
 */
@Immutable
data class StoppedPlaybackSnapshot(
    val queue: List<AudioTrackEntity>,
    val currentIndex: Int,
    val track: AudioTrackEntity,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
    val playbackSpeed: Float
)

/**
 * Pure queue helper functions tested directly in unit tests.
 */
object QueueOperations {
    fun reorder(queue: List<AudioTrackEntity>, fromIndex: Int, toIndex: Int): List<AudioTrackEntity> {
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return queue
        val mutable = queue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    fun insertNext(queue: List<AudioTrackEntity>, currentIndex: Int, track: AudioTrackEntity): List<AudioTrackEntity> {
        if (queue.isEmpty() || currentIndex !in queue.indices) return queue + track
        val mutable = queue.toMutableList()
        mutable.add((currentIndex + 1).coerceAtMost(mutable.size), track)
        return mutable
    }

    fun removeAt(queue: List<AudioTrackEntity>, index: Int): List<AudioTrackEntity> {
        if (index !in queue.indices) return queue
        return queue.toMutableList().apply { removeAt(index) }
    }
}

class AudioPlaybackManager(
    private val context: Context,
    private val db: YoruneDatabase,
    private val prefs: YorunePreferencesRepository,
    val equalizerController: EqualizerController,
    private val customCoverStore: com.zykrave.yorune.data.media.CustomCoverStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /**
     * High-frequency playback position stream (~200 ms) separated from [state]
     * so screens observing track/queue/controls do not recompose every tick.
     */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var sleepTimerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var volumeFadeJob: Job? = null
    private var consecutivePlaybackErrors: Int = 0
    private var positionTickerJob: Job? = null
    private var lastHistoryTickMs: Long = 0L
    private var accumulatedListenMs: Long = 0L

    @Volatile
    var lastStoppedSnapshot: StoppedPlaybackSnapshot? = null
        private set

    val zeroVolumeMonitor = ZeroVolumeMonitor(
        context = context,
        isPlayingProvider = { _state.value.isPlaying },
        onAutoPause = {
            mediaController?.pause()
            _state.value = _state.value.copy(isPlaying = false, pausedByZeroVolume = true)
            pushWidgetUpdate()
        },
        onAutoResume = {
            mediaController?.play()
            _state.value = _state.value.copy(isPlaying = true, pausedByZeroVolume = false)
            pushWidgetUpdate()
        }
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val ctrl = mediaController ?: return
            val pos = ctrl.currentPosition.coerceAtLeast(0L)
            _positionMs.value = pos
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                positionMs = pos,
                durationMs = ctrl.duration.coerceAtLeast(0L).takeIf { it > 0 }
                    ?: _state.value.currentTrack?.durationMs ?: 0L,
                pausedByZeroVolume = if (isPlaying) false else _state.value.pausedByZeroVolume
            )
            if (isPlaying) {
                lastHistoryTickMs = System.currentTimeMillis()
                attachEqualizer()
            } else {
                flushListeningSession()
            }
            pushWidgetUpdate()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            if (playbackState == Player.STATE_READY) {
                consecutivePlaybackErrors = 0
                val dur = ctrl.duration.coerceAtLeast(0L).takeIf { it > 0 }
                    ?: _state.value.currentTrack?.durationMs ?: 0L
                val (prev, next) = resolveNeighborTracks(
                    ctrl = ctrl,
                    queue = _state.value.queue,
                    currentIndex = ctrl.currentMediaItemIndex.takeIf { it in _state.value.queue.indices }
                        ?: _state.value.currentIndex,
                    repeatMode = _state.value.repeatMode
                )
                _state.value = _state.value.copy(
                    durationMs = dur,
                    previousTrack = prev,
                    nextTrack = next
                )
            } else if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                val pos = ctrl.currentPosition.coerceAtLeast(0L)
                _positionMs.value = pos
                _state.value = _state.value.copy(
                    isPlaying = ctrl.isPlaying,
                    positionMs = pos,
                    durationMs = ctrl.duration.coerceAtLeast(0L).takeIf { it > 0 }
                        ?: _state.value.currentTrack?.durationMs ?: 0L
                )
                pushWidgetUpdate()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val ctrl = mediaController ?: return
            flushListeningSession()
            val idx = ctrl.currentMediaItemIndex
            val queue = _state.value.queue
            val track = queue.getOrNull(idx)
            val (prev, next) = resolveNeighborTracks(ctrl, queue, idx, _state.value.repeatMode)
            val transitionPos = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                ctrl.currentPosition.coerceAtLeast(0L).takeIf { it > 0L } ?: _positionMs.value
            } else {
                0L
            }
            _positionMs.value = transitionPos
            _state.value = _state.value.copy(
                currentIndex = idx,
                currentTrack = track,
                previousTrack = prev,
                nextTrack = next,
                positionMs = transitionPos,
                durationMs = track?.durationMs ?: ctrl.duration.coerceAtLeast(0L)
            )
            if (track != null) {
                scope.launch(Dispatchers.IO) {
                    if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                        db.audioTrackDao().recordPlay(track.uri)
                    }
                    prefs.update { it.copy(lastTrackUri = track.uri, lastTrackPositionMs = transitionPos) }
                }
            }
            pushWidgetUpdate()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            refreshNeighborsFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            val s = _state.value
            val (prev, next) = resolveNeighborTracks(mediaController, s.queue, s.currentIndex, s.repeatMode)
            _state.value = s.copy(
                shuffleEnabled = shuffleModeEnabled,
                previousTrack = prev,
                nextTrack = next
            )
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = repeatModeFromPlayer(repeatMode)
            val s = _state.value
            val (prev, next) = resolveNeighborTracks(mediaController, s.queue, s.currentIndex, mapped)
            _state.value = s.copy(
                repeatMode = mapped,
                previousTrack = prev,
                nextTrack = next
            )
            if (repeatModeRestored) {
                val safeMode = repeatModeToPlayer(mapped)
                scope.launch(Dispatchers.IO) {
                    prefs.update { it.copy(repeatMode = safeMode) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val ctrl = mediaController
            cancelVolumeFadeAndRestoreVolume(ctrl)
            val queueSize = _state.value.queue.size
            val canAutoSkip = ctrl != null && queueSize > 1 && ctrl.hasNextMediaItem() &&
                consecutivePlaybackErrors < queueSize - 1
            if (canAutoSkip) {
                consecutivePlaybackErrors++
                ContextCompat.getMainExecutor(context).execute {
                    Toast.makeText(context, "Skipped unreadable track", Toast.LENGTH_SHORT).show()
                }
                ctrl.seekToNextMediaItem()
                ctrl.prepare()
                ctrl.play()
            } else {
                consecutivePlaybackErrors = 0
                ContextCompat.getMainExecutor(context).execute {
                    Toast.makeText(context, "Can't play this file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    @Volatile
    private var initialized = false
    @Volatile
    private var repeatModeRestored = false
    @Volatile
    private var cachedCrossfadeEnabled: Boolean = true
    @Volatile
    private var cachedCrossfadeSeconds: Int = 3
    @Volatile
    private var cachedLowRamMode: Boolean = false
    private var pendingControllerAction: ((MediaController) -> Unit)? = null

    fun initialize() {
        if (initialized) return
        initialized = true
        restorePersistedQueueIfNeeded()
        scope.launch(Dispatchers.Default) {
            val devices = getAvailableAudioOutputs()
            val preferred = devices.firstOrNull {
                it.typeLabel.contains("USB") || it.typeLabel.contains("Bluetooth") || it.typeLabel.contains("Wired")
            } ?: devices.firstOrNull()
            val name = preferred?.name ?: "Device Speaker"
            if (_state.value.activeAudioOutput != name) {
                _state.value = _state.value.copy(activeAudioOutput = name)
            }
        }
        runCatching { zeroVolumeMonitor.start() }
        startPositionTicker()
    }

    private fun ensureControllerConnected(onReady: (MediaController) -> Unit) {
        val existing = mediaController
        if (existing != null) {
            onReady(existing)
            return
        }
        pendingControllerAction = onReady
        if (controllerFuture != null) return
        runCatching {
            val token = SessionToken(context, ComponentName(context, YoruneMediaSessionService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            controllerFuture = future
            future.addListener({
                runCatching {
                    val ctrl = future.get()
                    mediaController = ctrl
                    val s = _state.value
                    ctrl.shuffleModeEnabled = s.shuffleEnabled
                    ctrl.repeatMode = repeatModeToPlayer(s.repeatMode)
                    ctrl.addListener(playerListener)
                    val action = pendingControllerAction
                    pendingControllerAction = null
                    action?.invoke(ctrl)
                    refreshNeighborsFromPlayer()
                }.onFailure {
                    controllerFuture = null
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun syncSettings(
        zeroVolumeEnabled: Boolean,
        defaultSpeed: Float,
        crossfadeEnabled: Boolean = cachedCrossfadeEnabled,
        crossfadeSeconds: Int = cachedCrossfadeSeconds,
        lowRamMode: Boolean = cachedLowRamMode
    ) {
        zeroVolumeMonitor.setEnabled(zeroVolumeEnabled)
        cachedCrossfadeEnabled = crossfadeEnabled
        cachedCrossfadeSeconds = crossfadeSeconds.coerceIn(1, 8)
        cachedLowRamMode = lowRamMode
        if (_state.value.playbackSpeed == 1.0f && defaultSpeed != 1.0f) {
            setPlaybackSpeed(defaultSpeed)
        }
    }

    fun playTrackList(tracks: List<AudioTrackEntity>, startIndex: Int = 0, startPositionMs: Long = 0L) {
        if (tracks.isEmpty()) return
        consecutivePlaybackErrors = 0
        lastStoppedSnapshot = null
        zeroVolumeMonitor.notifyManualUserAction()
        val resolvedTracks = tracks.map { customCoverStore.applyToTrack(it) }
        val safeIdx = startIndex.coerceIn(0, resolvedTracks.lastIndex)
        val selected = resolvedTracks[safeIdx]
        val (prev, next) = resolveNeighborTracks(
            ctrl = null,
            queue = resolvedTracks,
            currentIndex = safeIdx,
            repeatMode = _state.value.repeatMode
        )

        _positionMs.value = startPositionMs
        _state.value = _state.value.copy(
            queue = resolvedTracks,
            currentIndex = safeIdx,
            currentTrack = selected,
            previousTrack = prev,
            nextTrack = next,
            positionMs = startPositionMs,
            durationMs = selected.durationMs,
            pausedByZeroVolume = false
        )

        ensureControllerConnected { ctrl ->
            val items = resolvedTracks.map { it.toMediaItem() }
            fadeOutThenSwitchAndFadeIn(
                ctrl = ctrl,
                switchAction = {
                    ctrl.setMediaItems(items, safeIdx, startPositionMs)
                    ctrl.prepare()
                    refreshNeighborsFromPlayer()
                },
                shouldPlayAfter = true
            )
        }

        scope.launch(Dispatchers.IO) {
            db.audioTrackDao().recordPlay(selected.uri)
            if (prefs.snapshot().persistentQueue) {
                db.queueDao().replaceQueue(tracks.map { it.uri })
            }
            prefs.update {
                it.copy(
                    lastTrackUri = selected.uri,
                    lastTrackPositionMs = startPositionMs,
                    miniPlayerDismissed = false
                )
            }
        }
        pushWidgetUpdate()
    }

    /**
     * Plays an external audio URI opened via Android "Open with" without modifying the Room
     * library or persistent queue.
     */
    fun playExternalTrack(track: AudioTrackEntity) {
        lastStoppedSnapshot = null
        zeroVolumeMonitor.notifyManualUserAction()
        _positionMs.value = 0L
        _state.value = _state.value.copy(
            queue = listOf(track),
            currentIndex = 0,
            currentTrack = track,
            previousTrack = null,
            nextTrack = null,
            positionMs = 0L,
            durationMs = track.durationMs,
            pausedByZeroVolume = false
        )
        ensureControllerConnected { ctrl ->
            fadeOutThenSwitchAndFadeIn(
                ctrl = ctrl,
                switchAction = {
                    ctrl.setMediaItems(listOf(track.toMediaItem()), 0, 0L)
                    ctrl.prepare()
                    refreshNeighborsFromPlayer()
                },
                shouldPlayAfter = true
            )
        }
        pushWidgetUpdate()
    }

    fun playNext(track: AudioTrackEntity) {
        val resolvedTrack = customCoverStore.applyToTrack(track)
        val s = _state.value
        if (s.queue.isEmpty()) {
            playTrackList(listOf(resolvedTrack), 0)
            return
        }
        val insertPos = (s.currentIndex + 1).coerceIn(0, s.queue.size)
        val updated = QueueOperations.insertNext(s.queue, s.currentIndex, resolvedTrack)
        mediaController?.addMediaItem(insertPos, resolvedTrack.toMediaItem())
        val (prev, next) = resolveNeighborTracks(mediaController, updated, s.currentIndex, s.repeatMode)
        _state.value = s.copy(queue = updated, previousTrack = prev, nextTrack = next)
        persistQueueAsync(updated)
    }

    fun addToQueue(track: AudioTrackEntity) {
        val resolvedTrack = customCoverStore.applyToTrack(track)
        val s = _state.value
        if (s.queue.isEmpty()) {
            playTrackList(listOf(resolvedTrack), 0)
            return
        }
        val updated = s.queue + resolvedTrack
        mediaController?.addMediaItem(resolvedTrack.toMediaItem())
        val (prev, next) = resolveNeighborTracks(mediaController, updated, s.currentIndex, s.repeatMode)
        _state.value = s.copy(queue = updated, previousTrack = prev, nextTrack = next)
        persistQueueAsync(updated)
    }

    fun jumpToQueueIndex(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        zeroVolumeMonitor.notifyManualUserAction()
        val ctrl = mediaController
        if (ctrl != null && ctrl.mediaItemCount == s.queue.size) {
            ctrl.seekTo(index, 0L)
            ctrl.play()
        } else {
            playTrackList(s.queue, index, 0L)
            return
        }
        val (prev, next) = resolveNeighborTracks(ctrl, s.queue, index, s.repeatMode)
        _positionMs.value = 0L
        _state.value = s.copy(
            currentIndex = index,
            currentTrack = s.queue[index],
            previousTrack = prev,
            nextTrack = next,
            positionMs = 0L,
            durationMs = s.queue[index].durationMs,
            pausedByZeroVolume = false
        )
        scope.launch(Dispatchers.IO) {
            prefs.update { it.copy(miniPlayerDismissed = false) }
        }
        pushWidgetUpdate()
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        val s = _state.value
        val updated = QueueOperations.reorder(s.queue, fromIndex, toIndex)
        if (updated === s.queue) return
        val newCurrent = updated.indexOfFirst { it.uri == s.currentTrack?.uri }
        mediaController?.moveMediaItem(fromIndex, toIndex)
        val (prev, next) = resolveNeighborTracks(mediaController, updated, newCurrent, s.repeatMode)
        _state.value = s.copy(queue = updated, currentIndex = newCurrent, previousTrack = prev, nextTrack = next)
        persistQueueAsync(updated)
    }

    fun removeFromQueue(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        val updated = QueueOperations.removeAt(s.queue, index)
        mediaController?.removeMediaItem(index)
        val nextIndex = if (updated.isEmpty()) -1 else s.currentIndex.coerceAtMost(updated.lastIndex)
        val (prev, next) = resolveNeighborTracks(mediaController, updated, nextIndex, s.repeatMode)
        _state.value = s.copy(
            queue = updated,
            currentIndex = nextIndex,
            currentTrack = updated.getOrNull(nextIndex),
            previousTrack = prev,
            nextTrack = next
        )
        persistQueueAsync(updated)
    }

    fun clearQueue() {
        lastStoppedSnapshot = null
        zeroVolumeMonitor.notifyManualUserAction()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _positionMs.value = 0L
        _state.value = _state.value.copy(
            queue = emptyList(),
            currentIndex = -1,
            currentTrack = null,
            previousTrack = null,
            nextTrack = null,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L
        )
        persistQueueAsync(emptyList())
        pushWidgetUpdate()
    }

    /**
     * Stops playback and hides the mini-player while preserving the queue and exact track position
     * in memory and local storage so the user can Undo immediately or restore later (e.g. from Recently Played).
     */
    fun stopAndDismissMiniPlayer(): StoppedPlaybackSnapshot? {
        val s = _state.value
        val track = s.currentTrack ?: return null
        val safeQueue = s.queue.ifEmpty { listOf(track) }
        val safeIndex = s.currentIndex.takeIf { it in safeQueue.indices }
            ?: safeQueue.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
        val livePos = (mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value)
            .coerceAtMost(
                (s.durationMs.takeIf { it > 0L } ?: track.durationMs).coerceAtLeast(0L)
                    .let { if (it > 0L) it else Long.MAX_VALUE }
            )

        val snapshot = StoppedPlaybackSnapshot(
            queue = safeQueue,
            currentIndex = safeIndex,
            track = track,
            positionMs = livePos,
            shuffleEnabled = s.shuffleEnabled,
            repeatMode = s.repeatMode,
            playbackSpeed = s.playbackSpeed
        )
        lastStoppedSnapshot = snapshot

        zeroVolumeMonitor.notifyManualUserAction()
        flushListeningSession()
        cancelVolumeFadeAndRestoreVolume(mediaController)
        mediaController?.pause()
        mediaController?.stop()

        _positionMs.value = livePos
        _state.value = s.copy(
            currentTrack = null,
            previousTrack = null,
            nextTrack = null,
            isPlaying = false,
            positionMs = livePos,
            pausedByZeroVolume = false
        )

        scope.launch(Dispatchers.IO) {
            db.audioTrackDao().updatePosition(track.uri, livePos)
            if (prefs.snapshot().persistentQueue) {
                db.queueDao().replaceQueue(safeQueue.map { it.uri })
            }
            prefs.update {
                it.copy(
                    lastTrackUri = track.uri,
                    lastTrackPositionMs = livePos,
                    miniPlayerDismissed = true
                )
            }
        }
        pushWidgetUpdate()
        return snapshot
    }

    /**
     * Restores a previously stopped session (queue, track, exact position, shuffle/repeat/speed)
     * and optionally resumes playing immediately.
     */
    fun restoreFromSnapshot(snapshot: StoppedPlaybackSnapshot, autoPlay: Boolean = true) {
        if (snapshot.queue.isEmpty()) return
        lastStoppedSnapshot = null
        zeroVolumeMonitor.notifyManualUserAction()
        val safeIdx = snapshot.currentIndex.coerceIn(0, snapshot.queue.lastIndex)
        val selected = snapshot.queue[safeIdx]
        val (prev, next) = resolveNeighborTracks(
            ctrl = null,
            queue = snapshot.queue,
            currentIndex = safeIdx,
            repeatMode = snapshot.repeatMode
        )

        _positionMs.value = snapshot.positionMs
        _state.value = _state.value.copy(
            queue = snapshot.queue,
            currentIndex = safeIdx,
            currentTrack = selected,
            previousTrack = prev,
            nextTrack = next,
            isPlaying = autoPlay,
            positionMs = snapshot.positionMs,
            durationMs = selected.durationMs,
            shuffleEnabled = snapshot.shuffleEnabled,
            repeatMode = snapshot.repeatMode,
            playbackSpeed = snapshot.playbackSpeed,
            pausedByZeroVolume = false
        )

        ensureControllerConnected { ctrl ->
            ctrl.shuffleModeEnabled = snapshot.shuffleEnabled
            ctrl.repeatMode = when (snapshot.repeatMode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            }
            ctrl.playbackParameters = PlaybackParameters(snapshot.playbackSpeed.coerceIn(0.25f, 2.5f))
            val items = snapshot.queue.map { it.toMediaItem() }
            ctrl.setMediaItems(items, safeIdx, snapshot.positionMs)
            ctrl.prepare()
            if (autoPlay) {
                ctrl.play()
            } else {
                ctrl.pause()
            }
            refreshNeighborsFromPlayer()
        }

        scope.launch(Dispatchers.IO) {
            if (prefs.snapshot().persistentQueue) {
                db.queueDao().replaceQueue(snapshot.queue.map { it.uri })
            }
            prefs.update {
                it.copy(
                    lastTrackUri = selected.uri,
                    lastTrackPositionMs = snapshot.positionMs,
                    miniPlayerDismissed = false
                )
            }
        }
        pushWidgetUpdate()
    }

    /**
     * Resumes a track tapped from Recently Played: if playback is currently stopped and this track
     * matches the saved stopped session, restores its saved queue and position; otherwise resumes
     * at the track's saved position (when stopped and meaningfully mid-track) or plays from start.
     */
    fun resumeRecentTrack(tracks: List<AudioTrackEntity>, index: Int) {
        val target = tracks.getOrNull(index) ?: return
        val stopped = lastStoppedSnapshot
        if (_state.value.currentTrack == null && stopped != null && stopped.track.uri == target.uri) {
            restoreFromSnapshot(stopped, autoPlay = true)
            return
        }
        val resumePos = if (
            _state.value.currentTrack == null &&
            target.lastPositionMs > 1_000L &&
            (target.durationMs <= 0L || target.lastPositionMs < target.durationMs - 3_000L)
        ) {
            target.lastPositionMs
        } else {
            0L
        }
        playTrackList(tracks, index, startPositionMs = resumePos)
    }

    fun togglePlayPause() {
        zeroVolumeMonitor.notifyManualUserAction()
        val s = _state.value
        val ctrl = mediaController
        if (ctrl == null) {
            if (s.queue.isNotEmpty()) {
                playTrackList(s.queue, s.currentIndex.coerceAtLeast(0), _positionMs.value)
            } else {
                _state.value = s.copy(isPlaying = !s.isPlaying, pausedByZeroVolume = false)
            }
            return
        }
        if (ctrl.isPlaying) {
            fadeOutThenPause(ctrl)
        } else {
            if (ctrl.mediaItemCount == 0 && s.queue.isNotEmpty()) {
                playTrackList(s.queue, s.currentIndex.coerceAtLeast(0), _positionMs.value)
            } else {
                fadeInPlay(ctrl)
            }
        }
    }

    fun pauseForVideoPlayback() {
        zeroVolumeMonitor.notifyManualUserAction()
        cancelVolumeFadeAndRestoreVolume(mediaController)
        mediaController?.pause()
    }

    fun seekTo(positionMs: Long) {
        val maxDur = (_state.value.durationMs.takeIf { it > 0L }
            ?: mediaController?.duration?.coerceAtLeast(0L)
            ?: _state.value.currentTrack?.durationMs
            ?: 0L).coerceAtLeast(0L)
        val clamped = positionMs.coerceIn(0L, maxDur)
        mediaController?.seekTo(clamped)
        _positionMs.value = clamped
        _state.value = _state.value.copy(positionMs = clamped)
        pushWidgetUpdate()
    }

    /**
     * Seeks relative to the live playback position, clamped safely to [0, duration].
     */
    fun seekBy(deltaMs: Long): Long {
        val maxDur = (_state.value.durationMs.takeIf { it > 0L }
            ?: mediaController?.duration?.coerceAtLeast(0L)
            ?: _state.value.currentTrack?.durationMs
            ?: 0L).coerceAtLeast(0L)
        val current = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
        val target = (current + deltaMs).coerceIn(0L, maxDur)
        seekTo(target)
        return target
    }

    fun skipNext() {
        zeroVolumeMonitor.notifyManualUserAction()
        val ctrl = mediaController
        val s = _state.value
        if (ctrl != null && ctrl.mediaItemCount > 0) {
            if (ctrl.hasNextMediaItem()) {
                fadeOutThenSwitchAndFadeIn(
                    ctrl = ctrl,
                    switchAction = { ctrl.seekToNextMediaItem() },
                    shouldPlayAfter = true
                )
            }
        } else if (s.queue.size > 1) {
            val nextIdx = when {
                s.currentIndex < s.queue.lastIndex -> s.currentIndex + 1
                s.repeatMode == RepeatMode.ALL -> 0
                else -> s.currentIndex
            }
            if (nextIdx != s.currentIndex) {
                playTrackList(s.queue, nextIdx, 0L)
            }
        }
    }

    fun skipPrevious() {
        zeroVolumeMonitor.notifyManualUserAction()
        val ctrl = mediaController
        val s = _state.value
        if (ctrl != null && ctrl.mediaItemCount > 0) {
            if (ctrl.hasPreviousMediaItem()) {
                fadeOutThenSwitchAndFadeIn(
                    ctrl = ctrl,
                    switchAction = { ctrl.seekToPreviousMediaItem() },
                    shouldPlayAfter = true
                )
            } else {
                ctrl.seekTo(0L)
                _positionMs.value = 0L
                _state.value = _state.value.copy(positionMs = 0L)
                pushWidgetUpdate()
            }
        } else if (s.queue.isNotEmpty()) {
            val prevIdx = when {
                s.currentIndex > 0 -> s.currentIndex - 1
                s.repeatMode == RepeatMode.ALL -> s.queue.lastIndex
                else -> 0
            }
            playTrackList(s.queue, prevIdx, 0L)
        }
    }

    /**
     * Directly switches to the next media item in the player's real order (used by artwork swipe).
     */
    fun skipToNextTrack() {
        zeroVolumeMonitor.notifyManualUserAction()
        val ctrl = mediaController
        val s = _state.value
        if (ctrl != null && ctrl.mediaItemCount > 0) {
            val nextIdx = ctrl.nextMediaItemIndex
            if (nextIdx != C.INDEX_UNSET && nextIdx != ctrl.currentMediaItemIndex) {
                val shouldPlay = ctrl.isPlaying || ctrl.playWhenReady
                fadeOutThenSwitchAndFadeIn(
                    ctrl = ctrl,
                    switchAction = {
                        ctrl.seekToNextMediaItem()
                        if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
                    },
                    shouldPlayAfter = shouldPlay
                )
            }
        } else if (s.queue.size > 1) {
            val nextIdx = when {
                s.currentIndex < s.queue.lastIndex -> s.currentIndex + 1
                s.repeatMode == RepeatMode.ALL -> 0
                else -> -1
            }
            if (nextIdx in s.queue.indices && nextIdx != s.currentIndex) {
                val selected = s.queue[nextIdx]
                val (prev, next) = resolveNeighborTracks(null, s.queue, nextIdx, s.repeatMode)
                _positionMs.value = 0L
                _state.value = s.copy(
                    currentIndex = nextIdx,
                    currentTrack = selected,
                    previousTrack = prev,
                    nextTrack = next,
                    positionMs = 0L,
                    durationMs = selected.durationMs
                )
                pushWidgetUpdate()
            }
        }
    }

    /**
     * Directly switches to the previous media item in the player's real order (used by artwork swipe,
     * bypassing the 3.5-second restart-current-track rule).
     */
    fun skipToPreviousTrack() {
        zeroVolumeMonitor.notifyManualUserAction()
        val ctrl = mediaController
        val s = _state.value
        if (ctrl != null && ctrl.mediaItemCount > 0) {
            val prevIdx = ctrl.previousMediaItemIndex
            if (prevIdx != C.INDEX_UNSET && prevIdx != ctrl.currentMediaItemIndex) {
                val shouldPlay = ctrl.isPlaying || ctrl.playWhenReady
                fadeOutThenSwitchAndFadeIn(
                    ctrl = ctrl,
                    switchAction = {
                        ctrl.seekToPreviousMediaItem()
                        if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
                    },
                    shouldPlayAfter = shouldPlay
                )
            }
        } else if (s.queue.size > 1) {
            val prevIdx = when {
                s.currentIndex > 0 -> s.currentIndex - 1
                s.repeatMode == RepeatMode.ALL -> s.queue.lastIndex
                else -> -1
            }
            if (prevIdx in s.queue.indices && prevIdx != s.currentIndex) {
                val selected = s.queue[prevIdx]
                val (prev, next) = resolveNeighborTracks(null, s.queue, prevIdx, s.repeatMode)
                _positionMs.value = 0L
                _state.value = s.copy(
                    currentIndex = prevIdx,
                    currentTrack = selected,
                    previousTrack = prev,
                    nextTrack = next,
                    positionMs = 0L,
                    durationMs = selected.durationMs
                )
                pushWidgetUpdate()
            }
        }
    }

    /**
     * Safely executes widget transport commands even after app process death or a stopped service.
     */
    fun handleWidgetCommand(action: String, onFinished: () -> Unit) {
        initialize()
        scope.launch {
            try {
                if (_state.value.queue.isEmpty() || _state.value.currentTrack == null) {
                    restorePersistedQueueSuspend()
                }
                val s = _state.value
                val track = s.currentTrack
                if (track == null || !WidgetArtworkLoader.isMediaReadable(context, track.uri)) {
                    YoruneWidgetUpdater.refreshMusicWidgetsAsync(context) { onFinished() }
                    return@launch
                }
                when (action) {
                    YoruneMusicWidgetProvider.ACTION_PLAY_PAUSE -> togglePlayPause()
                    YoruneMusicWidgetProvider.ACTION_NEXT -> skipNext()
                    YoruneMusicWidgetProvider.ACTION_PREV -> skipPrevious()
                }
                pushWidgetUpdate()
            } catch (_: Throwable) {
                YoruneWidgetUpdater.refreshMusicWidgetsAsync(context)
            } finally {
                onFinished()
            }
        }
    }

    fun toggleShuffle() {
        val next = !_state.value.shuffleEnabled
        mediaController?.shuffleModeEnabled = next
        val s = _state.value
        val (prev, nextTrack) = resolveNeighborTracks(mediaController, s.queue, s.currentIndex, s.repeatMode)
        _state.value = s.copy(
            shuffleEnabled = next,
            previousTrack = prev,
            nextTrack = nextTrack
        )
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        val m3Mode = repeatModeToPlayer(next)
        mediaController?.repeatMode = m3Mode
        val s = _state.value
        val (prev, nextTrack) = resolveNeighborTracks(mediaController, s.queue, s.currentIndex, next)
        _state.value = s.copy(
            repeatMode = next,
            previousTrack = prev,
            nextTrack = nextTrack
        )
        scope.launch(Dispatchers.IO) {
            prefs.update { it.copy(repeatMode = m3Mode) }
        }
    }

    private fun repeatModeFromPlayer(playerMode: Int): RepeatMode = when (playerMode) {
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }

    private fun repeatModeToPlayer(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.5f)
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        _state.value = _state.value.copy(playbackSpeed = clamped)
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingMs = 0L)
            return
        }
        val endMs = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerJob = scope.launch {
            while (isActive) {
                val rem = (endMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _state.value = _state.value.copy(sleepTimerRemainingMs = rem)
                if (rem <= 0L) {
                    zeroVolumeMonitor.notifyManualUserAction()
                    mediaController?.pause()
                    break
                }
                delay(1000L)
            }
        }
    }

    fun getAvailableAudioOutputs(): List<AudioOutputDevice> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .map { dev ->
                val label = when (dev.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth Audio"
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headphones"
                    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB DAC / Audio"
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Device Speaker"
                    AudioDeviceInfo.TYPE_HDMI -> "HDMI Output"
                    else -> "Audio Output"
                }
                AudioOutputDevice(
                    id = dev.id,
                    name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: label,
                    typeLabel = label
                )
            }
            .distinctBy { "${it.name}|${it.typeLabel}" }
    }

    fun refreshAudioOutputs() {
        val devices = getAvailableAudioOutputs()
        val preferred = devices.firstOrNull {
            it.typeLabel.contains("USB") || it.typeLabel.contains("Bluetooth") || it.typeLabel.contains("Wired")
        } ?: devices.firstOrNull()
        _state.value = _state.value.copy(activeAudioOutput = preferred?.name ?: "Device Speaker")
    }

    fun stopAndRelease() {
        flushListeningSession()
        sleepTimerJob?.cancel()
        crossfadeJob?.cancel()
        cancelVolumeFadeAndRestoreVolume(mediaController)
        positionTickerJob?.cancel()
        zeroVolumeMonitor.stop()
        val checkpointPos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
        _positionMs.value = checkpointPos
        _state.value = _state.value.copy(isPlaying = false, positionMs = checkpointPos)
        pushWidgetUpdate()
        mediaController?.pause()
        mediaController?.stop()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }

    private fun refreshNeighborsFromPlayer() {
        val s = _state.value
        val ctrl = mediaController
        val currentIdx = if (ctrl != null && ctrl.mediaItemCount == s.queue.size && ctrl.currentMediaItemIndex in s.queue.indices) {
            ctrl.currentMediaItemIndex
        } else {
            s.currentIndex
        }
        val (prev, next) = resolveNeighborTracks(ctrl, s.queue, currentIdx, s.repeatMode)
        if (prev != s.previousTrack || next != s.nextTrack) {
            _state.value = s.copy(previousTrack = prev, nextTrack = next)
        }
    }

    private fun resolveNeighborTracks(
        ctrl: MediaController?,
        queue: List<AudioTrackEntity>,
        currentIndex: Int,
        repeatMode: RepeatMode
    ): Pair<AudioTrackEntity?, AudioTrackEntity?> {
        if (queue.size <= 1 || currentIndex !in queue.indices) {
            return null to null
        }
        if (ctrl != null && ctrl.mediaItemCount == queue.size && ctrl.currentMediaItemIndex in queue.indices) {
            val activeIdx = ctrl.currentMediaItemIndex
            val prevIdx = ctrl.previousMediaItemIndex
            val nextIdx = ctrl.nextMediaItemIndex
            val prevTrack = prevIdx
                .takeIf { it != C.INDEX_UNSET && it in queue.indices && it != activeIdx }
                ?.let { queue[it] }
            val nextTrack = nextIdx
                .takeIf { it != C.INDEX_UNSET && it in queue.indices && it != activeIdx }
                ?.let { queue[it] }
            return prevTrack to nextTrack
        }
        val prevIdx = when {
            currentIndex > 0 -> currentIndex - 1
            repeatMode == RepeatMode.ALL -> queue.lastIndex
            else -> -1
        }
        val nextIdx = when {
            currentIndex < queue.lastIndex -> currentIndex + 1
            repeatMode == RepeatMode.ALL -> 0
            else -> -1
        }
        return queue.getOrNull(prevIdx) to queue.getOrNull(nextIdx)
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var saveCounter = 0
            while (isActive) {
                val ctrl = mediaController
                val isPlaying = ctrl?.isPlaying == true
                if (ctrl != null && _state.value.currentTrack != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.coerceAtLeast(0L).takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationMs ?: 0L

                    // Smooth crossfade envelope near track end when enabled
                    maybeRunCrossfadeEnvelope(ctrl, pos, dur)

                    if (_positionMs.value != pos) {
                        _positionMs.value = pos
                    }
                    if (dur > 0L && dur != _state.value.durationMs) {
                        _state.value = _state.value.copy(durationMs = dur)
                    }

                    if (isPlaying) {
                        val now = System.currentTimeMillis()
                        if (lastHistoryTickMs > 0L) {
                            accumulatedListenMs += (now - lastHistoryTickMs).coerceIn(0L, 1500L)
                        }
                        lastHistoryTickMs = now
                    }

                    saveCounter++
                    if (saveCounter >= 15) { // ~every 3s persist position (15 * 200ms)
                        saveCounter = 0
                        val uri = _state.value.currentTrack?.uri
                        if (uri != null) {
                            launch(Dispatchers.IO) {
                                db.audioTrackDao().updatePosition(uri, pos)
                                prefs.update { it.copy(lastTrackUri = uri, lastTrackPositionMs = pos) }
                            }
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    private fun cancelVolumeFadeAndRestoreVolume(ctrl: MediaController? = mediaController) {
        volumeFadeJob?.cancel()
        volumeFadeJob = null
        if (ctrl != null && ctrl.volume < 0.99f) {
            ctrl.volume = 1f
        }
    }

    private fun isInCrossfadeWindow(ctrl: MediaController): Boolean {
        if (!cachedCrossfadeEnabled || cachedLowRamMode || !ctrl.hasNextMediaItem()) return false
        val dur = ctrl.duration
        if (dur <= 10_000L) return false
        val pos = ctrl.currentPosition.coerceAtLeast(0L)
        val remaining = dur - pos
        val fadeWindowMs = cachedCrossfadeSeconds * 1000L
        return remaining in 1..fadeWindowMs || pos in 0..fadeWindowMs
    }

    /**
     * Smooth ease-out volume fade-in on start/resume (~220ms) to avoid pops/clicks.
     */
    private fun fadeInPlay(ctrl: MediaController, durationMs: Long = MICRO_FADE_IN_MS) {
        volumeFadeJob?.cancel()
        val targetVol = 1f
        volumeFadeJob = scope.launch {
            try {
                ctrl.volume = 0f
                ctrl.play()
                val startTime = System.nanoTime()
                val durationNs = durationMs * 1_000_000L
                while (true) {
                    val elapsedNs = System.nanoTime() - startTime
                    val t = (elapsedNs.toFloat() / durationNs.toFloat()).coerceIn(0f, 1f)
                    val eased = 1f - (1f - t) * (1f - t)
                    ctrl.volume = targetVol * eased
                    if (t >= 1f) break
                    delay(MICRO_FADE_STEP_MS)
                }
                ctrl.volume = targetVol
            } finally {
                volumeFadeJob = null
            }
        }
    }

    /**
     * Smooth fade-out (~160ms) before pausing, then restores target volume so the player
     * is never left muted. Cancelled immediately on rapid Play → Pause → Play taps.
     */
    private fun fadeOutThenPause(ctrl: MediaController, durationMs: Long = MICRO_FADE_OUT_MS) {
        volumeFadeJob?.cancel()
        val startVol = ctrl.volume.coerceIn(0f, 1f)
        volumeFadeJob = scope.launch {
            try {
                if (startVol > 0.01f) {
                    val startTime = System.nanoTime()
                    val durationNs = durationMs * 1_000_000L
                    while (true) {
                        val elapsedNs = System.nanoTime() - startTime
                        val t = (elapsedNs.toFloat() / durationNs.toFloat()).coerceIn(0f, 1f)
                        ctrl.volume = startVol * (1f - t)
                        if (t >= 1f) break
                        delay(MICRO_FADE_STEP_MS)
                    }
                }
                ctrl.pause()
                ctrl.volume = 1f
            } finally {
                volumeFadeJob = null
            }
        }
    }

    /**
     * Smooth quick fade-out (~130ms) before switching tracks, followed by fade-in (~220ms).
     * Steps aside when full crossfade is actively handling the transition.
     */
    private fun fadeOutThenSwitchAndFadeIn(
        ctrl: MediaController,
        switchAction: () -> Unit,
        shouldPlayAfter: Boolean
    ) {
        if (!ctrl.isPlaying || isInCrossfadeWindow(ctrl)) {
            volumeFadeJob?.cancel()
            volumeFadeJob = null
            switchAction()
            if (shouldPlayAfter) {
                fadeInPlay(ctrl)
            } else {
                ctrl.volume = 1f
            }
            return
        }
        volumeFadeJob?.cancel()
        val startVol = ctrl.volume.coerceIn(0f, 1f)
        volumeFadeJob = scope.launch {
            try {
                if (startVol > 0.01f) {
                    val startTime = System.nanoTime()
                    val outNs = MICRO_SKIP_FADE_OUT_MS * 1_000_000L
                    while (true) {
                        val elapsedNs = System.nanoTime() - startTime
                        val t = (elapsedNs.toFloat() / outNs.toFloat()).coerceIn(0f, 1f)
                        ctrl.volume = startVol * (1f - t)
                        if (t >= 1f) break
                        delay(MICRO_FADE_STEP_MS)
                    }
                }
                switchAction()
                if (shouldPlayAfter) {
                    ctrl.volume = 0f
                    ctrl.play()
                    val inStart = System.nanoTime()
                    val inNs = MICRO_FADE_IN_MS * 1_000_000L
                    while (true) {
                        val elapsedNs = System.nanoTime() - inStart
                        val t = (elapsedNs.toFloat() / inNs.toFloat()).coerceIn(0f, 1f)
                        val eased = 1f - (1f - t) * (1f - t)
                        ctrl.volume = eased
                        if (t >= 1f) break
                        delay(MICRO_FADE_STEP_MS)
                    }
                }
                ctrl.volume = 1f
            } finally {
                volumeFadeJob = null
            }
        }
    }

    private fun maybeRunCrossfadeEnvelope(ctrl: MediaController, pos: Long, dur: Long) {
        if (volumeFadeJob?.isActive == true) return
        if (!ctrl.isPlaying || dur <= 10_000L || !ctrl.hasNextMediaItem()) return
        if (!cachedCrossfadeEnabled || cachedLowRamMode) {
            if (ctrl.volume < 0.99f) ctrl.volume = 1f
            return
        }
        val remaining = dur - pos
        val fadeWindowMs = cachedCrossfadeSeconds * 1000L
        when {
            remaining in 1..fadeWindowMs -> {
                val factor = (remaining.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.15f, 1f)
                ctrl.volume = factor
            }
            pos in 0..fadeWindowMs -> {
                val factor = (pos.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.25f, 1f)
                ctrl.volume = factor
            }
            ctrl.volume < 0.99f -> ctrl.volume = 1f
        }
    }

    companion object {
        private const val MICRO_FADE_IN_MS = 220L
        private const val MICRO_FADE_OUT_MS = 160L
        private const val MICRO_SKIP_FADE_OUT_MS = 130L
        private const val MICRO_FADE_STEP_MS = 16L
    }

    private fun attachEqualizer() {
        val sessionId = YoruneMediaSessionService.activeAudioSessionId
        if (sessionId != 0) {
            equalizerController.attachToAudioSession(sessionId)
        }
    }

    private fun flushListeningSession() {
        val track = _state.value.currentTrack
        val listened = accumulatedListenMs
        accumulatedListenMs = 0L
        lastHistoryTickMs = 0L
        if (track != null && listened >= 3_000L) {
            scope.launch(Dispatchers.IO) {
                db.statsAndHistoryDao().insertHistory(
                    PlaybackHistoryEntity(
                        mediaUri = track.uri,
                        title = track.title,
                        subtitle = track.artist,
                        mediaType = "AUDIO",
                        startedAt = System.currentTimeMillis(),
                        durationListenedMs = listened
                    )
                )
            }
        }
    }

    private fun persistQueueAsync(tracks: List<AudioTrackEntity>) {
        scope.launch(Dispatchers.IO) {
            if (prefs.snapshot().persistentQueue) {
                db.queueDao().replaceQueue(tracks.map { it.uri })
            }
        }
    }

    private fun restorePersistedQueueIfNeeded() {
        scope.launch {
            restorePersistedQueueSuspend()
        }
    }

    private suspend fun restorePersistedQueueSuspend() {
        val restoredRepeatMode = kotlinx.coroutines.withContext(Dispatchers.IO) {
            val settings = prefs.snapshot()
            val savedRepeat = repeatModeFromPlayer(settings.repeatMode)
            repeatModeRestored = true

            if (!settings.persistentQueue) {
                val s = _state.value
                val (prev, next) = resolveNeighborTracks(null, s.queue, s.currentIndex, savedRepeat)
                _state.value = s.copy(repeatMode = savedRepeat, previousTrack = prev, nextTrack = next)
                return@withContext savedRepeat
            }
            val savedQueue = db.queueDao().getQueueSnapshot()
            if (savedQueue.isEmpty()) {
                val s = _state.value
                val (prev, next) = resolveNeighborTracks(null, s.queue, s.currentIndex, savedRepeat)
                _state.value = s.copy(repeatMode = savedRepeat, previousTrack = prev, nextTrack = next)
                return@withContext savedRepeat
            }
            val allByUri = db.audioTrackDao().getAllSnapshot().associateBy { it.uri }
            val resolved = savedQueue.mapNotNull { allByUri[it.trackUri] }
                .filter { isUriAccessible(context, it.uri) }
                .map { customCoverStore.applyToTrack(it) }
            if (resolved.isEmpty()) {
                val s = _state.value
                val (prev, next) = resolveNeighborTracks(null, s.queue, s.currentIndex, savedRepeat)
                _state.value = s.copy(repeatMode = savedRepeat, previousTrack = prev, nextTrack = next)
                return@withContext savedRepeat
            }
            val lastIdx = resolved.indexOfFirst { it.uri == settings.lastTrackUri }.coerceAtLeast(0)
            val track = resolved[lastIdx]
            val dismissed = settings.miniPlayerDismissed
            val (prev, next) = if (dismissed) {
                null to null
            } else {
                resolveNeighborTracks(null, resolved, lastIdx, savedRepeat)
            }
            _positionMs.value = settings.lastTrackPositionMs
            _state.value = _state.value.copy(
                queue = resolved,
                currentIndex = lastIdx,
                currentTrack = if (dismissed) null else track,
                previousTrack = prev,
                nextTrack = next,
                positionMs = settings.lastTrackPositionMs,
                durationMs = if (dismissed) 0L else track.durationMs,
                repeatMode = savedRepeat
            )
            pushWidgetUpdate()
            savedRepeat
        }
        val playerMode = repeatModeToPlayer(restoredRepeatMode)
        ContextCompat.getMainExecutor(context).execute {
            mediaController?.repeatMode = playerMode
        }
    }

    fun refreshTrackArtwork(targetTrack: AudioTrackEntity) {
        val targetKey = customCoverStore.trackKey(targetTrack)
        val s = _state.value
        if (s.queue.isEmpty() && s.currentTrack == null) return

        val updatedByUri = mutableMapOf<String, AudioTrackEntity>()
        val updatedQueue = s.queue.map { queued ->
            if (queued.uri == targetTrack.uri || customCoverStore.trackKey(queued) == targetKey) {
                customCoverStore.applyToTrack(queued).also { updatedByUri[it.uri] = it }
            } else {
                queued
            }
        }
        val updatedCurrent = s.currentTrack?.let { cur ->
            updatedByUri[cur.uri] ?: if (cur.uri == targetTrack.uri || customCoverStore.trackKey(cur) == targetKey) {
                customCoverStore.applyToTrack(cur).also { updatedByUri[it.uri] = it }
            } else {
                cur
            }
        }
        if (updatedByUri.isEmpty()) return

        val safeIdx = updatedCurrent?.let { cur -> updatedQueue.indexOfFirst { it.uri == cur.uri } }
            ?.takeIf { it >= 0 } ?: s.currentIndex
        val (prev, next) = resolveNeighborTracks(mediaController, updatedQueue, safeIdx, s.repeatMode)

        _state.value = s.copy(
            queue = updatedQueue,
            currentTrack = updatedCurrent,
            previousTrack = prev,
            nextTrack = next
        )
        pushWidgetUpdate()

        val ctrl = mediaController
        if (ctrl != null) {
            for (i in 0 until ctrl.mediaItemCount) {
                val id = ctrl.getMediaItemAt(i).mediaId
                val updated = updatedByUri[id] ?: continue
                ctrl.replaceMediaItem(i, updated.toMediaItem())
            }
        }
    }

    private fun pushWidgetUpdate() {
        val s = _state.value
        val track = s.currentTrack
        YoruneWidgetUpdater.updateMusicState(
            context = context,
            trackUri = track?.uri,
            title = track?.title,
            artist = track?.artist,
            artworkUri = track?.artworkUri,
            isPlaying = s.isPlaying && track != null,
            positionMs = _positionMs.value,
            durationMs = s.durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L,
            defaultCoverKey = track?.let { com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(it) }
        )
    }

    private fun AudioTrackEntity.toMediaItem(): MediaItem {
        val resolvedArtwork = customCoverStore.resolveArtworkUri(this)
        val extras = android.os.Bundle().apply {
            putString(YoruneMediaBitmapLoader.EXTRA_TRACK_URI, uri)
            putString(YoruneMediaBitmapLoader.EXTRA_ARTWORK_URI, resolvedArtwork)
            putLong(YoruneMediaBitmapLoader.EXTRA_SIZE_BYTES, sizeBytes)
            putString(
                YoruneMediaBitmapLoader.EXTRA_DEFAULT_COVER_KEY,
                com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(this@toMediaItem)
            )
        }
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(resolvedArtwork?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(meta)
            .build()
    }
}

fun isUriAccessible(context: Context, uriStr: String): Boolean = runCatching {
    val uri = Uri.parse(uriStr)
    when (uri.scheme?.lowercase()) {
        "file" -> {
            val path = uri.path ?: return@runCatching false
            val f = File(path)
            f.exists() && f.canRead()
        }
        "content" -> {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }
        else -> false
    }
}.getOrDefault(false)
