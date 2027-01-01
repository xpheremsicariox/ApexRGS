package com.pheremsicario.apexrgs.app.shared.coreoptions

import com.pheremsicario.apexrgs.R

internal object CoreOptionHelp {
    fun description(key: String): Int = mapped(key) ?: R.string.core_help_unknown

    /** Null for unmapped keys, so callers can leave the row bare. */
    fun descriptionOrNull(key: String): Int? = mapped(key)

    private fun mapped(key: String): Int? =
        when (key) {
            "dolphin_efb_scale" -> R.string.core_help_resolution
            "mupen64plus-43screensize" -> R.string.core_help_resolution
            "ppsspp_internal_resolution" -> R.string.core_help_resolution
            // Every emulated-CPU clock / overclock row, curated or
            // surfaced as a core extra, gets the same plain help.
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
            -> R.string.core_help_clock
            "dolphin_shader_compilation_mode" -> R.string.core_help_shaders
            "dolphin_main_cpu_thread" -> R.string.core_help_dual_core
            "dolphin_sync_gpu" -> R.string.core_help_sync_gpu
            "stella_filter" -> R.string.core_help_tv_filter
            "genesis_plus_gx_blargg_ntsc_filter" -> R.string.core_help_tv_filter
            "stella_crop_hoverscan" -> R.string.core_help_crop
            "fceumm_overscan_h" -> R.string.core_help_crop
            "fceumm_overscan_v" -> R.string.core_help_crop
            "genesis_plus_gx_overscan" -> R.string.core_help_crop
            "fceumm_nospritelimit" -> R.string.core_help_sprites
            "genesis_plus_gx_no_sprite_limit" -> R.string.core_help_sprites
            "genesis_plus_gx_lcd_filter" -> R.string.core_help_lcd
            "gambatte_mix_frames" -> R.string.core_help_lcd
            "mgba_interframe_blending" -> R.string.core_help_lcd
            "gambatte_gb_colorization" -> R.string.core_help_gb_color
            "gambatte_gb_internal_palette" -> R.string.core_help_gb_color
            "wswan_mono_palette" -> R.string.core_help_gb_color
            "gambatte_dark_filter_level" -> R.string.core_help_brightness
            "gambatte_gbc_color_correction" -> R.string.core_help_color_correction
            "mgba_color_correction" -> R.string.core_help_color_correction
            "mgba_solar_sensor_level" -> R.string.core_help_solar
            "mgba_frameskip" -> R.string.core_help_frameskip
            "pcsx_rearmed_frameskip" -> R.string.core_help_frameskip
            "ppsspp_frameskip" -> R.string.core_help_frameskip
            "fbneo-frameskip" -> R.string.core_help_frameskip
            "mupen64plus-cpucore" -> R.string.core_help_cpu
            "ppsspp_cpu_core" -> R.string.core_help_cpu
            "pcsx_rearmed_drc" -> R.string.core_help_cpu
            "mupen64plus-BilinearMode" -> R.string.core_help_bilinear
            "mupen64plus-pak1" -> R.string.core_help_pak
            "mupen64plus-pak2" -> R.string.core_help_pak
            "ppsspp_auto_frameskip" -> R.string.core_help_auto_skip
            "ppsspp_texture_scaling_level" -> R.string.core_help_texture_scale
            "handy_rot" -> R.string.core_help_rotate
            "wswan_rotate_display" -> R.string.core_help_rotate
            else -> null
        }
}
