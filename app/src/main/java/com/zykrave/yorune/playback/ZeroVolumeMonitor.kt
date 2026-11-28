package com.zykrave.yorune.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class ZeroVolumeAction {
    NONE,
    AUTO_PAUSE,
    AUTO_RESUME
}

/**
 * State machine for zero-volume auto-pause and auto-resume.
 * Manual user actions clear the auto-paused flag so manual pauses never auto-resume.
 */
class ZeroVolumePolicy {
    var enabled: Boolean = true
    var pausedByZeroVolume: Boolean = false
        private set

    fun onManualUserAction() {
        pausedByZeroVolume = false
    }

    fun onVolumeObserved(volume: Int, isCurrentlyPlaying: Boolean): ZeroVolumeAction {
        if (!enabled) {
            pausedByZeroVolume = false
            return ZeroVolumeAction.NONE
        }
        return when {
            volume <= 0 && isCurrentlyPlaying -> {
                pausedByZeroVolume = true
                ZeroVolumeAction.AUTO_PAUSE
            }
            volume > 0 && pausedByZeroVolume && !isCurrentlyPlaying -> {
                pausedByZeroVolume = false
                ZeroVolumeAction.AUTO_RESUME
            }
            else -> ZeroVolumeAction.NONE
        }
    }
}

/**
 * Compliant Android media-volume observer using Settings.System ContentObserver +
 * dynamically registered volume change broadcast while playback or UI is active.
 * Never uses AccessibilityService, hidden APIs, or aggressive polling.
 */
class ZeroVolumeMonitor(
    private val context: Context,
    private val isPlayingProvider: () -> Boolean,
    private val onAutoPause: () -> Unit,
    private val onAutoResume: () -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    val policy = ZeroVolumePolicy()
    private var started = false

    private val contentObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            checkCurrentVolume()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            checkCurrentVolume()
        }
    }

    fun start() {
        if (started) return
        started = true
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                contentObserver
            )
        }
        runCatching {
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            ContextCompat.registerReceiver(
                context,
                volumeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
        runCatching { context.unregisterReceiver(volumeReceiver) }
    }

    fun setEnabled(enabled: Boolean) {
        policy.enabled = enabled
    }

    fun notifyManualUserAction() {
        policy.onManualUserAction()
    }

    fun checkCurrentVolume() {
        val vol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(5)
        when (policy.onVolumeObserved(vol, isPlayingProvider())) {
            ZeroVolumeAction.AUTO_PAUSE -> onAutoPause()
            ZeroVolumeAction.AUTO_RESUME -> onAutoResume()
            ZeroVolumeAction.NONE -> Unit
        }
    }
}
