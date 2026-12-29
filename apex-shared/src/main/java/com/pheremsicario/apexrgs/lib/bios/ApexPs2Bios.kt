package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.lib.library.SystemID
import java.io.File
import java.io.IOException

private fun ps2Rom(
    name: String,
    hash: String,
    description: String,
) = Bios("ps2-$name.bin", hash, description, SystemID.PS2_DISC)

internal val apexPs2Bios =
    listOf(
        ps2Rom("us-160", "D5CE2C7D119F563CE04BC04DBC3A323E", "PS2 1.60 NTSC-U/C"),
        ps2Rom("us-200", "D333558CC14561C1FDC334C75D5F37B7", "PS2 2.00 NTSC-U/C"),
        ps2Rom("eu-200", "DC752F160044F2ED5FC1F4964DB2A095", "PS2 2.00 PAL"),
        ps2Rom("jp-100", "ACF4730CEB38AC9D8C7D8E21F2614600", "PS2 1.00 NTSC-J"),
        ps2Rom("jp-190", "00DA1B177096CFD2532C8FA22B43E667", "PS2 1.90 NTSC-J"),
        ps2Rom("cn", "4D6A13F619E99A7065AA215682FA0FF3", "PS2 NTSC-C (China)"),
    )

// The core reads one stable path. Each installed version has its own file.
// Older installations only have the active file, so preserve it before switching.
internal class Ps2BiosStore(
    private val system: File,
    private val catalog: List<Bios> = apexPs2Bios,
) {
    private val activeFile = File(system, "apexps2.bin")

    fun activateIfEmpty(bios: Bios): Boolean = bios in catalog && (activeFile.exists() || stage(bios))

    fun active(): Bios? = identifyFirmware(activeFile, catalog)

    // ARMSX2 discovers firmware before game load. Expose one verified copy in a core-private system root.
    fun prepareArmsx2(region: String? = null): File? {
        val root = File(system, "armsx2")
        val directory = File(root, "pcsx2/bios")
        val target = File(directory, "selected.bin")
        val fallback = active()
        val prefix =
            when (region) {
                "North America" -> "ps2-us-"
                "Europe" -> "ps2-eu-"
                "Japan", "Korea", "Asia" -> "ps2-jp-"
                "China" -> "ps2-cn."
                else -> null
            }
        val selected =
            if (prefix == null || fallback?.libretroFileName?.startsWith(prefix) == true) {
                fallback
            } else {
                catalog.lastOrNull {
                    it.libretroFileName.startsWith(prefix) && firmwareMatches(File(system, it.libretroFileName), it)
                } ?: fallback
            }
        if (selected == null) {
            if (target.isFile && !target.delete()) throw IOException("Cannot clear PS2 firmware")
            return null
        }
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create BIOS directory")
        val source = if (selected == fallback) activeFile else File(system, selected.libretroFileName)
        if (!firmwareMatches(target, selected) && !copyVerified(source, target, selected)) return null
        return root
    }

    fun select(bios: Bios): Boolean {
        if (bios !in catalog) return false
        val previous = active()
        if (previous == bios) return true
        if (previous != null) {
            val backup = File(system, previous.libretroFileName)
            if (!firmwareMatches(backup, previous)) {
                if (!copyVerified(activeFile, backup, previous)) return false
                File(system, ".${backup.name}.imported").createNewFile()
            }
        }
        return stage(bios)
    }

    fun delete(bios: Bios): Boolean {
        if (bios !in catalog) return false
        val staged = File(system, "armsx2/pcsx2/bios/selected.bin")
        if (firmwareMatches(staged, bios) && !staged.delete()) return false
        if (active() == bios) {
            val replacement =
                catalog.firstOrNull {
                    it != bios && firmwareMatches(File(system, it.libretroFileName), it)
                }
            if (replacement != null) {
                if (!stage(replacement)) return false
            } else if (!activeFile.delete()) {
                return false
            }
            File(system, ".apexps2.bin.imported").delete()
        }
        return deleteBiosFile(system, catalog, bios)
    }

    private fun stage(bios: Bios): Boolean = copyVerified(File(system, bios.libretroFileName), activeFile, bios)

    private fun copyVerified(
        source: File,
        target: File,
        bios: Bios,
    ): Boolean {
        if (source.length() != MAX_FIRMWARE_BYTES.toLong()) return false
        val temp = File.createTempFile("ps2-", ".part", target.parentFile)
        try {
            source.copyTo(temp, overwrite = true)
            if (!firmwareMatches(temp, bios)) return false
            if (!temp.renameTo(target)) throw IOException("Cannot activate PS2 BIOS")
            return true
        } finally {
            temp.delete()
        }
    }
}
