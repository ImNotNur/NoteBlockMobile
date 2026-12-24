package com.noteblockmobile.app.midi

import java.io.InputStream

data class MidiNote(
    val startTick: Long,
    val startMs: Double,
    val channel: Int,
    val midiNote: Int, // 0..127
    val velocity: Int, // 1..127
    val program: Int,
    val trackIndex: Int,
    val trackName: String
)

data class MidiTempoEvent(
    val tick: Long,
    val microsecondsPerQuarter: Int
)

data class MidiTrackInfo(
    val index: Int,
    val name: String,
    val noteCount: Int,
    val primaryProgram: Int,
    val isPercussion: Boolean
)

data class MidiSong(
    val format: Int,
    val ticksPerQuarter: Int,
    val notes: List<MidiNote>,
    val tempoEvents: List<MidiTempoEvent>,
    val tracks: List<MidiTrackInfo>
) {
    val estimatedBpm: Double
        get() {
            val first = tempoEvents.firstOrNull()?.microsecondsPerQuarter ?: 500_000
            return 60_000_000.0 / first.coerceAtLeast(1)
        }
}

/**
 * Pure Kotlin Standard MIDI File (SMF Format 0 & 1) binary parser.
 * Supports variable-length quantities, running status, meta tempo maps,
 * track names, Program Changes, and Channel 10 drum detection.
 */
object MidiParser {

    fun parse(input: InputStream): MidiSong = parse(input.readBytes())

