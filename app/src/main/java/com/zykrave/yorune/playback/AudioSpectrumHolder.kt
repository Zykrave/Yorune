package com.zykrave.yorune.playback

/**
 * Lock-free double-buffered holder for the latest 32-band audio spectrum and overall RMS level.
 * Written by [SpectrumAudioProcessor] on the audio thread and read by UI draw scopes.
 */
object AudioSpectrumHolder {

    const val BAND_COUNT = 32

    private val bufferA = FloatArray(BAND_COUNT)
    private val bufferB = FloatArray(BAND_COUNT)

    @Volatile
    private var activeBands: FloatArray = bufferA

    @Volatile
    var level: Float = 0f
        private set

    @Volatile
    var frameCounter: Long = 0L
        private set

    fun publish(sourceBands: FloatArray, overallLevel: Float) {
        val target = if (activeBands === bufferA) bufferB else bufferA
        val count = minOf(BAND_COUNT, sourceBands.size)
        for (i in 0 until count) {
            target[i] = sourceBands[i]
        }
        activeBands = target
        level = overallLevel.coerceIn(0f, 1f)
        frameCounter++
    }

    /**
     * Copies the latest band values into [destBands] and returns the current overall RMS level (0..1).
     */
    fun readInto(destBands: FloatArray): Float {
        val src = activeBands
        val count = minOf(destBands.size, src.size)
        for (i in 0 until count) {
            destBands[i] = src[i]
        }
        return level
    }

    fun reset() {
        bufferA.fill(0f)
        bufferB.fill(0f)
        level = 0f
        frameCounter++
    }
}
