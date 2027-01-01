package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.lib.storage.local.SevenZipArchive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

internal const val MAX_BIOS_BUNDLE = 128L * 1024 * 1024
private const val MAX_ENTRIES = 256

/** A picker may supply neither a useful filename nor a MIME type. Never write archive paths. */
internal fun importFirmwareBundle(
    system: File,
    catalog: List<Bios>,
    input: InputStream,
    manual: Boolean,
    timestamp: Long = System.currentTimeMillis(),
    checkActive: () -> Unit = {},
): Boolean =
    input.buffered().use { source ->
        source.mark(6)
        val header = List(6) { source.read() }
        source.reset()
        val zip = header.take(4) == listOf(80, 75, 3, 4)
        val seven = header == listOf(55, 122, 188, 175, 39, 28)
        if (!zip && !seven) return importKnownFirmware(system, catalog, source, manual, timestamp)

        var accepted = false
        var remaining = MAX_BIOS_BUNDLE
        val buffer = ByteArray(32768)

        fun visit(
            stream: InputStream,
            size: Long,
            directory: Boolean,
        ) {
            require(size in -1..remaining)
            val bytes = ByteArrayOutputStream()
            var total = 0L
            while (true) {
                checkActive()
                val count = stream.read(buffer)
                if (count < 0) break
                require(count > 0 && count <= remaining)
                remaining -= count
                total += count
                if (total <= MAX_FIRMWARE_BYTES) bytes.write(buffer, 0, count)
            }
            require(size == -1L || total == size)
            if (directory || total !in 1..MAX_FIRMWARE_BYTES.toLong()) return
            val data = bytes.toByteArray().inputStream()
            if (importKnownFirmware(system, catalog, data, manual, timestamp)) accepted = true
        }

        if (zip) {
            ZipInputStream(source).use { archive ->
                var entries = 0
                while (true) {
                    val entry = archive.nextEntry ?: break
                    require(++entries <= MAX_ENTRIES)
                    visit(archive, entry.size, entry.isDirectory)
                }
            }
        } else {
            SevenZipArchive.withArchive(system, source, MAX_BIOS_BUNDLE) { archive ->
                var entries = 0
                while (true) {
                    checkActive()
                    val entry = archive.nextEntry ?: break
                    require(++entries <= MAX_ENTRIES)
                    if (entry.isDirectory || !entry.hasStream()) continue
                    // Sequential reads also work with solid archives.
                    visit(
                        object : InputStream() {
                            override fun read(): Int = archive.read()

                            override fun read(
                                b: ByteArray,
                                off: Int,
                                len: Int,
                            ): Int = archive.read(b, off, len)
                        },
                        entry.size,
                        false,
                    )
                }
            }
        }
        accepted
    }
