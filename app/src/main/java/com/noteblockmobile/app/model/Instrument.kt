package com.noteblockmobile.app.model

/**
 * All 16 standard Minecraft Note Block instruments with exact NBS IDs (0..15),
 * Bedrock Edition base block identifiers, visual accent colors, and octave offsets
 * relative to Harp (F#3..F#5 = MIDI 54..78).
 */
enum class Instrument(
    val nbsId: Int,
    val displayName: String,
    val shortName: String,
    val baseBlockName: String,
    val bedrockBaseBlock: String,
    val colorHex: Long,
    val octaveOffset: Int,
    val isPercussion: Boolean = false
) {
    HARP(
        nbsId = 0,
        displayName = "Harp / Piano",
        shortName = "Harp",
        baseBlockName = "Dirt / Air",
        bedrockBaseBlock = "minecraft:grass_block",
        colorHex = 0xFF3FA6FF,
        octaveOffset = 0
    ),
    DOUBLE_BASS(
        nbsId = 1,
        displayName = "Double Bass",
        shortName = "Bass",
        baseBlockName = "Wood / Planks",
        bedrockBaseBlock = "minecraft:oak_planks",
        colorHex = 0xFF9C6644,
        octaveOffset = -2
    ),
    BASS_DRUM(
        nbsId = 2,
        displayName = "Bass Drum",
        shortName = "Kick",
        baseBlockName = "Stone",
        bedrockBaseBlock = "minecraft:stone",
        colorHex = 0xFF94A3B8,
        octaveOffset = 0,
        isPercussion = true
    ),
    SNARE_DRUM(
        nbsId = 3,
        displayName = "Snare Drum",
        shortName = "Snare",
        baseBlockName = "Sand / Gravel",
        bedrockBaseBlock = "minecraft:sand",
        colorHex = 0xFFE6C27A,
        octaveOffset = 0,
        isPercussion = true
    ),
    CLICK(
        nbsId = 4,
        displayName = "Clicks & Sticks",
        shortName = "Click",
        baseBlockName = "Glass",
        bedrockBaseBlock = "minecraft:glass",
        colorHex = 0xFFCBD5E1,
        octaveOffset = 0,
        isPercussion = true
    ),
    GUITAR(
        nbsId = 5,
        displayName = "Guitar",
        shortName = "Guitar",
        baseBlockName = "Wool",
        bedrockBaseBlock = "minecraft:white_wool",
        colorHex = 0xFFA855F7,
        octaveOffset = -1
    ),
    FLUTE(
        nbsId = 6,
        displayName = "Flute",
        shortName = "Flute",
        baseBlockName = "Clay",
        bedrockBaseBlock = "minecraft:clay",
        colorHex = 0xFF2DD4BF,
        octaveOffset = 1
    ),
    BELL(
        nbsId = 7,
        displayName = "Bell",
        shortName = "Bell",
        baseBlockName = "Gold Block",
        bedrockBaseBlock = "minecraft:gold_block",
        colorHex = 0xFFFACC15,
        octaveOffset = 2
    ),
    CHIME(
        nbsId = 8,
        displayName = "Chime",
        shortName = "Chime",
        baseBlockName = "Packed Ice",
        bedrockBaseBlock = "minecraft:packed_ice",
        colorHex = 0xFF7DD3FC,
        octaveOffset = 2
    ),
    XYLOPHONE(
        nbsId = 9,
        displayName = "Xylophone",
        shortName = "Xylo",
        baseBlockName = "Bone Block",
        bedrockBaseBlock = "minecraft:bone_block",
        colorHex = 0xFFF1F5F9,
        octaveOffset = 2
    ),
    IRON_XYLOPHONE(
        nbsId = 10,
        displayName = "Iron Xylophone",
        shortName = "IronX",
        baseBlockName = "Iron Block",
        bedrockBaseBlock = "minecraft:iron_block",
        colorHex = 0xFFE2E8F0,
        octaveOffset = 0
    ),
    COW_BELL(
        nbsId = 11,
        displayName = "Cow Bell",
        shortName = "CowB",
        baseBlockName = "Soul Sand",
        bedrockBaseBlock = "minecraft:soul_sand",
        colorHex = 0xFFB45309,
        octaveOffset = 1,
        isPercussion = true
    ),
    DIDGERIDOO(
        nbsId = 12,
        displayName = "Didgeridoo",
        shortName = "Didg",
        baseBlockName = "Pumpkin",
        bedrockBaseBlock = "minecraft:pumpkin",
        colorHex = 0xFFEA580C,
        octaveOffset = -2
    ),
    BIT(
        nbsId = 13,
        displayName = "Bit (8-bit)",
        shortName = "Bit",
        baseBlockName = "Emerald Block",
        bedrockBaseBlock = "minecraft:emerald_block",
        colorHex = 0xFF22C55E,
        octaveOffset = 0
    ),
    BANJO(
        nbsId = 14,
        displayName = "Banjo",
        shortName = "Banjo",
        baseBlockName = "Hay Bale",
        bedrockBaseBlock = "minecraft:hay_block",
        colorHex = 0xFFEAB308,
        octaveOffset = 0
    ),
    PLING(
        nbsId = 15,
        displayName = "Pling",
        shortName = "Pling",
        baseBlockName = "Glowstone",
        bedrockBaseBlock = "minecraft:glowstone",
        colorHex = 0xFFFB923C,
        octaveOffset = 0
    );

    companion object {
        fun fromNbsId(id: Int): Instrument = entries.firstOrNull { it.nbsId == id } ?: HARP

        /**
         * Maps a General MIDI program number (0..127) to the closest Minecraft instrument.
         */
        fun fromGeneralMidiProgram(program: Int): Instrument = when (program) {
            in 0..7 -> PLING // Pianos
            in 8..15 -> CHIME // Chromatic percussion
            in 16..23 -> DIDGERIDOO // Organs
            in 24..31 -> GUITAR // Guitars
            in 32..39 -> DOUBLE_BASS // Basses
            in 40..47 -> HARP // Strings
            in 48..55 -> HARP // Ensemble
            in 56..63 -> DIDGERIDOO // Brass
            in 64..71 -> FLUTE // Reed
            in 72..79 -> FLUTE // Pipe
            in 80..87 -> BIT // Synth Lead
            in 88..95 -> BELL // Synth Pad
            in 96..103 -> XYLOPHONE // Synth Effects
            in 104..111 -> BANJO // Ethnic
            in 112..119 -> IRON_XYLOPHONE // Percussive
            else -> HARP
        }

        /**
         * Maps a General MIDI percussion note (channel 10, 0-based ch 9) to a Minecraft drum.
         */
        fun fromMidiDrumNote(midiNote: Int): Pair<Instrument, Int> = when (midiNote) {
            35, 36 -> BASS_DRUM to 4 // Kick
            38, 40 -> SNARE_DRUM to 8 // Snare
            37, 39 -> CLICK to 12 // Rimshot / Clap
            42, 44 -> CLICK to 22 // Closed / Pedal Hi-Hat
            46 -> SNARE_DRUM to 18 // Open Hi-Hat
            41, 43, 45 -> BASS_DRUM to 10 // Low/Mid Toms
            47, 48, 50 -> BASS_DRUM to 16 // High Toms
            49, 51, 52, 55, 57, 59 -> SNARE_DRUM to 22 // Cymbals
            56 -> COW_BELL to 12 // Cowbell
            else -> CLICK to 12
        }
    }
}
