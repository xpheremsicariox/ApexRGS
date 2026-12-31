package com.pheremsicario.apexrgs.lib.backup

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import java.io.File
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
    private val progress: (Long) -> Unit = {},
) {
    data class Result(val files: Int, val skipped: Int, val bytes: Long, val checksum: String)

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
        ): Long {
            require(paths.size < 100000 && paths.add(path.lowercase()))
            val hash = MessageDigest.getInstance("SHA-256")
            var size = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(count > 0)
                size += count
                bytes += count
                require(bytes <= 512L * 1024 * 1024 * 1024)
                if (path.startsWith("settings/")) require(size <= 8L * 1024 * 1024)
                if (path.startsWith("bios/")) require(size <= 4L * 1024 * 1024)
                progress(bytes)
                hash.update(buffer, 0, count)
                output?.write(buffer, 0, count)
            }
            digest.update(path.toByteArray())
            digest.update(0.toByte())
            digest.update(hash.digest())
            return size
        }

        fun finish(skipped: Int) = Result(paths.size, skipped, bytes, digest.digest().toHexString())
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
        ZipOutputStream(output.buffered()).use { zip ->
            zip.setLevel(1)
            for ((name, directory) in roots) {
                if (!directory.exists()) continue
                val root = directory.canonicalFile
                root.walkTopDown()
                    .onEnter { it.canonicalFile == it && (it == root || !it.name.startsWith(".import-")) }
                    .onFail { _, error -> throw error }
                    .filter { it.isFile && it.canonicalFile == it }
                    .forEach { file ->
                        val path = name + "/" + file.relativeTo(root).invariantSeparatorsPath
                        require(destination(path) == file)
                        validate(path, file)
                        val length = file.length()
                        zip.putNextEntry(ZipEntry(prefix + path))
                        val copied = file.inputStream().use { inventory.transfer(path, it, zip) }
                        check(copied == length && file.length() == length)
                        zip.closeEntry()
                    }
            }
            val result = inventory.finish(0)
            zip.putNextEntry(ZipEntry(footer))
            zip.write(result.checksum.toByteArray())
            zip.closeEntry()
            return result
        }
    }

    fun verify(input: InputStream): Result = read(input, false)

    fun restore(input: InputStream): Result = read(input, true)

    private fun read(
        input: InputStream,
        restore: Boolean,
    ): Result {
        val inventory = Inventory()
        val staged = linkedMapOf<String, File>()
        val stageName = ".apex-restore-" + UUID.randomUUID()
        val directories = mutableSetOf<File>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = requireNotNull(zip.nextEntry)
                    if (entry.name == footer) break
                    require(entry.name.startsWith(prefix) && !entry.isDirectory)
                    val path = entry.name.removePrefix(prefix)
                    destination(path)
                    if (restore) {
                        val root = roots.getValue(path.substringBefore('/'))
                        val stage = File(requireNotNull(root.parentFile), stageName)
                        if (directories.add(stage)) check(stage.mkdirs())
                        val file = File(stage, staged.size.toString())
                        staged[path] = file
                        file.outputStream().use { inventory.transfer(path, zip, it) }
                        validate(path, file)
                    } else {
                        inventory.transfer(path, zip, null)
                    }
                }
                val result = inventory.finish(0)
                for (byte in result.checksum.toByteArray()) require(zip.read() == byte.toInt())
                require(zip.read() == -1 && zip.nextEntry == null)
                progress(result.bytes)
                if (!restore) return result
                return result.copy(skipped = publish(staged))
            }
        } finally {
            directories.forEach { it.deleteRecursively() }
        }
    }

    private fun publish(staged: Map<String, File>): Int {
        val created = mutableListOf<File>()
        try {
            for ((path, file) in staged) {
                val target = destination(path)
                val parent = requireNotNull(target.parentFile)
                check(parent.isDirectory || parent.mkdirs())
                if (target.isFile) continue
                check(target.createNewFile())
                created.add(target)
                check(file.renameTo(target))
            }
            return staged.size - created.size
        } catch (failure: Exception) {
            created.asReversed().forEach { it.delete() }
            throw failure
        }
    }
}
