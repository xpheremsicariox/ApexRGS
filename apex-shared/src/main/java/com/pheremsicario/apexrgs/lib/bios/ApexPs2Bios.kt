package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.lib.library.SystemID

// The core has one ROM slot. An explicit import can replace the active variant.
private fun ps2Rom(
    hash: String,
    description: String,
) = Bios("apexps2.bin", hash, description, SystemID.PS2_HOMEBREW)

internal val apexPs2Bios =
    listOf(
        ps2Rom("D5CE2C7D119F563CE04BC04DBC3A323E", "PS2 1.60 NTSC-U/C"),
        ps2Rom("D333558CC14561C1FDC334C75D5F37B7", "PS2 2.00 NTSC-U/C"),
        ps2Rom("DC752F160044F2ED5FC1F4964DB2A095", "PS2 2.00 PAL"),
        ps2Rom("ACF4730CEB38AC9D8C7D8E21F2614600", "PS2 1.00 NTSC-J"),
        ps2Rom("00DA1B177096CFD2532C8FA22B43E667", "PS2 1.90 NTSC-J"),
        ps2Rom("4D6A13F619E99A7065AA215682FA0FF3", "PS2 NTSC-C (China)"),
    )
