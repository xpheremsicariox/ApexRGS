package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.lib.storage.ArchiveSafety
import com.pheremsicario.apexrgs.lib.storage.ImportReport
import com.pheremsicario.apexrgs.lib.storage.local.SevenZipArchive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

internal const val MAX_BIOS_BUNDLE = 128L * 1024 * 1024
private const val MAX_ENTRIES = 256
private const val WINDOWS_REPARSE_POINT = 0x400

/** A picker may supply neither a useful filename nor a MIME type. Never write archive paths. */
internal fun importFirmwareBundle(
    system: File,
    catalog: List<Bios>,
    input: InputStream,
    manual: Boolean,
    timestamp: Long = System.currentTimeMillis(),
    checkActive: () -> Unit = {},
): Boolean = importFirmwareBundleReport(system, catalog, input, manual, timestamp, checkActive).keptCount > 0

/**
 * Same import, with plain accounting: kept BIOS files, unnecessary
 * entries removed, harmful/escaping entries blocked. A blocked entry
 * never fails the bundle while a real BIOS file is present.
 */
internal fun importFirmwareBundleReport(
    system: File,
    catalog: List<Bios>,
    input: InputStream,
    manual: Boolean,
    timestamp: Long = System.currentTimeMillis(),
    checkActive: () -> Unit = {},
    onProgress: (Long) -> Unit = {},
): ImportReport =
    input.buffered().use { source ->
        source.mark(6)
        val header = List(6) { source.read() }
        source.reset()
        val zip = header.take(4) == listOf(80, 75, 3, 4)
        val seven = header == listOf(55, 122, 188, 175, 39, 28)
        val kept = mutableListOf<String>()
        val removed = mutableListOf<String>()
        val blocked = mutableListOf<String>()
        if (!zip && !seven) {
            val accepted = importKnownFirmware(system, catalog, source, manual, timestamp)
            if (accepted) kept += "firmware" else removed += "firmware"
            return ImportReport(kept, removed, blocked)
        }

        var remaining = MAX_BIOS_BUNDLE
        var processed = 0L
        val buffer = ByteArray(32768)

        // Chunked skip: oversized/harmful entries are never buffered whole,
        // and cancellation is checked between chunks.
        fun discard(
            stream: InputStream,
            size: Long,
        ) {
            require(size in -1..remaining)
            var total = 0L
            while (true) {
                checkActive()
                val count = stream.read(buffer)
                if (count < 0) break
                require(count > 0 && count <= remaining)
                remaining -= count
                total += count
                processed += count
                onProgress(processed)
            }
            require(size == -1L || total == size)
        }

        fun visit(
            name: String,
            stream: InputStream,
            size: Long,
            directory: Boolean,
            symlink: Boolean = false,
        ) {
            if (directory) {
                discard(stream, size)
                return
            }
            if (symlink || ArchiveSafety.hasUnsafePath(name) || ArchiveSafety.isHarmful(name)) {
                blocked += name
                discard(stream, size)
                return
            }
            if (size > MAX_FIRMWARE_BYTES) {
                removed += name
                discard(stream, size)
                return
            }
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
                processed += count
                onProgress(processed)
                if (total <= MAX_FIRMWARE_BYTES) bytes.write(buffer, 0, count)
            }
            require(size == -1L || total == size)
            if (total !in 1..MAX_FIRMWARE_BYTES.toLong()) {
                removed += name
                return
            }
            val data = bytes.toByteArray().inputStream()
            if (importKnownFirmware(system, catalog, data, manual, timestamp)) {
                kept += name
            } else {
                removed += name
            }
        }

        if (zip) {
            ZipInputStream(source).use { archive ->
                var entries = 0
                while (true) {
                    checkActive()
                    val entry = archive.nextEntry ?: break
                    require(++entries <= MAX_ENTRIES)
                    visit(entry.name, archive, entry.size, entry.isDirectory)
                }
            }
        } else {
            SevenZipArchive.withArchive(
                system,
                source,
                MAX_BIOS_BUNDLE,
                onCopy = { bytes ->
                    checkActive()
                    processed = bytes
                    onProgress(processed)
                },
            ) { archive ->
                var entries = 0
                while (true) {
                    checkActive()
                    val entry = archive.nextEntry ?: break
                    require(++entries <= MAX_ENTRIES)
                    if (entry.isDirectory || !entry.hasStream()) continue
                    // Sequential reads also work with solid archives.
                    visit(
                        entry.name,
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
                        symlink =
                            entry.hasWindowsAttributes &&
                                entry.windowsAttributes and WINDOWS_REPARSE_POINT != 0,
                    )
                }
            }
        }
        ImportReport(kept, removed, blocked)
    }
