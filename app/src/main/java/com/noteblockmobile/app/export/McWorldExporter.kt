package com.noteblockmobile.app.export

import com.noteblockmobile.app.model.NoteEvent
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
 * World layout along the +X axis starting at (x = 4, y = 4, z = 4):
 *   - y = 0: bedrock
 *   - y = 1..2: dirt
 *   - y = 3: grass_block (flat world floor)
 *   - For each tick column (x = 4 + tick * 2):
 *       - Center spine at z = 4: redstone_wire / repeater chain so a player can flip a lever at (2,4,4)!
 *       - Parallel layer rows at z = 4 + (layerIdx + 1) * 2:
 *           - y = 3: instrument base block (oak_planks, sand, stone, glass, gold_block, etc.)
 *           - y = 4: minecraft:noteblock (plus note block entity NBT containing the exact click pitch 0..24)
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

        val maxBlockX = 8 + lastTick * 2
        val maxBlockZ = 8 + (activeLayers.size + 1) * 2
        val maxChunkX = (maxBlockX / 16) + 1
        val maxChunkZ = (maxBlockZ / 16) + 1

        // Map (chunkX, chunkZ) -> list of placed blocks inside that chunk
        val placedBlocks = mutableMapOf<Pair<Int, Int>, MutableList<PlacedBlock>>()

        fun setBlock(x: Int, y: Int, z: Int, blockName: String, notePitch: Int? = null) {
            val cx = Math.floorDiv(x, 16)
            val cz = Math.floorDiv(z, 16)
            val lx = Math.floorMod(x, 16)
            val lz = Math.floorMod(z, 16)
            placedBlocks.getOrPut(cx to cz) { mutableListOf() }
                .add(PlacedBlock(lx, y, lz, blockName, notePitch))
        }

        // Starter switch & redstone spine
        setBlock(2, 4, 4, "minecraft:stone")
        setBlock(2, 5, 4, "minecraft:lever")
        setBlock(3, 4, 4, "minecraft:redstone_wire")

        for (tick in 0..lastTick) {
            val x = 4 + tick * 2
            setBlock(x, 4, 4, "minecraft:unpowered_repeater")
            setBlock(x + 1, 4, 4, "minecraft:redstone_wire")
        }

        // Place note blocks and instrument base blocks per layer
        activeLayers.forEachIndexed { layerIdx, layer ->
            val z = 4 + (layerIdx + 1) * 2
            for ((tick, note) in layer.notes) {
                val x = 4 + tick * 2
                val clampedKey = note.key.coerceIn(NoteMath.MIN_MC_KEY, NoteMath.MAX_MC_KEY)
                // Base block under note block defines the Minecraft instrument
                setBlock(x, 3, z, note.instrument.bedrockBaseBlock)
                // Note block itself
                setBlock(x, 4, z, "minecraft:noteblock", notePitch = clampedKey)
                // Connect redstone line perpendicular to spine
                setBlock(x, 4, z - 1, "minecraft:redstone_wire")
            }
        }

        // Build LevelDB entries for every chunk in the song's bounding rectangle
        for (cx in 0..maxChunkX) {
            for (cz in 0..maxChunkZ) {
                val chunkBlocks = placedBlocks[cx to cz].orEmpty()
                writeFlatChunk(db, cx, cz, chunkBlocks)
            }
        }

        // Build level.dat (Bedrock little-endian NBT)
        val levelDatBytes = buildLevelDat(worldName, spawnX = 0, spawnY = 5, spawnZ = 4)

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
        val palette = LinkedHashMap<String, Int>()
        fun paletteId(blockName: String): Int =
            palette.getOrPut(blockName) { palette.size }

        // Ensure air is index 0
        val airId = paletteId("minecraft:air")
        val bedrockId = paletteId("minecraft:bedrock")
        val dirtId = paletteId("minecraft:dirt")
        val grassId = paletteId("minecraft:grass_block")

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
            blocks[idx] = paletteId(b.blockName)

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

    private fun encodeSubChunkV8(blocks: IntArray, paletteNames: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(SUBCHUNK_VERSION)
        out.write(1) // 1 storage layer

        // Choose smallest valid Bedrock bits-per-block in {1,2,3,4,5,6,8,16}
        val bpb = listOf(1, 2, 3, 4, 5, 6, 8, 16)
            .firstOrNull { (1 shl it) >= paletteNames.size } ?: 8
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
        val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(paletteNames.size)
        out.write(lenBuf.array())

        // Palette NBT compounds
        for (name in paletteNames) {
            val nbt = NbtWriter().apply {
                beginCompound("")
                writeStringTag("name", name)
                beginCompound("states")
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

    private data class PlacedBlock(
        val lx: Int,
        val ly: Int,
        val lz: Int,
        val blockName: String,
        val notePitch: Int?
    )
}
