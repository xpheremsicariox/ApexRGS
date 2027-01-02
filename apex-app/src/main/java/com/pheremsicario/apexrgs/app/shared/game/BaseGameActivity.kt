package com.pheremsicario.apexrgs.app.shared.game

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.game.GameActivity
import com.pheremsicario.apexrgs.app.mobile.feature.game.GameService
import com.pheremsicario.apexrgs.app.mobile.feature.settings.SettingsManager
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.AppTheme
import com.pheremsicario.apexrgs.app.shared.GameMenuContract
import com.pheremsicario.apexrgs.app.shared.ImmersiveActivity
import com.pheremsicario.apexrgs.app.shared.coreoptions.ApexCoreOption
import com.pheremsicario.apexrgs.app.shared.coreoptions.CoreOption
import com.pheremsicario.apexrgs.app.shared.game.viewmodel.ApexRailTab
import com.pheremsicario.apexrgs.app.shared.game.viewmodel.GameViewModelSideEffects
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameExitDiagnostics
import com.pheremsicario.apexrgs.app.shared.input.InputDeviceManager
import com.pheremsicario.apexrgs.app.shared.rumble.RumbleManager
import com.pheremsicario.apexrgs.app.shared.settings.ControllerConfigsManager
import com.pheremsicario.apexrgs.app.tv.game.TVGameActivity
import com.pheremsicario.apexrgs.common.animationDuration
import com.pheremsicario.apexrgs.common.coroutines.launchOnState
import com.pheremsicario.apexrgs.common.displayToast
import com.pheremsicario.apexrgs.common.dump
import com.pheremsicario.apexrgs.common.kotlin.serializable
import com.pheremsicario.apexrgs.lib.core.CoreVariablesManager
import com.pheremsicario.apexrgs.lib.game.GameLoader
import com.pheremsicario.apexrgs.lib.library.ExposedSetting
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.saves.SavesManager
import com.pheremsicario.apexrgs.lib.saves.StatesManager
import com.pheremsicario.apexrgs.lib.saves.StatesPreviewManager
import com.pheremsicario.apexrgs.touchinput.radial.sensors.TiltConfiguration
import dagger.Lazy
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

@OptIn(DelicateCoroutinesApi::class)
abstract class BaseGameActivity : ImmersiveActivity() {
    protected lateinit var game: Game
    private lateinit var system: GameSystem
    protected lateinit var systemCoreConfig: SystemCoreConfig

    @Inject
    lateinit var settingsManager: SettingsManager

    @Inject
    lateinit var statesManager: StatesManager

    @Inject
    lateinit var savesManager: SavesManager

    @Inject
    lateinit var statesPreviewManager: StatesPreviewManager

    @Inject
    lateinit var coreVariablesManager: CoreVariablesManager

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var gameLoader: GameLoader

    @Inject
    lateinit var controllerConfigsManager: ControllerConfigsManager

    @Inject
    lateinit var rumbleManager: RumbleManager

    @Inject
    lateinit var sharedPreferences: Lazy<SharedPreferences>

    private lateinit var baseGameScreenViewModel: BaseGameScreenViewModel

    private val startGameTime = System.currentTimeMillis()

