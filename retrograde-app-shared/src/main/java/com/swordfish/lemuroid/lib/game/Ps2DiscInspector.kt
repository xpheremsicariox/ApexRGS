package com.swordfish.lemuroid.lib.game

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Bounded ISO9660 inspection for uncompressed PS2 discs, including raw CD sectors. */
internal object Ps2DiscInspector {
    val supportedExtensions = setOf("iso", "bin", "cso", "isz", "cue", "chd", "elf")

    enum class Result {
        PS2,
        NOT_PS2,
        UNREADABLE,
    }

    private const val SECTOR = 2048
    private const val MAX_DIRECTORY = 1024 * 1024
    private const val MAX_CONFIG = 64 * 1024

    fun inspect(file: File): Result {
        return try {
            RandomAccessFile(file, "r").use { input ->
                val layouts = listOf(2048 to 0, 2352 to 16, 2352 to 24)
                for ((stride, offset) in layouts) {
                    val result = inspectLayout(input, stride, offset)
                    if (result != Result.UNREADABLE) return result
                }
                Result.UNREADABLE
            }
        } catch (_: IOException) {
            Result.UNREADABLE
        }
    }

    private fun inspectLayout(
        input: RandomAccessFile,
        stride: Int,
        offset: Int,
    ): Result {
        val pvd = readSector(input, 16L, stride, offset) ?: return Result.UNREADABLE
        if (pvd[0].toInt() != 1 || String(pvd, 1, 5, Charsets.US_ASCII) != "CD001") {
            return Result.UNREADABLE
        }
        val root = u32(pvd, 158)
        val size = u32(pvd, 166)
        if (size !in 1..MAX_DIRECTORY.toLong()) return Result.UNREADABLE
        val sectors = (size + SECTOR - 1) / SECTOR
        for (index in 0 until sectors) {
            val block = readSector(input, root + index, stride, offset) ?: return Result.UNREADABLE
            var cursor = 0
            while (cursor < SECTOR) {
                val length = block[cursor].toInt() and 255
                if (length == 0) break
                if (length < 34 || cursor + length > SECTOR) return Result.UNREADABLE
                val nameLength = block[cursor + 32].toInt() and 255
                if (nameLength > length - 33) return Result.UNREADABLE
                val name = String(block, cursor + 33, nameLength, Charsets.US_ASCII)
                if (name.substringBefore(';').equals("SYSTEM.CNF", ignoreCase = true)) {
                    val extent = u32(block, cursor + 2)
                    val configSize = u32(block, cursor + 10)
                    if (configSize !in 1..MAX_CONFIG.toLong()) return Result.UNREADABLE
                    val config = ByteArray(configSize.toInt())
                    var copied = 0
                    while (copied < config.size) {
                        val data =
                            readSector(input, extent + copied / SECTOR, stride, offset)
                                ?: return Result.UNREADABLE
                        val count = minOf(SECTOR, config.size - copied)
                        data.copyInto(config, copied, 0, count)
                        copied += count
                    }
                    return if (Regex("(?im)^\\s*BOOT2\\s*=").containsMatchIn(String(config, Charsets.US_ASCII))) {
                        Result.PS2
                    } else {
                        Result.NOT_PS2
                    }
                }
                cursor += length
            }
        }
        return Result.NOT_PS2
    }

    private fun readSector(
        input: RandomAccessFile,
        sector: Long,
        stride: Int,
        offset: Int,
    ): ByteArray? {
        val position = sector * stride + offset
        if (position < 0 || position > input.length() - SECTOR) return null
        input.seek(position)
        return ByteArray(SECTOR).also { input.readFully(it) }
    }

    private fun u32(
        data: ByteArray,
        offset: Int,
    ): Long =
        (0..3).fold(0L) { value, index ->
            value or ((data[offset + index].toLong() and 255L) shl (index * 8))
        }
}
