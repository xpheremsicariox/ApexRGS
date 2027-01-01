package com.pheremsicario.apexrgs.lib.storage.local

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal object SevenZipArchive {
    fun <T> withArchive(
        directory: File,
        input: InputStream,
        maxBytes: Long = Long.MAX_VALUE,
        sourceSize: Long? = null,
        onCopy: (Long) -> Unit = {},
        action: (SevenZFile) -> T,
    ): T {
        // In commons-compress 1.27 setMaxMemoryLimitKb divides by 1024, so pass bytes for 64 MiB.
        val builder = SevenZFile.builder().setMaxMemoryLimitKb(64 * 1024 * 1024)
        // Avoid a second, potentially multi-GB copy for whole local files. Providers can also
        // return pipes or slices of other files, which must be read through the supplied stream.
        if (input is FileInputStream && sourceSize != null && sourceSize in 1..maxBytes) {
            val channel =
                runCatching {
                    input.channel.takeIf { it.position() == 0L && it.size() == sourceSize }
                }.getOrNull()
            if (channel != null) return builder.setSeekableByteChannel(channel).get().use(action)
        }
        val temporary = File.createTempFile("archive-", ".7z", directory)
        try {
            input.use { source ->
                temporary.outputStream().use { output ->
                    copyBounded(source, output, minOf(directory.usableSpace, maxBytes), onCopy)
                }
            }
            return builder.setFile(temporary).get().use(action)
        } finally {
            temporary.delete()
        }
    }

    fun copyBounded(
        input: InputStream,
        output: OutputStream,
        limit: Long,
        onCopy: (Long) -> Unit = {},
    ): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return total
            if (count == 0) throw IOException("Archive read made no progress")
            total += count
            if (total > limit) throw IOException("Archive exceeds available space")
            output.write(buffer, 0, count)
            onCopy(total)
        }
    }
}
