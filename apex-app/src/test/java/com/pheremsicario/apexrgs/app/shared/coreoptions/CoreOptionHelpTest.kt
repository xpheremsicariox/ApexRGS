package com.pheremsicario.apexrgs.app.shared.coreoptions

import com.pheremsicario.apexrgs.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoreOptionHelpTest {
    @Test
    fun everyClockOptionGetsThePlainClockHelp() {
        // Curated rows plus every clock/overclock key a bundled
        // core can surface as an extra. None may fall back to the
        // generic unknown-option help.
        val clockKeys =
            listOf(
                "dolphin_cpu_clock_rate",
                "fbneo-cpu-speed-adjust",
                "pcsx_rearmed_psxclock",
                "armsx2_ee_cycle_rate",
                "armsx2_ee_cycle_skip",
                "ppsspp_locked_cpu_speed",
                "snes9x_overclock",
                "snes9x_overclock_cycles",
                "genesis_plus_gx_overclock",
                "reicast_sh4clock",
                "mupen64plus-virefresh",
                "mame2003-plus_cpu_clock_scale",
                "pce_ocmultiplier",
            )
        for (key in clockKeys) {
            assertEquals(key, R.string.core_help_clock, CoreOptionHelp.description(key))
            assertEquals(key, R.string.core_help_clock, CoreOptionHelp.descriptionOrNull(key))
        }
    }

    @Test
    fun unmappedKeysKeepUnknownHelpAndNullForBareRows() {
        assertEquals(
            R.string.core_help_unknown,
            CoreOptionHelp.description("some_core_future_option"),
        )
        assertNull(CoreOptionHelp.descriptionOrNull("some_core_future_option"))
    }
}
