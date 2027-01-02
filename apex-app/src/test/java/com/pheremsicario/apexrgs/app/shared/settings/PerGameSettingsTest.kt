package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerGameSettingsTest {
    private val ps2Key = "ps2_disc|content://Games/A.iso"
    private val pspKey = "psp|content://Games/B.iso"

    @Test
    fun resetRemovesPresetAndEveryPerGameRowForPs2() {
        val prefs = FakePrefs()
        val keys = Ps2Graphics.Keys(ps2Key)
        Ps2PresetStore.apply(prefs, keys, "quality")
        prefs
            .edit()
            .putString(keys.aspectRatio, "16:9")
            .putString(keys.deinterlacing, "Bob TFF")
            .putString(keys.renderer, "Software")
            .putString(keys.swThreads, "4")
            .putBoolean(keys.showFps, true)
            .putBoolean(keys.fastBoot, false)
            .putString("unrelated_global_setting", "keep")
            .apply()
        LaunchCrashFlag.markStarted(prefs, ps2Key, 1000)

        GameSettingsReset.reset(prefs, SystemID.PS2_DISC, ps2Key)

        for (key in GameSettingsReset.keys(SystemID.PS2_DISC, ps2Key)) {
            assertFalse("still present: $key", prefs.contains(key))
        }
        assertEquals("keep", prefs.getString("unrelated_global_setting", null))
        // Reset acknowledges the crash, so the notice clears.
        assertFalse(LaunchCrashFlag.lastLaunchCrashed(prefs, ps2Key))
        // Next launch derives Auto again, not the old preset.
        val (values, present) = Ps2PresetStore.snapshot(prefs, keys)
        assertEquals(
            "inherit",
            Ps2Graphics.deriveLabel(prefs.getString(keys.profile, null), values, present),
        )
    }

    @Test
    fun resetOnlyTouchesThatGameAndSystemProfile() {
        val prefs = FakePrefs()
        val otherKeys = Ps2Graphics.Keys("ps2_disc|content://Games/Other.iso")
        Ps2PresetStore.apply(prefs, otherKeys, "speed")
        prefs
            .edit()
            .putString(PerformanceProfile.forGameKey(SystemID.PSP, pspKey), "quality")
            .putString(PerformanceProfile.preferenceKey(SystemID.PSP), "balanced")
            .apply()

        GameSettingsReset.reset(prefs, SystemID.PSP, pspKey)

        assertFalse(prefs.contains(PerformanceProfile.forGameKey(SystemID.PSP, pspKey)))
        assertEquals(
            "balanced",
            prefs.getString(PerformanceProfile.preferenceKey(SystemID.PSP), null),
        )
        assertEquals("speed", prefs.getString(otherKeys.profile, null))
        assertEquals("1x", prefs.getString(otherKeys.scale, null))
    }

    @Test
    fun crashFlagReadsStartedUntilCleanExit() {
        val prefs = FakePrefs()
        assertFalse(LaunchCrashFlag.lastLaunchCrashed(prefs, ps2Key))
        LaunchCrashFlag.markStarted(prefs, ps2Key, 1000)
        assertTrue(LaunchCrashFlag.lastLaunchCrashed(prefs, ps2Key))
        // Another game is unaffected.
        assertFalse(LaunchCrashFlag.lastLaunchCrashed(prefs, pspKey))
        LaunchCrashFlag.markCleanExit(prefs, ps2Key, 2000)
        assertFalse(LaunchCrashFlag.lastLaunchCrashed(prefs, ps2Key))
        // Relaunch after a clean exit starts the cycle again.
        LaunchCrashFlag.markStarted(prefs, ps2Key, 3000)
        assertTrue(LaunchCrashFlag.lastLaunchCrashed(prefs, ps2Key))
    }

    @Test
    fun resetKeysCoverPresetBaseAndOwnedRows() {
        val keys = GameSettingsReset.keys(SystemID.PS2_DISC, ps2Key)
        val ps2Keys = Ps2Graphics.Keys(ps2Key)
        assertTrue(ps2Keys.profile in keys)
        assertTrue(ps2Keys.presetBase in keys)
        assertTrue(ps2Keys.frameCap in keys)
        assertTrue(ps2Keys.audioBuffer in keys)
        assertTrue(ps2Keys.aspectRatio in keys)
        assertTrue(ps2Keys.renderer in keys)
        assertTrue(ps2Keys.swThreads in keys)
        assertTrue(ps2Keys.showFps in keys)
        assertTrue(ps2Keys.fastBoot in keys)
        assertTrue(ps2Keys.eeCycleRate in keys)
        assertEquals(
            listOf(PerformanceProfile.forGameKey(SystemID.PSP, pspKey)),
            GameSettingsReset.keys(SystemID.PSP, pspKey),
        )
    }

    private class FakePrefs : SharedPreferences {
        private val map = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = map.toMutableMap()

        override fun getString(
            key: String,
            defValue: String?,
        ): String? = map[key] as? String ?: defValue

        override fun getStringSet(
            key: String,
            defValues: MutableSet<String>?,
        ): MutableSet<String>? = defValues

        override fun getInt(
            key: String,
            defValue: Int,
        ): Int = map[key] as? Int ?: defValue

        override fun getLong(
            key: String,
            defValue: Long,
        ): Long = map[key] as? Long ?: defValue

        override fun getFloat(
            key: String,
            defValue: Float,
        ): Float = map[key] as? Float ?: defValue

        override fun getBoolean(
            key: String,
            defValue: Boolean,
        ): Boolean = map[key] as? Boolean ?: defValue

        override fun contains(key: String): Boolean = key in map

        override fun edit(): SharedPreferences.Editor = Editor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class Editor : SharedPreferences.Editor {
            override fun putString(
                key: String,
                value: String?,
            ) = apply { map[key] = value }

            override fun putStringSet(
                key: String,
                values: MutableSet<String>?,
            ) = apply { map[key] = values }

            override fun putInt(
                key: String,
                value: Int,
            ) = apply { map[key] = value }

            override fun putLong(
                key: String,
                value: Long,
            ) = apply { map[key] = value }

            override fun putFloat(
                key: String,
                value: Float,
            ) = apply { map[key] = value }

            override fun putBoolean(
                key: String,
                value: Boolean,
            ) = apply { map[key] = value }

            override fun remove(key: String) = apply { map.remove(key) }

            override fun clear() = apply { map.clear() }

            override fun commit(): Boolean = true

            override fun apply() = Unit
        }
    }
}
