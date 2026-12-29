package com.pheremsicario.apexrgs.lib.core

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

/** Private to the app. The game process verifies the approved build again before loading it. */
class Ps2Engine(directory: File) {
    private val engine =
        VerifiedEngine(
            File(directory, "ps2/libarmsx2_libretro_android.so"),
            "armsx2_libretro_android.so",
            setOf(
                // Keep previously installed engines and offline backups usable.
                EngineBuild(34247000L, "d2e69515fcac40a754863e872d4c8f123e9986b6c6d1a80e1a1c4c559cfd1cea"),
                EngineBuild(34257624L, "ff396be78da8eeeabb01b87dc94f69b9066045c24ca3c130797a46970f034d64"),
            ),
        )

    fun verifiedFile(): File? = engine.verifiedFile()

    fun remove(): Boolean = engine.remove()

    fun install(
        input: InputStream,
        progress: (Int) -> Unit,
    ) = engine.install(input, progress)

    fun download(progress: (Int) -> Unit) {
        val url = URL("https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/armsx2_libretro_android.so.zip")
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = false
            if (connection.responseCode != 200) throw IOException("PS2 engine unavailable")
            install(connection.inputStream, progress)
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

    private fun allowedSize(size: Long): Boolean = builds.any { it.size == size }

    private fun approved(
        size: Long,
        digest: MessageDigest,
    ): Boolean = EngineBuild(size, digest.digest().toHexString()) in builds

    fun verifiedFile(): File? {
        if (!target.isFile) return null
        val size = target.length()
        if (!allowedSize(size)) return null
        val digest = MessageDigest.getInstance("SHA-256")
        target.inputStream().buffered().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return target.takeIf { approved(size, digest) }
    }

    fun remove(): Boolean = !target.exists() || target.delete()

    fun install(
        input: InputStream,
        progress: (Int) -> Unit,
    ) {
        ZipInputStream(input.buffered()).use { zip ->
            val entry = zip.nextEntry ?: throw Ps2Engine.WrongVersion()
            val declared = entry.size
            if (entry.name != entryName || (declared >= 0 && !allowedSize(declared))) throw Ps2Engine.WrongVersion()
            // Deflated entries can omit the size until their data descriptor is read.
            val limit = if (declared >= 0) declared else maxSize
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
                        val count = zip.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > limit) throw Ps2Engine.WrongVersion()
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        progress((total * 100 / limit).toInt().coerceAtMost(99))
                    }
                    output.fd.sync()
                }
                if (!approved(total, digest) || zip.nextEntry != null) {
                    throw Ps2Engine.WrongVersion()
                }
                progress(100)
                if (!temp.renameTo(target)) throw IOException("Cannot install PS2 engine")
            } finally {
                temp.delete()
            }
        }
    }
}
