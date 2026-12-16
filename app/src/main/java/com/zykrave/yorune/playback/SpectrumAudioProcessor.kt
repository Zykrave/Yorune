package com.zykrave.yorune.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation Media3 BaseAudioProcessor that measures a 32-band logarithmic FFT spectrum
 * and overall RMS level from decoded PCM audio while passing all audio bytes through unchanged.
 */
@UnstableApi
class SpectrumAudioProcessor : BaseAudioProcessor() {

    companion object {
        private const val FFT_SIZE = 512
        private const val FFT_BITS = 9 // 2^9 = 512
        private const val BAND_COUNT = AudioSpectrumHolder.BAND_COUNT
        private const val PUBLISH_INTERVAL_MS = 40L
        private const val MIN_FREQ_HZ = 40f
        private const val MAX_FREQ_HZ = 12_000f
    }

    @Volatile
    var enabled: Boolean = false

    private val ringSamples = FloatArray(FFT_SIZE)
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val hannWindow = FloatArray(FFT_SIZE)
    private val cosTable = FloatArray(FFT_SIZE / 2)
    private val sinTable = FloatArray(FFT_SIZE / 2)
    private val bitReversed = IntArray(FFT_SIZE)
    private val bandStartBin = IntArray(BAND_COUNT)
    private val bandEndBin = IntArray(BAND_COUNT)
    private val rawBands = FloatArray(BAND_COUNT)
    private val smoothedBands = FloatArray(BAND_COUNT)

    private var sampleCount = 0
    private var frameStride = 1
    private var frameCounter = 0
    private var bytesPerSample = 2
    private var configuredChannels = 2
    private var configuredEncoding = C.ENCODING_INVALID
    private var lastPublishElapsedMs = 0L
    private var autoGainPeak = 0.08f

