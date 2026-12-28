package com.pheremsicario.apexrgs.lib.library

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A bounded scanner probe. The native loader revalidates every segment before touching EE memory. */
internal object Ps2Homebrew {
    private const val HEADER_SIZE = 52
    private const val MAX_SIZE = 64L * 1024 * 1024

    val discExtensions = listOf("iso", "ciso", "cso", "zso", "chd", "cue")
    val extensions = listOf("elf") + discExtensions + "7z"

    // Only explicit PS2 paths qualify. Never probe a PS1 or PSP folder,
    // even if it contains a PS2 subfolder or a renamed executable.
    fun isCandidate(path: String?): Boolean {
        if (path == null || path.substringAfterLast('.', "").lowercase() !in extensions) return false
        var ps2 = false
        for (part in path.substringBeforeLast('/', "").split('/')) {
            when (part.substringAfterLast(':').trim().lowercase()) {
                "ps2", "playstation 2" -> ps2 = true
                "ps1", "psx", "playstation", "playstation 1", "psp", "playstation portable",
                "ps3", "playstation 3", "ps4", "playstation 4",
                -> return false
            }
        }
        return ps2
    }

    fun matches(
        stream: InputStream,
        size: Long,
    ): Boolean {
        // SAF may return zero when the length is unknown.
        if (size > MAX_SIZE || size in 1L until HEADER_SIZE.toLong()) return false
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        try {
            DataInputStream(stream).readFully(header.array())
        } catch (_: EOFException) {
            return false
        }
        val entry = header.getInt(24)
        val table = header.getInt(28)
        val count = header.getShort(44).toInt()
        return header.getInt(0) == 0x464c457f &&
            header.getInt(4) and 0xffffff == 0x010101 &&
            header.getInt(16) == 0x00080002 &&
            header.getInt(20) == 1 &&
            entry in 0 until 32 * 1024 * 1024 && entry % 4 == 0 &&
            header.getInt(36) and 0xff0000 == 0x920000 &&
            header.getInt(40) == 0x00200034 &&
            count in 1..128 && table >= HEADER_SIZE &&
            table + 32L * count <= if (size > 0) size else MAX_SIZE
    }
}
