package com.pheremsicario.apexrgs.lib.game

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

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

    fun inspect(file: File): Result =
        try {
            RandomAccessFile(file, "r").use { inspect(it.channel) }
        } catch (_: IOException) {
            Result.UNREADABLE
        }

    // Positional reads only: a virtual SAF descriptor stays open and its
    // offset is untouched, so Direct Load games can be checked without
    // copying a multi-gigabyte disc into cache first.
    fun inspect(channel: FileChannel): Result =
        try {
            val layouts = listOf(2048 to 0, 2352 to 16, 2352 to 24)
            var result = Result.UNREADABLE
            for ((stride, offset) in layouts) {
                result = inspectLayout(channel, stride, offset)
                if (result != Result.UNREADABLE) break
            }
            result
        } catch (_: IOException) {
            Result.UNREADABLE
        }

    fun referencedFileNames(cueText: String): List<String> =
        Regex("""(?im)^\s*FILE\s+(?:"([^"]+)"|(\S+))""")
            .findAll(cueText)
            .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            .map { it.substringAfterLast('/').substringAfterLast('\\') }
            .filter { it.isNotEmpty() }
            .toList()

    private fun inspectLayout(
        input: FileChannel,
        stride: Int,
        offset: Int,
    ): Result = inspectLayoutWithConfig(input, stride, offset).first

    private fun readSector(
        input: FileChannel,
        sector: Long,
        stride: Int,
        offset: Int,
    ): ByteArray? {
        val position = sector * stride + offset
        if (position < 0 || position > input.size() - SECTOR) return null
        val buffer = ByteBuffer.allocate(SECTOR)
        var readPosition = position
        while (buffer.hasRemaining()) {
            val read = input.read(buffer, readPosition)
            if (read < 0) return null
            readPosition += read
        }
        return buffer.array()
    }

    private fun u32(
        data: ByteArray,
        offset: Int,
    ): Long =
        (0..3).fold(0L) { value, index ->
            value or ((data[offset + index].toLong() and 255L) shl (index * 8))
        }

    /**
     * Disc serial from SYSTEM.CNF BOOT2 path, e.g.
     * "cdrom0:\\SLUS_200.01;1" -> "SLUS-20001". Null when the disc
     * is compressed, unreadable, or carries no parseable serial.
     * Diagnostics/compatibility profiles only; never a load gate.
     */
    fun serial(file: File): String? {
        val config =
            try {
                RandomAccessFile(file, "r").use { inspectWithConfig(it.channel).second }
            } catch (_: IOException) {
                null
            } ?: return null
        val boot =
            Regex("(?im)^\\s*BOOT2\\s*=\\s*(\\S+)").find(config)?.groupValues?.get(1)
                ?: return null
        val match =
            Regex("([A-Z]{4})_(\\d{3})\\.(\\d{2})", RegexOption.IGNORE_CASE)
                .find(boot) ?: return null
        return "${match.groupValues[1].uppercase()}-${match.groupValues[2]}${match.groupValues[3]}"
    }

    private fun inspectWithConfig(channel: FileChannel): Pair<Result, String?> =
        try {
            val layouts = listOf(2048 to 0, 2352 to 16, 2352 to 24)
            var result: Pair<Result, String?> = Result.UNREADABLE to null
            for ((stride, offset) in layouts) {
                result = inspectLayoutWithConfig(channel, stride, offset)
                if (result.first != Result.UNREADABLE) break
            }
            result
        } catch (_: IOException) {
            Result.UNREADABLE to null
        }

    private fun inspectLayoutWithConfig(
        input: FileChannel,
        stride: Int,
        offset: Int,
    ): Pair<Result, String?> {
        val pvd = readSector(input, 16L, stride, offset) ?: return Result.UNREADABLE to null
        if (pvd[0].toInt() != 1 || String(pvd, 1, 5, Charsets.US_ASCII) != "CD001") {
            return Result.UNREADABLE to null
        }
        val root = u32(pvd, 158)
        val size = u32(pvd, 166)
        if (size !in 1..MAX_DIRECTORY.toLong()) return Result.UNREADABLE to null
        val sectors = (size + SECTOR - 1) / SECTOR
        for (index in 0 until sectors) {
            val block = readSector(input, root + index, stride, offset) ?: return Result.UNREADABLE to null
            var cursor = 0
            while (cursor < SECTOR) {
                val length = block[cursor].toInt() and 255
                if (length == 0) break
                if (length < 34 || cursor + length > SECTOR) return Result.UNREADABLE to null
                val nameLength = block[cursor + 32].toInt() and 255
                if (nameLength > length - 33) return Result.UNREADABLE to null
                val name = String(block, cursor + 33, nameLength, Charsets.US_ASCII)
                if (name.substringBefore(';').equals("SYSTEM.CNF", ignoreCase = true)) {
                    val extent = u32(block, cursor + 2)
                    val configSize = u32(block, cursor + 10)
                    if (configSize !in 1..MAX_CONFIG.toLong()) return Result.UNREADABLE to null
                    val config = ByteArray(configSize.toInt())
                    var copied = 0
                    while (copied < config.size) {
                        val data =
                            readSector(input, extent + copied / SECTOR, stride, offset)
                                ?: return Result.UNREADABLE to null
                        val count = minOf(SECTOR, config.size - copied)
                        data.copyInto(config, copied, 0, count)
                        copied += count
                    }
                    val configText = String(config, Charsets.US_ASCII)
                    return if (Regex("(?im)^\\s*BOOT2\\s*=").containsMatchIn(configText)) {
                        Result.PS2 to configText
                    } else {
                        Result.NOT_PS2 to configText
                    }
                }
                cursor += length
            }
        }
        return Result.NOT_PS2 to null
    }
}
