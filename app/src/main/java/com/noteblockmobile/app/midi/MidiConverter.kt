package com.noteblockmobile.app.midi

import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.Layer
import com.noteblockmobile.app.model.NoteEvent
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.OctaveLimitMode
import com.noteblockmobile.app.model.Song
import kotlin.math.roundToInt

data class MidiConversionOptions(
    val title: String = "Imported MIDI",
    val tempoTps: Float = 10.0f, // Minecraft redstone ticks per second
    val octaveLimitMode: OctaveLimitMode = OctaveLimitMode.AUTO_TRANSPOSE_FOLD,
    val includeDrums: Boolean = true,
    val maxLayers: Int = 24
)

data class MidiConversionReport(
    val totalInputNotes: Int,
    val placedNotes: Int,
    val outOfRangeOriginalCount: Int,
    val octaveAdjustedCount: Int,
    val transposeSemitones: Int,
    val layerCount: Int,
    val lengthTicks: Int,
    val droppedPolyphonyNotes: Int
)

data class MidiConversionResult(
    val song: Song,
    val report: MidiConversionReport
)

/**
 * Converts a parsed MidiSong into a Minecraft Note Block Song while strictly
 * enforcing Minecraft's 2-octave F#3..F#5 (key 0..24) note block limits.
 */
object MidiConverter {

    fun convert(midi: MidiSong, options: MidiConversionOptions): MidiConversionResult {
        val tps = options.tempoTps.coerceIn(1.0f, 20.0f)
        val msPerTick = 1000.0 / tps

        val melodicNotes = midi.notes.filter { it.channel != 9 }
        val transposeSemitones = if (options.octaveLimitMode == OctaveLimitMode.AUTO_TRANSPOSE_FOLD) {
            findBestOctaveTranspose(melodicNotes.map { it.midiNote })
        } else {
            0
        }

        val outOfRangeOriginal = melodicNotes.count { !NoteMath.isWithinMinecraftLimits(it.midiNote) }
        var octaveAdjusted = 0
        var droppedPolyphony = 0

        // Mutable layers keyed by logical slot key: (trackIndex, instrument)
        val layerNotes = LinkedHashMap<String, MutableMap<Int, NoteEvent>>()
        val layerMeta = LinkedHashMap<String, Pair<String, Instrument>>()

        fun addNoteToLayer(baseName: String, inst: Instrument, tick: Int, key: Int, velocity: Int) {
            // Try main layer for this track+instrument; if occupied at same tick, spill to polyphony layer
            val clampedKey = key.coerceIn(NoteMath.MIN_MC_KEY, NoteMath.MAX_MC_KEY)
            for (polyIdx in 0 until 8) {
                val slotId = "${baseName}_${inst.nbsId}_$polyIdx"
                val existingMap = layerNotes[slotId]
                if (existingMap == null) {
                    if (layerNotes.size >= options.maxLayers) {
                        droppedPolyphony++
                        return
                    }
                    val newMap = mutableMapOf(tick to NoteEvent(clampedKey, inst, velocity))
                    layerNotes[slotId] = newMap
                    val label = if (polyIdx == 0) baseName else "$baseName (${polyIdx + 1})"
                    layerMeta[slotId] = label to inst
                    return
                } else if (!existingMap.containsKey(tick)) {
                    existingMap[tick] = NoteEvent(clampedKey, inst, velocity)
                    return
                }
            }
            droppedPolyphony++
        }

        for (n in midi.notes) {
            val tick = (n.startMs / msPerTick).roundToInt().coerceAtLeast(0)
            val velocity = ((n.velocity / 127f) * 100f).roundToInt().coerceIn(20, 100)

            if (n.channel == 9) {
                if (!options.includeDrums) continue
                val (drumInst, drumKey) = Instrument.fromMidiDrumNote(n.midiNote)
                addNoteToLayer("Drums (${drumInst.shortName})", drumInst, tick, drumKey, velocity)
                continue
            }

            val baseInst = Instrument.fromGeneralMidiProgram(n.program)
            val shiftedMidi = n.midiNote + transposeSemitones
            val (finalInst, finalKey, wasAdjusted) = applyOctaveLimit(
                midiNote = shiftedMidi,
                originalInst = baseInst,
                mode = options.octaveLimitMode
            )
            if (wasAdjusted || transposeSemitones != 0) octaveAdjusted++

            addNoteToLayer(n.trackName, finalInst, tick, finalKey, velocity)
        }

        val layers = layerNotes.entries.mapIndexed { idx, (slotId, notes) ->
            val (label, inst) = layerMeta[slotId]!!
            Layer(
                id = idx,
                name = label,
                defaultInstrument = inst,
                volume = 100,
                notes = notes.toMap()
            )
        }.ifEmpty { Song.defaultLayers() }

        val placedCount = layers.sumOf { it.notes.size }
        val maxTick = layers.flatMap { it.notes.keys }.maxOrNull() ?: 0
        val lengthTicks = maxOf(32, maxTick + 4)

        val song = Song(
            title = options.title.ifBlank { "Imported MIDI" },
            author = "MIDI Import",
            description = "Converted with ${options.octaveLimitMode.label} (${tps} TPS)",
            tempoTps = tps,
            loopEnabled = true,
            lengthTicks = lengthTicks,
            layers = layers
        )

        val report = MidiConversionReport(
            totalInputNotes = midi.notes.size,
            placedNotes = placedCount,
            outOfRangeOriginalCount = outOfRangeOriginal,
            octaveAdjustedCount = octaveAdjusted,
            transposeSemitones = transposeSemitones,
            layerCount = layers.size,
            lengthTicks = lengthTicks,
            droppedPolyphonyNotes = droppedPolyphony
        )

        return MidiConversionResult(song = song, report = report)
    }