    fun parse(bytes: ByteArray): MidiSong {
        var pos = 0

        fun readU8(): Int {
            if (pos >= bytes.size) return 0
            return bytes[pos++].toInt() and 0xFF
        }

        fun readU16(): Int = (readU8() shl 8) or readU8()
        fun readU32(): Int = (readU8() shl 24) or (readU8() shl 16) or (readU8() shl 8) or readU8()

        fun readAscii(len: Int): String {
            val end = (pos + len).coerceAtMost(bytes.size)
            val str = String(bytes, pos, end - pos, Charsets.US_ASCII)
            pos = end
            return str
        }

        fun readVlq(): Long {
            var value = 0L
            for (i in 0 until 4) {
                val b = readU8()
                value = (value shl 7) or (b and 0x7F).toLong()
                if ((b and 0x80) == 0) break
            }
            return value
        }

        val headerTag = readAscii(4)
        require(headerTag == "MThd") { "Invalid MIDI header: expected 'MThd', got '$headerTag'" }
        val headerLength = readU32()
        val format = readU16()
        val numTracks = readU16()
        val division = readU16()
        if (headerLength > 6) pos += (headerLength - 6)

        require((division and 0x8000) == 0) {
            "SMPTE timecode MIDI files are not yet supported; please use PPQ/ticks-per-quarter MIDI."
        }
        val ticksPerQuarter = division.coerceAtLeast(1)

        val tempoEvents = mutableListOf(MidiTempoEvent(0L, 500_000)) // Default 120 BPM
        val rawNotes = mutableListOf<RawNote>()
        val trackInfos = mutableListOf<MidiTrackInfo>()

        for (trackIdx in 0 until numTracks) {
            if (pos + 8 > bytes.size) break
            val chunkTag = readAscii(4)
            val chunkLen = readU32()
            val trackEnd = (pos + chunkLen).coerceAtMost(bytes.size)

            if (chunkTag != "MTrk") {
                pos = trackEnd
                continue
            }

            var currentTick = 0L
            var runningStatus = 0
            var trackName = "Track ${trackIdx + 1}"
            val channelPrograms = IntArray(16) { 0 }
            var trackNoteCount = 0
            var hasDrum = false
            val programCounts = IntArray(128)

            while (pos < trackEnd) {
                val delta = readVlq()
                currentTick += delta
                if (pos >= trackEnd) break

                val peek = bytes[pos].toInt() and 0xFF
                val status: Int
                if (peek >= 0x80) {
                    status = readU8()
                    if (status < 0xF0) {
                        runningStatus = status
                    }
                } else {
                    status = runningStatus
                }

                if (status == 0xFF) {
                    // Meta event
                    val metaType = readU8()
                    val metaLen = readVlq().toInt()
                    val metaStart = pos
                    val metaEnd = (pos + metaLen).coerceAtMost(trackEnd)
                    when (metaType) {
                        0x03 -> {
                            val name = String(bytes, metaStart, metaEnd - metaStart, Charsets.UTF_8).trim()
                            if (name.isNotEmpty()) trackName = name
                        }
                        0x51 -> {
                            if (metaEnd - metaStart >= 3) {
                                val us = ((bytes[metaStart].toInt() and 0xFF) shl 16) or
                                    ((bytes[metaStart + 1].toInt() and 0xFF) shl 8) or
                                    (bytes[metaStart + 2].toInt() and 0xFF)
                                tempoEvents.add(MidiTempoEvent(currentTick, us))
                            }
                        }
                    }
                    pos = metaEnd
                } else if (status == 0xF0 || status == 0xF7) {
                    // SysEx
                    val syxLen = readVlq().toInt()
                    pos = (pos + syxLen).coerceAtMost(trackEnd)
                } else {
                    val eventType = status and 0xF0
                    val channel = status and 0x0F
                    when (eventType) {
                        0x90 -> { // Note On
                            val note = readU8()
                            val vel = readU8()
                            if (vel > 0) {
                                val prog = channelPrograms[channel]
                                rawNotes.add(
                                    RawNote(
                                        tick = currentTick,
                                        channel = channel,
                                        midiNote = note,
                                        velocity = vel,
                                        program = prog,
                                        trackIndex = trackIdx
                                    )
                                )
                                trackNoteCount++
                                if (channel == 9) hasDrum = true
                                else programCounts[prog.coerceIn(0, 127)]++
                            }
                        }
                        0x80, 0xA0, 0xB0, 0xE0 -> {
                            readU8()
                            readU8()
                        }
                        0xC0 -> { // Program Change
                            val program = readU8()
                            channelPrograms[channel] = program
                        }
                        0xD0 -> {
                            readU8()
                        }
                    }
                }
            }
            pos = trackEnd

            if (trackNoteCount > 0) {
                val primaryProg = programCounts.indices.maxByOrNull { programCounts[it] } ?: 0
                trackInfos.add(
                    MidiTrackInfo(
                        index = trackIdx,
                        name = trackName,
                        noteCount = trackNoteCount,
                        primaryProgram = primaryProg,
                        isPercussion = hasDrum
                    )
                )
            }
        }

        // Deduplicate and sort tempo events by tick
        val sortedTempos = tempoEvents
            .groupBy { it.tick }
            .map { (_, events) -> events.last() }
            .sortedBy { it.tick }

        fun tickToMs(targetTick: Long): Double {
            var ms = 0.0
            var lastTick = 0L
            var currentUsPerQuarter = 500_000.0
            for (te in sortedTempos) {
                if (te.tick >= targetTick) break
                if (te.tick > lastTick) {
                    ms += ((te.tick - lastTick).toDouble() / ticksPerQuarter) * (currentUsPerQuarter / 1000.0)
                    lastTick = te.tick
                }
                currentUsPerQuarter = te.microsecondsPerQuarter.toDouble()
            }
            ms += ((targetTick - lastTick).toDouble() / ticksPerQuarter) * (currentUsPerQuarter / 1000.0)
            return ms
        }

        val trackNameMap = trackInfos.associate { it.index to it.name }
        val resolvedNotes = rawNotes
            .map { raw ->
                MidiNote(
                    startTick = raw.tick,
                    startMs = tickToMs(raw.tick),
                    channel = raw.channel,
                    midiNote = raw.midiNote,
                    velocity = raw.velocity,
                    program = raw.program,
                    trackIndex = raw.trackIndex,
                    trackName = trackNameMap[raw.trackIndex] ?: "Track ${raw.trackIndex + 1}"
                )
            }
            .sortedWith(compareBy({ it.startMs }, { it.trackIndex }, { -it.midiNote }))

        return MidiSong(
            format = format,
            ticksPerQuarter = ticksPerQuarter,
            notes = resolvedNotes,
            tempoEvents = sortedTempos,
            tracks = trackInfos
        )
    }

    private data class RawNote(
        val tick: Long,
        val channel: Int,
        val midiNote: Int,
        val velocity: Int,
        val program: Int,
        val trackIndex: Int
    )
}
