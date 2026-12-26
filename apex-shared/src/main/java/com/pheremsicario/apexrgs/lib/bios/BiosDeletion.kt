package com.pheremsicario.apexrgs.lib.bios

import java.io.File

internal fun deleteBiosFile(
    system: File,
    catalog: List<Bios>,
    bios: Bios,
): Boolean {
    if (bios !in catalog) return false
    val file = File(system, bios.libretroFileName)
    if (file.exists() && (!file.isFile || !file.delete())) return false
    val marker = File(system, ".${file.name}.imported")
    return !marker.exists() || (marker.isFile && marker.delete())
}
