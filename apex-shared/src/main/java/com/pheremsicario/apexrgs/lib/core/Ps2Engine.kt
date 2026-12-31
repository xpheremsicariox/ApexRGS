package com.pheremsicario.apexrgs.lib.core

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

/** Private to the app. The game process verifies the approved build again before loading it. */
class Ps2Engine(directory: File) {
    // Exact hashes continue to support offline imports and installations made before signed updates.
    private val revisions =
        linkedMapOf(
            EngineBuild(34247000L, "d2e69515fcac40a754863e872d4c8f123e9986b6c6d1a80e1a1c4c559cfd1cea") to "643ee069",
            EngineBuild(34257624L, "ff396be78da8eeeabb01b87dc94f69b9066045c24ca3c130797a46970f034d64") to "d883613a",
            EngineBuild(34279576L, "6524e94f202aef8039c07647b26518a67df2af3fa44423f57af1df2e6b17fb00") to "dc50d418",
            EngineBuild(34278872L, "9474f2db834dee030c18606536d118a51e9adc5d99a18c84350027fb42fc5c7e") to "d248e5ad",
        )
    private val engine =
        VerifiedEngine(
            File(directory, "ps2/libarmsx2_libretro_android.so"),
            ARMSX2_CORE,
            revisions.keys,
        )

    data class Status(val installed: String?, val newerPinnedRevision: String?)

    fun status(): Status {
        val installed =
            try {
                engine.verifiedBuild()
            } catch (_: IOException) {
                null
            }
        val known = revisions[installed]
        return Status(
            known ?: installed?.sha256?.take(12),
            revisions.values.last().takeIf { known != null && known != it },
        )
    }

    fun verifiedFile(): File? = engine.verifiedFile()

    fun remove(): Boolean = engine.remove()

    fun install(
        input: InputStream,
        progress: (Int) -> Unit,
    ) = engine.importFile(input, progress)

    fun download(progress: (Int) -> Unit): Boolean {
        val proof = fetch("sig") { LibretroSignature.read(it) }
        return engine.updateSigned(proof, progress) { accept -> fetch("zip", accept) }
    }

    private fun <T> fetch(
        extension: String,
        accept: (InputStream) -> T,
    ): T {
        val url = URI("https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/$ARMSX2_CORE.$extension").toURL()
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = false
            if (connection.responseCode != 200) throw IOException("PS2 engine unavailable")
            return connection.inputStream.use(accept)
        } finally {
            connection.disconnect()
        }
    }

    class WrongVersion : IOException()
}

internal data class EngineBuild(
    val size: Long,
    val sha256: String,
)

