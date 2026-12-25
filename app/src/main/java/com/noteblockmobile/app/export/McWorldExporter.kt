package com.noteblockmobile.app.export

import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.Song
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Exports a Song as a Minecraft Bedrock Edition flat world (.mcworld zip archive).
 *
 * v2.1 symmetric PC-NBS-style layout:
 *   - y = 0: bedrock, y = 1..2: dirt, y = 3: grass_block
 *   - Center redstone spine along z = centerZ (y = 4) running East (+X).
 *   - Elevated glass walkway right above the spine at (x, 6, centerZ) so you can
 *     calmly walk straight down the middle and listen in stereo without breaking redstone.
 *   - Even layers branch compactly North (-Z); odd layers branch compactly South (+Z).
 *     Both wings are powered from the same tick node on the spine, cutting wire distance in half.
 *   - Every 12 blocks along a branch, a minimal-delay repeater boosts signal strength so
 *     100% of note blocks get full redstone power even on huge 24-layer MIDI songs.
 *   - Every note block sits directly in front of a perpendicular redstone_wire stub (East).
 */
object McWorldExporter {

    private const val SUBCHUNK_VERSION = 8
    private const val BLOCK_VERSION_CHUNK = 40 // Bedrock 1.20/1.21 chunk format marker

    fun exportToBytes(song: Song): ByteArray {
        val baos = ByteArrayOutputStream()
        export(song, baos)
        return baos.toByteArray()
    }

