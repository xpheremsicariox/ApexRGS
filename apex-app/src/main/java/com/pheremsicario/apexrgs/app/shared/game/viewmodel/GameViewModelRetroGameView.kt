package com.pheremsicario.apexrgs.app.shared.game.viewmodel

import android.app.ActivityManager
import android.content.Context
import android.graphics.RectF
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceHolder
import android.view.View
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.settings.SettingsManager
import com.pheremsicario.apexrgs.app.shared.game.CheatCodes
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.shared.game.GameplaySmoothness
import com.pheremsicario.apexrgs.app.shared.game.PspCheats
import com.pheremsicario.apexrgs.app.shared.game.ShaderChooser
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameExitDiagnostics
import com.pheremsicario.apexrgs.app.shared.rumble.RumbleManager
import com.pheremsicario.apexrgs.app.shared.settings.BatteryHeatGuard
import com.pheremsicario.apexrgs.app.shared.settings.FirstLoadLogic
import com.pheremsicario.apexrgs.app.shared.settings.FirstLoadReason
import com.pheremsicario.apexrgs.app.shared.settings.FirstLoadRecord
import com.pheremsicario.apexrgs.app.shared.settings.GameVideoSettings
import com.pheremsicario.apexrgs.app.shared.settings.GameViewport
import com.pheremsicario.apexrgs.app.shared.settings.HardwareScanner
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.shared.settings.Ps2OutputGuard
import com.pheremsicario.apexrgs.app.shared.settings.Ps2PresetStore
import com.pheremsicario.apexrgs.app.utils.android.getGLSLVersion
import com.pheremsicario.apexrgs.common.coroutines.MutableStateProperty
import com.pheremsicario.apexrgs.common.coroutines.launchOnState
import com.pheremsicario.apexrgs.common.view.disableTouchEvents
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.core.CoreVariablesManager
import com.pheremsicario.apexrgs.lib.core.FlycastOptions
import com.pheremsicario.apexrgs.lib.core.N64Options
import com.pheremsicario.apexrgs.lib.game.GameLoader
import com.pheremsicario.apexrgs.lib.game.GameLoaderError
import com.pheremsicario.apexrgs.lib.game.GameLoaderException
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.ViewportAlignment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

