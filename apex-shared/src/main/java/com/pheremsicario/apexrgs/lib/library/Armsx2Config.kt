package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.core.CoreVariable

/**
 * Experimental ARMSX2 configuration. Not exposed until the matching native
 * binary and resource package are installed and verified.
 */
internal fun armsx2Config(play: SystemCoreConfig): SystemCoreConfig =
    play.copy(
        coreID = CoreID.ARMSX2,
        defaultSettings = listOf(CoreVariable("armsx2_renderer", "OpenGL")),
        exposedSettings = emptyList(),
        exposedAdvancedSettings = emptyList(),
        statesSupported = false,
        skipDuplicateFrames = false,
    )
