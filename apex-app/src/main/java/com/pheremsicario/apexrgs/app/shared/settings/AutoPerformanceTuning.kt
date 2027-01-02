package com.pheremsicario.apexrgs.app.shared.settings

import android.content.SharedPreferences

/**
 * Automatic Performance Tuning: per-game, opt-in, PS2 only (the rows it
 * steps are the PS2 preset rows). It watches emulation speed in windows,
 * lowers ONE setting at a time, keeps the step only when speed really
 * improves, and puts it back when it does not help or the game crashed
 * with the trial in place. The player's own preset tap or manual tweak
 * always wins and cancels any pending trial.
 *
 * Live frontend levers go first: the frame cap applies immediately.
 * Every other row is a launch snapshot (see [Ps2Graphics]), so those
 * steps are written now, clearly labelled next-launch, and only judged
 * in a session that actually started with the new value.
 */
enum class TuningSetting(
    val field: String,
    val label: String,
    val live: Boolean,
) {
    FRAME_CAP("frameCap", "Frame cap", true),
    ADAPTIVE_OUTPUT("adaptiveOutput", "Adaptive output", false),
    SCALE("scale", "Resolution", false),
    ANISOTROPIC("anisotropicFiltering", "Anisotropic filtering", false),
    BLENDING("blendingAccuracy", "Blending accuracy", false),
    EE_CYCLE_RATE("eeCycleRate", "Clock Speed (CPU)", false),
    ;

    companion object {
        fun fromField(field: String): TuningSetting? = entries.find { it.field == field }
    }
}

/** One ladder step: [setting] moves [from] -> [to], nothing else changes. */
data class TuningStep(
    val setting: TuningSetting,
    val from: String,
    val to: String,
) {
    fun describe(): String =
        when (setting) {
            TuningSetting.FRAME_CAP -> "frame cap $to FPS"
            TuningSetting.ADAPTIVE_OUTPUT -> "adaptive output on"
            TuningSetting.SCALE -> "resolution $to"
            TuningSetting.ANISOTROPIC ->
                if (to == "disabled") "anisotropic filtering off" else "anisotropic filtering $to"
            TuningSetting.BLENDING -> "blending accuracy $to"
            TuningSetting.EE_CYCLE_RATE -> "Clock Speed (CPU) $to"
        }
}

/**
 * A step that has been written but not yet judged. [armed] means the
 * current session actually started with [step]'s value (always true for
 * the live frame cap; next-launch steps arm at the following launch).
 * [baseline] is the median speed that triggered the step.
 */
data class TuningTrial(
    val step: TuningStep,
    val baseline: Int,
    val armed: Boolean,
)

/** Plain status shown under the toggle; stored as a code, never prose. */
enum class TuningStatus {
    WATCHING,
    FULL_SPEED,
    TRIAL_LIVE,
    TRIAL_NEXT_LAUNCH,
    KEPT,
    REVERTED,
    CRASH_REVERTED,
    FLOOR,
}

