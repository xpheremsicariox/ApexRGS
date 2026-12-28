package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BiosDeletionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bios = Bios("scph5501.bin", "hash", "PS1 BIOS", SystemID.PSX)

    @Test
    fun deletesOnlySelectedBiosAndImportMarker() {
        val system = folder.newFolder("system")
        val source = folder.newFile(bios.libretroFileName)
        val target = File(system, bios.libretroFileName).apply { writeText("bios") }
        val marker = File(system, ".${target.name}.imported").apply { createNewFile() }
        val other = File(system, "other.bin").apply { writeText("other") }

        assertTrue(deleteBiosFile(system, listOf(bios), bios))
        assertFalse(target.exists())
        assertFalse(marker.exists())
        assertTrue(source.exists())
        assertTrue(other.exists())
        assertTrue(deleteBiosFile(system, listOf(bios), bios))
    }

    @Test
    fun rejectsUnknownBios() {
        val system = folder.newFolder("system")
        val target = File(system, bios.libretroFileName).apply { writeText("bios") }

        assertFalse(deleteBiosFile(system, emptyList(), bios))
        assertTrue(target.exists())
    }
}
