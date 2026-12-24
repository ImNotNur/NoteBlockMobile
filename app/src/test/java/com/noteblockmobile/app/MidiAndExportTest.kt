package com.noteblockmobile.app

import com.noteblockmobile.app.audio.NoteBlockSynth
import com.noteblockmobile.app.export.McWorldExporter
import com.noteblockmobile.app.export.NbsExporter
import com.noteblockmobile.app.midi.MidiConversionOptions
import com.noteblockmobile.app.midi.MidiConverter
import com.noteblockmobile.app.midi.MidiParser
import com.noteblockmobile.app.model.DemoSongs
import com.noteblockmobile.app.model.Instrument
import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.OctaveLimitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import kotlin.math.abs

class MidiAndExportTest {

    @Test
    fun noteMathMatchesMinecraftRange() {
        assertEquals(54, NoteMath.mcKeyToMidi(0))
        assertEquals(66, NoteMath.mcKeyToMidi(12))
        assertEquals(78, NoteMath.mcKeyToMidi(24))
        assertEquals("F#3", NoteMath.noteNameForMcKey(0))
        assertEquals("F#4", NoteMath.noteNameForMcKey(12))
        assertEquals("F#5", NoteMath.noteNameForMcKey(24))
        assertEquals(33, NoteMath.mcKeyToNbsKey(0))
        assertEquals(57, NoteMath.mcKeyToNbsKey(24))
    }

    @Test
    fun allSixteenInstrumentsSynthesizeCleanAudio() {
        for (inst in Instrument.entries) {
            val samples = NoteBlockSynth.synthesize(inst, mcKey = 12, velocity = 1.0f)
            assertTrue("${inst.name} should have audio samples", samples.size > 1000)
            var peak = 0f
            for (s in samples) {
                assertFalse("${inst.name} produced NaN", s.isNaN())
                assertTrue("${inst.name} exceeded [-1,1]", abs(s) <= 1.0f)
                if (abs(s) > peak) peak = abs(s)
            }
            assertTrue("${inst.name} should not be silent (peak=$peak)", peak > 0.05f)
        }
    }

    @Test
    fun midiParserAndAllOctaveLimitModesStayWithinMinecraftBounds() {
        val midiBytes = buildSampleMidiWithOutOfRangeNotes()
        val parsed = MidiParser.parse(midiBytes)
        assertEquals(1, parsed.format)
        assertEquals(4, parsed.notes.size)
        assertTrue("Expected ~120 BPM", abs(parsed.estimatedBpm - 120.0) < 0.5)

        for (mode in OctaveLimitMode.entries) {
            val res = MidiConverter.convert(
                parsed,
                MidiConversionOptions(title = "Test", tempoTps = 10f, octaveLimitMode = mode)
            )
            assertTrue("Expected placed notes for $mode", res.report.placedNotes > 0)
            for (layer in res.song.layers) {
                for (note in layer.notes.values) {
                    assertTrue(
                        "Mode $mode produced out-of-range key ${note.key}",
                        note.key in NoteMath.MIN_MC_KEY..NoteMath.MAX_MC_KEY
                    )
                }
            }
        }
    }

    @Test
    fun nbsExporterProducesValidV5Header() {
        val song = DemoSongs.starterCalmLoop()
        val bytes = NbsExporter.exportToBytes(song)
        assertTrue("NBS output should be substantial", bytes.size > 64)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("First 2 bytes must be 0 in NBS v1+", 0, buf.short.toInt())
        assertEquals("NBS version must be 5", 5, buf.get().toInt() and 0xFF)
        assertEquals("Vanilla instrument count must be 16", 16, buf.get().toInt() and 0xFF)
    }

    @Test
    fun mcWorldExporterProducesValidBedrockArchive() {
        val song = DemoSongs.starterCalmLoop()
        val zipBytes = McWorldExporter.exportToBytes(song)
        assertTrue("mcworld zip should be non-empty", zipBytes.size > 500)

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }

        assertTrue("Missing levelname.txt", entries.containsKey("levelname.txt"))
        assertTrue("Missing level.dat", entries.containsKey("level.dat"))
        assertTrue("Missing db/CURRENT", entries.containsKey("db/CURRENT"))
        assertTrue("Missing db/MANIFEST-000001", entries.containsKey("db/MANIFEST-000001"))
        assertTrue("Missing db/000003.log", entries.containsKey("db/000003.log"))

        val levelName = String(entries["levelname.txt"]!!, Charsets.UTF_8)
        assertEquals(song.title, levelName)

        // Verify level.dat 8-byte header matches payload length
        val ld = ByteBuffer.wrap(entries["level.dat"]!!).order(ByteOrder.LITTLE_ENDIAN)
        val storageVersion = ld.int
        val payloadLength = ld.int
        assertEquals(10, storageVersion)
        assertEquals(entries["level.dat"]!!.size - 8, payloadLength)
    }

    private fun buildSampleMidiWithOutOfRangeNotes(): ByteArray {
        val track = ByteArrayOutputStream()
        // Tempo meta event: 500,000 us/quarter (120 BPM)
        track.write(byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20))
        // Program change ch 0 -> Guitar (24)
        track.write(byteArrayOf(0x00, 0xC0.toByte(), 24))
        // Note 1: Very low C2 (36) - below Minecraft F#3 (54)
        track.write(byteArrayOf(0x00, 0x90.toByte(), 36, 100))
        // Note 2: In-range C4 (60) at +480 ticks
        track.write(byteArrayOf(0x83.toByte(), 0x60, 0x90.toByte(), 60, 100))
        // Note 3: Very high C7 (96) at +480 ticks - above Minecraft F#5 (78)
        track.write(byteArrayOf(0x83.toByte(), 0x60, 0x90.toByte(), 96, 100))
        // Note 4: Drum kick on ch 10 (0x99, note 36) at +480 ticks
        track.write(byteArrayOf(0x83.toByte(), 0x60, 0x99.toByte(), 36, 110))
        // End of track
        track.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))

        val trkBytes = track.toByteArray()
        val out = ByteArrayOutputStream()
        // MThd header: format 1, 1 track, 480 PPQ
        out.write("MThd".toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(10).apply {
            putInt(6)
            putShort(1)
            putShort(1)
            putShort(480)
        }.array())
        // MTrk chunk
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).putInt(trkBytes.size).array())
        out.write(trkBytes)
        return out.toByteArray()
    }
}
