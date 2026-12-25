package com.pheremsicario.apexrgs.lib.storage.local

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal object SevenZipArchive {
    fun <T> withArchive(
        directory: File,
        input: InputStream,
        action: (SevenZFile) -> T,
    ): T {
        val temporary = File.createTempFile("archive-", ".7z", directory)
        try {
            input.use { source ->
                temporary.outputStream().use { output ->
                    copyBounded(source, output, directory.usableSpace)
                }
            }
            // commons-compress 1.27 has no setMaxMemoryLimitKiB (added in 1.28);
            // its setMaxMemoryLimitKb divides the argument by 1024, so pass bytes
            // for a 64 MiB limit.
            return SevenZFile.builder().setFile(temporary).setMaxMemoryLimitKb(64 * 1024 * 1024).get().use(action)
        } finally {
            temporary.delete()
        }
    }

    fun copyBounded(
        input: InputStream,
        output: OutputStream,
        limit: Long,
    ): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return total
            total += count
            if (total > limit) throw IOException("Archive exceeds available space")
            output.write(buffer, 0, count)
        }
    }
}
