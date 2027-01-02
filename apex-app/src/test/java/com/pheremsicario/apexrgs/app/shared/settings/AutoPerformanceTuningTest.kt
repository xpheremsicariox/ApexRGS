package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPerformanceTuningTest {
    private fun values(
        frameCap: String = "native",
        adaptiveOutput: String = "true",
        scale: String = "2x",
        anisotropic: String = "2x",
        blending: String = "Medium",
        eeCycleRate: String = "100% (default)",
    ): Map<String, String> =
        mapOf(
            "frameCap" to frameCap,
            "adaptiveOutput" to adaptiveOutput,
            "scale" to scale,
            "anisotropicFiltering" to anisotropic,
            "blendingAccuracy" to blending,
            "eeCycleRate" to eeCycleRate,
        )

    /** Feed one full window at [speed]; returns the last decision. */
    private fun TuningEngine.window(
        speed: Int,
        values: Map<String, String>,
    ): TuningDecision {
        var decision: TuningDecision = TuningDecision.None(state)
        repeat(TuningEngine.WINDOW_SAMPLES) {
            decision = record(speed, fastForward = false, values = values)
        }
        return decision
    }

    @Test
    fun ladderStepsOneSettingAtATimeLiveFirst() {
        assertEquals(
            TuningStep(TuningSetting.FRAME_CAP, "native", "30"),
            TuningLadder.nextStep(values(), emptySet()),
        )
        assertEquals(
            TuningStep(TuningSetting.ADAPTIVE_OUTPUT, "false", "true"),
            TuningLadder.nextStep(values(frameCap = "30", adaptiveOutput = "false"), emptySet()),
        )
        assertEquals(
            TuningStep(TuningSetting.SCALE, "2x", "1x"),
            TuningLadder.nextStep(values(frameCap = "30"), emptySet()),
        )
        assertEquals(
            TuningStep(TuningSetting.ANISOTROPIC, "2x", "disabled"),
            TuningLadder.nextStep(values(frameCap = "30", scale = "1x"), emptySet()),
        )
        assertEquals(
            TuningStep(TuningSetting.BLENDING, "Medium", "Basic"),
            TuningLadder.nextStep(
                values(frameCap = "30", scale = "1x", anisotropic = "disabled"),
                emptySet(),
            ),
        )
        assertEquals(
            TuningStep(TuningSetting.EE_CYCLE_RATE, "100% (default)", "75%"),
            TuningLadder.nextStep(
                values(
                    frameCap = "30",
                    scale = "1x",
                    anisotropic = "disabled",
                    blending = "Basic",
                ),
                emptySet(),
            ),
        )
    }

    @Test
    fun ladderStopsAtFloorAndSkipsBlockedSettings() {
        val floor =
            values(
                frameCap = "30",
                scale = "1x",
                anisotropic = "disabled",
                blending = "Basic",
                eeCycleRate = "75%",
            )
        assertNull(TuningLadder.nextStep(floor, emptySet()))
        // Blending and EE never go below the preset-trusted floors.
        assertNull(
            TuningLadder.nextStep(
                floor.copy(blending = "Minimum", eeCycleRate = "50%"),
                emptySet(),
            ),
        )
        assertEquals(
            TuningStep(TuningSetting.SCALE, "2x", "1x"),
            TuningLadder.nextStep(values(), setOf(TuningSetting.FRAME_CAP)),
        )
    }

    private fun Map<String, String>.copy(
        blending: String = getValue("blendingAccuracy"),
        eeCycleRate: String = getValue("eeCycleRate"),
    ): Map<String, String> = this + mapOf("blendingAccuracy" to blending, "eeCycleRate" to eeCycleRate)

    @Test
    fun warmupWindowIsNeverJudgedAndFullSpeedNeedsNoStep() {
        val engine = TuningEngine(TuningState())
        // Boot window at low speed: ignored.
        assertTrue(engine.window(60, values()) is TuningDecision.None)
        assertEquals(TuningStatus.WATCHING, engine.state.status)
        assertTrue(engine.window(100, values()) is TuningDecision.None)
        assertEquals(TuningStatus.FULL_SPEED, engine.state.status)
        assertNull(engine.state.trial)
    }

    @Test
    fun slowWindowAppliesOneLiveStepAndKeepsItWhenSpeedImproves() {
        val engine = TuningEngine(TuningState())
        engine.window(100, values())
        val applied = engine.window(80, values())
        assertTrue(applied is TuningDecision.ApplyStep)
        val step = (applied as TuningDecision.ApplyStep).step
        assertEquals(TuningSetting.FRAME_CAP, step.setting)
        assertEquals(80, engine.state.trial?.baseline)
        assertEquals(true, engine.state.trial?.armed)
        assertEquals(TuningStatus.TRIAL_LIVE, engine.state.status)

        val kept = engine.window(97, values(frameCap = "30"))
        assertTrue(kept is TuningDecision.KeepStep)
        assertNull(engine.state.trial)
        assertEquals(TuningStatus.KEPT, engine.state.status)
        assertTrue(engine.state.statusText().contains("80% → 97%"))
    }

    @Test
    fun stepThatDoesNotHelpIsRevertedAndNeverRetried() {
        val engine = TuningEngine(TuningState())
        engine.window(100, values())
        engine.window(80, values())
        // Flat speed: no real improvement, put the frame cap back.
        val reverted = engine.window(81, values(frameCap = "30"))
        assertTrue(reverted is TuningDecision.RevertStep)
        assertEquals("native", (reverted as TuningDecision.RevertStep).step.from)
        assertEquals(setOf(TuningSetting.FRAME_CAP), engine.state.blocked)
        assertEquals(TuningStatus.REVERTED, engine.state.status)

        // Still slow: the ladder moves on instead of retrying the cap.
        val next = engine.window(80, values())
        assertTrue(next is TuningDecision.ApplyStep)
        assertEquals(
            TuningSetting.SCALE,
            (next as TuningDecision.ApplyStep).step.setting,
        )
        assertEquals(TuningStatus.TRIAL_NEXT_LAUNCH, engine.state.status)
    }

    @Test
    fun nextLaunchTrialIsNotJudgedUntilArmed() {
        val engine = TuningEngine(TuningState(blocked = setOf(TuningSetting.FRAME_CAP)))
        engine.window(100, values())
        engine.window(75, values())
        assertEquals(
            TuningSetting.SCALE,
            engine.state.trial
                ?.step
                ?.setting,
        )
        assertEquals(false, engine.state.trial?.armed)
        // Same session still runs 2x: even a fast window proves nothing.
        assertTrue(engine.window(100, values(scale = "1x")) is TuningDecision.None)
        assertEquals(TuningStatus.TRIAL_NEXT_LAUNCH, engine.state.status)

        // Next launch arms the trial; now the window judges it.
        val armed =
            TuningEngine(
                engine.state.copy(trial = engine.state.trial?.copy(armed = true)),
            )
        armed.window(75, values(scale = "1x"))
        val kept = armed.window(96, values(scale = "1x"))
        assertTrue(kept is TuningDecision.KeepStep)
    }

    @Test
    fun floorStatusWhenNothingLeftToLower() {
        val floor =
            values(
                frameCap = "30",
                scale = "1x",
                anisotropic = "disabled",
                blending = "Basic",
                eeCycleRate = "75%",
            )
        val engine = TuningEngine(TuningState())
        engine.window(100, floor)
        assertTrue(engine.window(70, floor) is TuningDecision.None)
        assertEquals(TuningStatus.FLOOR, engine.state.status)
        assertNull(engine.state.trial)
    }

    @Test
    fun fastForwardAndInvalidSamplesResetTheWindow() {
        val engine = TuningEngine(TuningState())
        engine.window(100, values())
        repeat(TuningEngine.WINDOW_SAMPLES - 1) {
            engine.record(70, fastForward = false, values = values())
        }
        engine.record(70, fastForward = true, values = values())
        // One more slow sample is not a window any more.
        val decision = engine.record(70, fastForward = false, values = values())
        assertTrue(decision is TuningDecision.None)
        assertNull(engine.state.trial)
        engine.record(null, fastForward = false, values = values())
        assertNull(engine.state.trial)
    }

    @Test
    fun stateRoundTripsThroughEncoding() {
        val state =
            TuningState(
                blocked = setOf(TuningSetting.FRAME_CAP, TuningSetting.BLENDING),
                trial =
                    TuningTrial(
                        TuningStep(TuningSetting.EE_CYCLE_RATE, "100% (default)", "75%"),
                        baseline = 82,
                        armed = true,
                    ),
                status = TuningStatus.TRIAL_NEXT_LAUNCH,
                statusStep =
                    TuningStep(TuningSetting.EE_CYCLE_RATE, "100% (default)", "75%"),
                statusFromSpeed = 82,
            )
        assertEquals(state, TuningState.decode(state.encode()))
        assertEquals(TuningState(), TuningState.decode(null))
        assertEquals(TuningState(), TuningState.decode("garbage"))
    }

    @Test
    fun crashWithArmedTrialRevertsAndBlocksTheSetting() {
        val prefs = FakePrefs()
        val gameKey = "ps2_disc|content://Games/A.iso"
        val keys = Ps2Graphics.Keys(gameKey)
        AutoTuningStore.setEnabled(prefs, keys, true)
        // Trial written and armed, resolution already lowered.
        prefs.edit().putString(keys.scale, "1x").commit()
        AutoTuningStore.saveState(
            prefs,
            keys,
            TuningState(
                trial =
                    TuningTrial(
                        TuningStep(TuningSetting.SCALE, "2x", "1x"),
                        baseline = 75,
                        armed = true,
                    ),
                status = TuningStatus.TRIAL_NEXT_LAUNCH,
            ),
        )

        AutoTuningStore.onLaunch(prefs, gameKey, lastLaunchCrashed = true)

        assertEquals("2x", prefs.getString(keys.scale, null))
        val state = AutoTuningStore.loadState(prefs, keys)
        assertNull(state.trial)
        assertEquals(setOf(TuningSetting.SCALE), state.blocked)
        assertEquals(TuningStatus.CRASH_REVERTED, state.status)
    }

    @Test
    fun cleanLaunchArmsNextLaunchTrialAndOptOutUndoesIt() {
        val prefs = FakePrefs()
        val gameKey = "ps2_disc|content://Games/A.iso"
        val keys = Ps2Graphics.Keys(gameKey)
        AutoTuningStore.setEnabled(prefs, keys, true)
        prefs.edit().putString(keys.frameCap, "30").commit()
        AutoTuningStore.saveState(
            prefs,
            keys,
            TuningState(
                trial =
                    TuningTrial(
                        TuningStep(TuningSetting.FRAME_CAP, "native", "30"),
                        baseline = 80,
                        armed = false,
                    ),
            ),
        )

        AutoTuningStore.onLaunch(prefs, gameKey, lastLaunchCrashed = false)
        assertEquals(true, AutoTuningStore.loadState(prefs, keys).trial?.armed)
        assertEquals("30", prefs.getString(keys.frameCap, null))

        // Opting out restores the row instead of stranding the trial.
        val reverted = AutoTuningStore.setEnabled(prefs, keys, false)
        assertEquals(TuningSetting.FRAME_CAP, reverted?.setting)
        assertEquals("native", prefs.getString(keys.frameCap, null))
        assertFalse(AutoTuningStore.isEnabled(prefs, keys))
        assertEquals(TuningState(), AutoTuningStore.loadState(prefs, keys))
    }

    @Test
    fun tuningIsOffByDefaultAndLaunchHookIgnoresIt() {
        val prefs = FakePrefs()
        val gameKey = "ps2_disc|content://Games/A.iso"
        val keys = Ps2Graphics.Keys(gameKey)
        assertFalse(AutoTuningStore.isEnabled(prefs, keys))
        AutoTuningStore.onLaunch(prefs, gameKey, lastLaunchCrashed = true)
        assertEquals(TuningState(), AutoTuningStore.loadState(prefs, keys))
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
