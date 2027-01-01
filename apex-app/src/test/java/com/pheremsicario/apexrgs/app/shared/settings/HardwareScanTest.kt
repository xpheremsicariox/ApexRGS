package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareScanTest {
    private fun scan(
        gpu: String? = "Adreno (TM) 750",
        ramMiB: Long = 12288,
        cores: Int = 8,
        gles: Int = 0x30002,
        vulkanVersion: Int = (1 shl 22) or (3 shl 12),
        refresh: Float = 120f,
        lowRam: Boolean = false,
        abis: List<String> = listOf("arm64-v8a"),
    ) = HardwareScan(
        socManufacturer = "Qualcomm",
        socModel = "SM8650",
        board = "pineapple",
        hardware = "qcom",
        abis = abis,
        ramTotalMiB = ramMiB,
        memoryClassMiB = 512,
        largeMemoryClassMiB = 1024,
        lowRam = lowRam,
        cpuCores = cores,
        gpuRenderer = gpu,
        gpuVendor = "Qualcomm",
        glVersion = "OpenGL ES 3.2 V@0676.0",
        glExtensionsCount = 180,
        maxTextureSize = 16384,
        glesVersion = gles,
        vulkanPresent = vulkanVersion > 0,
        vulkanVersion = vulkanVersion,
        displayRefreshHz = refresh,
        displayModes = listOf("1440 x 3120 @ 120 Hz"),
        audioSampleRate = 48000,
        audioFramesPerBuffer = 192,
        lowLatencyAudioFeature = true,
        fingerprint = "brand/device:14/UP1A/1:user/release-keys",
        appVersionCode = 256,
    )

    @Test
    fun flagshipHardwareScoresHighAndPs2AutoCapsAtBalanced() {
        val flagship = scan()
        assertEquals(PhoneTuning.HIGH, flagship.tier())
        assertEquals(PerformanceProfile.BALANCED, flagship.autoProfile(SystemID.PS2_DISC))
        assertEquals(PerformanceProfile.QUALITY, flagship.autoProfile(SystemID.PSP))
        assertEquals("1.3", flagship.vulkanLabel)
        assertTrue(flagship.reasonFactors().any { "Adreno" in it })
    }

    @Test
    fun budgetHardwareScoresLightOrStandardAndPs2AutoIsSpeed() {
        // 4 GiB class phone: modest GPU, GLES 3.2, Vulkan present.
        val budget =
            scan(
                gpu = "Mali-G57 MC2",
                ramMiB = 4096,
                refresh = 90f,
            )
        assertTrue(budget.tier() != PhoneTuning.HIGH)
        assertEquals(PerformanceProfile.SPEED, budget.autoProfile(SystemID.PS2_DISC))
        val weak =
            scan(
                gpu = "Adreno (TM) 506",
                ramMiB = 3072,
                cores = 4,
                gles = 0x30000,
                vulkanVersion = 0,
                refresh = 60f,
            )
        assertEquals(PhoneTuning.LIGHT, weak.tier())
        assertEquals(PerformanceProfile.SPEED, weak.autoProfile(SystemID.PS2_DISC))
    }

    @Test
    fun constrainedHardwareCapsTierRegardlessOfScore() {
        assertEquals(PhoneTuning.LIGHT, scan(lowRam = true).tier())
        assertEquals(PhoneTuning.LIGHT, scan(ramMiB = 2048).tier())
        assertEquals(PhoneTuning.LIGHT, scan(gles = 0x20000).tier())
        assertEquals(PhoneTuning.LIGHT, scan(abis = listOf("armeabi-v7a")).tier())
        // Under 5 GiB RAM never reaches High, even with a fast GPU.
        assertTrue(scan(ramMiB = 4096).tier() != PhoneTuning.HIGH)
    }

    @Test
    fun gpuFamilyPointsComeFromRendererString() {
        assertTrue(HardwareScan.gpuPoints("Adreno (TM) 750") > HardwareScan.gpuPoints("Adreno (TM) 610"))
        assertTrue(HardwareScan.gpuPoints("Mali-G710 MC10") > HardwareScan.gpuPoints("Mali-G57 MC2"))
        assertTrue(HardwareScan.gpuPoints("Immortalis-G715") >= 36)
        assertTrue(HardwareScan.gpuPoints("Xclipse 940") >= 36)
        assertEquals(0, HardwareScan.gpuPoints(null))
        assertEquals(10, HardwareScan.gpuPoints("Some Unknown GPU"))
    }

    @Test
    fun recentSpeedOnlyLowersAutoPick() {
        val flagship = scan()
        assertEquals(
            PerformanceProfile.QUALITY,
            flagship.forGame(SystemID.PSP, 100),
        )
        assertEquals(
            PerformanceProfile.BALANCED,
            flagship.forGame(SystemID.PSP, 90),
        )
        assertEquals(
            PerformanceProfile.SPEED,
            flagship.forGame(SystemID.PSP, 80),
        )
        assertEquals(
            PerformanceProfile.BALANCED,
            flagship.forGame(SystemID.PS2_DISC, null),
        )
    }

    @Test
    fun cacheRoundTripsAndInvalidatesOnFingerprintOrAppVersion() {
        val original = scan().copy(thermalHeadroom = 0.42f)
        val decoded = HardwareScan.decode(original.encode())
        assertEquals(original.copy(thermalHeadroom = null), decoded)
        assertTrue(
            HardwareScan.cacheValid(decoded, original.fingerprint, original.appVersionCode),
        )
        assertFalse(HardwareScan.cacheValid(decoded, "other/fingerprint", original.appVersionCode))
        assertFalse(HardwareScan.cacheValid(decoded, original.fingerprint, original.appVersionCode + 1))
        assertFalse(HardwareScan.cacheValid(null, original.fingerprint, original.appVersionCode))
        assertFalse(
            HardwareScan.cacheValid(
                decoded?.copy(ramTotalMiB = 0),
                original.fingerprint,
                original.appVersionCode,
            ),
        )
    }
}