    fun export(song: Song, output: OutputStream) {
        val worldName = song.title.ifBlank { "NoteBlock Song" }
        val db = LevelDbWriter()

        val lastTick = song.actualLastTick
        val activeLayers = song.layers.filter { it.notes.isNotEmpty() }.ifEmpty { song.layers.take(1) }

        val maxWingPairs = ((activeLayers.size + 1) / 2).coerceAtLeast(1)
        val centerZ = maxOf(16, maxWingPairs * 2 + 6)

        val maxBlockX = 12 + lastTick * 4
        val maxBlockZ = centerZ + maxWingPairs * 2 + 8
        val maxChunkX = (maxBlockX / 16) + 1
        val maxChunkZ = (maxBlockZ / 16) + 1

        // Map (chunkX, chunkZ) -> list of placed blocks inside that chunk
        val placedBlocks = mutableMapOf<Pair<Int, Int>, MutableList<PlacedBlock>>()

        fun setBlock(
            x: Int,
            y: Int,
            z: Int,
            blockName: String,
            states: BlockState = BlockState.EMPTY,
            notePitch: Int? = null
        ) {
            if (x < 0 || z < 0) return
            val cx = Math.floorDiv(x, 16)
            val cz = Math.floorDiv(z, 16)
            val lx = Math.floorMod(x, 16)
            val lz = Math.floorMod(z, 16)
            placedBlocks.getOrPut(cx to cz) { mutableListOf() }
                .add(PlacedBlock(lx, y, lz, blockName, states, notePitch))
        }

        // Auto-calculate the best delay (0..3 in Bedrock -> 1..4 redstone ticks, 100ms each)
        // for EACH repeater using a cumulative timing accumulator so overall tempo matches
        // the song's TPS accurately without rounding drift.
        val redstoneTicksPerSongTick = (10.0 / song.tempoTps.coerceIn(2.0f, 20.0f))
        var targetCumulativeRt = 0.0
        var actualCumulativeRt = 0.0

        val leverOnTopState = BlockState(
            strings = mapOf("lever_direction" to "up_east_west"),
            bytes = mapOf("open_bit" to 0)
        )
        // Repeater facing North (-Z): output points toward North => cardinal_direction = "south"
        val northPointingRepeater = BlockState(
            strings = mapOf("minecraft:cardinal_direction" to "south"),
            ints = mapOf("repeater_delay" to 0)
        )
        // Repeater facing South (+Z): output points toward South => cardinal_direction = "north"
        val southPointingRepeater = BlockState(
            strings = mapOf("minecraft:cardinal_direction" to "north"),
            ints = mapOf("repeater_delay" to 0)
        )

        // Elevated glass walkway right over the center spine so the player can walk calmly along +X
        for (x in 0..(maxBlockX - 4)) {
            setBlock(x, 6, centerZ, "minecraft:glass")
        }

        // Starter switch & redstone spine
        setBlock(2, 4, centerZ, "minecraft:stone")
        setBlock(2, 5, centerZ, "minecraft:lever", states = leverOnTopState)
        setBlock(3, 4, centerZ, "minecraft:redstone_wire")

        // Map layer index -> symmetric wing Z coordinate
        fun wingZForLayer(layerIdx: Int): Int {
            val pairIndex = layerIdx / 2
            val offset = 2 + pairIndex * 2
            return if (layerIdx % 2 == 0) centerZ - offset else centerZ + offset
        }

        // 4-block tick spacing prevents adjacent tick stubs from merging into each other:
        //   repeaterX = 4 + tick * 4 : unpowered_repeater (output pointing East +X)
        //   wireX     = repeaterX + 1: redstone_wire bus node (spine + N/S wings)
        //   stubX     = repeaterX + 2: redstone_wire stub running straight East into note block
        //   noteX     = repeaterX + 3: minecraft:noteblock (powered head-on by stubX!)
        for (tick in 0..lastTick) {
            val repeaterX = 4 + tick * 4
            val wireX = repeaterX + 1
            val stubX = repeaterX + 2
            val noteX = repeaterX + 3

            val stepRedstoneTicks = if (tick == 0) {
                1 // Start immediately on lever flip
            } else {
                targetCumulativeRt += redstoneTicksPerSongTick
                val needed = kotlin.math.round(targetCumulativeRt - actualCumulativeRt).toInt()
                needed.coerceIn(1, 4)
            }
            if (tick > 0) {
                actualCumulativeRt += stepRedstoneTicks
            }

            // In Bedrock Edition, `minecraft:cardinal_direction = "west"` faces the repeater's
            // OUTPUT arrow toward EAST (+X), away from the starter lever at x = 2.
            val repeaterState = BlockState(
                strings = mapOf("minecraft:cardinal_direction" to "west"),
                ints = mapOf("repeater_delay" to (stepRedstoneTicks - 1))
            )

            // Main spine along z = centerZ
            setBlock(repeaterX, 4, centerZ, "minecraft:unpowered_repeater", states = repeaterState)
            setBlock(wireX, 4, centerZ, "minecraft:redstone_wire")
            setBlock(stubX, 4, centerZ, "minecraft:redstone_wire")
            if (tick < lastTick) {
                setBlock(noteX, 4, centerZ, "minecraft:redstone_wire")
            }

            // Find all layers that have a note on this tick
            val tickNotes = activeLayers.mapIndexedNotNull { layerIdx, layer ->
                val note = layer.notes[tick] ?: return@mapIndexedNotNull null
                val z = wingZForLayer(layerIdx)
                z to note
            }

            if (tickNotes.isNotEmpty()) {
                val minZ = tickNotes.minOf { it.first }
                val maxZ = tickNotes.maxOf { it.first }
                val noteZSet = tickNotes.map { it.first }.toSet()

                // North wing (-Z) from centerZ-1 down to minZ, with booster repeater every 12 blocks
                if (minZ < centerZ) {
                    for (z in (centerZ - 1) downTo minZ) {
                        val dist = centerZ - z
                        val needsBooster = (dist % 12 == 0) && !noteZSet.contains(z)
                        if (needsBooster) {
                            setBlock(wireX, 4, z, "minecraft:unpowered_repeater", states = northPointingRepeater)
                        } else {
                            setBlock(wireX, 4, z, "minecraft:redstone_wire")
                        }
                    }
                }

                // South wing (+Z) from centerZ+1 up to maxZ, with booster repeater every 12 blocks
                if (maxZ > centerZ) {
                    for (z in (centerZ + 1)..maxZ) {
                        val dist = abs(z - centerZ)
                        val needsBooster = (dist % 12 == 0) && !noteZSet.contains(z)
                        if (needsBooster) {
                            setBlock(wireX, 4, z, "minecraft:unpowered_repeater", states = southPointingRepeater)
                        } else {
                            setBlock(wireX, 4, z, "minecraft:redstone_wire")
                        }
                    }
                }

                // Route a perpendicular redstone_wire stub directly INTO each note block
                for ((noteZ, note) in tickNotes) {
                    val clampedKey = note.key.coerceIn(NoteMath.MIN_MC_KEY, NoteMath.MAX_MC_KEY)
                    setBlock(stubX, 4, noteZ, "minecraft:redstone_wire")
                    // Base block under note block defines the Minecraft instrument
                    setBlock(noteX, 3, noteZ, note.instrument.bedrockBaseBlock)
                    // Note block directly in front of the wire stub at stubX
                    setBlock(noteX, 4, noteZ, "minecraft:noteblock", notePitch = clampedKey)
                }
            }
        }

        // Build LevelDB entries for every chunk in the song's bounding rectangle
        for (cx in 0..maxChunkX) {
            for (cz in 0..maxChunkZ) {
                val chunkBlocks = placedBlocks[cx to cz].orEmpty()
                writeFlatChunk(db, cx, cz, chunkBlocks)
            }
        }

        // Spawn player right on the glass walkway looking down the song
        val levelDatBytes = buildLevelDat(worldName, spawnX = 0, spawnY = 7, spawnZ = centerZ)

        // Package everything into a .mcworld ZIP archive
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("levelname.txt"))
            zip.write(worldName.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("level.dat"))
            zip.write(levelDatBytes)
            zip.closeEntry()

