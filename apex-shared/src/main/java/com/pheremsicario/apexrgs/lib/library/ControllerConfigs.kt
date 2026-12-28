package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.R
import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID

// TODO PADS... Make sure the ids are correct.
object ControllerConfigs {
    val ATARI_2600 =
        ControllerConfig(
            "default",
            R.string.controller_atari2600,
            TouchControllerID.ATARI2600,
            mergeDPADAndLeftStickEvents = true,
        )

    val NES =
        ControllerConfig(
            "default",
            R.string.controller_nes,
            TouchControllerID.NES,
            mergeDPADAndLeftStickEvents = true,
        )

    val SNES =
        ControllerConfig(
            "default",
            R.string.controller_snes,
            TouchControllerID.SNES,
            mergeDPADAndLeftStickEvents = true,
        )

    val SMS =
        ControllerConfig(
            "default",
            R.string.controller_sms,
            TouchControllerID.SMS,
            mergeDPADAndLeftStickEvents = true,
        )

    val GENESIS_6 =
        ControllerConfig(
            "default_6",
            R.string.controller_genesis_6,
            TouchControllerID.GENESIS_6,
            mergeDPADAndLeftStickEvents = true,
            libretroDescriptor = "MD Joypad 6 Button",
        )

    val GENESIS_3 =
        ControllerConfig(
            "default_3",
            R.string.controller_genesis_3,
            TouchControllerID.GENESIS_3,
            mergeDPADAndLeftStickEvents = true,
            libretroDescriptor = "MD Joypad 3 Button",
        )

    val GG =
        ControllerConfig(
            "default",
            R.string.controller_gg,
            TouchControllerID.GG,
            mergeDPADAndLeftStickEvents = true,
        )

    val GB =
        ControllerConfig(
            "default",
            R.string.controller_gb,
            TouchControllerID.GB,
            mergeDPADAndLeftStickEvents = true,
        )

    val GBA =
        ControllerConfig(
            "default",
            R.string.controller_gba,
            TouchControllerID.GBA,
            mergeDPADAndLeftStickEvents = true,
        )

    val N64 =
        ControllerConfig(
            "default",
            R.string.controller_n64,
            TouchControllerID.N64,
            allowTouchRotation = true,
        )

    val PSX_STANDARD =
        ControllerConfig(
            "standard",
            R.string.controller_standard,
            TouchControllerID.PSX,
            mergeDPADAndLeftStickEvents = true,
            libretroDescriptor = "standard",
        )

    val PS2_DISC =
        ControllerConfig(
            "apexps2_dualshock",
            R.string.controller_ps2_disc,
            TouchControllerID.PS2_DISC,
            allowTouchRotation = true,
            // ARMSX2 polls both analog sticks on its standard joypad port.
            libretroId = 1,
        )

    val PSX_DUALSHOCK =
        ControllerConfig(
            "dualshock",
            R.string.controller_dualshock,
            TouchControllerID.PSX_DUALSHOCK,
            allowTouchRotation = true,
            libretroDescriptor = "dualshock",
        )

    val PSP =
        ControllerConfig(
            "default",
            R.string.controller_psp,
            TouchControllerID.PSP,
            allowTouchRotation = true,
        )

    val FB_NEO_4 =
        ControllerConfig(
            "default_4",
            R.string.controller_arcade_4,
            TouchControllerID.ARCADE_4,
            mergeDPADAndLeftStickEvents = true,
        )

    val FB_NEO_6 =
        ControllerConfig(
            "default_6",
            R.string.controller_arcade_6,
            TouchControllerID.ARCADE_6,
            mergeDPADAndLeftStickEvents = true,
        )

    val MAME_2003_4 =
        ControllerConfig(
            "default_4",
            R.string.controller_arcade_4,
            TouchControllerID.ARCADE_4,
            mergeDPADAndLeftStickEvents = true,
        )

    val MAME_2003_6 =
        ControllerConfig(
            "default_6",
            R.string.controller_arcade_6,
            TouchControllerID.ARCADE_6,
            mergeDPADAndLeftStickEvents = true,
        )

    val DESMUME =
        ControllerConfig(
            "default",
            R.string.controller_ds,
            TouchControllerID.DESMUME,
            allowTouchOverlay = false,
        )

    val MELONDS =
        ControllerConfig(
            "default",
            R.string.controller_ds,
            TouchControllerID.MELONDS,
            mergeDPADAndLeftStickEvents = true,
            allowTouchOverlay = false,
        )

    val LYNX =
        ControllerConfig(
            "default",
            R.string.controller_lynx,
            TouchControllerID.LYNX,
            mergeDPADAndLeftStickEvents = true,
        )

    val ATARI7800 =
        ControllerConfig(
            "default",
            R.string.controller_atari7800,
            TouchControllerID.ATARI7800,
            mergeDPADAndLeftStickEvents = true,
        )

    val PCE =
        ControllerConfig(
            "default",
            R.string.controller_pce,
            TouchControllerID.PCE,
            mergeDPADAndLeftStickEvents = true,
        )

    val NGP =
        ControllerConfig(
            "default",
            R.string.controller_ngp,
            TouchControllerID.NGP,
            mergeDPADAndLeftStickEvents = true,
        )

    val DOS_AUTO =
        ControllerConfig(
            "auto",
            R.string.controller_dos_auto,
            TouchControllerID.DOS,
            allowTouchRotation = true,
        )

    val WS_LANDSCAPE =
        ControllerConfig(
            "landscape",
            R.string.controller_landscape,
            TouchControllerID.WS_LANDSCAPE,
            mergeDPADAndLeftStickEvents = true,
        )

    val WS_PORTRAIT =
        ControllerConfig(
            "portrait",
            R.string.controller_portrait,
            TouchControllerID.WS_PORTRAIT,
            mergeDPADAndLeftStickEvents = true,
        )

    val NINTENDO_3DS =
        ControllerConfig(
            "default",
            R.string.controller_3ds,
            TouchControllerID.NINTENDO_3DS,
            allowTouchOverlay = false,
        )
}
