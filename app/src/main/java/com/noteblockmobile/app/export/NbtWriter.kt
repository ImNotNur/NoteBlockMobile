package com.noteblockmobile.app.export

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal little-endian NBT binary writer for Minecraft Bedrock Edition
 * (`level.dat` and subchunk block-state palettes).
 */
class NbtWriter {
    private val out = ByteArrayOutputStream()

    fun toByteArray(): ByteArray = out.toByteArray()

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

    fun writeLongLE(v: Long) {
        for (i in 0 until 8) {
            out.write(((v ushr (i * 8)) and 0xFFL).toInt())
        }
    }

    fun writeFloatLE(v: Float) {
        val bits = java.lang.Float.floatToRawIntBits(v)
        writeIntLE(bits)
    }

    fun writeStringValue(s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeShortLE(bytes.size)
        out.write(bytes)
    }

    fun writeTagHeader(type: Int, name: String) {
        writeByte(type)
        writeStringValue(name)
    }

    fun beginCompound(name: String) = writeTagHeader(TAG_COMPOUND, name)
    fun endCompound() = writeByte(TAG_END)

    fun writeByteTag(name: String, v: Int) {
        writeTagHeader(TAG_BYTE, name)
        writeByte(v)
    }

    fun writeIntTag(name: String, v: Int) {
        writeTagHeader(TAG_INT, name)
        writeIntLE(v)
    }

    fun writeLongTag(name: String, v: Long) {
        writeTagHeader(TAG_LONG, name)
        writeLongLE(v)
    }

    fun writeFloatTag(name: String, v: Float) {
        writeTagHeader(TAG_FLOAT, name)
        writeFloatLE(v)
    }

    fun writeStringTag(name: String, v: String) {
        writeTagHeader(TAG_STRING, name)
        writeStringValue(v)
    }

    fun writeIntListTag(name: String, values: List<Int>) {
        writeTagHeader(TAG_LIST, name)
        writeByte(TAG_INT)
        writeIntLE(values.size)
        for (v in values) writeIntLE(v)
    }

    companion object {
        const val TAG_END = 0
        const val TAG_BYTE = 1
        const val TAG_SHORT = 2
        const val TAG_INT = 3
        const val TAG_LONG = 4
        const val TAG_FLOAT = 5
        const val TAG_DOUBLE = 6
        const val TAG_BYTE_ARRAY = 7
        const val TAG_STRING = 8
        const val TAG_LIST = 9
        const val TAG_COMPOUND = 10
        const val TAG_INT_ARRAY = 11

        fun wrapLevelDat(nbtPayload: ByteArray, storageVersion: Int = 10): ByteArray {
            val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            header.putInt(storageVersion)
            header.putInt(nbtPayload.size)
            val result = ByteArrayOutputStream(8 + nbtPayload.size)
            result.write(header.array())
            result.write(nbtPayload)
            return result.toByteArray()
        }
    }
}