            for ((path, content) in db.buildFiles()) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }

    private fun writeFlatChunk(
        db: LevelDbWriter,
        chunkX: Int,
        chunkZ: Int,
        extras: List<PlacedBlock>
    ) {
        // Chunk version tag (0x2C = 44)
        db.put(chunkKey(chunkX, chunkZ, 0x2C), byteArrayOf(BLOCK_VERSION_CHUNK.toByte()))
        // Finalized state tag (0x36 = 54) -> 2 (fully generated)
        db.put(chunkKey(chunkX, chunkZ, 0x36), byteArrayOf(2, 0, 0, 0))

        // Build subchunk yIndex = 0 (covers world Y = 0..15)
        val palette = LinkedHashMap<PaletteEntry, Int>()
        fun paletteId(entry: PaletteEntry): Int =
            palette.getOrPut(entry) { palette.size }

        // Ensure air is index 0
        val airId = paletteId(PaletteEntry("minecraft:air"))
        val bedrockId = paletteId(PaletteEntry("minecraft:bedrock"))
        val dirtId = paletteId(PaletteEntry("minecraft:dirt"))
        val grassId = paletteId(PaletteEntry("minecraft:grass_block"))

        // Index order in Bedrock subchunk: (x * 16 + z) * 16 + y
        val blocks = IntArray(4096) { airId }
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                val base = (x * 16 + z) * 16
                blocks[base + 0] = bedrockId
                blocks[base + 1] = dirtId
                blocks[base + 2] = dirtId
                blocks[base + 3] = grassId
            }
        }

        val blockEntities = ByteArrayOutputStream()
        for (b in extras) {
            if (b.ly !in 0..15) continue
            val idx = (b.lx * 16 + b.lz) * 16 + b.ly
            blocks[idx] = paletteId(PaletteEntry(b.blockName, b.states))

            if (b.notePitch != null) {
                val wx = chunkX * 16 + b.lx
                val wz = chunkZ * 16 + b.lz
                val nbt = NbtWriter().apply {
                    beginCompound("")
                    writeStringTag("id", "Music")
                    writeIntTag("x", wx)
                    writeIntTag("y", b.ly)
                    writeIntTag("z", wz)
                    writeByteTag("note", b.notePitch.coerceIn(0, 24))
                    writeByteTag("isMovable", 1)
                    endCompound()
                }
                blockEntities.write(nbt.toByteArray())
            }
        }

        val subChunkBytes = encodeSubChunkV8(blocks, palette.keys.toList())
        db.put(subChunkKey(chunkX, chunkZ, 0), subChunkBytes)

        // Write block entity NBT records (tag 0x31 = 49) if this chunk has note blocks
        if (blockEntities.size() > 0) {
            db.put(chunkKey(chunkX, chunkZ, 0x31), blockEntities.toByteArray())
        }
    }

    private fun encodeSubChunkV8(blocks: IntArray, paletteEntries: List<PaletteEntry>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(SUBCHUNK_VERSION)
        out.write(1) // 1 storage layer

        // Choose smallest valid Bedrock bits-per-block in {1,2,3,4,5,6,8,16}
        val bpb = listOf(1, 2, 3, 4, 5, 6, 8, 16)
            .firstOrNull { (1 shl it) >= paletteEntries.size } ?: 8
        out.write((bpb shl 1) or 0) // persistence flag 0

        val blocksPerWord = 32 / bpb
        val wordCount = ceil(4096.0 / blocksPerWord).toInt()
        val buf = ByteBuffer.allocate(wordCount * 4).order(ByteOrder.LITTLE_ENDIAN)

        val mask = (1 shl bpb) - 1
        var word = 0
        var posInWord = 0
        for (i in 0 until 4096) {
            word = word or ((blocks[i] and mask) shl (posInWord * bpb))
            posInWord++
            if (posInWord == blocksPerWord) {
                buf.putInt(word)
                word = 0
                posInWord = 0
            }
        }
        if (posInWord > 0) buf.putInt(word)
        out.write(buf.array())

        // Palette length (int32 LE)
        val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(paletteEntries.size)
        out.write(lenBuf.array())

        // Palette NBT compounds with real block states
        for (entry in paletteEntries) {
            val nbt = NbtWriter().apply {
                beginCompound("")
                writeStringTag("name", entry.name)
                beginCompound("states")
                entry.states.strings.forEach { (k, v) -> writeStringTag(k, v) }
                entry.states.ints.forEach { (k, v) -> writeIntTag(k, v) }
                entry.states.bytes.forEach { (k, v) -> writeByteTag(k, v) }
                endCompound()
                writeIntTag("version", 18100737) // Bedrock 1.20+ block state version
                endCompound()
            }
            out.write(nbt.toByteArray())
        }

        return out.toByteArray()
    }

    private fun buildLevelDat(worldName: String, spawnX: Int, spawnY: Int, spawnZ: Int): ByteArray {
        val nbt = NbtWriter().apply {
            beginCompound("")
            writeStringTag("LevelName", worldName)
            writeIntTag("Generator", 2) // 2 = Flat world
            writeIntTag("GameType", 1) // 1 = Creative
            writeIntTag("Difficulty", 0) // Peaceful
            writeIntTag("StorageVersion", 10)
            writeIntTag("NetworkVersion", 685)
            writeIntTag("SpawnX", spawnX)
            writeIntTag("SpawnY", spawnY)
            writeIntTag("SpawnZ", spawnZ)
            writeByteTag("allowcheats", 1)
            writeByteTag("commandsEnabled", 1)
            writeByteTag("dodaylightcycle", 0)
            writeByteTag("doweathercycle", 0)
            writeByteTag("domobspawning", 0)
            writeLongTag("RandomSeed", 123456789L)
            writeLongTag("Time", 6000L) // Bright noon
            writeLongTag("LastPlayed", System.currentTimeMillis() / 1000L)
            writeIntListTag("lastOpenedWithVersion", listOf(1, 21, 0, 0, 0))
            endCompound()
        }
        return NbtWriter.wrapLevelDat(nbt.toByteArray(), storageVersion = 10)
    }

    private fun chunkKey(cx: Int, cz: Int, tag: Int): ByteArray =
        ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cx)
            .putInt(cz)
            .put(tag.toByte())
            .array()

    private fun subChunkKey(cx: Int, cz: Int, subY: Int): ByteArray =
        ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cx)
            .putInt(cz)
            .put(0x2F.toByte()) // SubChunkPrefix
            .put(subY.toByte())
            .array()

    data class BlockState(
        val strings: Map<String, String> = emptyMap(),
        val ints: Map<String, Int> = emptyMap(),
        val bytes: Map<String, Int> = emptyMap()
    ) {
        companion object {
            val EMPTY = BlockState()
        }
    }

    private data class PaletteEntry(
        val name: String,
        val states: BlockState = BlockState.EMPTY
    )

    private data class PlacedBlock(
        val lx: Int,
        val ly: Int,
        val lz: Int,
        val blockName: String,
        val states: BlockState,
        val notePitch: Int?
    )
}