@OptIn(FlowPreview::class)
class GameViewModelRetroGameView(
    private val appContext: Context,
    private val system: GameSystem,
    systemCoreConfig: SystemCoreConfig,
    private val settingsManager: SettingsManager,
    private val coreVariablesManager: CoreVariablesManager,
    private val sideEffects: GameViewModelSideEffects,
    private val rumbleManager: RumbleManager,
    private val scope: CoroutineScope,
    private val gameKey: String? = null,
) : DefaultLifecycleObserver {
    sealed interface GameState {
        data object Uninitialized : GameState

        data class Loading(
            val message: String,
            val firstLoad: FirstLoadUiState? = null,
            val title: String? = null,
            val coverUrl: String? = null,
        ) : GameState

        data class Loaded(
            val gameData: GameLoader.GameData,
            val retroViewData: GLRetroViewData,
            val video: GameVideoSettings,
        ) : GameState

        data object Ready : GameState
    }

    /**
     * First-launch optimizing screen state. [changes] is the ticker:
     * one plain line per finished step/setting, in the order they
     * actually happened. [progress] counts finished steps only.
     * While [awaitingChoice] the launch is parked on the preset
     * chips + Start button; nothing is applied before that tap.
     */
    data class FirstLoadUiState(
        val title: String,
        val heading: String,
        val step: String,
        val progress: Float,
        val reason: String?,
        val changes: List<String>,
        val choices: List<Choice> = emptyList(),
        val defaultChoice: String? = null,
        val awaitingChoice: Boolean = false,
        val coverUrl: String? = null,
        /** Core is loading: bar animates instead of parking. */
        val loading: Boolean = false,
    ) {
        data class Choice(
            val key: String,
            val label: String,
        )
    }

    private var firstLoadChoice: CompletableDeferred<String>? = null

    /** Start tap on the optimizing screen, with the chosen preset key. */
    fun confirmFirstLoadChoice(key: String) {
        firstLoadChoice?.complete(key)
    }

    private var cheats: CheatCodes? = null
    private var createdGameData: GameLoader.GameData? = null
    private var appliedCodes = emptyList<String>()
    private var gameSize = "100"
    private var alignment = "center"

    // Surface lifecycle gate: native viewport/reset work only ever
    // lands on the live surface generation, serialized on one mutex.
    // #163 moved the viewport setter off main (ANR fix) but left it
    // unordered against surface create/destroy: an async apply could
    // land before the surface existed or after rotate tore it down,
    // racing the native presentation path (SIGSEGV, exit reason 2).
    private val surfaceGate = ApexSurfaceGate()
    private val nativeSurfaceMutex = Mutex()
    private var lastViewport: RectF? = null
    private var lastViewportGeneration = 0

    @Volatile
    private var pendingViewport: RectF? = null

    // Viewport/surface size lock until the core renders its first
    // frame: a mid-launch resize (portrait layout settling from
    // full-height to top-48%) races the GS thread starting up and
    // SIGSEGVs in the Mali GLES driver. The first viewport applies;
    // later changes queue and flush on the first frame.
    @Volatile
    private var firstFrameRendered = false

    suspend fun updateViewport(area: RectF) {
        updateViewport(area, surfaceGate.currentGeneration())
    }

    private suspend fun updateViewport(
        area: RectF,
        requestedGeneration: Int,
    ) {
        val scaled =
            if (gameSize == "100") {
                area
            } else {
                val bounds =
                    GameViewport(area.left, area.top, area.right, area.bottom).scaled(gameSize, alignment)
                RectF(bounds.left, bounds.top, bounds.right, bounds.bottom)
            }
        val clean =
            ApexSurfaceGate.sanitize(
                ApexSurfaceGate.Rect(scaled.left, scaled.top, scaled.right, scaled.bottom),
            ) ?: return
        val viewport = RectF(clean.left, clean.top, clean.right, clean.bottom)
        if (!firstFrameRendered && lastViewport != null && viewport != lastViewport) {
            pendingViewport = viewport
            GameExitDiagnostics.recordAction(
                appContext,
                "viewport held until first frame rect=" +
                    "%.3f,%.3f-%.3f,%.3f".format(
                        viewport.left,
                        viewport.top,
                        viewport.right,
                        viewport.bottom,
                    ),
            )
            return
        }
        when (val decision = surfaceGate.decide(requestedGeneration)) {
            is ApexSurfaceGate.Decision.DropStale -> {
                Timber.w("Dropping stale viewport for dead surface generation")
                return
            }
            ApexSurfaceGate.Decision.Defer -> {
                // No live surface yet (early layout, mid-rotate): keep
                // the newest intent, apply on surfaceChanged.
                pendingViewport = viewport
                return
            }
            is ApexSurfaceGate.Decision.Apply -> applyViewport(viewport, decision.generation)
        }
    }

    private suspend fun applyViewport(
        viewport: RectF,
        generation: Int,
    ) {
        // Layout passes repeat identical bounds (menu open, OSD ticks);
        // only a real change for this generation touches native.
        if (viewport == lastViewport && generation == lastViewportGeneration) return
        val view = retroGameViewFlow()
        nativeSurfaceMutex.withLock {
            // Recheck inside the lock: rotate may have destroyed the
            // surface while this apply waited its turn.
            if (!surfaceGate.isAlive(generation)) {
                pendingViewport = viewport
                return
            }
            if (viewport == lastViewport && generation == lastViewportGeneration) return
            lastViewport = RectF(viewport)
            lastViewportGeneration = generation
            pendingViewport = null
            val startedAt = SystemClock.elapsedRealtime()
            try {
                withContext(Dispatchers.IO) { view.viewport = viewport }
            } catch (e: IllegalStateException) {
                if (e.message?.contains("session is closed") != true) throw e
                Timber.w("Ignoring viewport update after emulator session closed")
            }
            val tookMs = SystemClock.elapsedRealtime() - startedAt
            if (tookMs > 250) Timber.w("Viewport update took ${tookMs}ms")
            val surface = surfaceGate.surfaceSize()
            GameExitDiagnostics.recordAction(
                appContext,
                "viewport applied gen=$generation rect=" +
                    "%.3f,%.3f-%.3f,%.3f".format(
                        viewport.left,
                        viewport.top,
                        viewport.right,
                        viewport.bottom,
                    ) + " surface=${surface?.let { "${it.first}x${it.second}" } ?: "none"}",
            )
        }
    }

    /** Native reset, serialized with viewport/surface transitions. */
    suspend fun resetCore() {
        val view = retroGameViewFlow()
        nativeSurfaceMutex.withLock {
            withContext(Dispatchers.IO) { view.reset() }
        }
        GameExitDiagnostics.recordAction(appContext, "core reset")
    }

    private var sessionCoreConfig = systemCoreConfig
    private var loadDiagnostic = "system=${system.id} core=${systemCoreConfig.coreID.coreName}"
    private var sessionRumbleEnabled = false
    private val gameState: MutableStateFlow<GameState> = MutableStateFlow(GameState.Uninitialized)

    private val retroGameViewFlow = MutableStateFlow<GLRetroView?>(null)
    var retroGameView: GLRetroView? by MutableStateProperty(retroGameViewFlow)

    fun getGameState(): Flow<GameState> = gameState

    suspend fun initialize(
        applicationContext: Context,
        game: Game,
        systemCoreConfig: SystemCoreConfig,
        gameLoader: GameLoader,
        requestLoadSave: Boolean,
    ) {
        val currentState = gameState.value
        if (currentState != GameState.Uninitialized) return

        val autoSaveEnabled = settingsManager.autoSave()
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val lowRamDevice = activityManager.isLowRamDevice
        val title = game.displayName()
        gameState.value =
            GameState.Loading(
                appContext.getString(R.string.game_loading_preparing_title, title),
                title = title,
                coverUrl = game.displayCoverUrl(),
            )
        // First-launch optimizing: real steps only (hardware scan,
        // preset applied, settings written), no timer or delay. The
        // bar advances as each step actually finishes.
        val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
        val firstLoadKey = gameKey?.let { FirstLoadLogic.preferenceKey(it) }
        val record = firstLoadKey?.let { FirstLoadRecord.decode(prefs.getString(it, null)) }
        val ps2Keys = if (system.id == SystemID.PS2_DISC && gameKey != null) Ps2Graphics.Keys(gameKey) else null
        // Old Speed/Battery rows (trilinear/dithering Off,
        // Unsynchronized download) migrate before anything reads
        // them, so the launch snapshot and label are current.
        if (ps2Keys != null) Ps2PresetStore.migrateLegacyPresetRows(prefs, ps2Keys)

        fun presetLabel(): String =
            if (ps2Keys != null) {
                val (values, present) = Ps2PresetStore.snapshot(prefs, ps2Keys)
                Ps2Graphics.deriveLabel(prefs.getString(ps2Keys.profile, null), values, present)
            } else if (gameKey != null) {
                prefs.getString(PerformanceProfile.forGameKey(system.id, gameKey), null)
                    ?: PerformanceProfile.INHERIT.key
            } else {
                PerformanceProfile.INHERIT.key
            }
        var firstLoadUi: FirstLoadUiState? = null
        val ticker = mutableListOf<String>()

        fun emitFirstLoad(
            stepRes: Int,
            progress: Float,
            reason: String?,
            choices: List<FirstLoadUiState.Choice> = emptyList(),
            defaultChoice: String? = null,
            awaitingChoice: Boolean = false,
            loading: Boolean = false,
        ) {
            firstLoadUi =
                FirstLoadUiState(
                    title = title,
                    heading = appContext.getString(R.string.first_load_heading),
                    step = appContext.getString(stepRes),
                    progress = progress,
                    reason = reason,
                    // Short ticker only: last six distinct lines.
                    changes = ticker.distinct().takeLast(6),
                    choices = choices,
                    defaultChoice = defaultChoice,
                    awaitingChoice = awaitingChoice,
                    coverUrl = game.displayCoverUrl(),
                    loading = loading,
                )
            gameState.value =
                GameState.Loading(
                    appContext.getString(R.string.game_loading_preparing_title, title),
                    firstLoadUi,
                    title = title,
                    coverUrl = game.displayCoverUrl(),
                )
        }
        // Step 1: hardware scan (cached after the first read). The
        // screen shows from the start whenever this launch may need
        // it: no v2 record yet, or a record that could be stale.
        val mayShow = firstLoadKey != null
        if (mayShow && record == null) {
            emitFirstLoad(R.string.first_load_step_scan, 0f, null)
        }
        val scan =
            if (firstLoadKey != null) {
                withContext(Dispatchers.IO) {
                    runCatching { HardwareScanner.get(appContext, prefs) }.getOrNull()
                }
            } else {
                null
            }
        val tier = scan?.tier()?.key ?: "standard"
        val fingerprint = scan?.fingerprint ?: Build.FINGERPRINT.orEmpty()
        val decision =
            if (firstLoadKey != null) {
                FirstLoadLogic.decide(record, presetLabel(), tier, fingerprint)
            } else {
                null
            }
        val reasonText =
            when (decision?.reason) {
                FirstLoadReason.FIRST_LAUNCH -> appContext.getString(R.string.first_load_reason_first)
                FirstLoadReason.PRESET_CHANGED -> appContext.getString(R.string.first_load_reason_preset)
                FirstLoadReason.HARDWARE_CHANGED -> appContext.getString(R.string.first_load_reason_hardware)
                null -> null
            }
        var autoAppliedProfile: String? = record?.autoAppliedProfile
        if (decision?.show == true && gameKey != null) {
            // Ticker line 1: what the scan actually found.
            val scanLine =
                scan?.let {
                    "Hardware: " +
                        (
                            it
                                .reasonFactors()
                                .take(3)
                                .joinToString(" · ")
                                .ifEmpty { "scan unavailable" }
                        ) +
                        " · ${tier.replaceFirstChar { c -> c.uppercase() }}"
                } ?: "Hardware scan unavailable; using Balanced"
            ticker += scanLine
            val recommended = scan?.autoProfile(system.id) ?: PerformanceProfile.BALANCED
            ticker +=
                "Recommended: " +
                FirstLoadLogic.presetDisplayName(recommended.key)
            val (choiceKeys, defaultChoice) = FirstLoadLogic.choicesFor(presetLabel())
            val choices =
                choiceKeys.map { key ->
                    FirstLoadUiState.Choice(
                        key = key,
                        label =
                            when (key) {
                                Ps2Graphics.INHERIT ->
                                    appContext.getString(
                                        R.string.first_load_auto_chip,
                                        FirstLoadLogic.presetDisplayName(recommended.key),
                                    )
                                FirstLoadLogic.KEEP_CURRENT ->
                                    appContext.getString(R.string.first_load_keep_current)
                                else -> FirstLoadLogic.presetDisplayName(key)
                            },
                    )
                }
            // Step 2: preset choice. Launch parks here until Start;
            // the bar and ticker stay on screen while he picks.
            val deferred = CompletableDeferred<String>()
            firstLoadChoice = deferred
            emitFirstLoad(
                R.string.first_load_step_choose,
                0.25f,
                reasonText,
                choices = choices,
                defaultChoice = defaultChoice,
                awaitingChoice = true,
            )
            val chosen = deferred.await()
            firstLoadChoice = null
            // Step 3: apply the choice and commit it BEFORE any
            // launch snapshot reads the rows, so the preset that
            // launches is the preset that was picked — never a
            // label written after the variables were taken.
            emitFirstLoad(R.string.first_load_step_preset, 0.5f, reasonText)
            val appliedKey =
                when {
                    chosen == FirstLoadLogic.KEEP_CURRENT -> presetLabel()
                    chosen == Ps2Graphics.INHERIT && ps2Keys != null -> recommended.key
                    else -> chosen
                }
            if (chosen != FirstLoadLogic.KEEP_CURRENT) {
                if (ps2Keys != null) {
                    Ps2PresetStore.apply(prefs, ps2Keys, appliedKey)
                } else {
                    prefs
                        .edit()
                        .putString(
                            PerformanceProfile.forGameKey(system.id, gameKey),
                            if (chosen == Ps2Graphics.INHERIT) {
                                PerformanceProfile.INHERIT.key
                            } else {
                                appliedKey
                            },
                        ).commit()
                }
            }
            autoAppliedProfile =
                if (chosen == Ps2Graphics.INHERIT && ps2Keys != null) appliedKey else null
            ticker +=
                "Preset: " + FirstLoadLogic.presetDisplayName(appliedKey) +
                if (chosen == Ps2Graphics.INHERIT && ps2Keys != null) " (Auto)" else ""
            emitFirstLoad(R.string.first_load_step_settings, 0.5f, reasonText)
        }
        // Launch snapshot reads the rows only after the choice above
        // has been written and committed.
        val video =
            settingsManager
                .gameVideoSettings(system.id, gameKey, lowRamDevice)
                .resolve(
                    lowRam = lowRamDevice,
                    glesVersion = appContext.getGLSLVersion(),
                ).let {
                    if (system.id == SystemID.GAMECUBE || system.id == SystemID.DREAMCAST) {
                        it.copy(screenFilter = "smooth", hdQuality = null, immersiveMode = false)
                    } else {
                        it
                    }
                }
        if (decision?.show == true && firstLoadKey != null) {
            // Step 4: ticker every applied setting, then write the
            // v2 record so later launches skip straight to Preparing.
            val labelAfter = presetLabel()
            val appliedChanges =
                video.ps2Graphics?.let { FirstLoadLogic.ps2Changes(labelAfter, it) }
                    ?: FirstLoadLogic.profileChanges(
                        labelAfter,
                        video.maxSurfaceHeight,
                        video.profile
                            .configure(systemCoreConfig, video.batterySaver)
                            .defaultSettings
                            .filter { seeded ->
                                systemCoreConfig.defaultSettings.none {
                                    it.key == seeded.key && it.value == seeded.value
                                }
                            }.map { it.key to it.value },
                    )
            ticker += appliedChanges
            if (autoAppliedProfile != null && labelAfter != autoAppliedProfile) {
                autoAppliedProfile = null
            }
            prefs
                .edit()
                .putString(
                    firstLoadKey,
                    FirstLoadRecord(labelAfter, tier, fingerprint, autoAppliedProfile).encode(),
                ).commit()
            ticker += "Settings saved"
            emitFirstLoad(R.string.first_load_step_load, 0.75f, reasonText, loading = true)
        }
        // Applied preset + rows, logged every launch so a report
        // shows what actually ran, not what a chip claimed.
        val appliedLog =
            "preset label=${presetLabel()} profile=${video.profile.key} " +
                "batterySaver=${video.batterySaver} " +
                (
                    video.ps2Graphics
                        ?.variables(video.batterySaver)
                        ?.joinToString(",") { "${it.key}=${it.value}" }
                        ?: "surfaceCap=${video.maxSurfaceHeight ?: "native"}"
                )
        Timber.i(appliedLog)
        GameExitDiagnostics.recordAction(appContext, appliedLog)
        // Keep the same defaults when returning from the in-game options menu.
        sessionCoreConfig = video.ps2Graphics?.let { graphics ->
            val options = graphics.variables(video.batterySaver)
            systemCoreConfig.copy(defaultSettings = (options + systemCoreConfig.defaultSettings).distinctBy { it.key })
        } ?: video.profile.configure(systemCoreConfig, batterySaver = video.batterySaver)
        alignment = settingsManager.viewportAlignment()
        gameSize = settingsManager.gameSize()
        // The explicit setting is respected on every system/profile;
        // see GameplaySmoothness. A PS2 game's materialized audio
        // buffer row maps onto that same switch: large forces the
        // stable buffer, low forces low-latency, standard follows
        // the global setting. Log the applied audio config so a
        // crackle/delay report shows what actually ran, not the toggle.
        val globalLowLatency =
            GameplaySmoothness.resolveLowLatencyAudio(settingsManager.lowLatencyAudio())
        val lowLatencyAudio =
            video.ps2Graphics?.let {
                Ps2Graphics.audioLowLatency(it.audioBuffer, globalLowLatency)
            } ?: globalLowLatency
        val audioPreferences = SharedPreferencesHelper.getSharedPreferences(appContext)
        val audioConfig =
            "audio lowLatency=$lowLatencyAudio ps2Buffer=${video.ps2Graphics?.audioBuffer} " +
                "soundEnabled=" +
                audioPreferences.getBoolean(
                    appContext.getString(R.string.pref_key_game_sound_enabled),
                    true,
                ) +
                " quietBoost=" +
                audioPreferences.getBoolean(
                    appContext.getString(R.string.pref_key_quiet_game_boost),
                    false,
                ) +
                " volume=" +
                audioPreferences.getInt(appContext.getString(R.string.pref_key_game_volume), 100) +
                " profile=${video.profile.key} lowRam=$lowRamDevice"
        Timber.i(audioConfig)
        GameExitDiagnostics.recordAction(appContext, audioConfig)
        sessionRumbleEnabled = sessionCoreConfig.rumbleSupported && settingsManager.enableRumble()
        // Decisive crash context without title/path: which system/core the
        // library row selected, container and source scheme.
        loadDiagnostic =
            "system=${game.systemId} core=${sessionCoreConfig.coreID.coreName} " +
            "ext=${game.fileName.substringAfterLast('.', "none").lowercase()} " +
            "source=${game.fileUri.substringBefore(':', "unknown")}"
        recordNativeStage("Loading $loadDiagnostic")

        val loadingStatesFlow =
            gameLoader.load(
                applicationContext,
                game,
                requestLoadSave && autoSaveEnabled,
                sessionCoreConfig,
                ps2Codes = { crc ->
                    CheatCodes(
                        SharedPreferencesHelper.getSharedPreferences(applicationContext),
                        game,
                        ps2Crc = crc,
                    ).active()
                },
            )

        loadingStatesFlow
            .flowOn(Dispatchers.IO)
            .catch {
                val message =
                    if (it is GameLoaderException) {
                        getErrorMessage(it.error)
                    } else {
                        ""
                    }
                sideEffects.requestFailureFinish(message)
            }.debounce(200)
            .collect { loadingState ->
                if (loadingState is GameLoader.LoadingState.Ready && firstLoadUi != null) {
                    // Step 4 finished: the game itself is loaded.
                    gameState.value =
                        GameState.Loading(
                            appContext.getString(R.string.game_loading_preparing_title, title),
                            firstLoadUi?.copy(progress = 1f, loading = false),
                            title = title,
                            coverUrl = game.displayCoverUrl(),
                        )
                }
                gameState.value =
                    if (loadingState is GameLoader.LoadingState.Ready) {
                        Timber.i("Setting state to loaded")
                        val retroViewData =
                            buildRetroViewData(
                                applicationContext,
                                systemCoreConfig,
                                loadingState.gameData,
                                video,
                                alignment,
                                lowLatencyAudio,
                                sessionRumbleEnabled,
                            )
                        GameState.Loaded(
                            gameData = loadingState.gameData,
                            retroViewData = retroViewData,
                            video = video,
                        )
                    } else {
                        GameState.Loading(
                            getLoadingMessage(loadingState, title),
                            firstLoadUi,
                            title = title,
                            coverUrl = game.displayCoverUrl(),
                        )
                    }
            }
    }

    fun createRetroView(
        context: Context,
        lifecycle: LifecycleOwner,
    ): Pair<GameLoader.GameData, GLRetroView> {
        val currentState = gameState.value
        if (currentState is GameState.Ready) {
            // AndroidView can be recreated (rotation, resume, recomposition)
            // after the first creation moved state Loaded -> Ready. Returning
            // the existing view keeps that from crashing the session with
            // IllegalStateException("Game is not loaded.").
            val existingView = retroGameViewFlow.value
            val existingData = createdGameData
            if (existingView != null && existingData != null) {
                return existingData to existingView
            }
        }
        if (currentState !is GameState.Loaded) throw IllegalStateException("Game is not loaded.")

        createdGameData = currentState.gameData
        val game = currentState.gameData.game
        // These variables reach the core through GLRetroViewData at
        // creation. Seeding the applied set stops the RESUMED flow
        // re-pushing identical values via updateVariables() into a
        // core still starting up.
        lastAppliedVariables = currentState.gameData.coreVariables.toList()
        currentState.gameData.ps2BootDiagnostic?.let { diagnostic ->
            loadDiagnostic += " $diagnostic"
            recordNativeStage(diagnostic)
            sideEffects.showToast(diagnostic)
        }
        recordNativeStage("Preparing ${sessionCoreConfig.coreID.coreName} view")
        GameExitDiagnostics.recordAction(
            appContext,
            "core view created serial=${currentState.gameData.discSerial ?: "unknown"} " +
                "format=${game.fileName.substringAfterLast('.', "?").lowercase()} " +
                "core=${sessionCoreConfig.coreID.coreName} " +
                "profile=${currentState.video.profile.key} " +
                "surfaceCap=${currentState.video.maxSurfaceHeight ?: "native"} " +
                "vars=" +
                currentState.gameData.coreVariables.joinToString(",") {
                    "${it.key}=${it.value}"
                },
        )
        if (system.id == SystemID.PSP) {
            cheats =
                currentState.gameData.discSerial?.let { id ->
                    CheatCodes(SharedPreferencesHelper.getSharedPreferences(appContext), game, id)
                }
        } else if (system.id == SystemID.GAMECUBE) {
            cheats =
                currentState.gameData.discSerial?.let { id ->
                    CheatCodes(SharedPreferencesHelper.getSharedPreferences(appContext), game, gameCubeId = id)
                }
        } else if (system.id != SystemID.PS2_DISC && CheatFormat.forSystem(game.systemId) != null) {
            cheats = CheatCodes(SharedPreferencesHelper.getSharedPreferences(appContext), game)
        }
        val preferences = SharedPreferencesHelper.getSharedPreferences(appContext)
        LibretroDroid.setQuietGameBoost(
            preferences.getBoolean(appContext.getString(R.string.pref_key_quiet_game_boost), false),
        )
        LibretroDroid.setGameVolume(
            preferences.getInt(appContext.getString(R.string.pref_key_game_volume), 100).coerceIn(0, 100),
        )
        LibretroDroid.setFrameCap(
            if (system.id == SystemID.PS2_DISC && gameKey != null) {
                Ps2Graphics.frameCapFps(
                    preferences.getString(Ps2Graphics.Keys(gameKey).frameCap, null),
                )
            } else {
                0
            },
        )
        val result =
            GLRetroView(context, currentState.retroViewData)
                .apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    // Start from the persisted mute choice, not always-on.
                    audioEnabled =
                        preferences.getBoolean(
                            appContext.getString(R.string.pref_key_game_sound_enabled),
                            true,
                        )
                }

        val monitorHeat =
            system.id == SystemID.PS2_DISC &&
                !currentState.video.batterySaver &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val adaptive = currentState.video.adaptivePs2Output
        if (currentState.video.maxSurfaceHeight != null || monitorHeat || adaptive) {
            val guard = Ps2OutputGuard()
            var hot = false
            val reducedVideo = currentState.video.copy(batterySaver = true)
            // Dedupe: layout passes fire constantly (menu, OSD,
            // overlay); re-issuing setFixedSize for the same size
            // churns the EGL surface under a booting core.
            var appliedFixedSize: Pair<Int, Int>? = null

            fun updateSurfaceSize() {
                if (result.width <= 0 || result.height <= 0) return
                // Same first-frame lock as the viewport: resizing the
                // EGL surface while the GS thread starts is the crash
                // suspect, so only the first size lands pre-frame.
                if (appliedFixedSize != null && !firstFrameRendered) return
                val video = if (hot || guard.reduced) reducedVideo else currentState.video
                val size = video.fixedSurfaceSize(result.width, result.height)
                if (size == null) {
                    if (appliedFixedSize != null) {
                        appliedFixedSize = null
                        result.holder.setSizeFromLayout()
                    }
                } else if (size != appliedFixedSize) {
                    appliedFixedSize = size
                    result.holder.setFixedSize(size.first, size.second)
                }
            }
            result.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateSurfaceSize() }
            if (monitorHeat && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                observePs2Heat(result) { reduced ->
                    // Never reconfigure the engine or change audio timing mid-game.
                    hot = reduced
                    guard.resetSamples()
                    updateSurfaceSize()
                }
            }
            if (adaptive) {
                // Sample independently of the optional FPS overlay, including on TV.
                lifecycle.launchOnState(Lifecycle.State.RESUMED) {
                    guard.resetSamples()
                    while (true) {
                        delay(1_000)
                        if (retroGameViewFlow.value !== result) break
                        if (hot ||
                            !result.isAttachedToWindow ||
                            result.frameSpeed != 1 ||
                            LibretroDroid.getSubmittedVideoFrames() <= 0
                        ) {
                            guard.resetSamples()
                            continue
                        }
                        val changed =
                            guard.sample(
                                SystemClock.elapsedRealtime(),
                                LibretroDroid.getEmulatedFrames(),
                                LibretroDroid.getNominalFps(),
                            )
                        if (changed) updateSurfaceSize()
                    }
                }
            }
        }

        requestFixedFrameRate(result)

        result.disableTouchEvents()

        recordNativeStage("Initializing ${sessionCoreConfig.coreID.coreName} native core")
        lifecycle.lifecycle.addObserver(result)

        // No debug getVariables() probe here: debug APKs are the
        // daily-driver build, and querying a busy core on the
        // main thread is an ANR risk for zero user benefit.

        if (currentState.gameData.recoveredSave) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_recovered))
        }
        retroGameViewFlow.value = result
        gameState.value = GameState.Ready
        scope.launch {
            if (system.id == SystemID.DREAMCAST) {
                // Hardware cores can submit frames that present black;
                // FrameRendered alone proved nothing for Dreamcast CDI.
                // Track submitted/dupe/audio/probe so a black screen
                // report carries the exact native state.
                val label = "Flycast"

                fun dupeFrames() = LibretroDroid.getFlycastDupeFrames()

                fun audioFrames() = LibretroDroid.getFlycastAudioFrames()

                fun videoProbe() = LibretroDroid.getFlycastVideoProbe()
                recordNativeStage("$label initialized; waiting for native video")
                var lastStage = ""
                var firstFrameRecorded = false
                repeat(20) {
                    delay(1000)
                    val videoFrames = LibretroDroid.getSubmittedVideoFrames()
                    if (videoFrames > 0 && !firstFrameRecorded) {
                        firstFrameRecorded = true
                        onFirstFrameRendered()
                        GameExitDiagnostics.recordAction(
                            appContext,
                            "$label first video frame submitted",
                        )
                    }
                    if (videoProbe() == 2) {
                        recordNativeStage("$label nonblack output detected")
                        // Heartbeat: a later native crash then reports how far
                        // gameplay got instead of staying at first output.
                        repeat(20) { beat ->
                            delay(30_000)
                            recordNativeStage("$label running heartbeat ${beat + 1}")
                        }
                        return@launch
                    }
                    if (it % 2 == 1) {
                        val stage =
                            "$label video=$videoFrames dupe=${dupeFrames()} " +
                                "audio=${audioFrames()} probe=${videoProbe()}"
                        if (stage != lastStage) {
                            lastStage = stage
                            recordNativeStage(stage)
                        }
                    }
                }
                if (lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    val video = LibretroDroid.getSubmittedVideoFrames()
                    val audio = audioFrames()
                    val probe = videoProbe()
                    recordNativeStage(
                        "$label video=$video dupe=${dupeFrames()} audio=$audio probe=$probe",
                    )
                    val message =
                        appContext.getString(
                            R.string.dreamcast_boot_diagnostic,
                            video,
                            audio,
                            probe,
                        )
                    sideEffects.showToast(message)
                }
            } else {
                result.getGLRetroEvents().filterIsInstance<GLRetroView.GLRetroEvents.FrameRendered>().first()
                onFirstFrameRendered()
                recordNativeStage("Running ${sessionCoreConfig.coreID.coreName}: first frame rendered")
            }
        }

        return currentState.gameData to result
    }

    /** First frame is on screen: viewport/surface changes may land now. */
    private fun onFirstFrameRendered() {
        if (firstFrameRendered) return
        firstFrameRendered = true
        val pending = pendingViewport ?: return
        pendingViewport = null
        scope.launch { updateViewport(pending) }
    }

    private fun recordNativeStage(stage: String) {
        GameExitDiagnostics.record(appContext, stage)
        if (Build.VERSION.SDK_INT >= 30) {
            runCatching {
                appContext
                    .getSystemService(ActivityManager::class.java)
                    ?.setProcessStateSummary(stage.toByteArray(Charsets.UTF_8))
            }
        }
    }

    suspend fun retroGameViewFlow() =
        retroGameViewFlow
            .filterNotNull()
            .first()

    suspend fun waitRetroGameViewInitialized() {
        retroGameViewFlow()
    }

    suspend inline fun <reified T> waitGLEvent() {
        val retroView = retroGameViewFlow()
        retroView
            .getGLRetroEvents()
            .filterIsInstance<T>()
            .first()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun observePs2Heat(
        view: View,
        onChange: (Boolean) -> Unit,
    ) {
        val power = appContext.getSystemService(PowerManager::class.java) ?: return
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                private var reduced = false
                private val listener =
                    PowerManager.OnThermalStatusChangedListener { status ->
                        val next = BatteryHeatGuard.reduceSurface(status, reduced)
                        if (view.isAttachedToWindow && reduced != next) {
                            reduced = next
                            onChange(next)
                        }
                    }

                override fun onViewAttachedToWindow(v: View) {
                    power.addThermalStatusListener(listener)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    power.removeThermalStatusListener(listener)
                }
            },
        )
    }

    /**
     * Surface lifecycle gate + fixed 60 Hz source-rate hint. Every
     * creation starts a new generation; viewport work deferred while
     * no surface is alive flushes on the first sane surfaceChanged,
     * and the last viewport reapplies after a recreate (rotate).
     * Frame-rate hint is a no-op below API 30; gating is not.
     */
    private fun requestFixedFrameRate(view: GLRetroView) {
        view.holder.addCallback(
            object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    val generation = surfaceGate.surfaceCreated()
                    GameExitDiagnostics.recordAction(
                        appContext,
                        "surface created gen=$generation",
                    )
                    applyFrameRate(holder)
                }

                override fun surfaceChanged(
                    holder: SurfaceHolder,
                    format: Int,
                    width: Int,
                    height: Int,
                ) {
                    val generation = surfaceGate.surfaceChanged(width, height)
                    GameExitDiagnostics.recordAction(
                        appContext,
                        "surface changed ${width}x$height gen=${generation ?: -1}",
                    )
                    applyFrameRate(holder)
                    if (generation != null) {
                        pendingViewport?.let { pending ->
                            scope.launch { updateViewport(pending, generation) }
                        }
                    }
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    // Keep the last viewport as pending so the next
                    // surface generation reapplies it exactly once.
                    pendingViewport = pendingViewport ?: lastViewport
                    lastViewport = null
                    lastViewportGeneration = 0
                    val generation = surfaceGate.surfaceDestroyed()
                    GameExitDiagnostics.recordAction(
                        appContext,
                        "surface destroyed gen=$generation",
                    )
                }

                private fun applyFrameRate(holder: SurfaceHolder) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
                    runCatching {
                        holder.surface.setFrameRate(
                            GameplaySmoothness.CORE_FRAME_RATE,
                            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                        )
                    }
                }
            },
        )
    }

    private fun buildRetroViewData(
        appContext: Context,
        systemCoreConfig: SystemCoreConfig,
        gameData: GameLoader.GameData,
        video: GameVideoSettings,
        alignment: String,
        lowLatencyAudio: Boolean,
        requestRumble: Boolean,
    ): GLRetroViewData =
        GLRetroViewData(appContext).apply {
            coreFilePath = gameData.coreLibrary

            gameFilePath = gameData.gameFiles.first().absolutePath

            systemDirectory = gameData.systemDirectory.absolutePath
            savesDirectory = gameData.savesDirectory.absolutePath
            val options = gameData.coreVariables.map { Variable(it.key, it.value) }
            variables =
                if (system.id == SystemID.PSP) {
                    // Never activate stale files from another session during boot.
                    val filtered = options.filterNot { it.key == PspCheats.OPTION }
                    (filtered + Variable(PspCheats.OPTION, "disabled")).toTypedArray()
                } else {
                    options.toTypedArray()
                }
            saveRAMState = gameData.saveRAMData
            shader = ShaderChooser.getShaderForSystem(video, system)
            viewportAlignment =
                when (alignment) {
                    "top" -> ViewportAlignment.TOP
                    "bottom" -> ViewportAlignment.BOTTOM
                    else -> ViewportAlignment.CENTER
                }
            preferLowLatencyAudio = lowLatencyAudio
            rumbleEventsEnabled = requestRumble
            skipDuplicateFrames = systemCoreConfig.skipDuplicateFrames
            enableMicrophone = false
            immersiveMode = buildImmersiveModeConfiguration(video.immersiveMode)
        }

    private fun buildImmersiveModeConfiguration(enableImmersiveMode: Boolean): ImmersiveMode? =
        if (enableImmersiveMode) {
            ImmersiveMode(blendFactor = 0.05f)
        } else {
            null
        }

    private fun getLoadingMessage(
        loadingState: GameLoader.LoadingState,
        title: String,
    ): String =
        when (loadingState) {
            is GameLoader.LoadingState.LoadingCore -> {
                appContext.getString(com.pheremsicario.apexrgs.ext.R.string.game_loading_download_core)
            }

            is GameLoader.LoadingState.LoadingGame -> {
                appContext.getString(R.string.game_loading_preparing_title, title)
            }

            else -> ""
        }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.STARTED) {
            initializeRetroGameViewErrorsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeCoreVariablesFlow()
            applyCheats()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeRumbleFlow()
        }
    }

    val ps2DiscInfo: String? get() = createdGameData?.ps2BootDiagnostic

    val ps2ActiveGraphics: Pair<String, String>?
        get() {
            val variables = createdGameData?.coreVariables ?: return null
            val renderer = variables.firstOrNull { it.key == "armsx2_renderer" } ?: return null
            val scale = variables.firstOrNull { it.key == "armsx2_upscale" } ?: return null
            return renderer.value to scale.value
        }

    val discRelease: String?
        get() = createdGameData?.discSerial

    fun refreshCheats() {
        scope.launch { applyCheats(waitForFrame = false) }
    }

    private suspend fun applyCheats(waitForFrame: Boolean = true) {
        val view = retroGameViewFlow()
        val data = createdGameData ?: return
        val store = cheats ?: return
        if (waitForFrame) waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
        val codes = withContext(Dispatchers.IO) { store.active() }
        // Reset and replace together between frames. Keep the applied list on the GL thread.
        view.queueEvent {
            if (appliedCodes == codes) return@queueEvent
            if (system.id == SystemID.PSP) {
                val id = data.discSerial ?: return@queueEvent
                val saved =
                    runCatching {
                        PspCheats.update(data.savesDirectory, id, codes) {
                            if (appliedCodes.isNotEmpty()) LibretroDroid.resetCheat()
                        }
                    }.getOrDefault(false)
                val enabled = saved && codes.isNotEmpty()
                view.updateVariables(Variable(PspCheats.OPTION, if (enabled) "enabled" else "disabled"))
                appliedCodes = if (saved) codes else emptyList()
                if (!saved) sideEffects.showToast(appContext.getString(R.string.cheat_psp_file_error))
                return@queueEvent
            }
            try {
                if (system.id == SystemID.GAMECUBE) {
                    // Dolphin looks up each exact code. Avoid shutting down its patch engine on every toggle.
                    appliedCodes.filterNot { it in codes }.forEachIndexed { index, code ->
                        view.setCheat(index, false, code, useEmulationThread = false)
                    }
                } else {
                    LibretroDroid.resetCheat()
                }
                codes.forEachIndexed { index, code ->
                    view.setCheat(index, true, code, useEmulationThread = false)
                }
                appliedCodes = codes
            } catch (e: Exception) {
                runCatching { LibretroDroid.resetCheat() }
                appliedCodes = emptyList()
                sideEffects.showToast(appContext.getString(R.string.cheats_failed))
            }
        }
    }

    private suspend fun initializeCoreVariablesFlow() {
        try {
            waitRetroGameViewInitialized()
            // ARMSX2 settings are a launch snapshot. Applying a renderer change live can lose the graphics context.
            if (system.id == SystemID.PS2_DISC) return
            // Same game key as load: the PCSX pad-type override
            // must be reapplied here too, or a stale saved
            // cv_psx_*pad1type would revert the pad on resume.
            val options =
                coreVariablesManager.getOptionsForCore(system.id, sessionCoreConfig, gameKey)
            // A resume after closing the menu must respect "Applies next start".
            if (system.id == SystemID.DREAMCAST || system.id == SystemID.N64) {
                val changed =
                    options.filterNot {
                        FlycastOptions.isRestartRequired(it.key) ||
                            N64Options.isRestartRequired(it.key) ||
                            it in lastAppliedVariables.orEmpty()
                    }
                pushCoreVariables(changed)
            } else {
                updateCoreVariables(
                    if (system.id == SystemID.PSP) options.filterNot { it.key == PspCheats.OPTION } else options,
                )
            }
        } catch (e: Exception) {
            Timber.e(e)
        }
    }

    private suspend fun initializeRumbleFlow() {
        val retroGameView = retroGameViewFlow()
        if (sessionRumbleEnabled) {
            rumbleManager.collectAndProcessRumbleEvents(retroGameView.getRumbleEvents())
        }
    }

    private suspend fun initializeRetroGameViewErrorsFlow() {
        retroGameViewFlow()
            .getGLRetroErrors()
            .catch { Timber.e(it, "Exception in GLRetroErrors. Ironic.") }
            .collect { handleRetroViewError(it) }
    }

    private var lastAppliedVariables: List<CoreVariable>? = null

    /**
     * Apply core variables off the main thread, only when they changed.
     * This runs on every RESUMED (menu return, background/foreground);
     * re-pushing identical variables into a busy core on main
     * each resume is needless ANR exposure. Initial values already
     * reach the core through GLRetroViewData.variables at creation.
     */
    private suspend fun updateCoreVariables(options: List<CoreVariable>) {
        if (options.toSet() == lastAppliedVariables?.toSet()) return
        lastAppliedVariables = options
        val updatedVariables =
            options
                .map { Variable(it.key, it.value) }
                .toTypedArray()
        updatedVariables.forEach {
            Timber.i("Updating core variable: ${it.key} ${it.value}")
        }
        try {
            withContext(Dispatchers.IO) {
                retroGameView?.updateVariables(*updatedVariables)
            }
        } catch (e: IllegalStateException) {
            if (e.message?.contains("session is closed") != true) throw e
            Timber.w("Ignoring core variable update after emulator session closed")
        }
    }

    /**
     * Push a small variable set into the running core now (live
     * PCSX pad-type sync on pad switch) and fold it into
     * [lastAppliedVariables] so the resume re-push compares
     * against the truth instead of reverting it.
     */
    suspend fun pushCoreVariables(variables: List<CoreVariable>) {
        if (variables.isEmpty()) return
        lastAppliedVariables =
            (
                lastAppliedVariables.orEmpty().associateBy { it.key } +
                    variables.associateBy { it.key }
            ).values.toList()
        try {
            withContext(Dispatchers.IO) {
                retroGameView?.updateVariables(
                    *variables.map { Variable(it.key, it.value) }.toTypedArray(),
                )
            }
        } catch (e: IllegalStateException) {
            if (e.message?.contains("session is closed") != true) throw e
            Timber.w("Ignoring core variable push after emulator session closed")
        }
    }

    private fun handleRetroViewError(errorCode: Int) {
        Timber.e("Error in GLRetroView $errorCode")
        recordNativeStage("Native view error: $errorCode $loadDiagnostic")
        val gameLoaderError =
            when (errorCode) {
                GLRetroView.ERROR_GL_NOT_COMPATIBLE -> GameLoaderError.GLIncompatible
                GLRetroView.ERROR_LOAD_GAME -> GameLoaderError.LoadGame
                GLRetroView.ERROR_LOAD_LIBRARY -> GameLoaderError.LoadCore
                GLRetroView.ERROR_SERIALIZATION -> GameLoaderError.Saves
                else -> GameLoaderError.Generic
            }

        sideEffects.requestFailureFinish(getErrorMessage(gameLoaderError))
    }

    private fun getErrorMessage(gameError: GameLoaderError): String {
        val message =
            when (gameError) {
                is GameLoaderError.GLIncompatible -> {
                    appContext.getString(R.string.game_loader_error_gl_incompatible)
                }
                is GameLoaderError.Generic -> {
                    appContext.getString(R.string.game_loader_error_generic)
                }
                is GameLoaderError.LoadCore -> {
                    appContext.getString(com.pheremsicario.apexrgs.ext.R.string.game_loader_error_load_core)
                }
                is GameLoaderError.LoadGame -> {
                    if (sessionCoreConfig.coreID == CoreID.ARMSX2) {
                        appContext.getString(R.string.armsx2_load_error)
                    } else {
                        appContext.getString(R.string.game_loader_error_load_game)
                    }
                }
                is GameLoaderError.Ps2Disc -> appContext.getString(R.string.apexps2_disc_error, gameError.reason)
                is GameLoaderError.AutoState -> {
                    appContext.getString(R.string.game_loader_error_auto_state)
                }
                is GameLoaderError.Saves -> {
                    appContext.getString(R.string.game_loader_error_save)
                }
                GameLoaderError.InsufficientSpace -> appContext.getString(R.string.game_loader_space)
                is GameLoaderError.UnsupportedArchitecture -> {
                    appContext.getString(R.string.game_loader_error_unsupported_architecture)
                }
                is GameLoaderError.MissingBiosFiles -> {
                    appContext.getString(R.string.game_loader_error_missing_bios, gameError.missingFiles)
                }
            }

        return message
    }
}
