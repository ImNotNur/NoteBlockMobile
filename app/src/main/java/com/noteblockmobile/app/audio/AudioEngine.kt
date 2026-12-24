package com.noteblockmobile.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.noteblockmobile.app.model.Instrument
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.tanh

/**
 * Polyphonic real-time AudioTrack mixer for instant piano touches and sequencer playback.
 * Voices are cached per (Instrument, mcKey) for zero-allocation low-latency triggering.
 */
class AudioEngine {
    private class ActiveVoice(
        val samples: FloatArray,
        val gain: Float,
        var position: Int = 0
    )

    private val voiceCache = ConcurrentHashMap<Pair<Instrument, Int>, FloatArray>()
    private val activeVoices = CopyOnWriteArrayList<ActiveVoice>()
    private val running = AtomicBoolean(false)
    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (running.getAndSet(true)) return

        val sampleRate = NoteBlockSynth.SAMPLE_RATE
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()

        audioThread = Thread({
            val chunkSize = 512
            val mixBuffer = FloatArray(chunkSize)
            val pcmBuffer = ShortArray(chunkSize)

            while (running.get()) {
                mixBuffer.fill(0f)
                if (activeVoices.isNotEmpty()) {
                    val finished = ArrayList<ActiveVoice>()
                    for (voice in activeVoices) {
                        val remaining = voice.samples.size - voice.position
                        val count = minOf(chunkSize, remaining)
                        for (i in 0 until count) {
                            mixBuffer[i] += voice.samples[voice.position + i] * voice.gain
                        }
                        voice.position += count
                        if (voice.position >= voice.samples.size) {
                            finished.add(voice)
                        }
                    }
                    if (finished.isNotEmpty()) {
                        activeVoices.removeAll(finished.toSet())
                    }
                }

                for (i in 0 until chunkSize) {
                    val softClipped = tanh(mixBuffer[i].toDouble()).toFloat()
                    pcmBuffer[i] = (softClipped * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }

                track.write(pcmBuffer, 0, chunkSize)
            }
        }, "NoteBlockAudioMixer").apply {
            priority = Thread.MAX_PRIORITY
            isDaemon = true
            start()
        }
    }

    fun playNote(instrument: Instrument, mcKey: Int, volume: Float = 1.0f) {
        if (!running.get()) start()
        val cacheKey = instrument to mcKey
        val samples = voiceCache.getOrPut(cacheKey) {
            NoteBlockSynth.synthesize(instrument, mcKey, 1.0f)
        }
        // Keep polyphony bounded for smooth mobile performance
        if (activeVoices.size > 48) {
            activeVoices.removeAt(0)
        }
        activeVoices.add(ActiveVoice(samples = samples, gain = volume.coerceIn(0f, 1.5f)))
    }

    fun stopAllVoices() {
        activeVoices.clear()
    }

    fun release() {
        running.set(false)
        audioThread?.join(250)
        audioThread = null
        activeVoices.clear()
        audioTrack?.let {
            try {
                it.pause()
                it.flush()
                it.stop()
                it.release()
            } catch (_: IllegalStateException) {
            }
        }
        audioTrack = null
    }
}
