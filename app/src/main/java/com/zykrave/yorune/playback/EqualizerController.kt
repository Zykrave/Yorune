package com.zykrave.yorune.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqualizerState(
    val isSupported: Boolean = true,
    val engineName: String = "DynamicsProcessing 10-Band",
    val enabled: Boolean = false,
    val bandFrequenciesHz: List<Int> = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000),
    val bandLevelsDb: List<Float> = List(10) { 0f },
    val minDb: Float = -12f,
    val maxDb: Float = 12f,
    val bassBoostStrength: Int = 0, // 0..1000
    val trebleBoostDb: Float = 0f,  // -6..+6
    val bassSupported: Boolean = true,
    val trebleSupported: Boolean = true,
    val loudnessNormalizeEnabled: Boolean = false,
    val activePresetName: String = "Flat",
    val capabilityNote: String = ""
)

/**
 * Genuine 10-band Equalizer powered by Android API 28+ DynamicsProcessing,
 * with honest hardware fallback to android.media.audiofx.Equalizer + BassBoost
 * if a specific OEM audio HAL rejects DynamicsProcessing.
 */
class EqualizerController {

    private var currentSessionId: Int = 0
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var fallbackEq: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    companion object {
        val TEN_BAND_FREQS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

        val BUILT_IN_PRESETS: Map<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Cream Warmth" to listOf(3f, 2.5f, 1.5f, 0.5f, -0.5f, -0.5f, 0.5f, 1.5f, 2f, 1f),
            "Deep Bass" to listOf(6.5f, 5.5f, 4f, 1.5f, 0f, 0f, 1f, 2f, 2.5f, 2f),
            "Vocal Focus" to listOf(-2f, -1.5f, 0f, 2f, 4.5f, 4.5f, 2.5f, 1f, 0f, -1f),
            "Anime OST" to listOf(2.5f, 2f, 1f, 0.5f, 1.5f, 2.5f, 3f, 3.5f, 3f, 2f),
            "Acoustic" to listOf(1.5f, 1f, 0.5f, 1f, 2f, 2f, 3f, 3.5f, 4f, 3f),
            "Electronic" to listOf(5.5f, 4.5f, 2f, 0f, -1f, 1.5f, 3f, 4.5f, 5f, 4f),
            "Classical" to listOf(2f, 1.5f, 1f, 0.5f, 0f, 0f, 1f, 2f, 3f, 3.5f)
        )
    }

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == currentSessionId) return
        releaseEffects()
        currentSessionId = audioSessionId

        val dpAttached = runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true, TEN_BAND_FREQS.size,
                false, 0,
                false, 0,
                true
            ).build()
            val dp = DynamicsProcessing(0, audioSessionId, config)
            val preEq = DynamicsProcessing.Eq(true, true, TEN_BAND_FREQS.size)
            TEN_BAND_FREQS.forEachIndexed { idx, freq ->
                preEq.setBand(idx, DynamicsProcessing.EqBand(true, freq.toFloat(), 0f))
            }
            dp.setPreEqAllChannelsTo(preEq)
            dp.enabled = _state.value.enabled
            dynamicsProcessing = dp
            true
        }.getOrDefault(false)

        val bbAttached = runCatching {
            val bb = BassBoost(0, audioSessionId)
            val supported = bb.strengthSupported
            if (supported) {
                bb.enabled = _state.value.enabled && _state.value.bassBoostStrength > 0
                bassBoost = bb
            } else {
                bb.release()
            }
            supported
        }.getOrDefault(false)

        runCatching {
            val le = LoudnessEnhancer(audioSessionId)
            le.setTargetGain(if (_state.value.loudnessNormalizeEnabled) 350 else 0)
            le.enabled = _state.value.loudnessNormalizeEnabled
            loudnessEnhancer = le
        }

        if (dpAttached) {
            _state.value = _state.value.copy(
                isSupported = true,
                engineName = "10-Band DynamicsProcessing",
                bandFrequenciesHz = TEN_BAND_FREQS,
                bassSupported = true,
                trebleSupported = true,
                capabilityNote = "Hardware-accelerated 10-band EQ & limiter active."
            )
            applyCurrentBands()
        } else {
            // Honest fallback to standard Android Equalizer
            val eqAttached = runCatching {
                val eq = Equalizer(0, audioSessionId)
                val count = eq.numberOfBands.toInt().coerceAtLeast(1)
                val freqs = (0 until count).map { (eq.getCenterFreq(it.toShort()) / 1000).coerceAtLeast(30) }
                val range = eq.bandLevelRange
                val minDb = (range.getOrNull(0) ?: -1200) / 100f
                val maxDb = (range.getOrNull(1) ?: 1200) / 100f
                eq.enabled = _state.value.enabled
                fallbackEq = eq
                _state.value = _state.value.copy(
                    isSupported = true,
                    engineName = "Device Equalizer ($count-Band)",
                    bandFrequenciesHz = freqs,
                    bandLevelsDb = List(count) { i -> _state.value.bandLevelsDb.getOrElse(i) { 0f }.coerceIn(minDb, maxDb) },
                    minDb = minDb,
                    maxDb = maxDb,
                    bassSupported = bbAttached,
                    trebleSupported = false,
                    capabilityNote = "Using device $count-band hardware EQ (10-band DynamicsProcessing unavailable on this audio route)."
                )
                true
            }.getOrDefault(false)

            if (!eqAttached) {
                _state.value = _state.value.copy(
                    isSupported = false,
                    engineName = "Unavailable on current output",
                    bassSupported = false,
                    trebleSupported = false,
                    capabilityNote = "This device or output route does not expose Android audio effects."
                )
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled)
        runCatching { dynamicsProcessing?.enabled = enabled }
        runCatching { fallbackEq?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled && _state.value.bassBoostStrength > 0 }
        if (enabled) applyCurrentBands()
    }

    fun setBandLevel(bandIndex: Int, db: Float) {
        val s = _state.value
        if (bandIndex !in s.bandLevelsDb.indices) return
        val clamped = db.coerceIn(s.minDb, s.maxDb)
        val updated = s.bandLevelsDb.toMutableList().also { it[bandIndex] = clamped }
        _state.value = s.copy(bandLevelsDb = updated, activePresetName = "Custom")
        applyCurrentBands()
    }

    fun applyPreset(name: String, levels: List<Float>) {
        val s = _state.value
        val sized = List(s.bandFrequenciesHz.size) { idx ->
            levels.getOrElse(idx) { 0f }.coerceIn(s.minDb, s.maxDb)
        }
        _state.value = s.copy(
            enabled = true,
            bandLevelsDb = sized,
            activePresetName = name
        )
        runCatching { dynamicsProcessing?.enabled = true }
        runCatching { fallbackEq?.enabled = true }
        applyCurrentBands()
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.value = _state.value.copy(bassBoostStrength = clamped)
        runCatching {
            bassBoost?.setStrength(clamped.toShort())
            bassBoost?.enabled = _state.value.enabled && clamped > 0
        }
        applyCurrentBands()
    }

    fun setTrebleBoost(db: Float) {
        val clamped = db.coerceIn(-6f, 6f)
        _state.value = _state.value.copy(trebleBoostDb = clamped)
        applyCurrentBands()
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        _state.value = _state.value.copy(loudnessNormalizeEnabled = enabled)
        runCatching {
            loudnessEnhancer?.setTargetGain(if (enabled) 350 else 0)
            loudnessEnhancer?.enabled = enabled
        }
    }

    fun reset() {
        val count = _state.value.bandFrequenciesHz.size
        _state.value = _state.value.copy(
            bandLevelsDb = List(count) { 0f },
            bassBoostStrength = 0,
            trebleBoostDb = 0f,
            activePresetName = "Flat"
        )
        runCatching { bassBoost?.setStrength(0); bassBoost?.enabled = false }
        applyCurrentBands()
    }

    fun serializeBandsCsv(): String = _state.value.bandLevelsDb.joinToString(",") { "%.1f".format(it) }

    fun loadFromProfile(
        enabled: Boolean,
        bandsCsv: String,
        bass: Int,
        treble: Int,
        normalize: Boolean,
        profileName: String
    ) {
        val parsed = bandsCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }
        val count = _state.value.bandFrequenciesHz.size
        val bands = List(count) { i -> parsed.getOrElse(i) { 0f }.coerceIn(_state.value.minDb, _state.value.maxDb) }
        _state.value = _state.value.copy(
            enabled = enabled,
            bandLevelsDb = bands,
            bassBoostStrength = bass.coerceIn(0, 1000),
            trebleBoostDb = (treble / 100f).coerceIn(-6f, 6f),
            loudnessNormalizeEnabled = normalize,
            activePresetName = profileName
        )
        setEnabled(enabled)
        setLoudnessNormalization(normalize)
        applyCurrentBands()
    }

    private fun applyCurrentBands() {
        val s = _state.value
        val dp = dynamicsProcessing
        if (dp != null) {
            runCatching {
                val eq = DynamicsProcessing.Eq(true, s.enabled, s.bandFrequenciesHz.size)
                s.bandFrequenciesHz.forEachIndexed { idx, freq ->
                    var gain = s.bandLevelsDb.getOrElse(idx) { 0f }
                    // Apply subtle bass shelf on 31-125Hz and treble shelf on 4k-16kHz
                    if (idx <= 2 && s.bassBoostStrength > 0) {
                        gain += (s.bassBoostStrength / 1000f) * 4.5f
                    }
                    if (idx >= 7) {
                        gain += s.trebleBoostDb
                    }
                    eq.setBand(idx, DynamicsProcessing.EqBand(true, freq.toFloat(), gain.coerceIn(-15f, 15f)))
                }
                dp.setPreEqAllChannelsTo(eq)
            }
            return
        }

        val eq = fallbackEq
        if (eq != null) {
            runCatching {
                s.bandLevelsDb.forEachIndexed { idx, db ->
                    eq.setBandLevel(idx.toShort(), (db * 100f).toInt().toShort())
                }
            }
        }
    }

    fun releaseEffects() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { fallbackEq?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        dynamicsProcessing = null
        fallbackEq = null
        bassBoost = null
        loudnessEnhancer = null
        currentSessionId = 0
    }
}
