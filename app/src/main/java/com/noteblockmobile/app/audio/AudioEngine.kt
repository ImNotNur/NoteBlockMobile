package com.noteblockmobile.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import com.noteblockmobile.app.model.Instrument
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Dual-mode polyphonic note block audio engine:
 *  1. If real Minecraft note block `.ogg` files are present in `res/raw/` (e.g. `nb_harp.ogg`,
 *     `nb_bass.ogg`, `nb_pling.ogg`, etc.), plays them via Android `SoundPool` at exact
 *     Minecraft pitch rate: `2^((key - 12) / 12)`.
 *  2. Otherwise, falls back seamlessly to the built-in procedural `NoteBlockSynth` PCM mixer.
 */
class AudioEngine(private val context: Context? = null) {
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

    private var soundPool: SoundPool? = null
    private val soundPoolIds = ConcurrentHashMap<Instrument, Int>()
    private val loadedPoolIds = ConcurrentHashMap.newKeySet<Int>()

    /** Number of real `.ogg` note block samples loaded from `res/raw/`. */
    val loadedRealSampleCount: Int get() = soundPoolIds.size

    fun start() {
        if (running.getAndSet(true)) return

        // Try loading any real Minecraft .ogg note block samples in res/raw/
        context?.let { initSoundPool(it) }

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

    private fun initSoundPool(ctx: Context) {
        val sp = SoundPool.Builder()
            .setMaxStreams(32)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .build()

        sp.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedPoolIds.add(sampleId)
        }

        val pkg = ctx.packageName
        for (inst in Instrument.entries) {
            val rawName = rawResourceNameFor(inst)
            val resId = ctx.resources.getIdentifier(rawName, "raw", pkg)
            if (resId != 0) {
                val sampleId = sp.load(ctx, resId, 1)
                if (sampleId != 0) soundPoolIds[inst] = sampleId
            }
        }
        soundPool = sp
    }

    fun playNote(instrument: Instrument, mcKey: Int, volume: Float = 1.0f) {
        if (!running.get()) start()
        val vol = volume.coerceIn(0f, 1.0f)

        // Prefer real Minecraft .ogg sample via SoundPool if loaded
        val sp = soundPool
        val sampleId = soundPoolIds[instrument]
        if (sp != null && sampleId != null && loadedPoolIds.contains(sampleId)) {
            // Exact Minecraft note block pitch multiplier: 2^((key - 12) / 12), clamped to SoundPool's 0.5..2.0
            val rate = 2.0.pow((mcKey - 12) / 12.0).toFloat().coerceIn(0.5f, 2.0f)
            sp.play(sampleId, vol, vol, 1, 0, rate)
            return
        }

        // Fallback to procedural synthesizer
        val cacheKey = instrument to mcKey
        val samples = voiceCache.getOrPut(cacheKey) {
            NoteBlockSynth.synthesize(instrument, mcKey, 1.0f)
        }
        if (activeVoices.size > 48) {
            activeVoices.removeAt(0)
        }
        activeVoices.add(ActiveVoice(samples = samples, gain = vol))
    }

    fun stopAllVoices() {
        activeVoices.clear()
        soundPool?.autoPause()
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
        soundPool?.release()
        soundPool = null
        soundPoolIds.clear()
        loadedPoolIds.clear()
    }

    companion object {
        fun rawResourceNameFor(instrument: Instrument): String = when (instrument) {
            Instrument.HARP -> "nb_harp"
            Instrument.DOUBLE_BASS -> "nb_bass"
            Instrument.BASS_DRUM -> "nb_bd"
            Instrument.SNARE_DRUM -> "nb_snare"
            Instrument.CLICK -> "nb_hat"
            Instrument.GUITAR -> "nb_guitar"
            Instrument.FLUTE -> "nb_flute"
            Instrument.BELL -> "nb_bell"
            Instrument.CHIME -> "nb_chime"
            Instrument.XYLOPHONE -> "nb_xylophone"
            Instrument.IRON_XYLOPHONE -> "nb_iron_xylophone"
            Instrument.COW_BELL -> "nb_cow_bell"
            Instrument.DIDGERIDOO -> "nb_didgeridoo"
            Instrument.BIT -> "nb_bit"
            Instrument.BANJO -> "nb_banjo"
            Instrument.PLING -> "nb_pling"
        }
    }
}
