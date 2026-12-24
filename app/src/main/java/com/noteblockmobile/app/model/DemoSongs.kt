package com.noteblockmobile.app.model

/**
 * Starter demo loop so the app sounds great immediately on first launch.
 */
object DemoSongs {
    fun starterCalmLoop(): Song {
        val melodyNotes = mapOf(
            0 to NoteEvent(18, Instrument.HARP),   // C5
            2 to NoteEvent(15, Instrument.HARP),   // A4
            4 to NoteEvent(13, Instrument.HARP),   // G4
            6 to NoteEvent(10, Instrument.HARP),   // E4
            8 to NoteEvent(13, Instrument.HARP),   // G4
            10 to NoteEvent(15, Instrument.HARP),  // A4
            12 to NoteEvent(18, Instrument.HARP),  // C5
            14 to NoteEvent(22, Instrument.HARP),  // E5
            16 to NoteEvent(20, Instrument.HARP),  // D5
            18 to NoteEvent(18, Instrument.HARP),  // C5
            20 to NoteEvent(15, Instrument.HARP),  // A4
            22 to NoteEvent(13, Instrument.HARP),  // G4
            24 to NoteEvent(10, Instrument.HARP),  // E4
            26 to NoteEvent(13, Instrument.HARP),  // G4
            28 to NoteEvent(15, Instrument.HARP),  // A4
            30 to NoteEvent(13, Instrument.HARP)   // G4
        )

        val harmonyNotes = mapOf(
            0 to NoteEvent(10, Instrument.PLING),
            4 to NoteEvent(13, Instrument.PLING),
            8 to NoteEvent(10, Instrument.PLING),
            12 to NoteEvent(13, Instrument.PLING),
            16 to NoteEvent(11, Instrument.PLING),
            20 to NoteEvent(15, Instrument.PLING),
            24 to NoteEvent(8, Instrument.PLING),
            28 to NoteEvent(11, Instrument.PLING)
        )

        val bassNotes = mapOf(
            0 to NoteEvent(6, Instrument.DOUBLE_BASS),   // C
            8 to NoteEvent(6, Instrument.DOUBLE_BASS),   // C
            16 to NoteEvent(11, Instrument.DOUBLE_BASS), // F
            24 to NoteEvent(13, Instrument.DOUBLE_BASS)  // G
        )

        val chimeNotes = mapOf(
            0 to NoteEvent(22, Instrument.CHIME),
            12 to NoteEvent(18, Instrument.CHIME),
            16 to NoteEvent(20, Instrument.CHIME),
            28 to NoteEvent(18, Instrument.CHIME)
        )

        val kickNotes = mapOf(
            0 to NoteEvent(4, Instrument.BASS_DRUM),
            8 to NoteEvent(4, Instrument.BASS_DRUM),
            16 to NoteEvent(4, Instrument.BASS_DRUM),
            24 to NoteEvent(4, Instrument.BASS_DRUM)
        )

        val snareNotes = mapOf(
            4 to NoteEvent(12, Instrument.SNARE_DRUM),
            12 to NoteEvent(12, Instrument.SNARE_DRUM),
            20 to NoteEvent(12, Instrument.SNARE_DRUM),
            28 to NoteEvent(12, Instrument.SNARE_DRUM)
        )

        return Song(
            title = "Redstone Morning",
            author = "NoteBlock Mobile",
            description = "Starter 32-tick Minecraft note block loop",
            tempoTps = 6.0f,
            loopEnabled = true,
            lengthTicks = 32,
            layers = listOf(
                Layer(0, "Melody", Instrument.HARP, notes = melodyNotes),
                Layer(1, "Pling Chords", Instrument.PLING, volume = 80, notes = harmonyNotes),
                Layer(2, "Bassline", Instrument.DOUBLE_BASS, volume = 95, notes = bassNotes),
                Layer(3, "Ice Chimes", Instrument.CHIME, volume = 65, notes = chimeNotes),
                Layer(4, "Stone Kick", Instrument.BASS_DRUM, volume = 90, notes = kickNotes),
                Layer(5, "Sand Snare", Instrument.SNARE_DRUM, volume = 70, notes = snareNotes)
            )
        )
    }
}
