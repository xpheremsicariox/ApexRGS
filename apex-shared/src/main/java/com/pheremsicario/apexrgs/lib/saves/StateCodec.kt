package com.pheremsicario.apexrgs.lib.saves

import android.util.AtomicFile
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipException

/** The emulator needs one contiguous byte array. Avoid growing and copying a second state-sized buffer. */
internal object StateCodec {
    private const val BUFFER_SIZE = 32 * 1024

    fun read(
        file: FileInputStream,
        maxBytes: Long = Runtime.getRuntime().maxMemory(),
    ): ByteArray {
        val channel = file.channel
        val length = channel.size()
        val gzip = file.read() == 0x1f && file.read() == 0x8b
        val size =
            if (gzip) {
                // Our writer emits a single gzip member. Its final four bytes are unsigned ISIZE.
                if (length < 18) throw ZipException("Truncated gzip state")
                channel.position(length - 4)
                val trailer = ByteArray(4)
                DataInputStream(file).readFully(trailer)
                ByteBuffer.wrap(trailer).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
            } else {
                length
            }
        channel.position(0)
        if (size !in 1..minOf(maxBytes, Int.MAX_VALUE.toLong() - 8)) throw ZipException("Invalid state size")
        // Even maximum-length DEFLATE matches need at least two bits for 258 bytes.
        if (gzip && size > length * 1032L) throw ZipException("Impossible gzip state size")

        val stream = if (gzip) GZIPInputStream(file, BUFFER_SIZE) else file
        return DataInputStream(stream).use { input ->
            val data =
                try {
                    ByteArray(size.toInt())
                } catch (e: OutOfMemoryError) {
                    // A fragmented heap may not have enough contiguous space even below maxMemory.
                    throw StateMemoryException(e)
                }
            input.readFully(data)
            // Force gzip trailer and checksum validation even when the destination is exactly full.
            if (input.read() != -1) throw ZipException("State exceeds declared size")
            data
        }
    }

    fun write(
        output: OutputStream,
        data: ByteArray,
        fast: Boolean,
    ) {
        // Finish gzip but leave the descriptor open for AtomicFile to sync and commit.
        val wrapper =
            object : FilterOutputStream(output) {
                override fun close() = flush()

                override fun write(
                    buffer: ByteArray,
                    offset: Int,
                    length: Int,
                ) = out.write(buffer, offset, length)
            }
        val gzip =
            object : GZIPOutputStream(wrapper, BUFFER_SIZE) {
                init {
                    if (fast) def.setLevel(Deflater.BEST_SPEED)
                }
            }
        gzip.use { it.write(data) }
    }
}

private class StateMemoryException(cause: OutOfMemoryError) : Exception("Not enough memory for the save state", cause)

/** Finish compression without closing the descriptor before AtomicFile can commit it. */
internal fun File.writeBytesCompressedAtomic(
    array: ByteArray,
    fast: Boolean = false,
) {
    val atomicFile = AtomicFile(this)
    val outputStream = atomicFile.startWrite()
    try {
        StateCodec.write(outputStream, array, fast)
        outputStream.fd.sync()
        atomicFile.finishWrite(outputStream)
    } catch (e: Throwable) {
        atomicFile.failWrite(outputStream)
        throw e
    }
}

/** Read bytes using AtomicFile. If the file is compressed with GZIP the uncompressed data is returned. */
internal fun File.readBytesUncompressedAtomic(): ByteArray {
    val atomicFile = AtomicFile(this)
    return atomicFile.openRead().use { input ->
        StateCodec.read(input)
    }
}
