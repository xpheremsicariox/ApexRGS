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

class Ps1BiosTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val data = ByteArray(512 * 1024) { it.toByte() }
    private val hash = MessageDigest.getInstance("MD5").digest(data).toHexString().uppercase()
    private val bios = Bios("test.bin", hash, "Test BIOS", SystemID.PSX)

    @Test
    fun acceptsOnlyKnownPs1FilesAndPreservesManualImport() {
        val system = folder.root
        val file = File(system, bios.libretroFileName)
        assertFalse(Ps1Bios.isManual(file))
        assertFalse(Ps1Bios.importFile(system, listOf(bios.copy(systemID = SystemID.GBA)), data.inputStream()))
        assertTrue(Ps1Bios.importFile(system, listOf(bios), data.inputStream()))
        assertTrue(Ps1Bios.isManual(file))
        for (invalid in listOf(data.copyOf(31), data + 0.toByte(), ByteArray(data.size))) {
            assertFalse(Ps1Bios.importFile(system, listOf(bios), invalid.inputStream()))
        }
        assertArrayEquals(data, file.readBytes())
    }
}