    // Game audio holds focus while playing so calls/other apps duck or
    // mute it through the listener instead of mixing over the game.
    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioFocusListener =
        AudioManager.OnAudioFocusChangeListener { change ->
            if (!::baseGameScreenViewModel.isInitialized) return@OnAudioFocusChangeListener
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN ->
                    baseGameScreenViewModel.setAudioFocusMuted(false)
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
                -> baseGameScreenViewModel.setAudioFocusMuted(true)
            }
        }
    private var finishTriggered = false
    private var immediateTouch = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpExceptionsHandler()
        game = intent.getSerializableExtra(EXTRA_GAME) as Game
        val supportedSystem = GameSystem.findByIdOrNull(game.systemId)
        if (supportedSystem == null) {
            finish()
            return
        }
        system = supportedSystem
        systemCoreConfig = intent.getSerializableExtra(EXTRA_SYSTEM_CORE_CONFIG) as SystemCoreConfig
        // TV controller setup also uses :game. Only a running game should hold this lock.
        GameProcessLock.acquire(applicationContext)
        GameService.startService(applicationContext, intent)
        GameExitDiagnostics.sessionStarted(startGameTime)
        GameExitDiagnostics.record(applicationContext, "Starting ${systemCoreConfig.coreID.coreName} game activity")
        GameExitDiagnostics.recordAction(applicationContext, "game activity created")

        val preferences = sharedPreferences.get()
        immediateTouch = preferences.getBoolean(getString(R.string.pref_key_immediate_touch), false)
        // Match the existing fixed-source hint on high-refresh phones without changing emulation speed.
        if (system.id == SystemID.PS2_DISC ||
            preferences.getBoolean(getString(R.string.pref_key_prefer_60hz), false) ||
            preferences.getBoolean(getString(R.string.pref_key_battery_saver), false)
        ) {
            requestGameRefreshRate()
        }

        val viewModel by viewModels<BaseGameScreenViewModel> {
            BaseGameScreenViewModel.Factory(
                applicationContext,
                game,
                settingsManager,
                inputDeviceManager,
                controllerConfigsManager,
                system,
                systemCoreConfig,
                preferences,
                savesManager,
                statesManager,
                statesPreviewManager,
                coreVariablesManager,
                rumbleManager,
            )
        }

        baseGameScreenViewModel = viewModel

        lifecycle.addObserver(baseGameScreenViewModel)

        setContent {
            AppTheme {
                BaseGameScreen(viewModel = baseGameScreenViewModel) {
                    GameScreen(viewModel)
                }
            }
        }

        lifecycleScope.launch {
            baseGameScreenViewModel.loadGame(
                applicationContext,
                game,
                systemCoreConfig,
                gameLoader,
                intent.getBooleanExtra(EXTRA_LOAD_SAVE, false),
            )
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    baseGameScreenViewModel.requestFinish()
                }
            },
        )

        initialiseFlows()
    }

    @Suppress("DEPRECATION")
    private fun requestGameRefreshRate() {
        // LibretroDroid reads the display refresh rate when the core starts. Request it before creating the view.
        val display = windowManager.defaultDisplay
        val current = display.mode
        val rates =
            display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .map { it.refreshRate }
        val target = preferredGameRefreshRate(display.refreshRate, rates) ?: return
        window.attributes = window.attributes.apply { preferredRefreshRate = target }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (immediateTouch &&
            event.actionMasked == MotionEvent.ACTION_DOWN &&
            event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) &&
            baseGameScreenViewModel.retroGameView.retroGameView != null
        ) {
            // Android returns to batched delivery at the end of each gesture.
            window.decorView.requestUnbufferedDispatch(event)
        }
        return super.dispatchTouchEvent(event)
    }

    @Composable
    abstract fun GameScreen(viewModel: BaseGameScreenViewModel)

    private fun initialiseFlows() {
        launchOnState(Lifecycle.State.CREATED) {
            initializeViewModelsEffectsFlow()
        }
    }

    private fun setUpExceptionsHandler() {
        Thread.setDefaultUncaughtExceptionHandler { thread, exception ->
            performUnexpectedErrorFinish(exception)
        }
    }

    private fun transformExposedSetting(
        exposedSetting: ExposedSetting,
        coreOptions: List<CoreOption>,
    ): ApexCoreOption? =
        coreOptions
            .firstOrNull { it.variable.key == exposedSetting.key }
            ?.let { ApexCoreOption(exposedSetting, it) }

    private fun displayOptionsDialog(
        currentTiltConfiguration: TiltConfiguration,
        tiltConfigurations: List<TiltConfiguration>,
    ) {
        if (baseGameScreenViewModel.loadingState.value) {
            return
        }

        // Menu metadata queries can block on the emulation thread/core lock
        // for seconds. Running them on the main thread
        // ANRs the whole app (input dispatch timeout, exit reason 6), so
        // collect them on IO and only build/start the dialog back on main.
        lifecycleScope.launch {
            val (options, advancedOptions, diskState) =
                withContext(Dispatchers.IO) {
                    val coreOptions = getCoreOptions()
                    val retroGameView = baseGameScreenViewModel.retroGameView.retroGameView
                    Triple(
                        systemCoreConfig.exposedSettings
                            .mapNotNull { transformExposedSetting(it, coreOptions) },
                        systemCoreConfig.exposedAdvancedSettings
                            .mapNotNull { transformExposedSetting(it, coreOptions) },
                        if (system.hasMultiDiskSupport) {
                            val current =
                                runCatching { retroGameView?.getCurrentDisk() ?: 0 }
                                    .getOrDefault(0)
                            val available =
                                runCatching { retroGameView?.getAvailableDisks() ?: 0 }
                                    .getOrDefault(0)
                            current to available
                        } else {
                            0 to 1
                        },
                    )
                }
            if (isFinishing || isDestroyed) return@launch
            val (currentDisk, availableDisks) = diskState

            val intent =
                Intent(this@BaseGameActivity, getDialogClass()).apply {
                    this.putExtra(GameMenuContract.EXTRA_CORE_OPTIONS, options.toTypedArray())
                    this.putExtra(GameMenuContract.EXTRA_ADVANCED_CORE_OPTIONS, advancedOptions.toTypedArray())
                    this.putExtra(GameMenuContract.EXTRA_CURRENT_DISK, currentDisk)
                    this.putExtra(GameMenuContract.EXTRA_DISKS, availableDisks)
                    this.putExtra(GameMenuContract.EXTRA_GAME, game)
                    this.putExtra(GameMenuContract.EXTRA_SYSTEM_CORE_CONFIG, systemCoreConfig)
                    this.putExtra(
                        GameMenuContract.EXTRA_AUDIO_ENABLED,
                        baseGameScreenViewModel.soundEnabled,
                    )
                    this.putExtra(GameMenuContract.EXTRA_FAST_FORWARD_SUPPORTED, system.fastForwardSupport)
                    this.putExtra(
                        GameMenuContract.EXTRA_FAST_FORWARD,
                        baseGameScreenViewModel.fastForward.value,
                    )
                    this.putExtra(GameMenuContract.EXTRA_CURRENT_TILT_CONFIG, currentTiltConfiguration)
                    // TODO PADS... Make sure to avoid passing this if a physical pad is connected.
                    this.putExtra(GameMenuContract.EXTRA_TILT_ALL_CONFIGS, tiltConfigurations.toTypedArray())
                }
            startActivityForResult(intent, DIALOG_REQUEST)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    protected abstract fun getDialogClass(): Class<out Activity>

    private fun getCoreOptions(): List<CoreOption> {
        if (systemCoreConfig.exposedSettings.isEmpty() &&
            systemCoreConfig.exposedAdvancedSettings.isEmpty()
        ) {
            return emptyList()
        }
        val variables =
            runCatching {
                baseGameScreenViewModel.retroGameView.retroGameView?.getVariables()
            }.getOrNull()
        return variables
            ?.mapNotNull {
                val coreOptionResult =
                    runCatching {
                        CoreOption.fromLibretroDroidVariable(it)
                    }
                coreOptionResult.getOrNull()
            } ?: listOf()
    }

    private suspend fun initializeViewModelsEffectsFlow() {
        baseGameScreenViewModel
            .getSideEffects()
            .collect {
                when (it) {
                    is GameViewModelSideEffects.UiEffect.ShowMenu ->
                        displayOptionsDialog(
                            it.currentTiltConfiguration,
                            it.tiltConfigurations,
                        )
                    is GameViewModelSideEffects.UiEffect.ShowToast -> displayToast(it.message)
                    is GameViewModelSideEffects.UiEffect.SaveFailedOnExit -> showSaveFailure(it.openPs2Cards)
                    is GameViewModelSideEffects.UiEffect.SuccessfulFinish ->
                        performSuccessfulActivityFinish(it.openPs2Cards)
                    is GameViewModelSideEffects.UiEffect.FailureFinish -> performErrorFinish(it.message)
                    is GameViewModelSideEffects.UiEffect.SaveQuickSave -> performSaveQuickSave()
                    is GameViewModelSideEffects.UiEffect.LoadQuickSave -> performLoadQuickSave()
                    is GameViewModelSideEffects.UiEffect.ToggleFastForward -> performToggleFastForward()
                }
            }
    }

    private fun showSaveFailure(openPs2Cards: Boolean) {
        if (isFinishing || isDestroyed) return
        AlertDialog
            .Builder(this)
            .setMessage(R.string.game_save_exit_failed)
            .setPositiveButton(R.string.game_retry_save) { _, _ -> baseGameScreenViewModel.requestFinish(openPs2Cards) }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.game_quit_without_saving) { _, _ ->
                performSuccessfulActivityFinish(openPs2Cards)
            }
            .show()
    }

    private fun performSaveQuickSave() {
        baseGameScreenViewModel.saveQuickSave()
    }

    private fun performLoadQuickSave() {
        baseGameScreenViewModel.loadQuickSave()
    }

    private fun performToggleFastForward() {
        baseGameScreenViewModel.toggleFastForward()
    }

    // Gamepad input is handled before it walks the Compose view hierarchy,
    // so a press reaches the core without waiting on layout or focus checks.
    // Anything the game does not claim falls through to normal dispatch,
    // and Back always keeps its normal exit behaviour.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK &&
            ::baseGameScreenViewModel.isInitialized &&
            baseGameScreenViewModel.sendKeyEvent(event.keyCode, event)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (::baseGameScreenViewModel.isInitialized &&
            baseGameScreenViewModel.sendMotionEvent(event)
        ) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun performSuccessfulActivityFinish(openPs2Cards: Boolean) {
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_SESSION_DURATION, System.currentTimeMillis() - startGameTime)
                if (openPs2Cards) putExtra(PLAY_GAME_RESULT_PS2_CARDS, true)
                putExtra(PLAY_GAME_RESULT_GAME, intent.getSerializableExtra(EXTRA_GAME))
                putExtra(PLAY_GAME_RESULT_LEANBACK, intent.getBooleanExtra(EXTRA_LEANBACK, false))
            }

        GameExitDiagnostics.outcome(applicationContext, "Activity returned RESULT_OK")
        setResult(RESULT_OK, resultIntent)
        finishAndExitProcess()
    }

    private fun performUnexpectedErrorFinish(exception: Throwable) {
        Timber.e(exception, "Handling java exception in BaseGameActivity")
        val systemInfo =
            if (::system.isInitialized && ::systemCoreConfig.isInitialized) {
                "${system.id}/${systemCoreConfig.coreID.coreName}"
            } else {
                "unknown (before system init)"
            }
        GameExitDiagnostics.recordJavaError(applicationContext, exception, systemInfo)
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_ERROR, exception.message)
            }

        GameExitDiagnostics.outcome(applicationContext, "Activity returned RESULT_UNEXPECTED_ERROR")
        setResult(RESULT_UNEXPECTED_ERROR, resultIntent)
        finishAndExitProcess()
    }

    private fun performErrorFinish(message: String) {
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_ERROR, message)
            }

        GameExitDiagnostics.outcome(applicationContext, "Activity returned RESULT_ERROR")
        setResult(RESULT_ERROR, resultIntent)
        finishAndExitProcess()
    }

    private fun finishAndExitProcess() {
        onFinishTriggered()
        GlobalScope.launch {
            delay(animationDuration().toLong())
            GameService.requestTermination()
        }
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    open fun onFinishTriggered() {
        finishTriggered = true
    }

    override fun onResume() {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        super.onResume()
        requestGameAudioFocus()
        val tookMs = android.os.SystemClock.elapsedRealtime() - startedAt
        if (tookMs > 250) Timber.w("Game onResume took ${tookMs}ms")
        GameExitDiagnostics.recordAction(applicationContext, "activity resumed (${tookMs}ms)")
    }

    override fun onPause() {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        abandonGameAudioFocus()
        super.onPause()
        val tookMs = android.os.SystemClock.elapsedRealtime() - startedAt
        if (tookMs > 250) Timber.w("Game onPause took ${tookMs}ms")
        GameExitDiagnostics.recordAction(applicationContext, "activity paused (${tookMs}ms)")
    }

    private fun requestGameAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attributes =
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            val request =
                AudioFocusRequest
                    .Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attributes)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
    }

    private fun abandonGameAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
        // Leaving the game screen must not leave a stale focus mute on
        // the next resume; focus is re-requested there.
        if (::baseGameScreenViewModel.isInitialized) {
            baseGameScreenViewModel.setAudioFocusMuted(false)
        }
    }

    override fun onStop() {
        if (!finishTriggered && !isFinishing && !isChangingConfigurations) {
            baseGameScreenViewModel.requestBackgroundSave()
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            GameService.requestTermination()
        }
        super.onDestroy()
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DIALOG_REQUEST) {
            Timber.i("Game menu dialog response: ${data?.extras.dump()}")
            if (data?.getBooleanExtra(GameMenuContract.RESULT_RESET, false) == true) {
                GlobalScope.launch {
                    baseGameScreenViewModel.reset()
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_SAVE) == true) {
                GlobalScope.launch {
                    baseGameScreenViewModel.saveSlot(data.getIntExtra(GameMenuContract.RESULT_SAVE, 0))
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_LOAD) == true) {
                GlobalScope.launch {
                    baseGameScreenViewModel.loadSlot(data.getIntExtra(GameMenuContract.RESULT_LOAD, 0))
                }
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_QUIT, false) == true) {
                baseGameScreenViewModel.requestFinish()
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_DISK) == true) {
                val index = data.getIntExtra(GameMenuContract.RESULT_CHANGE_DISK, 0)
                baseGameScreenViewModel.changeRailDisk(index)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_AUDIO) == true) {
                baseGameScreenViewModel.setGameAudio(data.getBooleanExtra(GameMenuContract.RESULT_ENABLE_AUDIO, true))
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD) == true) {
                baseGameScreenViewModel.setFastForward(
                    data.getBooleanExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, false),
                )
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, false) == true) {
                // Open the same editor as Controller > Edit Controls.
                baseGameScreenViewModel.showEditControls(true, ApexRailTab.CONTROLLER)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_TILT_CONFIG) == true) {
                val tiltConfig = data.serializable<TiltConfiguration>(GameMenuContract.RESULT_CHANGE_TILT_CONFIG)
                baseGameScreenViewModel.changeTiltConfiguration(tiltConfig!!)
            }
        }
    }

    companion object {
        const val DIALOG_REQUEST = 100

        private const val EXTRA_GAME = "GAME"
        private const val EXTRA_LOAD_SAVE = "LOAD_SAVE"
        private const val EXTRA_LEANBACK = "LEANBACK"
        private const val EXTRA_SYSTEM_CORE_CONFIG = "EXTRA_SYSTEM_CORE_CONFIG"

        const val REQUEST_PLAY_GAME = 1001
        const val PLAY_GAME_RESULT_SESSION_DURATION = "PLAY_GAME_RESULT_SESSION_DURATION"
        const val PLAY_GAME_RESULT_PS2_CARDS = "PLAY_GAME_RESULT_PS2_CARDS"
        const val PLAY_GAME_RESULT_GAME = "PLAY_GAME_RESULT_GAME"
        const val PLAY_GAME_RESULT_LEANBACK = "PLAY_GAME_RESULT_LEANBACK"
        const val PLAY_GAME_RESULT_ERROR = "PLAY_GAME_RESULT_ERROR"

        const val RESULT_ERROR = Activity.RESULT_FIRST_USER + 2
        const val RESULT_UNEXPECTED_ERROR = Activity.RESULT_FIRST_USER + 3

        fun launchGame(
            activity: Activity,
            systemCoreConfig: SystemCoreConfig,
            game: Game,
            loadSave: Boolean,
            useLeanback: Boolean,
        ) {
            val gameActivity =
                if (useLeanback) {
                    TVGameActivity::class.java
                } else {
                    GameActivity::class.java
                }
            activity.startActivityForResult(
                Intent(activity, gameActivity).apply {
                    putExtra(EXTRA_GAME, game)
                    putExtra(EXTRA_LOAD_SAVE, loadSave)
                    putExtra(EXTRA_LEANBACK, useLeanback)
                    putExtra(EXTRA_SYSTEM_CORE_CONFIG, systemCoreConfig)
                },
                REQUEST_PLAY_GAME,
            )
            activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }
}