    /**
     * Finds the integer octave shift (-36..+36 in steps of 12) that places the
     * maximum number of MIDI notes directly inside F#3..F#5 (54..78).
     */
    private fun findBestOctaveTranspose(midiNotes: List<Int>): Int {
        if (midiNotes.isEmpty()) return 0
        val candidates = listOf(0, 12, -12, 24, -24, 36, -36)
        return candidates.maxByOrNull { shift ->
            midiNotes.count { NoteMath.isWithinMinecraftLimits(it + shift) }
        } ?: 0
    }

    /**
     * Maps a MIDI note (0..127) to a valid Minecraft Note Block (Instrument, key 0..24).
     * Returns Triple(instrument, mcKey, wasOctaveAdjusted).
     */
    fun applyOctaveLimit(
        midiNote: Int,
        originalInst: Instrument,
        mode: OctaveLimitMode
    ): Triple<Instrument, Int, Boolean> {
        val rawInRange = NoteMath.isWithinMinecraftLimits(midiNote)
        return when (mode) {
            OctaveLimitMode.CLAMP -> {
                val clampedMidi = midiNote.coerceIn(NoteMath.MIN_MIDI_NOTE, NoteMath.MAX_MIDI_NOTE)
                Triple(originalInst, NoteMath.midiToMcKey(clampedMidi), !rawInRange)
            }

            OctaveLimitMode.FOLD, OctaveLimitMode.AUTO_TRANSPOSE_FOLD -> {
                var folded = midiNote
                while (folded < NoteMath.MIN_MIDI_NOTE) folded += 12
                while (folded > NoteMath.MAX_MIDI_NOTE) folded -= 12
                Triple(originalInst, NoteMath.midiToMcKey(folded), !rawInRange)
            }

            OctaveLimitMode.SPLIT_BY_RANGE -> {
                // Keep real audible pitch by picking an instrument whose natural octave covers this range
                when {
                    midiNote < 42 -> {
                        val key = foldIntoMc(midiNote + 24)
                        Triple(Instrument.DOUBLE_BASS, key, true)
                    }
                    midiNote < NoteMath.MIN_MIDI_NOTE -> {
                        // 1 octave lower: Bass (-2) or Guitar (-1)
                        val key = foldIntoMc(midiNote + 12)
                        Triple(Instrument.GUITAR, key, true)
                    }
                    midiNote > 90 -> {
                        // 2 octaves higher: Chime/Bell (+2)
                        val key = foldIntoMc(midiNote - 24)
                        Triple(Instrument.CHIME, key, true)
                    }
                    midiNote > NoteMath.MAX_MIDI_NOTE -> {
                        // 1 octave higher: Flute (+1)
                        val key = foldIntoMc(midiNote - 12)
                        Triple(Instrument.FLUTE, key, true)
                    }
                    else -> Triple(originalInst, NoteMath.midiToMcKey(midiNote), false)
                }
            }
        }
    }

    private fun foldIntoMc(midiNote: Int): Int {
        var m = midiNote
        while (m < NoteMath.MIN_MIDI_NOTE) m += 12
        while (m > NoteMath.MAX_MIDI_NOTE) m -= 12
        return NoteMath.midiToMcKey(m)
    }
}
