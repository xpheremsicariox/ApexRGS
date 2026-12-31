package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.storage.local.SevenZipArchive
import java.io.Closeable
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Stage the selection off the scanner's path until the user approves any replacements. */
class RomImportBatch(
    private val system: GameSystem,
    private val root: File,
    private val checkActive: () -> Unit = {},
) : Closeable {
    private val directory = File(root, SystemFolders.folderName(system.id))
    private val staging = File(directory, ".import-" + UUID.randomUUID())
    private val files = linkedMapOf<String, File>()
    private val playStation = RomFamily.forSystem(system.id) == RomFamily.PLAYSTATION
    private val buffer = ByteArray(128 * 1024)
    private var keepBackups = false

    init {
        require(RomImport.ownsFile(root, directory))
        if (!staging.mkdirs()) throw IOException("Could not stage ROM import")
    }

    val conflicts: List<String>
        get() = files.keys.filter { File(directory, it).exists() }

    fun add(
        name: String,
        source: InputStream,
    ) {
        val safeName = RomImport.safeFileName(name)
        require(RomImport.isAllowed(system, safeName))
        val extension = safeName.substringAfterLast('.').lowercase()
        val before = files.size
        val input =
            object : FilterInputStream(source) {
                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int {
                    checkActive()
                    return super.read(b, off, len)
                }
            }
        val arcade = system.id == SystemID.FBNEO || system.id == SystemID.MAME2003PLUS
        when {
            arcade && extension == "zip" -> stage(safeName, input, MAX_EXPANDED)
            arcade && extension == "7z" -> arcadeZip(safeName.substringBeforeLast('.'), input)
            extension == "zip" -> unzip(input)
            extension == "7z" -> un7z(input)
            else -> stage(safeName, input, Long.MAX_VALUE)
        }
        require(files.size > before) { "No supported game files" }
    }

    // Extract only game files, never archive paths. Reject ambiguous flattened tracks.
    private fun gameEntry(path: String): String? {
        val parts = path.replace('\\', '/').split('/')
        require(!path.startsWith('/') && ".." !in parts)
        if (parts.any { it.startsWith(".") || it == "__MACOSX" }) return null
        val name = RomImport.safeFileName(path)
        if (name.substringAfterLast('.').lowercase() in setOf("zip", "7z")) return null
        return name.takeIf { RomImport.isAllowed(system, it) }
    }

    private fun unzip(input: InputStream) {
        ZipInputStream(input.buffered()).use { zip ->
            var remaining = MAX_EXPANDED
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                require(++entries <= MAX_ENTRIES)
                val name = if (entry.isDirectory) null else gameEntry(entry.name)
                // Consume ignored entries under the same limit, including unknown-size streams.
                remaining -= stage(name, zip, remaining)
            }
        }
    }

    private fun un7z(input: InputStream) {
        SevenZipArchive.withArchive(staging, input) { archive ->
            var remaining = MAX_EXPANDED
            var entries = 0
            for (entry in archive.entries) {
                checkActive()
                require(++entries <= MAX_ENTRIES && entry.size in 0..remaining)
                remaining -= entry.size
                if (entry.isDirectory || !entry.hasStream()) continue
                val name = gameEntry(entry.name) ?: continue
                archive.getInputStream(entry).use { require(stage(name, it, entry.size) == entry.size) }
            }
        }
    }

    // Arcade cores identify a complete set by the ZIP filename. Keep its chip files together.
    private fun arcadeZip(
        base: String,
        input: InputStream,
    ) {
        SevenZipArchive.withArchive(staging, input) { archive ->
            val entries = archive.entries.filter { !it.isDirectory && it.hasStream() }
            require(entries.size in 1..MAX_ENTRIES)
            val packaged = entries.all { it.name.endsWith(".zip", true) }
            var remaining = MAX_EXPANDED
            val output = if (packaged) null else ZipOutputStream(output("$base.zip").outputStream().buffered())
            output.use { zip ->
                for (entry in entries) {
                    checkActive()
                    require(entry.size in 1..remaining)
                    remaining -= entry.size
                    val path = entry.name.replace('\\', '/')
                    require(!path.startsWith('/') && ".." !in path.split('/') && path.none { it.isISOControl() })
                    archive.getInputStream(entry).use { stream ->
                        if (zip == null) {
                            require(stage(RomImport.safeFileName(path), stream, entry.size) == entry.size)
                        } else {
                            require(!path.endsWith(".zip", true))
                            zip.putNextEntry(ZipEntry(path))
                            var written = 0L
                            while (true) {
                                checkActive()
                                val count = stream.read(buffer)
                                if (count < 0) break
                                written += count
                                require(written <= entry.size)
                                zip.write(buffer, 0, count)
                            }
                            require(written == entry.size)
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
    }

    private fun output(name: String): File {
        require(name.isNotBlank() && !name.startsWith('.') && name.none { it.isISOControl() || it == '"' })
        require(files.keys.none { it.equals(name, ignoreCase = true) })
        return File(staging, name).also { files[name] = it }
    }

    private fun stage(
        name: String?,
        source: InputStream,
        limit: Long,
    ): Long {
        val file = name?.let(::output)
        var total = 0L
        file?.outputStream().use { sink ->
            while (true) {
                checkActive()
                val size = source.read(buffer)
                if (size < 0) break
                total += size
                require(total <= limit)
                sink?.write(buffer, 0, size)
            }
        }
        if (file != null) {
            require(total > 0)
            if (playStation && file.extension.equals("raw", true)) normalizeRaw(file)
        }
        return total
    }

    /** Only accept ISO9660 data sectors. A raw CD track needs a cue for the existing disc reader. */
    private fun normalizeRaw(file: File) {
        val base = file.nameWithoutExtension
        val mode =
            RandomAccessFile(file, "r").use { image ->
                fun matches(
                    sector: Int,
                    offset: Int,
                ): Boolean {
                    if (image.length() % sector != 0L || image.length() < 17L * sector) return false
                    image.seek(16L * sector + offset)
                    val header = ByteArray(7)
                    image.readFully(header)
                    return header.contentEquals(byteArrayOf(1, 67, 68, 48, 48, 49, 1))
                }
                when {
                    matches(2048, 0) -> null
                    system.id == SystemID.PSP -> throw IOException("PSP needs 2048-byte sectors")
                    matches(2352, 16) -> "MODE1/2352"
                    matches(2352, 24) -> "MODE2/2352"
                    else -> throw IOException("Unknown raw disc layout")
                }
            }
        files.remove(file.name)
        val image = output(if (mode == null) "$base.iso" else "$base.bin")
        if (!file.renameTo(image)) throw IOException("Cannot prepare disc")
        if (mode != null) {
            output("$base.cue").writeText("FILE \"${image.name}\" BINARY\n  TRACK 01 $mode\n    INDEX 01 00:00:00\n")
        }
    }

    /** Refuse any new collision after confirmation. Roll back a failed multi-file install. */
    fun install(approved: Set<String> = emptySet()) =
        synchronized(RomImport) {
            require(files.isNotEmpty() && conflicts.toSet() == approved)
            val backups = mutableMapOf<File, File>()
            val published = mutableListOf<File>()
            try {
                for ((name, staged) in files) {
                    val target = File(directory, name)
                    require(RomImport.ownsFile(directory, target))
                    if (target.exists()) {
                        require(name in approved && target.isFile)
                        val backup = File(staging, ".previous-" + backups.size)
                        if (!target.renameTo(backup)) throw IOException("Cannot back up game")
                        backups[target] = backup
                    }
                    if (!staged.renameTo(target)) throw IOException("Cannot install game")
                    published += target
                }
            } catch (e: Exception) {
                for (target in published) target.delete()
                for ((target, backup) in backups) {
                    if (!backup.renameTo(target)) keepBackups = true
                }
                throw e
            }
        }

    override fun close() {
        if (!keepBackups) staging.deleteRecursively()
    }

    private companion object {
        const val MAX_ENTRIES = 512
        const val MAX_EXPANDED = 16L * 1024 * 1024 * 1024
    }
}
