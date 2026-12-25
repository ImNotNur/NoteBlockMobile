package com.noteblockmobile.app.export

import com.noteblockmobile.app.model.NoteMath
import com.noteblockmobile.app.model.Song
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.ceil

/**
 * Exports a Song as a Minecraft Bedrock Edition flat world (.mcworld zip archive).
 *
 * v2.2.0 Serpentine (snake) layout with central glass pathway & control panel:
 *   - Control panel at the entrance (bottom center) with stone BUTTONS (auto-reset):
 *       - Start Song (`minecraft:stone_button` on stone block -> feeds redstone line)
 *       - Day / Night (`minecraft:command_block` with `time set day/night`)
 *       - Clear / Rain (`minecraft:command_block` with `weather clear/rain`)
 *   - 3-block-wide glass pathway (`minecraft:glass`) running straight down the middle (+Z).
 *   - Left wing snakes back-and-forth going forward for the FIRST half of the song.
 *   - Top crossover bridges the redstone signal across the far end to the right wing.
 *   - Right wing snakes back-and-forth coming back for the SECOND half of the song.
 *   - Every tick has a repeater (output pointing along the snake direction) with
 *     auto-calculated `repeater_delay` (0..3) so signal strength is always refreshed to 15.
 */
object McWorldExporter {

    private const val SUBCHUNK_VERSION = 8
    private const val BLOCK_VERSION_CHUNK = 40 // Bedrock 1.20/1.21 chunk format marker
    private const val TICKS_PER_ROW = 8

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

        val totalTicks = (lastTick + 1).coerceAtLeast(1)
        val halfTicks = ((totalTicks + 1) / 2).coerceAtLeast(1)
        val rowsPerWing = ((halfTicks + TICKS_PER_ROW - 1) / TICKS_PER_ROW).coerceAtLeast(1)

        // Wing & walkway geometry (all positive coordinates)
        val rowPitchX = 3 // 3 blocks per tick along X: repeater, wire, note/turn
        val wingWidth = TICKS_PER_ROW * rowPitchX + 4
        val leftWingStartX = 4
        val pathLeftX = leftWingStartX + wingWidth + 2
        val pathRightX = pathLeftX + 2 // 3-block wide glass pathway
        val pathCenterX = pathLeftX + 1
        val rightWingStartX = pathRightX + 3

        val startZ = 8
        val rowPitchZ = 4 // Z spacing between serpentine rows so note blocks never collide
        val lastRowZ = startZ + (rowsPerWing - 1) * rowPitchZ
        val crossoverZ = lastRowZ + 5

        val maxBlockX = rightWingStartX + wingWidth + 6
        val maxBlockZ = crossoverZ + 6
        val maxChunkX = (maxBlockX / 16) + 1
        val maxChunkZ = (maxBlockZ / 16) + 1

        val placedBlocks = mutableMapOf<Pair<Int, Int>, MutableList<PlacedBlock>>()

        fun setBlock(
            x: Int,
            y: Int,
            z: Int,
            blockName: String,
            states: BlockState = BlockState.EMPTY,
            notePitch: Int? = null,
            command: String? = null
        ) {
            if (x < 0 || z < 0) return
            val cx = Math.floorDiv(x, 16)
            val cz = Math.floorDiv(z, 16)
            val lx = Math.floorMod(x, 16)
            val lz = Math.floorMod(z, 16)
            placedBlocks.getOrPut(cx to cz) { mutableListOf() }
                .add(PlacedBlock(lx, y, lz, blockName, states, notePitch, command))
        }

        // In Bedrock Edition, repeater `cardinal_direction` is opposite the output arrow:
        //   "west"  -> output points East  (+X)
        //   "east"  -> output points West  (-X)
        //   "north" -> output points South (+Z)
        //   "south" -> output points North (-Z)
        fun repeaterState(outputDir: Dir, delay: Int): BlockState {
            val cardinal = when (outputDir) {
                Dir.EAST -> "west"
                Dir.WEST -> "east"
                Dir.SOUTH -> "north"
                Dir.NORTH -> "south"
            }
            return BlockState(
                strings = mapOf("minecraft:cardinal_direction" to cardinal),
                ints = mapOf("repeater_delay" to delay.coerceIn(0, 3))
            )
        }

        val buttonOnTop = BlockState(
            ints = mapOf("facing_direction" to 1),
            bytes = mapOf("button_pressed_bit" to 0)
        )