/** Persisted per-game tuning state. */
data class TuningState(
    val blocked: Set<TuningSetting> = emptySet(),
    val trial: TuningTrial? = null,
    val status: TuningStatus = TuningStatus.WATCHING,
    val statusStep: TuningStep? = null,
    val statusFromSpeed: Int? = null,
    val statusToSpeed: Int? = null,
) {
    fun statusText(): String =
        when (status) {
            TuningStatus.WATCHING -> "Watching this game's speed…"
            TuningStatus.FULL_SPEED -> "Running at full speed — no changes needed."
            TuningStatus.TRIAL_LIVE ->
                "Trying ${statusStep?.describe() ?: "a lighter setting"} — watching if it helps."
            TuningStatus.TRIAL_NEXT_LAUNCH ->
                "Set ${statusStep?.describe() ?: "a lighter setting"} for next launch — " +
                    "then I'll check if it helped."
            TuningStatus.KEPT ->
                "${statusStep?.describe()?.replaceFirstChar { it.uppercase() } ?: "That change"} " +
                    "helped (${statusFromSpeed ?: "—"}% → ${statusToSpeed ?: "—"}%) — keeping it."
            TuningStatus.REVERTED ->
                "${statusStep?.describe()?.replaceFirstChar { it.uppercase() } ?: "That change"} " +
                    "didn't help — put it back."
            TuningStatus.CRASH_REVERTED ->
                "Last launch crashed — undid the ${statusStep?.setting?.label?.lowercase() ?: "last"} change."
            TuningStatus.FLOOR -> "At the lightest settings — nothing left to lower."
        }

    /** Pipe-joined; row values never contain a pipe. */
    fun encode(): String =
        listOf(
            "v1",
            blocked.joinToString(",") { it.field },
            trial?.let {
                listOf(it.step.setting.field, it.step.from, it.step.to, it.baseline, it.armed)
                    .joinToString(",")
            } ?: "",
            status.name,
            statusStep?.let { listOf(it.setting.field, it.from, it.to).joinToString(",") } ?: "",
            statusFromSpeed?.toString() ?: "",
            statusToSpeed?.toString() ?: "",
        ).joinToString("|")

    companion object {
        fun decode(raw: String?): TuningState {
            val parts = raw?.split("|") ?: return TuningState()
            if (parts.size != 7 || parts[0] != "v1") return TuningState()

            fun step(text: String): TuningStep? {
                val fields = text.split(",")
                if (fields.size < 3) return null
                val setting = TuningSetting.fromField(fields[0]) ?: return null
                return TuningStep(setting, fields[1], fields[2])
            }
            val trialFields = parts[2].split(",")
            val trial =
                step(parts[2])?.let {
                    TuningTrial(
                        step = it,
                        baseline = trialFields.getOrNull(3)?.toIntOrNull() ?: return TuningState(),
                        armed = trialFields.getOrNull(4)?.toBooleanStrictOrNull() ?: false,
                    )
                }
            return TuningState(
                blocked =
                    parts[1].split(",").mapNotNull { TuningSetting.fromField(it) }.toSet(),
                trial = trial,
                status = TuningStatus.entries.find { it.name == parts[3] } ?: TuningStatus.WATCHING,
                statusStep = step(parts[4]),
                statusFromSpeed = parts[5].toIntOrNull(),
                statusToSpeed = parts[6].toIntOrNull(),
            )
        }
    }
}

/** What the caller must do after a window is judged. */
sealed interface TuningDecision {
    val state: TuningState

    /** Nothing to apply; [state] may still carry a new status to persist. */
    data class None(
        override val state: TuningState,
    ) : TuningDecision

    /** Write [step] (and apply live when its setting is live). */
    data class ApplyStep(
        override val state: TuningState,
        val step: TuningStep,
    ) : TuningDecision

    /** Trial judged good: the written value stays. */
    data class KeepStep(
        override val state: TuningState,
        val step: TuningStep,
    ) : TuningDecision

    /** Trial judged bad: write the step's original value back. */
    data class RevertStep(
        override val state: TuningState,
        val step: TuningStep,
    ) : TuningDecision
}

/**
 * The ladder. One notch at a time, live lever first, floors chosen to
 * stay inside settings the presets already trust: blending never goes
 * below Basic and EE never below 75% (both bought core warning boxes
 * and crash risk on Mali when the old Speed bundle went further).
 * A setting in [blocked] failed a trial before and is never retried.
 */
object TuningLadder {
    fun nextStep(
        values: Map<String, String>,
        blocked: Set<TuningSetting>,
    ): TuningStep? {
        for (setting in TuningSetting.entries) {
            if (setting in blocked) continue
            val current = values[setting.field] ?: continue
            val to = lower(setting, current) ?: continue
            return TuningStep(setting, current, to)
        }
        return null
    }

    private fun lower(
        setting: TuningSetting,
        current: String,
    ): String? =
        when (setting) {
            TuningSetting.FRAME_CAP -> if (current == "30") null else "30"
            TuningSetting.ADAPTIVE_OUTPUT -> if (current == "true") null else "true"
            TuningSetting.SCALE ->
                when (current) {
                    "4x" -> "3x"
                    "3x" -> "2x"
                    "2x" -> "1x"
                    else -> null // 1x, or auto which already launches at 1x
                }
            TuningSetting.ANISOTROPIC ->
                when (current) {
                    "16x" -> "8x"
                    "8x" -> "4x"
                    "4x" -> "2x"
                    "2x" -> "disabled"
                    else -> null
                }
            TuningSetting.BLENDING ->
                when (current) {
                    "Maximum" -> "Full"
                    "Full" -> "High"
                    "High" -> "Medium"
                    "Medium" -> "Basic"
                    else -> null
                }
            TuningSetting.EE_CYCLE_RATE ->
                when (current) {
                    "300%", "180%", "130%" -> "100% (default)"
                    "100% (default)" -> "75%"
                    else -> null
                }
        }
}

