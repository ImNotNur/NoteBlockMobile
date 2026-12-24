package com.noteblockmobile.app.export

import java.io.ByteArrayOutputStream

/**
 * Pure Kotlin minimal LevelDB writer producing a valid uncompressed Bedrock `db/` directory:
 *   - CURRENT
 *   - MANIFEST-000001
 *   - 000003.log (WriteBatch containing all chunk/subchunk key-value records)
 *
 * Uses official LevelDB record framing (32 KiB blocks, CRC32C masked checksums) so
 * Minecraft Bedrock Edition can open the database directly without native C++ libraries.
 */
class LevelDbWriter {
    private val entries = LinkedHashMap<ByteArrayKey, ByteArray>()

    fun put(key: ByteArray, value: ByteArray) {
        entries[ByteArrayKey(key)] = value
    }

    /**
     * Returns a map of relative filenames (e.g. "db/CURRENT") to file bytes.
     */
    fun buildFiles(): Map<String, ByteArray> {
        val logBytes = buildLogFile()
        val manifestBytes = buildManifestFile()
        return linkedMapOf(
            "db/CURRENT" to "MANIFEST-000001\n".toByteArray(Charsets.US_ASCII),
            "db/MANIFEST-000001" to manifestBytes,
            "db/000003.log" to logBytes
        )
    }

    private fun buildLogFile(): ByteArray {
        val batch = ByteArrayOutputStream()
        // LevelDB WriteBatch header: sequence (8 bytes LE) + count (4 bytes LE)
        writeLongLE(batch, 1L)
        writeIntLE(batch, entries.size)
        for ((k, v) in entries) {
            batch.write(1) // kTypeValue = 1
            writeVarInt32(batch, k.bytes.size)
            batch.write(k.bytes)
            writeVarInt32(batch, v.size)
            batch.write(v)
        }
        return encodeLogRecords(batch.toByteArray())
    }

    private fun buildManifestFile(): ByteArray {
        val payload = ByteArrayOutputStream()
        // VersionEdit tags:
        // 1 = comparator name
        writeVarInt32(payload, 1)
        val cmpName = "leveldb.BytewiseComparator".toByteArray(Charsets.US_ASCII)
        writeVarInt32(payload, cmpName.size)
        payload.write(cmpName)
        // 2 = log number (3 -> 000003.log)
        writeVarInt32(payload, 2)
        writeVarInt64(payload, 3L)
        // 3 = next file number (4)
        writeVarInt32(payload, 3)
        writeVarInt64(payload, 4L)
        // 4 = last sequence (1)
        writeVarInt32(payload, 4)
        writeVarInt64(payload, 1L)
        return encodeLogRecords(payload.toByteArray())
    }

    private fun encodeLogRecords(data: ByteArray): ByteArray {
        val blockSize = 32768
        val headerSize = 7
        val out = ByteArrayOutputStream()
        var offset = 0
        var blockOffset = 0
        var first = true

        while (offset < data.size || first) {
            val leftover = blockSize - blockOffset
            if (leftover < headerSize) {
                if (leftover > 0) out.write(ByteArray(leftover))
                blockOffset = 0
            }

            val avail = blockSize - blockOffset - headerSize
            val remaining = data.size - offset
            val fragmentLen = minOf(remaining, avail)
            val end = (fragmentLen == remaining)

            val type = when {
                first && end -> 1 // FULL
                first -> 2 // FIRST
                end -> 4 // LAST
                else -> 3 // MIDDLE
            }

            val fragment = data.copyOfRange(offset, offset + fragmentLen)
            val crc = maskedCrc32c(type.toByte(), fragment)

            writeIntLE(out, crc)
            out.write(fragmentLen and 0xFF)
            out.write((fragmentLen ushr 8) and 0xFF)
            out.write(type and 0xFF)
            out.write(fragment)

            offset += fragmentLen
            blockOffset += headerSize + fragmentLen
            first = false
            if (offset >= data.size) break
        }
        return out.toByteArray()
    }

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeLongLE(out: ByteArrayOutputStream, v: Long) {
        for (i in 0 until 8) {
            out.write(((v ushr (i * 8)) and 0xFFL).toInt())
        }
    }

    private fun writeVarInt32(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
    }

    private fun writeVarInt64(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    companion object {
        // Castagnoli polynomial CRC32C lookup table (required by LevelDB)
        private val CRC32C_TABLE = IntArray(256) { i ->
            var crc = i
            repeat(8) {
                crc = if ((crc and 1) != 0) {
                    (crc ushr 1) xor 0x82F63B78.toInt()
                } else {
                    crc ushr 1
                }
            }
            crc
        }

        fun crc32c(firstByte: Byte, data: ByteArray): Int {
            var crc = 0xFFFFFFFF.toInt()
            crc = CRC32C_TABLE[(crc xor (firstByte.toInt() and 0xFF)) and 0xFF] xor (crc ushr 8)
            for (b in data) {
                crc = CRC32C_TABLE[(crc xor (b.toInt() and 0xFF)) and 0xFF] xor (crc ushr 8)
            }
            return crc xor 0xFFFFFFFF.toInt()
        }

        fun maskedCrc32c(typeByte: Byte, data: ByteArray): Int {
            val crc = crc32c(typeByte, data)
            val rotated = (crc ushr 15) or (crc shl 17)
            return rotated + 0xa282ead8.toInt()
        }
    }

    private class ByteArrayKey(val bytes: ByteArray) {
        override fun equals(other: Any?): Boolean =
            other is ByteArrayKey && bytes.contentEquals(other.bytes)
        override fun hashCode(): Int = bytes.contentHashCode()
    }
}