        // --- 1. Central 3-block-wide glass pathway ---
        for (z in (startZ - 3)..(crossoverZ - 2)) {
            for (x in pathLeftX..pathRightX) {
                setBlock(x, 4, z, "minecraft:glass")
            }
        }

        // --- 2. Control panel at the entrance (buttons auto-reset!) ---
        val panelZ = startZ - 4
        setBlock(pathCenterX, 4, panelZ, "minecraft:stone")
        setBlock(pathCenterX, 5, panelZ, "minecraft:stone_button", states = buttonOnTop)

        // Command blocks for Time & Weather right beside the start button
        setBlock(pathLeftX - 2, 4, panelZ, "minecraft:command_block", command = "time set day")
        setBlock(pathLeftX - 2, 5, panelZ, "minecraft:stone_button", states = buttonOnTop)

        setBlock(pathLeftX - 1, 4, panelZ, "minecraft:command_block", command = "time set night")
        setBlock(pathLeftX - 1, 5, panelZ, "minecraft:stone_button", states = buttonOnTop)

        setBlock(pathRightX + 1, 4, panelZ, "minecraft:command_block", command = "weather clear")
        setBlock(pathRightX + 1, 5, panelZ, "minecraft:stone_button", states = buttonOnTop)

        setBlock(pathRightX + 2, 4, panelZ, "minecraft:command_block", command = "weather rain")
        setBlock(pathRightX + 2, 5, panelZ, "minecraft:stone_button", states = buttonOnTop)

        // Connect start button under the glass edge over to the first left-wing tick
        val firstCellX = leftWingStartX + wingWidth - 3
        for (x in (pathCenterX - 1) downTo firstCellX) {
            setBlock(x, 4, panelZ, "minecraft:redstone_wire")
        }
        for (z in (panelZ + 1) until startZ) {
            setBlock(firstCellX, 4, z, "minecraft:redstone_wire")
        }

        // Cumulative tempo accumulator for accurate per-repeater delays
        val redstoneTicksPerSongTick = (10.0 / song.tempoTps.coerceIn(2.0f, 20.0f))
        var targetCumulativeRt = 0.0
        var actualCumulativeRt = 0.0

        fun nextDelay(tick: Int): Int {
            if (tick == 0) return 0
            targetCumulativeRt += redstoneTicksPerSongTick
            val needed = kotlin.math.round(targetCumulativeRt - actualCumulativeRt).toInt().coerceIn(1, 4)
            actualCumulativeRt += needed
            return needed - 1
        }

        // Helper to place a tick's note blocks directly touching the strongly-powered solid block
        // at (powerX, 4, baseZ). Because the repeater strongly powers that solid block, ALL
        // adjacent note blocks (North, South, and Top) are 100% guaranteed to fire!
        fun placeNotesForTick(tick: Int, powerX: Int, baseZ: Int) {
            val tickNotes = activeLayers.mapIndexedNotNull { _, layer ->
                layer.notes[tick]
            }
            tickNotes.forEachIndexed { idx, note ->
                val clampedKey = note.key.coerceIn(NoteMath.MIN_MC_KEY, NoteMath.MAX_MC_KEY)
                when (idx) {
                    0 -> {
                        setBlock(powerX, 3, baseZ - 1, note.instrument.bedrockBaseBlock)
                        setBlock(powerX, 4, baseZ - 1, "minecraft:noteblock", notePitch = clampedKey)
                    }
                    1 -> {
                        setBlock(powerX, 3, baseZ + 1, note.instrument.bedrockBaseBlock)
                        setBlock(powerX, 4, baseZ + 1, "minecraft:noteblock", notePitch = clampedKey)
                    }
                    2 -> {
                        // Directly on top of the strongly-powered block (uses its own base block if index 2+)
                        setBlock(powerX, 5, baseZ, "minecraft:noteblock", notePitch = clampedKey)
                    }
                    else -> {
                        // Extra polyphony notes branch via redstone_wire continuing outward from the power block
                        val step = idx - 2
                        val noteZ = if (step % 2 == 1) baseZ - 1 - ((step + 1) / 2) * 2 else baseZ + 1 + (step / 2) * 2
                        setBlock(powerX, 3, noteZ, note.instrument.bedrockBaseBlock)
                        setBlock(powerX, 4, noteZ, "minecraft:noteblock", notePitch = clampedKey)
                    }
                }
            }
        }