/**
 * Pure window judge. Feed one emulation-speed sample per second;
 * a window is [WINDOW_SAMPLES] valid samples judged by median, so a
 * loading stall or one heavy room cannot trigger a step. Fast-forward,
 * menus and invalid readings reset the partial window. The first full
 * window of a session is warmup (boot logos, shader compile) and is
 * never judged.
 */
class TuningEngine(
    initial: TuningState,
) {
    var state: TuningState = initial
        private set

    private val samples = ArrayDeque<Int>()
    private var warmupDone = false

    fun record(
        speedPercent: Int?,
        fastForward: Boolean,
        values: Map<String, String>,
    ): TuningDecision {
        if (fastForward || speedPercent == null || speedPercent !in 1..110) {
            samples.clear()
            return TuningDecision.None(state)
        }
        samples.addLast(speedPercent)
        if (samples.size < WINDOW_SAMPLES) return TuningDecision.None(state)
        val median = samples.sorted()[WINDOW_SAMPLES / 2]
        samples.clear()
        if (!warmupDone) {
            warmupDone = true
            return TuningDecision.None(state)
        }
        return judge(median, values)
    }

    private fun judge(
        median: Int,
        values: Map<String, String>,
    ): TuningDecision {
        val trial = state.trial
        if (trial != null) {
            // Written for next launch: this session still runs the old
            // value, so judging now would blame the wrong setting.
            if (!trial.armed) return TuningDecision.None(state)
            val helped = median >= FULL_SPEED || median >= trial.baseline + IMPROVE_POINTS
            return if (helped) {
                state =
                    state.copy(
                        trial = null,
                        status = TuningStatus.KEPT,
                        statusStep = trial.step,
                        statusFromSpeed = trial.baseline,
                        statusToSpeed = median,
                    )
                TuningDecision.KeepStep(state, trial.step)
            } else {
                state =
                    state.copy(
                        blocked = state.blocked + trial.step.setting,
                        trial = null,
                        status = TuningStatus.REVERTED,
                        statusStep = trial.step,
                        statusFromSpeed = trial.baseline,
                        statusToSpeed = median,
                    )
                TuningDecision.RevertStep(state, trial.step)
            }
        }
        if (median >= FULL_SPEED) {
            if (state.status != TuningStatus.FULL_SPEED) {
                state =
                    state.copy(
                        status = TuningStatus.FULL_SPEED,
                        statusStep = null,
                        statusFromSpeed = null,
                        statusToSpeed = median,
                    )
            }
            return TuningDecision.None(state)
        }
        val step =
            TuningLadder.nextStep(values, state.blocked)
                ?: run {
                    if (state.status != TuningStatus.FLOOR) {
                        state =
                            state.copy(
                                status = TuningStatus.FLOOR,
                                statusStep = null,
                                statusFromSpeed = null,
                                statusToSpeed = median,
                            )
                    }
                    return TuningDecision.None(state)
                }
        state =
            state.copy(
                trial = TuningTrial(step, baseline = median, armed = step.setting.live),
                status =
                    if (step.setting.live) TuningStatus.TRIAL_LIVE else TuningStatus.TRIAL_NEXT_LAUNCH,
                statusStep = step,
                statusFromSpeed = median,
                statusToSpeed = null,
            )
        return TuningDecision.ApplyStep(state, step)
    }

    companion object {
        const val WINDOW_SAMPLES = 12
        const val FULL_SPEED = 95
        const val IMPROVE_POINTS = 3
    }
}

/**
 * Preference adapter: enable flag, persisted state, row writes and the
 * launch-time crash/arm handling. All writes commit synchronously —
 * a native crash must not lose a trial or its revert.
 */
object AutoTuningStore {
    fun isEnabled(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
    ): Boolean = prefs.getBoolean(keys.autoTuning, false)

