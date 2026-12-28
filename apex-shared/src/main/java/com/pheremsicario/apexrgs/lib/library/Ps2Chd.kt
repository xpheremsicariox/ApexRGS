package com.pheremsicario.apexrgs.lib.library

import android.os.ParcelFileDescriptor
import java.io.FileInputStream

/** Read the selected file descriptor only. No paths or parent CHDs are opened. */
internal object Ps2Chd {
    private external fun open(
        fd: Int,
        geometry: LongArray,
    ): Long

    private external fun read(
        handle: Long,
        block: Int,
        buffer: ByteArray,
    ): Boolean

    private external fun close(handle: Long)

    fun inspect(
        input: FileInputStream,
        probe: (Ps2Image) -> Ps2Iso.Disc,
    ): Ps2Iso.Disc {
        try {
            System.loadLibrary("apexchd")
        } catch (_: UnsatisfiedLinkError) {
            throw Ps2Iso.Invalid("CHD reader unavailable on this device")
        }
        val info = LongArray(3)
        val handle = ParcelFileDescriptor.dup(input.fd).use { open(it.fd, info) }
        if (handle == 0L) throw Ps2Iso.Invalid("Invalid or unsupported CHD")
        try {
            val hunk = ByteArray(info[1].toInt())
            var current = -1

            fun bytes(
                pos: Long,
                count: Int,
            ): ByteArray {
                val block = (pos / hunk.size).toInt()
                val start = (pos % hunk.size).toInt()
                if (current != block) {
                    if (!read(handle, block, hunk)) throw Ps2Iso.Invalid("Cannot read CHD block")
                    current = block
                }
                return hunk.copyOfRange(start, start + count)
            }
            val stride = info[2].toInt()
            val skip =
                when (stride) {
                    2048 -> 0
                    2352, 2448 -> if (bytes(15, 1).single().toInt() == 1) 16 else 24
                    else -> throw Ps2Iso.Invalid("Unsupported CHD sector size")
                }
            return probe(Ps2Image.sectors(info[0], stride, skip, ::bytes))
        } finally {
            close(handle)
        }
    }
}
