package com.pheremsicario.apexrgs.lib.library

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.util.zip.ZipInputStream

internal object GameCubeDisc {
    private const val GAMECUBE_MAGIC = -1036804291
    private const val RVZ_MAGIC = 0x52565a01
    private const val TGC_MAGIC = -1374734174

    fun matches(
        input: InputStream,
        extension: String = "iso",
    ): Boolean = input.use { matchesHeader(it, extension) }

    // RVZ embeds the original disc header after its two header prefixes.
    private fun matchesHeader(
        input: InputStream,
        extension: String,
    ): Boolean {
        val data = DataInputStream(input)
        return try {
            when (extension.lowercase()) {
                "iso", "gcm" -> {
                    data.readFully(ByteArray(0x1c))
                    data.readInt() == GAMECUBE_MAGIC
                }

                "rvz" -> {
                    if (data.readInt() != RVZ_MAGIC) return false
                    data.readFully(ByteArray(0x44))
                    if (data.readInt() != 1) return false
                    data.readFully(ByteArray(0x0c + 0x1c))
                    data.readInt() == GAMECUBE_MAGIC
                }

                "tgc" -> data.readInt() == TGC_MAGIC
                else -> false
            }
        } catch (_: EOFException) {
            false
        }
    }

    // Only inspect the first file's header. Do not inflate an entire disc during scanning.
    fun firstZipGame(input: InputStream): String? {
        ZipInputStream(input.buffered()).use { zip ->
            repeat(16) {
                val entry = zip.nextEntry ?: return null
                if (!entry.isDirectory) {
                    val extension = entry.name.substringAfterLast('.', "")
                    if (matchesHeader(zip, extension)) return entry.name
                    return null
                }
            }
        }
        return null
    }
}
