package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.library.SystemID
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * What this phone actually reports about itself, read from the hardware
 * and drivers — never from a model lookup table. Cached in preferences
 * and invalidated when the build fingerprint or app version changes.
 * Thermal headroom is momentary, so it is refreshed on every read and
 * never served from the cache.
 *
 * Auto tier scoring uses GPU family, RAM, cores, GLES version and
 * refresh rate only — the same OpenGL path the games render with.
 * Vulkan device facts are recorded for renderer resolution/logging;
 * they never change the tier or a saved renderer choice by themselves.
 */
data class HardwareScan(
    val socManufacturer: String? = null,
    val socModel: String? = null,
    val board: String? = null,
    val hardware: String? = null,
    val abis: List<String> = emptyList(),
    val ramTotalMiB: Long = 0,
    val memoryClassMiB: Int = 0,
    val largeMemoryClassMiB: Int = 0,
    val lowRam: Boolean = false,
    val cpuCores: Int = 0,
    val gpuRenderer: String? = null,
    val gpuVendor: String? = null,
    val glVersion: String? = null,
    val glExtensionsCount: Int = 0,
    val maxTextureSize: Int = 0,
    /** Packed reqGlEsVersion, e.g. 0x30002 for OpenGL ES 3.2. */
    val glesVersion: Int = 0,
    val displayRefreshHz: Float = 0f,
    /** Supported modes as "width x height @ refreshHz", best first. */
    val displayModes: List<String> = emptyList(),
    val audioSampleRate: Int = 0,
    val audioFramesPerBuffer: Int = 0,
    val lowLatencyAudioFeature: Boolean = false,
    /** Packed Vulkan version from PackageManager, 0 when no Vulkan device is reported. */
    val vulkanVersion: Int = 0,
    /** Vulkan hardware level from PackageManager, 0 when unreported. */
    val vulkanLevel: Int = 0,
    /** PowerManager thermal headroom forecast (API 30+), null when unavailable. */
    val thermalHeadroom: Float? = null,
    val fingerprint: String = "",
    val appVersionCode: Long = 0,
) {
    val is64Bit: Boolean get() = abis.any { it.contains("64") }

    val glesLabel: String get() = "${glesVersion ushr 16}.${glesVersion and 0xffff}"

    val vulkanDevice: Boolean get() = vulkanVersion > 0

    val vulkanLabel: String
        get() =
            if (vulkanVersion > 0) {
                "${vulkanVersion ushr 22}.${(vulkanVersion ushr 12) and 0x3ff}.${vulkanVersion and 0xfff}"
            } else {
                "none"
            }

    /**
     * Tier score from GPU family, RAM, cores, GLES version and
     * refresh rate. Points are deliberately coarse: this picks a sane
     * Auto starting preset, it is not a benchmark.
     */
    fun score(): Int =
        gpuPoints(gpuRenderer) +
            ramPoints() +
            corePoints() +
            glesPoints() +
            refreshPoints()

    fun tier(): PhoneTuning =
        when {
            lowRam || ramTotalMiB < 3072 || glesVersion < 0x30000 || !is64Bit -> PhoneTuning.LIGHT
            score() >= HIGH_SCORE && ramTotalMiB >= 5120 -> PhoneTuning.HIGH
            score() >= STANDARD_SCORE -> PhoneTuning.STANDARD
            else -> PhoneTuning.LIGHT
        }

    /** Auto preset for a system. PS2 is capped at Balanced by PhoneTuning. */
    fun autoProfile(system: SystemID): PerformanceProfile = tier().profile(system)

    /** Recent slow gameplay can only lower the Auto pick, never raise it. */
    fun forGame(
        system: SystemID,
        speedPercent: Int?,
    ): PerformanceProfile {
        val suggested = autoProfile(system)
        if (speedPercent == null || speedPercent >= 95) return suggested
        return if (speedPercent < 85 || suggested != PerformanceProfile.QUALITY) {
            PerformanceProfile.SPEED
        } else {
            PerformanceProfile.BALANCED
        }
    }

    /** Plain-language factors behind the tier, for the Optimize screen. */
    fun reasonFactors(): List<String> =
        buildList {
            gpuRenderer?.let { add(it) }
            if (ramTotalMiB > 0) add("%.1f GiB RAM".format(ramTotalMiB / 1024.0))
            if (cpuCores > 0) add("$cpuCores CPU cores")
            if (glesVersion > 0) add("OpenGL ES $glesLabel")
            if (vulkanDevice) add("Vulkan $vulkanLabel")
            if (displayRefreshHz > 0) add("${displayRefreshHz.toInt()} Hz display")
        }

    private fun ramPoints(): Int =
        when {
            ramTotalMiB >= 11264 -> 20
            ramTotalMiB >= 7680 -> 16
            ramTotalMiB >= 5632 -> 12
            ramTotalMiB >= 3584 -> 7
            else -> 2
        }

    private fun corePoints(): Int =
        when {
            cpuCores >= 8 -> 10
            cpuCores >= 6 -> 7
            cpuCores >= 4 -> 4
            else -> 0
        }

    private fun glesPoints(): Int =
        when {
            glesVersion >= 0x30002 -> 10
            glesVersion >= 0x30001 -> 7
            glesVersion >= 0x30000 -> 4
            else -> 0
        }

    private fun refreshPoints(): Int =
        when {
            displayRefreshHz >= 120f -> 4
            displayRefreshHz >= 90f -> 2
            else -> 0
        }

    /** Cache form: one URL-encoded key=value per line, thermal excluded. */
    fun encode(): String {
        val fields =
            listOf(
                "socManufacturer" to socManufacturer,
                "socModel" to socModel,
                "board" to board,
                "hardware" to hardware,
                "abis" to abis.joinToString(","),
                "ramTotalMiB" to ramTotalMiB.toString(),
                "memoryClassMiB" to memoryClassMiB.toString(),
                "largeMemoryClassMiB" to largeMemoryClassMiB.toString(),
                "lowRam" to lowRam.toString(),
                "cpuCores" to cpuCores.toString(),
                "gpuRenderer" to gpuRenderer,
                "gpuVendor" to gpuVendor,
                "glVersion" to glVersion,
                "glExtensionsCount" to glExtensionsCount.toString(),
                "maxTextureSize" to maxTextureSize.toString(),
                "glesVersion" to glesVersion.toString(),
                "displayRefreshHz" to displayRefreshHz.toString(),
                "displayModes" to displayModes.joinToString(";"),
                "audioSampleRate" to audioSampleRate.toString(),
                "audioFramesPerBuffer" to audioFramesPerBuffer.toString(),
                "lowLatencyAudioFeature" to lowLatencyAudioFeature.toString(),
                "vulkanVersion" to vulkanVersion.toString(),
                "vulkanLevel" to vulkanLevel.toString(),
                "fingerprint" to fingerprint,
                "appVersionCode" to appVersionCode.toString(),
            )
        return fields.joinToString("\n") { (key, value) ->
            "$key=${URLEncoder.encode(value.orEmpty(), "UTF-8")}"
        }
    }

    companion object {
        const val HIGH_SCORE = 58
        const val STANDARD_SCORE = 36

        fun decode(encoded: String): HardwareScan? =
            runCatching {
                val fields =
                    encoded
                        .lineSequence()
                        .filter { it.contains('=') }
                        .associate {
                            it.substringBefore('=') to
                                URLDecoder.decode(it.substringAfter('='), "UTF-8")
                        }

                fun text(key: String) = fields[key]?.takeIf { it.isNotEmpty() }
                HardwareScan(
                    socManufacturer = text("socManufacturer"),
                    socModel = text("socModel"),
                    board = text("board"),
                    hardware = text("hardware"),
                    abis = text("abis")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList(),
                    ramTotalMiB = fields["ramTotalMiB"]?.toLongOrNull() ?: 0,
                    memoryClassMiB = fields["memoryClassMiB"]?.toIntOrNull() ?: 0,
                    largeMemoryClassMiB = fields["largeMemoryClassMiB"]?.toIntOrNull() ?: 0,
                    lowRam = fields["lowRam"] == "true",
                    cpuCores = fields["cpuCores"]?.toIntOrNull() ?: 0,
                    gpuRenderer = text("gpuRenderer"),
                    gpuVendor = text("gpuVendor"),
                    glVersion = text("glVersion"),
                    glExtensionsCount = fields["glExtensionsCount"]?.toIntOrNull() ?: 0,
                    maxTextureSize = fields["maxTextureSize"]?.toIntOrNull() ?: 0,
                    glesVersion = fields["glesVersion"]?.toIntOrNull() ?: 0,
                    displayRefreshHz = fields["displayRefreshHz"]?.toFloatOrNull() ?: 0f,
                    displayModes =
                        text("displayModes")?.split(";")?.filter { it.isNotEmpty() }
                            ?: emptyList(),
                    audioSampleRate = fields["audioSampleRate"]?.toIntOrNull() ?: 0,
                    audioFramesPerBuffer = fields["audioFramesPerBuffer"]?.toIntOrNull() ?: 0,
                    lowLatencyAudioFeature = fields["lowLatencyAudioFeature"] == "true",
                    vulkanVersion = fields["vulkanVersion"]?.toIntOrNull() ?: 0,
                    vulkanLevel = fields["vulkanLevel"]?.toIntOrNull() ?: 0,
                    fingerprint = fields["fingerprint"].orEmpty(),
                    appVersionCode = fields["appVersionCode"]?.toLongOrNull() ?: 0,
                )
            }.getOrNull()

        /** Cache is only valid for the exact build and app version that produced it. */
        fun cacheValid(
            scan: HardwareScan?,
            fingerprint: String,
            appVersionCode: Long,
        ): Boolean =
            scan != null &&
                scan.fingerprint == fingerprint &&
                scan.appVersionCode == appVersionCode &&
                scan.ramTotalMiB > 0

        /**
         * GPU family points from the GL_RENDERER string the driver
         * reports. Unknown GPUs get a middle-low score rather than
         * being treated as flagship or junk.
         */
        fun gpuPoints(renderer: String?): Int {
            val name = renderer?.lowercase() ?: return 0
            val number = Regex("""\d{2,4}""").find(name)?.value?.toIntOrNull()
            return when {
                "adreno" in name ->
                    when {
                        number == null -> 10
                        number >= 800 -> 40
                        number >= 730 -> 36
                        number >= 700 -> 32
                        number >= 660 -> 30
                        number >= 640 -> 26
                        number >= 619 -> 22
                        number >= 610 -> 16
                        number >= 600 -> 12
                        else -> 6
                    }
                "immortalis" in name -> 38
                "xclipse" in name -> if ((number ?: 0) >= 940) 38 else 34
                "mali" in name ->
                    when {
                        number == null -> 10
                        number >= 715 -> 36
                        number >= 710 -> 34
                        number >= 610 -> 28
                        number >= 78 -> 28
                        number >= 68 -> 22
                        number >= 57 -> 16
                        number >= 52 -> 12
                        else -> 6
                    }
                "powervr" in name || "power vr" in name -> 12
                else -> 10
            }
        }
    }
}
