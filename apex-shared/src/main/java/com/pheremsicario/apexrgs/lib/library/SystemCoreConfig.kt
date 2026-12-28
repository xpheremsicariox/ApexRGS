package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import java.io.Serializable

data class SystemCoreConfig(
    val coreID: CoreID,
    val controllerConfigs: HashMap<Int, ArrayList<ControllerConfig>>,
    val exposedSettings: List<ExposedSetting> = listOf(),
    val exposedAdvancedSettings: List<ExposedSetting> = listOf(),
    val defaultSettings: List<CoreVariable> = listOf(),
    // Session-locked values (e.g. PS2 safe mode) applied after saved
    // player options, so a stale cv_* pref cannot re-enable a
    // crash-causing setting the profile was forced to avoid.
    val lockedSettings: List<CoreVariable> = listOf(),
    val statesSupported: Boolean = true,
    val rumbleSupported: Boolean = false,
    val requiredBIOSFiles: List<String> = listOf(),
    val regionalBIOSFiles: Map<String, String> = mapOf(),
    val statesVersion: Int = 0,
    val skipDuplicateFrames: Boolean = true,
    val supportedOnlyArchitectures: Set<String>? = null,
    val supportsMicrophone: Boolean = false,
) : Serializable
