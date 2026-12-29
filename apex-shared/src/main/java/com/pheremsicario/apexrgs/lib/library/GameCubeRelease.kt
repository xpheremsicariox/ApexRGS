package com.pheremsicario.apexrgs.lib.library

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream

/** Match Dolphin's six-character disc ID and revision. Never infer cheats from the filename. */
object GameCubeRelease {
    private val idPattern = Regex("[A-Z0-9]{6}")

    fun identify(input: InputStream): String? =
        try {
            input.buffered().use { stream ->
                val data = DataInputStream(stream)
                data.mark(4)
                val signature = data.readInt()
                data.reset()
                if (signature == 0x504B0304) {
                    ZipInputStream(data).use { zip ->
                        repeat(16) {
                            val entry = zip.nextEntry ?: return null
                            if (!entry.isDirectory) return readHeader(DataInputStream(zip))
                        }
                        null
                    }
                } else {
                    readHeader(data)
                }
            }
        } catch (_: IOException) {
            null
        }

    private fun readHeader(data: DataInputStream): String? {
        val first = ByteArray(32)
        data.readFully(first)
        val header = ByteBuffer.wrap(first)
        val disc =
            when (header.int) {
                0x52565A01 -> { // RVZ
                    if (data.skipBytes(0x48 - 32) != 0x48 - 32 || data.readInt() != 1) return null
                    if (data.skipBytes(12) != 12) return null
                    ByteArray(32).also { data.readFully(it) }
                }
                0x4349534F -> { // GameCube sparse CISO
                    if (first[8].toInt() != 1 || data.skipBytes(0x8000 - 32) != 0x8000 - 32) return null
                    ByteArray(32).also { data.readFully(it) }
                }
                0xAE0F38A2.toInt() -> { // TGC
                    val offset = header.getInt(8)
                    if (offset !in 32..1048576 || data.skipBytes(offset - 32) != offset - 32) return null
                    ByteArray(32).also { data.readFully(it) }
                }
                0x01C00BB1 -> { // GCZ block pointers and checksums precede the first block.
                    val blocks = header.order(ByteOrder.LITTLE_ENDIAN).getInt(28)
                    if (blocks !in 1..1048576) return null
                    val pointer = java.lang.Long.reverseBytes(data.readLong())
                    if (pointer and Long.MAX_VALUE != 0L) return null
                    val skip = blocks * 12 - 8
                    if (data.skipBytes(skip) != skip) return null
                    val bytes = ByteArray(32)
                    if (pointer < 0) {
                        data.readFully(bytes)
                    } else {
                        InflaterInputStream(data).use {
                            DataInputStream(it).readFully(bytes)
                        }
                    }
                    bytes
                }
                else -> first
            }
        if (ByteBuffer.wrap(disc).getInt(28) != 0xC2339F3D.toInt()) return null
        val id = String(disc, 0, 6, Charsets.US_ASCII)
        if (!idPattern.matches(id)) return null
        return "${id}r${disc[7].toInt() and 255}"
    }
}
