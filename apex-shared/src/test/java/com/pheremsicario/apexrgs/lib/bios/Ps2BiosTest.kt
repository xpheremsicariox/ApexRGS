package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class Ps2BiosTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val data = ByteArray(Ps2Bios.SIZE_BYTES) { it.toByte() }
    private val hash = MessageDigest.getInstance("MD5").digest(data).toHexString().uppercase()
    private val bios = Bios("scph39001.bin", hash, "Test PS2 BIOS", SystemID.PS2)

    @Test
    fun acceptsOnlyKnownPs2FilesAndPreservesManualImport() {
        val system = folder.root
        val file = File(system, bios.libretroFileName)
        assertFalse(Ps2Bios.isManual(file))
        assertFalse(Ps2Bios.importFile(system, listOf(bios.copy(systemID = SystemID.PSX)), data.inputStream()))
        assertTrue(Ps2Bios.importFile(system, listOf(bios), data.inputStream()))
        assertTrue(Ps2Bios.isManual(file))
        for (invalid in listOf(data.copyOf(512 * 1024), data + 0.toByte(), ByteArray(data.size))) {
            assertFalse(Ps2Bios.importFile(system, listOf(bios), invalid.inputStream()))
        }
        assertArrayEquals(data, file.readBytes())
    }
}
