package com.pheremsicario.apexrgs.lib.core

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Standard ARMSX2 raw PS2 cards use 512 data bytes plus 16 spare bytes per page. */
class Ps2MemoryCards(system: File) {
    private val folder = File(system, "armsx2/pcsx2/memcards")
    private val magic = "Sony PS2 Memory Card Format ".toByteArray()
    private val sizes = setOf(8, 16, 32, 64).map { it * 2048L * 528 }

    private fun card(slot: Int): File {
        require(slot in 1..2)
        return File(folder, "Mcd00$slot.ps2")
    }

    fun size(slot: Int): Long = card(slot).length()

    fun export(
        slot: Int,
        output: OutputStream,
    ) {
        val file = card(slot)
        require(file.length() > 0)
        file.inputStream().use { check(it.copyTo(output) == file.length()) }
    }

    internal fun validate(file: File) {
        require(file.length() in sizes)
        val header = ByteArray(magic.size)
        file.inputStream().use { java.io.DataInputStream(it).readFully(header) }
        require(header.contentEquals(magic))
    }

    // Only install into an empty slot. Never replace a card, including a damaged one.
    fun install(
        slot: Int,
        input: InputStream,
    ) {
        val target = card(slot)
        require(!target.exists())
        folder.mkdirs()
        val tmp = File.createTempFile("import", ".part", folder)
        try {
            tmp.outputStream().use { out ->
                val buffer = ByteArray(65536)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(n > 0)
                    total += n
                    require(total <= sizes.last())
                    out.write(buffer, 0, n)
                }
                require(total in sizes)
                out.fd.sync()
            }
            validate(tmp)
            check(!target.exists() && tmp.renameTo(target))
        } finally {
            tmp.delete()
        }
    }
}
