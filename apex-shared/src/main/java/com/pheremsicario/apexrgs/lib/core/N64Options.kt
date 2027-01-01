package com.pheremsicario.apexrgs.lib.core

object N64Options {
    const val RENDERER = "mupen64plus-rdp-plugin"
    const val HARDWARE = "gliden64"
    const val SOFTWARE = "angrylion"

    // Mupen selects the graphics and signal processors only when loading the ROM.
    fun isRestartRequired(key: String): Boolean =
        when (key) {
            RENDERER, "mupen64plus-rsp-plugin", "mupen64plus-ThreadedRenderer",
            "mupen64plus-43screensize", "mupen64plus-169screensize",
            -> true
            else -> false
        }

    // A previous raw menu could select ParaLLEl-RDP, which needs a frontend this app is not.
    fun forLaunch(options: Map<String, String>): Map<String, String> =
        when (options[RENDERER]) {
            HARDWARE, SOFTWARE -> options
            else -> options + (RENDERER to HARDWARE)
        }
}