        // --- 3. Left Wing (first half: ticks 0..halfTicks-1, snaking forward +Z) ---
        var lastLeftX = firstCellX
        var lastLeftZ = startZ
        for (tick in 0 until halfTicks) {
            val row = tick / TICKS_PER_ROW
            val col = tick % TICKS_PER_ROW
            val goingWest = (row % 2 == 0) // Starts near walkway heading West, turns around going East
            val rowZ = startZ + row * rowPitchZ
            val cellX = if (goingWest) {
                leftWingStartX + wingWidth - 3 - (col * rowPitchX)
            } else {
                leftWingStartX + 3 + (col * rowPitchX)
            }
            val dir = if (goingWest) Dir.WEST else Dir.EAST
            val delay = nextDelay(tick)

            // Repeater strongly powers the solid block right in front of it!
            setBlock(cellX, 4, rowZ, "minecraft:unpowered_repeater", states = repeaterState(dir, delay))
            val powerX = if (goingWest) cellX - 1 else cellX + 1
            val tailX = if (goingWest) cellX - 2 else cellX + 2
            setBlock(powerX, 4, rowZ, "minecraft:stone")
            setBlock(tailX, 4, rowZ, "minecraft:redstone_wire")

            placeNotesForTick(tick, powerX, rowZ)

            // Turnaround at end of row -> step forward (+Z) and bridge all the way into next row's cellX
            if (col == TICKS_PER_ROW - 1 && tick < halfTicks - 1) {
                val nextRowZ = rowZ + rowPitchZ
                val nextGoingWest = ((row + 1) % 2 == 0)
                val nextCellX = if (nextGoingWest) {
                    leftWingStartX + wingWidth - 3
                } else {
                    leftWingStartX + 3
                }
                for (z in (rowZ + 1)..nextRowZ) {
                    setBlock(tailX, 4, z, "minecraft:redstone_wire")
                }
                val minX = minOf(tailX, nextCellX)
                val maxX = maxOf(tailX, nextCellX)
                for (x in minX..maxX) {
                    if (x != nextCellX) setBlock(x, 4, nextRowZ, "minecraft:redstone_wire")
                }
            }
            lastLeftX = tailX
            lastLeftZ = rowZ
        }

        // --- 4. Top Crossover bridging Left Wing -> Right Wing ---
        val rightStartCellX = rightWingStartX + 3
        for (z in (lastLeftZ + 1)..crossoverZ) {
            setBlock(lastLeftX, 4, z, "minecraft:redstone_wire")
        }
        val crossMinX = minOf(lastLeftX, rightStartCellX)
        val crossMaxX = maxOf(lastLeftX, rightStartCellX)
        var crossDist = 0
        for (x in crossMinX..crossMaxX) {
            crossDist++
            if (crossDist % 12 == 0) {
                setBlock(x, 4, crossoverZ, "minecraft:unpowered_repeater", states = repeaterState(Dir.EAST, 0))
            } else {
                setBlock(x, 4, crossoverZ, "minecraft:redstone_wire")
            }
        }
        for (z in (crossoverZ - 1) downTo lastRowZ) {
            setBlock(rightStartCellX, 4, z, "minecraft:redstone_wire")
        }