    fun loadState(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
    ): TuningState = TuningState.decode(prefs.getString(keys.autoTuningState, null))

    fun saveState(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
        state: TuningState,
    ) {
        prefs.edit().putString(keys.autoTuningState, state.encode()).commit()
    }

    /**
     * Current preset-row values as the next launch would resolve them
     * (legacy auto scale/anisotropic resolved, never written back).
     */
    fun currentValues(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
    ): Map<String, String> {
        val (values, _) = Ps2PresetStore.snapshot(prefs, keys)
        val profile = prefs.getString(keys.profile, null)
        return values +
            mapOf(
                "scale" to (Ps2Graphics.legacyScale(profile, values["scale"]) ?: "1x"),
                "anisotropicFiltering" to
                    (
                        Ps2Graphics.legacyAnisotropic(profile, values["anisotropicFiltering"])
                            ?: "disabled"
                    ),
            )
    }

    /** Write one preset row. Returns the value for live application, if any. */
    fun writeRow(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
        setting: TuningSetting,
        value: String,
    ) {
        val editor = prefs.edit()
        when (setting) {
            TuningSetting.FRAME_CAP -> editor.putString(keys.frameCap, value)
            TuningSetting.ADAPTIVE_OUTPUT -> editor.putBoolean(keys.adaptiveOutput, value == "true")
            TuningSetting.SCALE -> editor.putString(keys.scale, value)
            TuningSetting.ANISOTROPIC -> editor.putString(keys.anisotropicFiltering, value)
            TuningSetting.BLENDING -> editor.putString(keys.blendingAccuracy, value)
            TuningSetting.EE_CYCLE_RATE -> editor.putString(keys.eeCycleRate, value)
        }
        editor.commit()
    }

    /**
     * Turn tuning on (fresh state) or off. Turning off undoes a pending
     * trial's written value first — opting out must not strand a change
     * the player never agreed to keep. Returns the reverted step, if
     * any, so a live frame cap can be restored immediately.
     */
    fun setEnabled(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
        enabled: Boolean,
    ): TuningStep? {
        var reverted: TuningStep? = null
        if (!enabled) {
            loadState(prefs, keys).trial?.let { trial ->
                writeRow(prefs, keys, trial.step.setting, trial.step.from)
                reverted = trial.step
            }
        }
        prefs
            .edit()
            .putBoolean(keys.autoTuning, enabled)
            .remove(keys.autoTuningState)
            .commit()
        return reverted
    }

    /**
     * The player changed rows by hand (preset tap or manual tweak):
     * their choice wins, so any pending trial is cancelled without
     * touching the rows they just set. Blocked settings stay blocked.
     */
    fun cancelTrial(
        prefs: SharedPreferences,
        keys: Ps2Graphics.Keys,
    ) {
        val state = loadState(prefs, keys)
        if (state.trial == null) return
        saveState(
            prefs,
            keys,
            state.copy(trial = null, status = TuningStatus.WATCHING, statusStep = null),
        )
    }

    /**
     * Run once per launch, before the crash flag is marked started.
     * A trial that was armed in a launch that never exited cleanly is
     * reverted and its setting blocked; a trial written last session
     * arms now, because this launch is the first to run its value.
     */
    fun onLaunch(
        prefs: SharedPreferences,
        gameKey: String,
        lastLaunchCrashed: Boolean,
    ) {
        val keys = Ps2Graphics.Keys(gameKey)
        if (!isEnabled(prefs, keys)) return
        val state = loadState(prefs, keys)
        val trial = state.trial ?: return
        when {
            trial.armed && lastLaunchCrashed -> {
                writeRow(prefs, keys, trial.step.setting, trial.step.from)
                saveState(
                    prefs,
                    keys,
                    state.copy(
                        blocked = state.blocked + trial.step.setting,
                        trial = null,
                        status = TuningStatus.CRASH_REVERTED,
                        statusStep = trial.step,
                        statusFromSpeed = trial.baseline,
                        statusToSpeed = null,
                    ),
                )
            }
            !trial.armed ->
                saveState(prefs, keys, state.copy(trial = trial.copy(armed = true)))
            else -> Unit
        }
    }
}
