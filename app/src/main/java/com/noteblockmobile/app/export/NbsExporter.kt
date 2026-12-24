package com.noteblockmobile.app.export

import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.Song
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Exports a Song to Open Note Block Studio (.nbs) v5 binary format.
 * Compatible with desktop Open Note Block Studio, Minecraft servers (NoteBlockAPI),
 * and Bedrock/Java schematic converters.
 */
object NbsExporter {
    private const val NBS_VERSION = 5

    fun exportToBytes(song: Song): ByteArray {
        val baos = ByteArrayOutputStream()
        export(song, baos)
        return baos.toByteArray()
    }

    fun export(song: Song, output: OutputStream) {
        val out = ByteArrayOutputStream()

        fun writeByte(v: Int) = out.write(v and 0xFF)
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeString(s: String) {
            val bytes = s.toByteArray(Charsets.UTF_8)
            writeIntLE(bytes.size)
            out.write(bytes)
        }

        val lastTick = song.actualLastTick
        val activeLayers = song.layers

        // --- Part 1: NBS v5 Header ---
        writeShortLE(0) // Must be 0 for NBS v1+ format
        writeByte(NBS_VERSION)
        writeByte(16) // Vanilla instrument count (0..15)
        writeShortLE(lastTick) // Song length in ticks
        writeShortLE(activeLayers.size) // Layer count
        writeString(song.title)
        writeString(song.author)
        writeString(song.author) // Original author
        writeString(song.description)
        writeShortLE((song.tempoTps * 100f).toInt().coerceIn(25, 10000)) // Tempo * 100
        writeByte(0) // Auto-saving off
        writeByte(10) // Auto-saving duration
        writeByte(4) // Time signature (4/4)
        writeIntLE(0) // Minutes spent
        writeIntLE(0) // Left clicks
        writeIntLE(0) // Right clicks
        writeIntLE(0) // Note blocks added
        writeIntLE(0) // Note blocks removed
        writeString("") // Imported MIDI filename
        writeByte(if (song.loopEnabled) 1 else 0)
        writeByte(0) // Max loop count (0 = infinite)
        writeShortLE(0) // Loop start tick

        // --- Part 2: Note Blocks (tick-delta -> layer-delta sparse encoding) ---
        val ticksWithNotes = activeLayers
            .flatMap { it.notes.keys }
            .distinct()
            .sorted()

        var prevTick = -1
        for (tick in ticksWithNotes) {
            val tickJump = tick - prevTick
            writeShortLE(tickJump)
            prevTick = tick

            var prevLayer = -1
            for ((layerIdx, layer) in activeLayers.withIndex()) {
                val note = layer.notes[tick] ?: continue
                val layerJump = layerIdx - prevLayer
                writeShortLE(layerJump)
                prevLayer = layerIdx

                val clampedKey = note.key.coerceIn(NoteMath.MIN_MC_KEY, NoteMath.MAX_MC_KEY)
                writeByte(note.instrument.nbsId)
                writeByte(NoteMath.mcKeyToNbsKey(clampedKey))
                writeByte(note.velocity.coerceIn(0, 100))
                writeByte(100) // Panning: 100 = center
                writeShortLE(0) // Pitch fine-tune: 0 cents
            }
            writeShortLE(0) // End of tick
        }
        writeShortLE(0) // End of note blocks section

        // --- Part 3: Layers ---
        for (layer in activeLayers) {
            writeString(layer.name)
            writeByte(if (layer.isMuted) 1 else 0) // Layer lock
            writeByte(layer.volume.coerceIn(0, 100))
            writeByte(100) // Stereo panning (center)
        }

        // --- Part 4: Custom Instruments (0) ---
        writeByte(0)

        output.write(out.toByteArray())
        output.flush()
    }
}
