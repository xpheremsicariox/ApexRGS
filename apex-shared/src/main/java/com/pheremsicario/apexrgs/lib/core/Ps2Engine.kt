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
            34247000L,
            "d2e69515fcac40a754863e872d4c8f123e9986b6c6d1a80e1a1c4c559cfd1cea",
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

internal class VerifiedEngine(
    private val target: File,
    private val entryName: String,
    private val size: Long,
    private val sha256: String,
) {
    fun verifiedFile(): File? {
        if (!target.isFile || target.length() != size) return null
        val digest = MessageDigest.getInstance("SHA-256")
        target.inputStream().buffered().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return target.takeIf { digest.digest().toHexString() == sha256 }
    }

    fun remove(): Boolean = !target.exists() || target.delete()

    fun install(
        input: InputStream,
        progress: (Int) -> Unit,
    ) {
        ZipInputStream(input.buffered()).use { zip ->
            val entry = zip.nextEntry ?: throw Ps2Engine.WrongVersion()
            if (entry.name != entryName || (entry.size >= 0 && entry.size != size)) throw Ps2Engine.WrongVersion()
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
                        if (total > size) throw Ps2Engine.WrongVersion()
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        progress((total * 100 / size).toInt())
                    }
                    output.fd.sync()
                }
                if (total != size || digest.digest().toHexString() != sha256 || zip.nextEntry != null) {
                    throw Ps2Engine.WrongVersion()
                }
                if (!temp.renameTo(target)) throw IOException("Cannot install PS2 engine")
            } finally {
                temp.delete()
            }
        }
    }
}
