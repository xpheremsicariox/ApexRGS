package com.pheremsicario.apexrgs.lib.game

import java.io.File
import java.io.RandomAccessFile

internal object NativeCoreHeader {
    fun matches(
        file: File,
        abi: String,
    ): Boolean =
        runCatching {
            if (!file.isFile || file.length() < 64) return false
            RandomAccessFile(file, "r").use { input ->
                val header = ByteArray(20)
                input.readFully(header)
                if (!matches(header, abi)) return false
                val minimumSize = if (header[4].toInt() == 2) 64L else 52L
                if (input.length() < minimumSize) return false
                input.seek(20)
                input.readInt() == 0x01000000
            }
        }.getOrDefault(false)

    fun matches(
        header: ByteArray,
        abi: String,
    ): Boolean {
        val expected =
            when (abi) {
                "arm64-v8a" -> 2 to 183
                "armeabi-v7a" -> 1 to 40
                "x86_64" -> 2 to 62
                "x86" -> 1 to 3
                else -> return false
            }
        if (header.size < 20) return false
        val machine = (header[18].toInt() and 255) or ((header[19].toInt() and 255) shl 8)
        return header.copyOfRange(0, 4).contentEquals(byteArrayOf(0x7f, 0x45, 0x4c, 0x46)) &&
            header[4].toInt() == expected.first && header[5].toInt() == 1 &&
            header[6].toInt() == 1 && header[16].toInt() == 3 && header[17].toInt() == 0 && machine == expected.second
    }
}
