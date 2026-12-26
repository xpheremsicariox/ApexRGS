package com.pheremsicario.apexrgs.lib.saves

import java.io.File
import java.io.IOException
import java.io.InputStream

/** Keep one previous, distinct SRAM image outside the directories scanned by cloud sync. */
internal class SaveRamFile(private val primary: File, private val backup: File) {
    data class Loaded(val data: ByteArray, val recovered: Boolean)

    // Android's older AtomicFile implementation leaves this file after an interrupted write.
    private val legacyBackup = File(primary.path + ".bak")

    private val importMarker = File(backup.path + ".import")

    fun importedAfter(stateTime: Long): Boolean = importMarker.isFile && importMarker.lastModified() >= stateTime

    private fun transferSize(): Long {
        val length = primary.length()
        if (length !in 1L..MAX_TRANSFER_BYTES || legacyBackup.length() > MAX_TRANSFER_BYTES) {
            throw IOException("Missing or unsupported save")
        }
        return length
    }

    fun exportData(): ByteArray {
        transferSize()
        return checkNotNull(read()).data
    }

    suspend fun importData(
        input: InputStream,
        canReplace: suspend () -> Boolean,
    ): Boolean {
        // Use the local save as the size reference. Never allocate based on a document provider's metadata.
        val timestamp = primary.lastModified()
        val expected = transferSize()
        val data = ByteArray(expected.toInt())
        var offset = 0
        while (offset < data.size) {
            val count = input.read(data, offset, data.size - offset)
            require(count > 0) { "Short save" }
            offset += count
        }
        require(input.read() == -1) { "Oversized save" }
        // Reading from a remote document provider can take long enough for a game or sync to start.
        if (!canReplace() || primary.length() != expected || primary.lastModified() != timestamp) return false
        write(data, imported = true)
        return true
    }

    fun read(): Loaded? {
        if (legacyBackup.isFile && legacyBackup.length() > 0) {
            if (!legacyBackup.renameTo(primary)) throw IOException("Could not restore interrupted save")
            return Loaded(primary.readBytes(), true)
        }
        if (primary.exists() && !primary.isFile) throw IOException("Invalid save path")
        if (primary.length() > 0) return Loaded(primary.readBytes(), false)
        if (backup.length() == 0L) return null

        val bytes = backup.readBytes()
        // Preserve the previous timestamp so recovery cannot outrank a newer auto state.
        stage(bytes) { pending ->
            if (pending.setLastModified(backup.lastModified())) {
                pending.moveTo(primary)
            } else {
                // Older Android volumes may deny timestamp changes. Rename preserves the original time.
                backup.moveTo(primary)
                pending.moveTo(backup)
            }
        }
        return Loaded(bytes, true)
    }

    fun write(
        data: ByteArray,
        imported: Boolean = false,
    ) {
        // Some cores have no SRAM. Never replace an existing save with their empty output.
        if (data.isEmpty()) return
        val previous = read()
        if (imported) require(previous?.data?.size == data.size)
        val changed = previous == null || !previous.data.contentEquals(data)
        if (changed) {
            stage(data) { pending ->
                // Only rotate after the replacement is fully written. A crash between renames
                // leaves the old save in the recovery path handled by read().
                if (previous != null) primary.moveTo(backup)
                try {
                    // Skip older auto states even inside the normal save timestamp tolerance.
                    if (imported) importMarker.writeText("import")
                    pending.moveTo(primary)
                } catch (e: IOException) {
                    if (previous != null) backup.renameTo(primary)
                    throw e
                }
            }
        }
        if (backup.length() == 0L) stage(data) { it.moveTo(backup) }
        if (imported && !changed) importMarker.writeText("import")
    }

    private fun File.moveTo(destination: File) {
        if (!renameTo(destination)) throw IOException("Cannot move save to ${destination.name}")
    }

    private fun stage(
        bytes: ByteArray,
        commit: (File) -> Unit,
    ) {
        val directory = checkNotNull(backup.parentFile)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create save backup directory")
        // Both destinations are on the same app-specific volume. Keep staging files out of cloud sync.
        val pending = File(directory, primary.name + ".tmp")
        try {
            pending.outputStream().use {
                it.write(bytes)
                it.fd.sync()
            }
            commit(pending)
        } finally {
            pending.delete()
        }
    }

    companion object {
        private const val MAX_TRANSFER_BYTES = 16L * 1024 * 1024
    }
}
