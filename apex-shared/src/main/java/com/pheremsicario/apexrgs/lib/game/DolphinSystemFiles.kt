package com.pheremsicario.apexrgs.lib.game

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

internal object DolphinSystemFiles {
    fun prepare(
        context: Context,
        systemDirectory: File,
    ) {
        val root = File(systemDirectory, "dolphin-emu")
        check(root.mkdirs() || root.isDirectory)
        val target = File(root, "Sys")
        val stamp = File(root, ".apexroid-sys-version")
        val version = context.assets.open("dolphin-sys.sha256").bufferedReader().use { it.readText().trim() }
        if (target.isDirectory && File(target, "GameSettings").isDirectory && stamp.isFile) {
            if (stamp.readText() == version) return
        }

        val staging = File(root, ".apexroid-sys-stage")
        staging.deleteRecursively()
        check(staging.mkdirs())
        try {
            ZipInputStream(context.assets.open("dolphin-sys.zip")).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val destination = File(staging, entry.name).canonicalFile
                    if (!destination.path.startsWith(staging.canonicalPath + File.separator)) {
                        throw IOException("Invalid Dolphin asset path")
                    }
                    if (entry.isDirectory) {
                        check(destination.mkdirs() || destination.isDirectory)
                    } else {
                        check(destination.parentFile?.let { it.mkdirs() || it.isDirectory } == true)
                        destination.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                }
            }
            check(File(staging, "GameSettings").isDirectory)
            if (target.exists() && !target.deleteRecursively()) throw IOException("Cannot replace Dolphin system files")
            if (!staging.renameTo(target)) throw IOException("Cannot install Dolphin system files")
            stamp.writeText(version)
        } finally {
            staging.deleteRecursively()
        }
    }
}
