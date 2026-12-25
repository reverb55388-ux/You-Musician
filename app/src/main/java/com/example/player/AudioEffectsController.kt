package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.example.data.model.EqualizerPreset

/**
 * Safely attaches Android Equalizer and BassBoost audio effects to ExoPlayer's audio session.
 * Wrapped defensively because some devices/emulators restrict or omit hardware DSP sessions.
 */
class AudioEffectsController {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = 0
    private var currentPreset: EqualizerPreset = EqualizerPreset.FLAT

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId
        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            applyPreset(currentPreset)
        }
    }

    fun applyPreset(preset: EqualizerPreset) {
        currentPreset = preset
        val eq = equalizer ?: return
        runCatching {
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            for (band in 0 until bands) {
                val centerFreqHz = eq.getCenterFreq(band.toShort()) / 1000
                val targetGainRatio = when (preset) {
                    EqualizerPreset.FLAT -> 0.0f
                    EqualizerPreset.BASS_BOOST -> when {
                        centerFreqHz < 160 -> 0.65f
                        centerFreqHz < 400 -> 0.25f
                        centerFreqHz > 4000 -> 0.1f
                        else -> 0.0f
                    }
                    EqualizerPreset.VOCAL -> when {
                        centerFreqHz < 160 -> -0.2f
                        centerFreqHz in 400..3500 -> 0.45f
                        centerFreqHz > 6000 -> 0.15f
                        else -> 0.0f
                    }
                    EqualizerPreset.STUDIO -> when {
                        centerFreqHz < 180 -> 0.3f
                        centerFreqHz in 500..2500 -> -0.05f
                        centerFreqHz > 4000 -> 0.35f
                        else -> 0.1f
                    }
                    EqualizerPreset.ACOUSTIC -> when {
                        centerFreqHz < 140 -> 0.2f
                        centerFreqHz in 800..4000 -> 0.25f
                        centerFreqHz > 6000 -> 0.3f
                        else -> 0.05f
                    }
                }
                val level = if (targetGainRatio >= 0f) {
                    (targetGainRatio * max).toInt()
                } else {
                    (-targetGainRatio * min).toInt()
                }.coerceIn(min, max).toShort()
                eq.setBandLevel(band.toShort(), level)
            }
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    val strength: Short = when (preset) {
                        EqualizerPreset.BASS_BOOST -> 700
                        EqualizerPreset.STUDIO -> 250
                        EqualizerPreset.ACOUSTIC -> 180
                        else -> 0
                    }
                    bb.setStrength(strength)
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }
}
