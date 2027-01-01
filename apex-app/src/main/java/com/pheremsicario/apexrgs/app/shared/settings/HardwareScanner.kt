package com.pheremsicario.apexrgs.app.shared.settings

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES30
import android.os.Build
import android.os.PowerManager
import android.view.Display

/**
 * Reads [HardwareScan] from the device itself: Build fields, activity /
 * display / audio / power managers, PackageManager feature flags and a
 * throwaway EGL pbuffer context for the GPU strings. Vulkan presence
 * and version come from PackageManager features only — libvulkan is
 * never loaded, and no Vulkan renderer exists to feed.
 */
object HardwareScanner {
    private const val CACHE_KEY = "hardware_scan_cache_v1"

    data class GpuInfo(
        val renderer: String?,
        val vendor: String?,
        val version: String?,
        val extensionsCount: Int,
        val maxTextureSize: Int,
    )

    /**
     * Cached scan when fingerprint and app version still match;
     * otherwise a fresh scan that replaces the cache. Thermal
     * headroom is always read live. Call off the main thread: the
     * first scan creates an EGL context.
     */
    fun get(
        context: Context,
        prefs: SharedPreferences,
    ): HardwareScan {
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val versionCode = appVersionCode(context)
        val cached = prefs.getString(CACHE_KEY, null)?.let(HardwareScan::decode)
        val scan =
            if (HardwareScan.cacheValid(cached, fingerprint, versionCode)) {
                cached!!
            } else {
                scan(context, fingerprint, versionCode).also {
                    prefs.edit().putString(CACHE_KEY, it.encode()).apply()
                }
            }
        return scan.copy(thermalHeadroom = thermalHeadroom(context))
    }

    fun scan(
        context: Context,
        fingerprint: String = Build.FINGERPRINT.orEmpty(),
        versionCode: Long = appVersionCode(context),
    ): HardwareScan {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memory)
        val gpu = gpuInfo()
        val (vulkanPresent, vulkanVersion) = vulkanFeature(context)
        val display = primaryDisplay(context)
        val modes =
            display
                ?.supportedModes
                ?.map { Triple(it.physicalWidth, it.physicalHeight, it.refreshRate) }
                ?.distinct()
                ?.sortedWith(compareByDescending<Triple<Int, Int, Float>> { it.third }.thenByDescending { it.first })
                .orEmpty()
        val audioManager = context.getSystemService(AudioManager::class.java)
        return HardwareScan(
            socManufacturer =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MANUFACTURER else null,
            socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else null,
            board = Build.BOARD,
            hardware = Build.HARDWARE,
            abis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
            ramTotalMiB = memory.totalMem / (1024 * 1024),
            memoryClassMiB = activityManager?.memoryClass ?: 0,
            largeMemoryClassMiB = activityManager?.largeMemoryClass ?: 0,
            lowRam = activityManager?.isLowRamDevice ?: false,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            gpuRenderer = gpu?.renderer,
            gpuVendor = gpu?.vendor,
            glVersion = gpu?.version,
            glExtensionsCount = gpu?.extensionsCount ?: 0,
            maxTextureSize = gpu?.maxTextureSize ?: 0,
            glesVersion = activityManager?.deviceConfigurationInfo?.reqGlEsVersion ?: 0,
            vulkanPresent = vulkanPresent,
            vulkanVersion = vulkanVersion,
            displayRefreshHz = display?.refreshRate ?: modes.firstOrNull()?.third ?: 0f,
            displayModes = modes.map { "${it.first} x ${it.second} @ ${it.third.toInt()} Hz" },
            audioSampleRate =
                audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0,
            audioFramesPerBuffer =
                audioManager
                    ?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
                    ?.toIntOrNull() ?: 0,
            lowLatencyAudioFeature =
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY),
            thermalHeadroom = thermalHeadroom(context),
            fingerprint = fingerprint,
            appVersionCode = versionCode,
        )
    }

    private fun appVersionCode(context: Context): Long =
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        }.getOrDefault(0)

    private fun primaryDisplay(context: Context): Display? =
        runCatching {
            context
                .getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()

    /** Feature-flag detection only; the version is the packed Vulkan version. */
    private fun vulkanFeature(context: Context): Pair<Boolean, Int> {
        val packageManager = context.packageManager
        val present =
            packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
                packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
        if (!present) return false to 0
        val version =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                packageManager.systemAvailableFeatures
                    .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                    ?.version ?: 0
            } else {
                0
            }
        return true to version
    }

    private fun thermalHeadroom(context: Context): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return null
        val headroom = runCatching { powerManager.getThermalHeadroom(10) }.getOrNull()
        return headroom?.takeIf { !it.isNaN() }
    }

    /**
     * GPU strings from a 1x1 pbuffer context, GLES3 first so the
     * extension count can use glGetStringi, GLES2 as fallback. The
     * context is destroyed before returning; nothing renders.
     */
    fun gpuInfo(): GpuInfo? = probeGpu(es3 = true) ?: probeGpu(es3 = false)

    private fun probeGpu(es3: Boolean): GpuInfo? =
        runCatching {
            val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
            try {
                val renderableBit = if (es3) 0x0040 else EGL14.EGL_OPENGL_ES2_BIT // EGL_OPENGL_ES3_BIT
                val configAttribs =
                    intArrayOf(
                        EGL14.EGL_RENDERABLE_TYPE,
                        renderableBit,
                        EGL14.EGL_SURFACE_TYPE,
                        EGL14.EGL_PBUFFER_BIT,
                        EGL14.EGL_NONE,
                    )
                val configs = arrayOfNulls<EGLConfig>(1)
                val numConfigs = IntArray(1)
                if (!EGL14.eglChooseConfig(
                        display,
                        configAttribs,
                        0,
                        configs,
                        0,
                        1,
                        numConfigs,
                        0,
                    ) ||
                    numConfigs[0] == 0
                ) {
                    return null
                }
                val contextAttribs =
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, if (es3) 3 else 2, EGL14.EGL_NONE)
                val eglContext: EGLContext =
                    EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
                if (eglContext == EGL14.EGL_NO_CONTEXT) return null
                try {
                    val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
                    val surface: EGLSurface =
                        EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttribs, 0)
                    if (surface == EGL14.EGL_NO_SURFACE) return null
                    try {
                        if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) return null
                        val maxTexture = IntArray(1)
                        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTexture, 0)
                        GpuInfo(
                            renderer = GLES20.glGetString(GLES20.GL_RENDERER),
                            vendor = GLES20.glGetString(GLES20.GL_VENDOR),
                            version = GLES20.glGetString(GLES20.GL_VERSION),
                            extensionsCount = extensionsCount(es3),
                            maxTextureSize = maxTexture[0],
                        )
                    } finally {
                        EGL14.eglMakeCurrent(
                            display,
                            EGL14.EGL_NO_SURFACE,
                            EGL14.EGL_NO_SURFACE,
                            EGL14.EGL_NO_CONTEXT,
                        )
                        EGL14.eglDestroySurface(display, surface)
                    }
                } finally {
                    EGL14.eglDestroyContext(display, eglContext)
                }
            } finally {
                EGL14.eglTerminate(display)
            }
        }.getOrNull()

    private fun extensionsCount(es3: Boolean): Int {
        if (es3) {
            val count = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_NUM_EXTENSIONS, count, 0)
            if (count[0] > 0) return count[0]
        }
        return GLES20
            .glGetString(GLES20.GL_EXTENSIONS)
            ?.split(' ')
            ?.count { it.isNotEmpty() }
            ?: 0
    }
}
