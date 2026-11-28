package com.zykrave.yorune.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Coordinates background media work (library scans, MediaMetadataRetriever thumbnail decodes,
 * and achievement DB syncs) with active video playback so hardware codecs and main/IO threads
 * stay free while a video is playing.
 */
object VideoPlaybackResourceGate {
    private val _isVideoPlaying = MutableStateFlow(false)

    fun setVideoPlaying(active: Boolean) {
        _isVideoPlaying.value = active
    }

    /**
     * Suspends while active video playback is running so background scans and thumbnail
     * decodes pause cleanly and resume once playback pauses or the player closes.
     */
    suspend fun awaitIdle() {
        if (_isVideoPlaying.value) {
            _isVideoPlaying.first { !it }
        }
    }
}
