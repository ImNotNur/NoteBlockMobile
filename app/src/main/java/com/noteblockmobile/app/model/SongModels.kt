package com.noteblockmobile.app.model

/**
 * Core song data structures mirroring Open Note Block Studio.
 * Standard Minecraft note block key range:
 *   key = 0  -> F#3 (MIDI 54, ~185.0 Hz for Harp)
 *   key = 24 -> F#5 (MIDI 78, ~740.0 Hz for Harp)
 *   NBS key offset: nbsKey = key + 33 (so NBS 33..57 maps to MC 0..24)
 */
object NoteMath {
    const val MIN_MC_KEY = 0
    const val MAX_MC_KEY = 24
    const val MIN_MIDI_NOTE = 54 // F#3
    const val MAX_MIDI_NOTE = 78 // F#5
    const val NBS_KEY_OFFSET = 33 // NBS key 33 == F#3 == MC key 0

    private val NOTE_NAMES = arrayOf(
        "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
    )

    fun mcKeyToMidi(mcKey: Int): Int = MIN_MIDI_NOTE + mcKey
    fun midiToMcKey(midiNote: Int): Int = midiNote - MIN_MIDI_NOTE
    fun mcKeyToNbsKey(mcKey: Int): Int = mcKey + NBS_KEY_OFFSET
    fun nbsKeyToMcKey(nbsKey: Int): Int = nbsKey - NBS_KEY_OFFSET

    fun isWithinMinecraftLimits(midiNote: Int): Boolean =
        midiNote in MIN_MIDI_NOTE..MAX_MIDI_NOTE

    fun isBlackKey(mcKey: Int): Boolean {
        val semitone = ((mcKeyToMidi(mcKey) % 12) + 12) % 12
        return semitone == 1 || semitone == 3 || semitone == 6 || semitone == 8 || semitone == 10
    }

    fun noteNameForMidi(midiNote: Int): String {
        val semitone = ((midiNote % 12) + 12) % 12
        val octave = (midiNote / 12) - 1
        return "${NOTE_NAMES[semitone]}$octave"
    }

    fun noteNameForMcKey(mcKey: Int): String = noteNameForMidi(mcKeyToMidi(mcKey))

    /**
     * Exact Minecraft note block pitch multiplier: 2^((key - 12) / 12)
     * F#4 (key 12) has multiplier 1.0 (base pitch).
     */
    fun minecraftFrequencyHz(mcKey: Int, instrument: Instrument): Double {
        val effectiveMidi = mcKeyToMidi(mcKey) + (instrument.octaveOffset * 12)
        return 440.0 * Math.pow(2.0, (effectiveMidi - 69) / 12.0)
    }

    fun midiFrequencyHz(midiNote: Int): Double =
        440.0 * Math.pow(2.0, (midiNote - 69) / 12.0)
}

/**
 * Strategy for constraining MIDI notes outside Minecraft's 2-octave F#3..F#5 limit.
 */
enum class OctaveLimitMode(val label: String, val description: String) {
    FOLD(
        label = "Fold Octaves",
        description = "Wraps notes up/down by 12 semitones until inside F#3–F#5 (best musical preservation)."
    ),
    CLAMP(
        label = "Clamp",
        description = "Pins too-low notes to F#3 (0) and too-high notes to F#5 (24)."
    ),
    AUTO_TRANSPOSE_FOLD(
        label = "Smart Transpose + Fold",
        description = "Shifts the whole song by octaves to maximize in-range notes, then folds outliers."
    ),
    SPLIT_BY_RANGE(
        label = "Split Across Instruments",
        description = "Routes low notes to Bass, mid to Harp/Guitar, and high to Flute/Chime so the real pitch stays intact."
    )
}

data class NoteEvent(
    val key: Int, // 0..24 standard MC clicks (can be outside for extended preview)
    val instrument: Instrument,
    val velocity: Int = 100 // 0..100
) {
    val isInMinecraftLimit: Boolean get() = key in NoteMath.MIN_MC_KEY..NoteMath.MAX_MC_KEY
}

data class Layer(
    val id: Int,
    val name: String,
    val defaultInstrument: Instrument = Instrument.HARP,
    val volume: Int = 100, // 0..100
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    val notes: Map<Int, NoteEvent> = emptyMap() // tick -> NoteEvent
)

data class Song(
    val title: String = "Untitled Song",
    val author: String = "NoteBlock Mobile",
    val description: String = "",
    val tempoTps: Float = 10.0f, // Minecraft redstone ticks/sec (10 TPS = 150 BPM quarter notes)
    val loopEnabled: Boolean = true,
    val lengthTicks: Int = 64,
    val layers: List<Layer> = defaultLayers()
) {
    val actualLastTick: Int
        get() = layers.flatMap { it.notes.keys }.maxOrNull() ?: 0

    companion object {
        fun defaultLayers(): List<Layer> = listOf(
            Layer(id = 0, name = "Melody", defaultInstrument = Instrument.HARP),
            Layer(id = 1, name = "Harmony", defaultInstrument = Instrument.PLING),
            Layer(id = 2, name = "Bassline", defaultInstrument = Instrument.DOUBLE_BASS),
            Layer(id = 3, name = "Chimes", defaultInstrument = Instrument.CHIME),
            Layer(id = 4, name = "Drums", defaultInstrument = Instrument.BASS_DRUM),
            Layer(id = 5, name = "Snare", defaultInstrument = Instrument.SNARE_DRUM)
        )
    }
}