        // --- 5. Right Wing (second half: ticks halfTicks..totalTicks-1, snaking back -Z) ---
        for (i in halfTicks until totalTicks) {
            val local = i - halfTicks
            val row = local / TICKS_PER_ROW
            val col = local % TICKS_PER_ROW
            val goingEast = (row % 2 == 0) // Starts near walkway heading East, turns around going West
            val rowZ = (lastRowZ - row * rowPitchZ).coerceAtLeast(startZ)
            val cellX = if (goingEast) {
                rightWingStartX + 3 + (col * rowPitchX)
            } else {
                rightWingStartX + wingWidth - 3 - (col * rowPitchX)
            }
            val dir = if (goingEast) Dir.EAST else Dir.WEST
            val delay = nextDelay(i)

            // Repeater strongly powers the solid block right in front of it!
            setBlock(cellX, 4, rowZ, "minecraft:unpowered_repeater", states = repeaterState(dir, delay))
            val powerX = if (goingEast) cellX + 1 else cellX - 1
            val tailX = if (goingEast) cellX + 2 else cellX - 2
            setBlock(powerX, 4, rowZ, "minecraft:stone")
            if (i < totalTicks - 1) {
                setBlock(tailX, 4, rowZ, "minecraft:redstone_wire")
            }

            placeNotesForTick(i, powerX, rowZ)

            // Turnaround at end of row -> step back (-Z) and bridge all the way into next row's cellX
            if (col == TICKS_PER_ROW - 1 && i < totalTicks - 1 && rowZ - rowPitchZ >= startZ) {
                val nextRowZ = rowZ - rowPitchZ
                val nextGoingEast = ((row + 1) % 2 == 0)
                val nextCellX = if (nextGoingEast) {
                    rightWingStartX + 3
                } else {
                    rightWingStartX + wingWidth - 3
                }
                for (z in (rowZ - 1) downTo nextRowZ) {
                    setBlock(tailX, 4, z, "minecraft:redstone_wire")
                }
                val minX = minOf(tailX, nextCellX)
                val maxX = maxOf(tailX, nextCellX)
                for (x in minX..maxX) {
                    if (x != nextCellX) setBlock(x, 4, nextRowZ, "minecraft:redstone_wire")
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

        // Spawn player right at the control panel facing the glass pathway (+Z)
        val levelDatBytes = buildLevelDat(worldName, spawnX = pathCenterX, spawnY = 5, spawnZ = panelZ - 1)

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
        db.put(chunkKey(chunkX, chunkZ, 0x2C), byteArrayOf(BLOCK_VERSION_CHUNK.toByte()))
        db.put(chunkKey(chunkX, chunkZ, 0x36), byteArrayOf(2, 0, 0, 0))

        val palette = LinkedHashMap<PaletteEntry, Int>()
        fun paletteId(entry: PaletteEntry): Int =
            palette.getOrPut(entry) { palette.size }

        val airId = paletteId(PaletteEntry("minecraft:air"))
        val bedrockId = paletteId(PaletteEntry("minecraft:bedrock"))
        val dirtId = paletteId(PaletteEntry("minecraft:dirt"))
        val grassId = paletteId(PaletteEntry("minecraft:grass_block"))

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

            val wx = chunkX * 16 + b.lx
            val wz = chunkZ * 16 + b.lz

            if (b.notePitch != null) {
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
            } else if (b.command != null) {
                val nbt = NbtWriter().apply {
                    beginCompound("")
                    writeStringTag("id", "CommandBlock")
                    writeIntTag("x", wx)
                    writeIntTag("y", b.ly)
                    writeIntTag("z", wz)
                    writeStringTag("Command", b.command)
                    writeByteTag("auto", 0)
                    writeByteTag("powered", 0)
                    writeByteTag("conditionMet", 1)
                    writeByteTag("TrackOutput", 0)
                    writeByteTag("isMovable", 1)
                    endCompound()
                }
                blockEntities.write(nbt.toByteArray())
            }
        }

        val subChunkBytes = encodeSubChunkV8(blocks, palette.keys.toList())
        db.put(subChunkKey(chunkX, chunkZ, 0), subChunkBytes)

        if (blockEntities.size() > 0) {
            db.put(chunkKey(chunkX, chunkZ, 0x31), blockEntities.toByteArray())
        }
    }

    private fun encodeSubChunkV8(blocks: IntArray, paletteEntries: List<PaletteEntry>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(SUBCHUNK_VERSION)
        out.write(1)

        val bpb = listOf(1, 2, 3, 4, 5, 6, 8, 16)
            .firstOrNull { (1 shl it) >= paletteEntries.size } ?: 8
        out.write((bpb shl 1) or 0)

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

        val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(paletteEntries.size)
        out.write(lenBuf.array())

        for (entry in paletteEntries) {
            val nbt = NbtWriter().apply {
                beginCompound("")
                writeStringTag("name", entry.name)
                beginCompound("states")
                entry.states.strings.forEach { (k, v) -> writeStringTag(k, v) }
                entry.states.ints.forEach { (k, v) -> writeIntTag(k, v) }
                entry.states.bytes.forEach { (k, v) -> writeByteTag(k, v) }
                endCompound()
                writeIntTag("version", 18100737)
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
            writeIntTag("Generator", 2)
            writeIntTag("GameType", 1)
            writeIntTag("Difficulty", 0)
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
            writeLongTag("Time", 6000L)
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
            .put(0x2F.toByte())
            .put(subY.toByte())
            .array()

    private enum class Dir { NORTH, SOUTH, EAST, WEST }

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
        val notePitch: Int? = null,
        val command: String? = null
    )
}