    init {
        for (i in 0 until FFT_SIZE) {
            hannWindow[i] = (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
            var rev = 0
            var x = i
            for (b in 0 until FFT_BITS) {
                rev = (rev shl 1) or (x and 1)
                x = x ushr 1
            }
            bitReversed[i] = rev
        }
        for (i in 0 until FFT_SIZE / 2) {
            val angle = -2.0 * PI * i / FFT_SIZE
            cosTable[i] = cos(angle).toFloat()
            sinTable[i] = sin(angle).toFloat()
        }
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val encoding = inputAudioFormat.encoding
        val supported = encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_FLOAT ||
            encoding == C.ENCODING_PCM_32BIT
        if (!supported || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) {
            configuredEncoding = C.ENCODING_INVALID
            return AudioFormat.NOT_SET
        }

        configuredEncoding = encoding
        configuredChannels = inputAudioFormat.channelCount
        bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
            else -> 2
        }

        val sr = inputAudioFormat.sampleRate.toFloat()
        frameStride = ((sr * 0.04f) / FFT_SIZE).toInt().coerceAtLeast(1)

        val nyquist = (sr * 0.5f).coerceAtLeast(MIN_FREQ_HZ + 10f)
        val hiFreq = MAX_FREQ_HZ.coerceAtMost(nyquist)
        val loFreq = MIN_FREQ_HZ.coerceAtMost(hiFreq * 0.5f)
        val binHz = sr / FFT_SIZE.toFloat()
        val maxBin = (FFT_SIZE / 2) - 1

        for (b in 0 until BAND_COUNT) {
            val f0 = loFreq * (hiFreq / loFreq).pow(b.toFloat() / BAND_COUNT)
            val f1 = loFreq * (hiFreq / loFreq).pow((b + 1).toFloat() / BAND_COUNT)
            val sBin = (f0 / binHz).toInt().coerceIn(1, maxBin)
            val eBin = (f1 / binHz).toInt().coerceIn(sBin, maxBin)
            bandStartBin[b] = sBin
            bandEndBin[b] = eBin
        }

        resetAnalysisState()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        if (enabled && configuredEncoding != C.ENCODING_INVALID) {
            analyzeBuffer(inputBuffer)
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        resetAnalysisState()
        AudioSpectrumHolder.reset()
    }

    override fun onReset() {
        resetAnalysisState()
        AudioSpectrumHolder.reset()
    }

    private fun resetAnalysisState() {
        sampleCount = 0
        frameCounter = 0
        lastPublishElapsedMs = 0L
        autoGainPeak = 0.08f
        ringSamples.fill(0f)
        smoothedBands.fill(0f)
    }

    private fun analyzeBuffer(inputBuffer: ByteBuffer) {
        val startPos = inputBuffer.position()
        val limitPos = inputBuffer.limit()
        val bytesPerFrame = bytesPerSample * configuredChannels
        if (bytesPerFrame <= 0) return

        var pos = startPos
        while (pos + bytesPerFrame <= limitPos) {
            if (frameCounter == 0) {
                var sum = 0f
                var chPos = pos
                for (c in 0 until configuredChannels) {
                    val sample = when (configuredEncoding) {
                        C.ENCODING_PCM_16BIT -> inputBuffer.getShort(chPos) / 32768f
                        C.ENCODING_PCM_FLOAT -> inputBuffer.getFloat(chPos)
                        C.ENCODING_PCM_32BIT -> inputBuffer.getInt(chPos) / 2147483648f
                        else -> 0f
                    }
                    sum += sample
                    chPos += bytesPerSample
                }
                val mono = (sum / configuredChannels).coerceIn(-1f, 1f)
                ringSamples[sampleCount] = mono
                sampleCount++
                if (sampleCount >= FFT_SIZE) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPublishElapsedMs >= PUBLISH_INTERVAL_MS) {
                        computeAndPublish()
                        lastPublishElapsedMs = now
                    }
                    sampleCount = 0
                }
            }
            frameCounter++
            if (frameCounter >= frameStride) {
                frameCounter = 0
            }
            pos += bytesPerFrame
        }
    }

    private fun computeAndPublish() {
        var rmsSumSq = 0f
        for (i in 0 until FFT_SIZE) {
            val s = ringSamples[i]
            rmsSumSq += s * s
            val rev = bitReversed[i]
            fftReal[rev] = s * hannWindow[i]
            fftImag[rev] = 0f
        }

        val rawRms = sqrt(rmsSumSq / FFT_SIZE)
        if (rawRms < 0.0005f) {
            autoGainPeak = (autoGainPeak * 0.96f).coerceAtLeast(0.08f)
            for (b in 0 until BAND_COUNT) {
                smoothedBands[b] *= 0.65f
            }
            AudioSpectrumHolder.publish(smoothedBands, 0f)
            return
        }

        // In-place radix-2 Cooley-Tukey FFT
        var size = 2
        while (size <= FFT_SIZE) {
            val half = size ushr 1
            val step = FFT_SIZE / size
            var start = 0
            while (start < FFT_SIZE) {
                var tableIdx = 0
                for (k in 0 until half) {
                    val i1 = start + k
                    val i2 = i1 + half
                    val wr = cosTable[tableIdx]
                    val wi = sinTable[tableIdx]
                    val tr = wr * fftReal[i2] - wi * fftImag[i2]
                    val ti = wr * fftImag[i2] + wi * fftReal[i2]
                    fftReal[i2] = fftReal[i1] - tr
                    fftImag[i2] = fftImag[i1] - ti
                    fftReal[i1] += tr
                    fftImag[i1] += ti
                    tableIdx += step
                }
                start += size
            }
            size = size shl 1
        }

        var frameMax = 0f
        val normScale = 2f / FFT_SIZE
        for (b in 0 until BAND_COUNT) {
            val sBin = bandStartBin[b]
            val eBin = bandEndBin[b]
            var magSum = 0f
            var binCount = 0
            for (bin in sBin..eBin) {
                val re = fftReal[bin] * normScale
                val im = fftImag[bin] * normScale
                magSum += sqrt(re * re + im * im)
                binCount++
            }
            val avgMag = if (binCount > 0) magSum / binCount else 0f
            rawBands[b] = avgMag
            if (avgMag > frameMax) frameMax = avgMag
        }

        if (frameMax > autoGainPeak) {
            autoGainPeak = autoGainPeak * 0.6f + frameMax * 0.4f
        } else {
            autoGainPeak = (autoGainPeak * 0.985f).coerceAtLeast(0.06f)
        }

        val gainRef = autoGainPeak.coerceAtLeast(0.02f)
        for (b in 0 until BAND_COUNT) {
            val normalized = (rawBands[b] / gainRef).coerceIn(0f, 1.5f)
            val compressed = (ln(1f + normalized * 6f) / ln(10f)).coerceIn(0f, 1f)
            smoothedBands[b] = smoothedBands[b] * 0.35f + compressed * 0.65f
        }

        val levelNormalized = sqrt((rawRms / (gainRef * 1.4f)).coerceIn(0f, 1f))
        AudioSpectrumHolder.publish(smoothedBands, levelNormalized)
    }
}