internal class VerifiedEngine(
    private val target: File,
    private val entryName: String,
    private val builds: Set<EngineBuild>,
) {
    private val maxSize = builds.maxOf { it.size }
    private val signedLimit = 64L * 1024 * 1024

    private fun proofFor(build: EngineBuild): LibretroSignature? {
        if (entryName != ARMSX2_CORE) return null
        val file = File(target.parentFile, "${build.sha256}.sig")
        if (!file.isFile) return null
        return file.inputStream().use { LibretroSignature.read(it) }.takeIf { it.sha256 == build.sha256 }
    }

    private fun isArm64(file: File): Boolean {
        val header = ByteArray(20)
        if (file.length() < header.size) return false
        file.inputStream().use { java.io.DataInputStream(it).readFully(header) }
        // ELF64, little endian, shared object, EM_AARCH64.
        return header.copyOfRange(0, 7).toHexString() == "7f454c46020101" &&
            header.copyOfRange(16, 20).toHexString() == "0300b700"
    }

    private fun allowedSize(size: Long): Boolean = builds.any { it.size == size }

    fun verifiedFile(): File? = verifiedBuild()?.let { target }

    fun verifiedBuild(): EngineBuild? {
        if (!target.isFile) return null
        val size = target.length()
        if (!allowedSize(size) && (entryName != ARMSX2_CORE || size !in 20..signedLimit)) return null
        val digest = MessageDigest.getInstance("SHA-256")
        target.inputStream().buffered().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        val build = EngineBuild(size, digest.digest().toHexString())
        if (build in builds) return build
        return try {
            build.takeIf { isArm64(target) && proofFor(it) != null }
        } catch (_: IOException) {
            null
        }
    }

    fun remove(): Boolean {
        if (target.exists() && !target.delete()) return false
        if (entryName == ARMSX2_CORE) {
            val signatureName = Regex("[0-9a-f]{64}[.]sig")
            target.parentFile?.listFiles()?.filter { signatureName.matches(it.name) }?.forEach { it.delete() }
        }
        return true
    }

    fun importFile(
        input: InputStream,
        progress: (Int) -> Unit,
    ) {
        input.buffered().use { source ->
            // Android document providers may omit file names and MIME types.
            source.mark(4)
            val elf = source.read() == 0x7f && source.read() == 0x45 && source.read() == 0x4c && source.read() == 0x46
            source.reset()
            if (elf) {
                installVerified(source, maxSize, progress)
            } else {
                install(source, progress)
            }
        }
    }

    fun install(
        input: InputStream,
        progress: (Int) -> Unit,
    ) {
        installZip(input, progress, null)
    }

    fun updateSigned(
        proof: LibretroSignature,
        progress: (Int) -> Unit,
        download: ((InputStream) -> Boolean) -> Boolean,
    ): Boolean {
        if (entryName != ARMSX2_CORE) throw Ps2Engine.WrongVersion()
        val current = verifiedBuild()
        if (current != null) {
            if (current.sha256 == proof.sha256) return false
            val installedProof = if (current in builds) null else proofFor(current)
            if (installedProof != null && installedProof.timestamp >= proof.timestamp) return false
        }
        return download { installZip(it, progress, current, proof) }
    }

    private fun installZip(
        input: InputStream,
        progress: (Int) -> Unit,
        current: EngineBuild?,
        proof: LibretroSignature? = null,
    ): Boolean {
        ZipInputStream(input.buffered()).use { zip ->
            val entry = zip.nextEntry ?: throw Ps2Engine.WrongVersion()
            val declared = entry.size
            val limit = if (proof == null) maxSize else signedLimit
            if (entry.name != entryName || declared > limit || declared == 0L ||
                (proof == null && declared > 0 && !allowedSize(declared))
            ) {
                throw Ps2Engine.WrongVersion()
            }
            // Deflated entries can omit the size until their data descriptor is read.
            val bound = if (declared > 0) declared else limit
            return installVerified(zip, bound, progress, current, proof) { zip.nextEntry == null }
        }
    }

    private fun installVerified(
        source: InputStream,
        limit: Long,
        progress: (Int) -> Unit,
        current: EngineBuild? = null,
        proof: LibretroSignature? = null,
        complete: () -> Boolean = { true },
    ): Boolean {
        val directory = requireNotNull(target.parentFile)
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create engine directory")
        val temp = File.createTempFile("engine-", ".part", directory)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            temp.outputStream().use { output ->
                // Android requires dynamically loaded code to be read-only. Write through the open descriptor.
                if (!temp.setReadOnly()) throw IOException("Cannot protect engine file")
                val buffer = ByteArray(65536)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > limit) throw Ps2Engine.WrongVersion()
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                    progress((total * 100 / limit).toInt().coerceAtMost(99))
                }
                output.fd.sync()
            }
            val candidate = EngineBuild(total, digest.digest().toHexString())
            if (!complete()) throw Ps2Engine.WrongVersion()
            if (proof != null) {
                if (candidate.sha256 != proof.sha256 || !isArm64(temp)) throw Ps2Engine.WrongVersion()
                if (candidate !in builds) proof.persist(directory)
            } else if (candidate !in builds) {
                throw Ps2Engine.WrongVersion()
            }
            if (current != null && candidate in builds &&
                (current !in builds || builds.indexOf(candidate) <= builds.indexOf(current))
            ) {
                return false
            }
            if (!temp.renameTo(target)) throw IOException("Cannot install PS2 engine")
            progress(100)
            return true
        } finally {
            temp.delete()
        }
    }
}
