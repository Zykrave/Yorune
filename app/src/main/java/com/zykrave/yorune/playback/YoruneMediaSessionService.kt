package com.zykrave.yorune.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.zykrave.yorune.MainActivity
import com.zykrave.yorune.R
import com.zykrave.yorune.YoruneApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Background Media3 MediaSessionService handling lock-screen controls,
 * media notification, Bluetooth/wired headphone disconnect auto-pause
 * (handleAudioBecomingNoisy), audio focus, and configurable stop-on-close behavior.
 */
@OptIn(UnstableApi::class)
class YoruneMediaSessionService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var bitmapLoader: YoruneMediaBitmapLoader? = null
    private val spectrumProcessor = SpectrumAudioProcessor()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        @Volatile
        var activeAudioSessionId: Int = 0
            private set

        @Volatile
        var currentServiceInstance: YoruneMediaSessionService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        currentServiceInstance = this

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(spectrumProcessor))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true) // Auto-pause on wired/BT headphone disconnect
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        exoPlayer = player
        activeAudioSessionId = player.audioSessionId

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.yorune_logo_black)
            }
        setMediaNotificationProvider(notificationProvider)

        val artLoader = YoruneMediaBitmapLoader(this)
        bitmapLoader = artLoader
        // Always jump straight to previous track (matching in-app skipPrevious), bypassing ExoPlayer's 3s restart rule.
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun seekToPrevious() {
                if (hasPreviousMediaItem()) {
                    seekToPreviousMediaItem()
                } else {
                    seekTo(0L)
                }
            }
        }
        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(openAppIntent)
            .setBitmapLoader(artLoader)
            .build()

        // Bind equalizer to the live audio session
        val app = application as? YoruneApplication
        app?.equalizerController?.attachToAudioSession(player.audioSessionId)

        serviceScope.launch {
            app?.preferences?.settingsFlow
                ?.map { it.ambientGlow }
                ?.distinctUntilChanged()
                ?.collect { enabled ->
                    spectrumProcessor.enabled = enabled
                    if (!enabled) {
                        AudioSpectrumHolder.reset()
                    }
                }
        }

        serviceScope.launch {
            app?.preferences?.settingsFlow
                ?.map { it.pauseOnHeadphoneDisconnect }
                ?.distinctUntilChanged()
                ?.collect { enabled ->
                    exoPlayer?.setHandleAudioBecomingNoisy(enabled)
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as? YoruneApplication
        serviceScope.launch {
            val stopOnClose = runCatching { app?.preferences?.snapshot()?.stopPlaybackOnAppClose ?: true }
                .getOrDefault(true)
            val player = mediaSession?.player
            if (stopOnClose || player == null || !player.playWhenReady || player.mediaItemCount == 0) {
                player?.pause()
                player?.stop()
                stopSelf()
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    fun getExoPlayer(): ExoPlayer? = exoPlayer

    override fun onDestroy() {
        currentServiceInstance = null
        spectrumProcessor.enabled = false
        AudioSpectrumHolder.reset()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        bitmapLoader?.shutdown()
        bitmapLoader = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
