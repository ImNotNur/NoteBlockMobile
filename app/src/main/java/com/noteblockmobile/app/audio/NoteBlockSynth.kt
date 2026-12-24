package com.noteblockmobile.app.audio

import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.NoteMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Pure Kotlin procedural PCM synthesizer modeling all 16 Minecraft Note Block instruments.
 * No proprietary assets required; generates crisp 44.1 kHz mono float samples tuned to
 * exact Minecraft note block pitches (F#3..F#5 + instrument octave offset).
 */
object NoteBlockSynth {
    const val SAMPLE_RATE = 44100

    fun synthesize(
        instrument: Instrument,
        mcKey: Int,
        velocity: Float = 1.0f
    ): FloatArray {
        val freq = NoteMath.minecraftFrequencyHz(mcKey, instrument).coerceIn(32.0, 12000.0)
        val durationSec = when (instrument) {
            Instrument.BASS_DRUM -> 0.28f
            Instrument.SNARE_DRUM -> 0.22f
            Instrument.CLICK -> 0.08f
            Instrument.COW_BELL -> 0.25f
            Instrument.CHIME -> 0.95f
            Instrument.BELL -> 1.10f
            Instrument.PLING -> 0.70f
            Instrument.HARP -> 0.55f
            Instrument.DOUBLE_BASS -> 0.50f
            Instrument.GUITAR -> 0.65f
            Instrument.FLUTE -> 0.60f
            Instrument.XYLOPHONE -> 0.35f
            Instrument.IRON_XYLOPHONE -> 0.65f
            Instrument.DIDGERIDOO -> 0.60f
            Instrument.BIT -> 0.38f
            Instrument.BANJO -> 0.45f
        }

        val numSamples = (durationSec * SAMPLE_RATE).toInt()
        val out = FloatArray(numSamples)
        val rng = Random(instrument.nbsId * 997 + mcKey * 31)
        val twoPi = 2.0 * PI

        var phase = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = when (instrument) {
                Instrument.HARP -> attack(t, 0.004) * exp(-t * 6.5)
                Instrument.DOUBLE_BASS -> attack(t, 0.006) * exp(-t * 5.8)
                Instrument.BASS_DRUM -> attack(t, 0.001) * exp(-t * 14.0)
                Instrument.SNARE_DRUM -> attack(t, 0.001) * exp(-t * 16.0)
                Instrument.CLICK -> attack(t, 0.0005) * exp(-t * 65.0)
                Instrument.GUITAR -> attack(t, 0.003) * exp(-t * 4.8)
                Instrument.FLUTE -> attack(t, 0.025) * exp(-t * 3.8)
                Instrument.BELL -> attack(t, 0.002) * exp(-t * 3.4)
                Instrument.CHIME -> attack(t, 0.002) * exp(-t * 4.0)
                Instrument.XYLOPHONE -> attack(t, 0.001) * exp(-t * 11.0)
                Instrument.IRON_XYLOPHONE -> attack(t, 0.002) * exp(-t * 5.5)
                Instrument.COW_BELL -> attack(t, 0.001) * exp(-t * 12.0)
                Instrument.DIDGERIDOO -> attack(t, 0.015) * exp(-t * 3.2)
                Instrument.BIT -> attack(t, 0.001) * (if (t < 0.25) 1.0 else exp(-(t - 0.25) * 28.0))
                Instrument.BANJO -> attack(t, 0.002) * exp(-t * 7.2)
                Instrument.PLING -> attack(t, 0.002) * exp(-t * 5.2)
            }

            val sample = when (instrument) {
                Instrument.HARP -> {
                    val p = twoPi * freq * t
                    0.55 * sin(p) + 0.26 * sin(2 * p) * exp(-t * 4.0) +
                        0.12 * sin(3 * p) * exp(-t * 8.0) + 0.07 * sin(4 * p) * exp(-t * 12.0)
                }

                Instrument.DOUBLE_BASS -> {
                    val p = twoPi * freq * t
                    0.65 * sin(p) + 0.25 * sin(2 * p) * exp(-t * 3.0) +
                        0.10 * triangle(p / twoPi)
                }

                Instrument.BASS_DRUM -> {
                    val pitchDrop = 55.0 + 130.0 * exp(-t * 38.0) + (mcKey * 1.6)
                    phase += twoPi * pitchDrop / SAMPLE_RATE
                    val clickNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 80.0) * 0.25
                    tanh((sin(phase) * 1.4) + clickNoise)
                }

                Instrument.SNARE_DRUM -> {
                    val noise = (rng.nextDouble() * 2.0 - 1.0)
                    val body = sin(twoPi * (165.0 + mcKey * 4.0) * t) * exp(-t * 22.0)
                    0.72 * noise + 0.45 * body
                }

                Instrument.CLICK -> {
                    val noise = (rng.nextDouble() * 2.0 - 1.0)
                    val pop = sin(twoPi * (1100.0 + mcKey * 55.0) * t)
                    0.55 * noise + 0.55 * pop
                }

                Instrument.GUITAR -> {
                    val p = twoPi * freq * t
                    0.45 * sin(p) + 0.28 * sin(2 * p) * exp(-t * 3.2) +
                        0.18 * sin(3 * p) * exp(-t * 5.5) + 0.09 * saw(p / twoPi) * exp(-t * 10.0)
                }

                Instrument.FLUTE -> {
                    val vibrato = 1.0 + 0.004 * sin(twoPi * 5.5 * t)
                    val p = twoPi * freq * vibrato * t
                    val breath = (rng.nextDouble() * 2.0 - 1.0) * 0.045 * exp(-t * 12.0)
                    0.72 * sin(p) + 0.16 * sin(2 * p) + 0.06 * sin(3 * p) + breath
                }

                Instrument.BELL -> {
                    val p = twoPi * freq * t
                    0.50 * sin(p) + 0.25 * sin(2.0 * p) * exp(-t * 2.5) +
                        0.18 * sin(3.01 * p) * exp(-t * 5.0) + 0.12 * sin(4.18 * p) * exp(-t * 7.5)
                }

                Instrument.CHIME -> {
                    val p = twoPi * freq * t
                    0.58 * sin(p) + 0.22 * sin(2.76 * p) * exp(-t * 4.5) +
                        0.15 * sin(5.40 * p) * exp(-t * 9.0)
                }

                Instrument.XYLOPHONE -> {
                    val p = twoPi * freq * t
                    0.60 * sin(p) + 0.28 * sin(3.0 * p) * exp(-t * 18.0) +
                        0.12 * sin(6.0 * p) * exp(-t * 28.0)
                }

                Instrument.IRON_XYLOPHONE -> {
                    val p = twoPi * freq * t
                    0.55 * sin(p) + 0.28 * sin(2.0 * p) * exp(-t * 3.8) +
                        0.18 * sin(4.0 * p) * exp(-t * 7.0)
                }

                Instrument.COW_BELL -> {
                    val f1 = freq * 0.72
                    val f2 = freq * 1.08
                    0.55 * square(f1 * t) * exp(-t * 6.0) + 0.45 * square(f2 * t)
                }

                Instrument.DIDGERIDOO -> {
                    val p = twoPi * freq * t
                    val wobble = 0.75 + 0.25 * sin(twoPi * 6.0 * t)
                    wobble * (0.40 * saw(p / twoPi) + 0.35 * sin(p) + 0.25 * sin(2 * p))
                }

                Instrument.BIT -> {
                    val duty = if (((freq * t) % 1.0) < 0.25) 0.55 else -0.55
                    duty * 0.8 + 0.2 * triangle(freq * 0.5 * t)
                }

                Instrument.BANJO -> {
                    val p = twoPi * freq * t
                    0.36 * sin(p) + 0.32 * sin(2 * p) * exp(-t * 4.0) +
                        0.22 * saw(p / twoPi) * exp(-t * 8.5) + 0.12 * sin(5 * p) * exp(-t * 14.0)
                }

                Instrument.PLING -> {
                    val p = twoPi * freq * t
                    0.52 * sin(p) + 0.26 * sin(2 * p) * exp(-t * 3.5) +
                        0.15 * sin(3 * p) * exp(-t * 7.0) + 0.08 * sin(4 * p) * exp(-t * 11.0)
                }
            }

            out[i] = (sample * env * velocity * 0.42).toFloat().coerceIn(-0.98f, 0.98f)
        }
        return out
    }

    private fun attack(t: Double, attackSec: Double): Double =
        if (t < attackSec) (t / attackSec).coerceIn(0.0, 1.0) else 1.0

    private fun triangle(cycles: Double): Double {
        val frac = cycles - kotlin.math.floor(cycles)
        return 4.0 * abs(frac - 0.5) - 1.0
    }

    private fun saw(cycles: Double): Double {
        val frac = cycles - kotlin.math.floor(cycles)
        return 2.0 * frac - 1.0
    }

    private fun square(cycles: Double): Double {
        val frac = cycles - kotlin.math.floor(cycles)
        return if (frac < 0.5) 1.0 else -1.0
    }
}
