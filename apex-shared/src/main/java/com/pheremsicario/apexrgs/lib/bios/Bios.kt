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
    val usesGeneralImporter: Boolean
        get() = systemID != SystemID.PSX && systemID !in SystemFolders.BIOS_REQUIRED_SYSTEMS

    fun displayName() = externalName ?: libretroFileName
}
