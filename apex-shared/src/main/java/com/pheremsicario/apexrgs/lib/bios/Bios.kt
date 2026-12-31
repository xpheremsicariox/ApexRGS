package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.lib.library.SystemFolders
import com.pheremsicario.apexrgs.lib.library.SystemID

enum class BiosScope {
    ALL,
    GENERAL,
    PS2,
    ;

    fun includes(system: SystemID): Boolean =
        when (this) {
            ALL -> true
            GENERAL -> system != SystemID.PS2_DISC
            PS2 -> system == SystemID.PS2_DISC
        }
}

data class Bios(
    val libretroFileName: String,
    val md5: String,
    val description: String,
    val systemID: SystemID,
    val externalCRC32: String? = null,
    val externalName: String? = null,
) {
    fun displayName() = externalName ?: libretroFileName
}

/** One row per system, including systems where every supported file is already installed. */
data class BiosSection(
    val system: SystemID,
    val installed: List<Bios>,
    val available: List<Bios>,
) {
    val required = system in SystemFolders.BIOS_REQUIRED_SYSTEMS
}

fun biosSections(
    detected: List<Bios>,
    missing: List<Bios>,
): List<BiosSection> {
    val installed = detected.groupBy { it.systemID }
    val available = missing.groupBy { it.systemID }
    return (installed.keys + available.keys)
        .map { BiosSection(it, installed[it].orEmpty(), available[it].orEmpty()) }
        .sortedWith(compareByDescending<BiosSection> { it.required }.thenBy { it.system.name })
}
