package com.pheremsicario.apexrgs.lib.backup

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.storage.ArchiveSafety
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Streaming ZIP. Only the app supplies destination roots. No files are published before the final digest matches. */
class TransferArchive(
    private val roots: Map<String, File>,
    private val validate: (String, File) -> Unit = { _, _ -> },
    private val checkActive: () -> Unit = {},
    private val progress: (Long) -> Unit = {},
) {
    data class Result(
        val files: Int,
        val skipped: Int,
        val bytes: Long,
        val checksum: String,
        val omittedGames: Int = 0,
        val blocked: Int = 0,
    )

    class NoSpace : IOException()

    class InvalidBackup : IllegalArgumentException()

    var step: String = "Opening backup"
        private set

    // Bound writes on both app volumes even for streaming ZIP entries with no declared size.
    internal var availableBytes: (File) -> Long = { it.usableSpace }
    private var checkAt = 0L

    private val buffer = ByteArray(128 * 1024)
    private val prefix = "ApexRGS-v1/"
    private val footer = "ApexRGS-complete.sha256"

    private inner class Inventory {
        val paths = mutableSetOf<String>()
        val digest = MessageDigest.getInstance("SHA-256")
        var bytes = 0L

        fun transfer(
            path: String,
            input: InputStream,
            output: OutputStream?,
            staging: File? = null,
        ): Long {
            require(paths.size < 100000 && paths.add(path.lowercase()))
            val hash = MessageDigest.getInstance("SHA-256")
            var size = 0L
            while (true) {
                checkActive()
                val count = input.read(buffer)
                if (count < 0) break
                require(count > 0)
                size += count
                bytes += count
                require(bytes <= 512L * 1024 * 1024 * 1024)
                if (path.startsWith("settings/")) require(size <= 8L * 1024 * 1024)
                if (path.startsWith("bios/")) require(size <= 4L * 1024 * 1024)
                if (staging != null && (size == count.toLong() || bytes >= checkAt)) {
                    val available = availableBytes(staging)
                    if (available < 8L * 1024 * 1024 + count) throw NoSpace()
                    checkAt = bytes + 4L * 1024 * 1024
                }
                progress(bytes)
                hash.update(buffer, 0, count)
                output?.write(buffer, 0, count)
            }
            digest.update(path.toByteArray())
            digest.update(0.toByte())
            digest.update(hash.digest())
            return size
        }

        fun finish(
            skipped: Int,
            blocked: Int = 0,
        ) = Result(paths.size, skipped, bytes, digest.digest().toHexString(), blocked = blocked)
    }

    private fun destination(path: String): File {
        val parts = path.split('/')
        require(path.length <= 2048 && parts.size in 2..32 && path.none { it == '\\' || it.isISOControl() })
        require(parts.none { it.isBlank() || it == "." || it == ".." })
        val root = requireNotNull(roots[parts.first()]).canonicalFile
        val target = File(root, path.substringAfter('/'))
        require(target.canonicalFile == target && target.path.startsWith(root.path + File.separator))
        return target
    }

    fun write(output: OutputStream): Result {
        val inventory = Inventory()
        var blocked = 0
        ZipOutputStream(output.buffered()).use { zip ->
            zip.setLevel(1)
            for ((name, directory) in roots) {
                if (!directory.exists()) continue
                val root = directory.canonicalFile
                root
                    .walkTopDown()
                    .onEnter { it.canonicalFile == it && (it == root || !it.name.startsWith(".import-")) }
                    .onFail { _, error -> throw error }
                    .filter { it.isFile && it.canonicalFile == it }
                    .forEach { file ->
                        checkActive()
                        val path = name + "/" + file.relativeTo(root).invariantSeparatorsPath
                        require(destination(path) == file)
                        // Executables/scripts never ride along in a backup.
                        if (ArchiveSafety.isHarmful(path)) {
                            blocked++
                            return@forEach
                        }
                        validate(path, file)
                        val length = file.length()
                        zip.putNextEntry(ZipEntry(prefix + path))
                        val copied = file.inputStream().use { inventory.transfer(path, it, zip) }
                        check(copied == length && file.length() == length)
                        zip.closeEntry()
                    }
            }
            val result = inventory.finish(0, blocked)
            zip.putNextEntry(ZipEntry(footer))
            zip.write(result.checksum.toByteArray())
            zip.closeEntry()
            return result
        }
    }

    fun verify(input: InputStream): Result = read(input, false)

    fun restore(
        input: InputStream,
        includeGames: Boolean = true,
    ): Result = read(input, true, includeGames)

    private fun read(
        input: InputStream,
        restore: Boolean,
        includeGames: Boolean = true,
    ): Result {
        val inventory = Inventory()
        step = "Opening ApexRGS ZIP"
        var skipped = 0
        var blocked = 0
        var omittedGames = 0
        val staged = linkedMapOf<String, File>()
        val stageName = ".apex-restore-" + UUID.randomUUID()
        val directories = mutableSetOf<File>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    checkActive()
                    val entry = zip.nextEntry ?: throw InvalidBackup()
                    if (entry.name == footer) break
                    if (!entry.name.startsWith(prefix) || entry.isDirectory) throw InvalidBackup()
                    val path = entry.name.removePrefix(prefix)
                    val target = destination(path)
                    val group = path.substringBefore('/')
                    step = "Checking $group"
                    // Harmful or bomb-shaped entries are hashed for the digest
                    // check but never staged or published.
                    val bomb =
                        entry.size > 0 &&
                            entry.compressedSize > 0 &&
                            ArchiveSafety.exceedsRatio(entry.size, entry.compressedSize)
                    if (ArchiveSafety.isHarmful(path) || bomb) {
                        blocked++
                        inventory.transfer(path, zip, null)
                        continue
                    }
                    // Still hash every skipped byte. No existing file or omitted game needs a second copy.
                    val omit = !includeGames && group == "roms"
                    if (!restore || omit || target.isFile) {
                        if (omit) {
                            omittedGames++
                        } else if (restore) {
                            skipped++
                        }
                        val size = inventory.transfer(path, zip, null)
                        if (entry.compressedSize > 0 &&
                            ArchiveSafety.exceedsRatio(size, entry.compressedSize)
                        ) {
                            blocked++
                            if (omit) {
                                omittedGames--
                            } else if (restore) {
                                skipped--
                            }
                        }
                    } else {
                        val root = roots.getValue(group)
                        val stage = File(requireNotNull(root.parentFile), stageName)
                        if (directories.add(stage)) check(stage.mkdirs())
                        val file = File(stage, staged.size.toString())
                        staged[path] = file
                        step = "Unpacking $group"
                        val size = file.outputStream().use { inventory.transfer(path, zip, it, stage) }
                        // Sizes unknown in the local header are known once read.
                        if (entry.compressedSize > 0 &&
                            ArchiveSafety.exceedsRatio(size, entry.compressedSize)
                        ) {
                            staged.remove(path)
                            file.delete()
                            blocked++
                            continue
                        }
                        step = "Validating $group"
                        validate(path, file)
                    }
                }
                step = "Verifying backup"
                val result = inventory.finish(0, blocked)
                for (byte in result.checksum.toByteArray()) {
                    checkActive()
                    if (zip.read() != byte.toInt()) throw InvalidBackup()
                }
                if (zip.read() != -1 || zip.nextEntry != null) throw InvalidBackup()
                progress(result.bytes)
                if (!restore) return result
                return result.copy(skipped = skipped + publish(staged), omittedGames = omittedGames)
            }
        } finally {
            directories.forEach { it.deleteRecursively() }
        }
    }

    private fun publish(staged: Map<String, File>): Int {
        val created = mutableListOf<File>()
        try {
            for ((path, file) in staged) {
                checkActive()
                step = "Installing ${path.substringBefore('/')}"
                val target = destination(path)
                val parent = requireNotNull(target.parentFile)
                check(parent.isDirectory || parent.mkdirs())
                if (target.isFile) continue
                val stagedSize = file.length()
                check(target.createNewFile())
                created.add(target)
                if (!file.renameTo(target)) {
                    // Some Android storage providers refuse a rename onto our reserved empty file.
                    file.inputStream().use { source ->
                        target.outputStream().use { output ->
                            check(source.copyTo(output, buffer.size) == stagedSize)
                            output.fd.sync()
                        }
                    }
                    check(file.delete())
                }
                // Published bytes must match what was staged and digested.
                check(target.length() == stagedSize) { "Restored file size mismatch: $path" }
            }
            return staged.size - created.size
        } catch (failure: Exception) {
            created.asReversed().forEach { it.delete() }
            throw failure
        }
    }
}
