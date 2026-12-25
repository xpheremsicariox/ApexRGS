package com.pheremsicario.apexrgs.app.tv.settings

import android.content.Context
import android.os.Bundle
import android.view.InputDevice
import android.view.View
import androidx.leanback.preference.LeanbackPreferenceFragmentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.input.InputDeviceManager
import com.pheremsicario.apexrgs.app.shared.library.PendingOperationsMonitor
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.SaveSyncPreferences
import com.pheremsicario.apexrgs.app.shared.settings.SettingsInteractor
import com.pheremsicario.apexrgs.common.coroutines.launchOnState
import com.pheremsicario.apexrgs.common.coroutines.safeCollect
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.lib.savesync.SaveSyncManager
import dagger.android.support.AndroidSupportInjection
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

class TVSettingsFragment : LeanbackPreferenceFragmentCompat() {
    @Inject
    lateinit var settingsInteractor: SettingsInteractor

    @Inject
    lateinit var biosPreferences: BiosPreferences

    @Inject
    lateinit var gamePadPreferencesHelper: GamePadPreferencesHelper

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var coresSelectionPreferences: CoresSelectionPreferences

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    lateinit var saveSyncPreferences: SaveSyncPreferences

    override fun onAttach(context: Context) {
        AndroidSupportInjection.inject(this)

        saveSyncPreferences = SaveSyncPreferences(saveSyncManager)

        super.onAttach(context)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        launchOnState(Lifecycle.State.CREATED) {
            val gamePadStatus =
                combine(
                    inputDeviceManager.getGamePadsObservable(),
                    inputDeviceManager.getEnabledInputsObservable(),
                    inputDeviceManager.editingSystem(),
                    ::Triple,
                )

            gamePadStatus
                .distinctUntilChanged()
                .collect { (pads, enabledPads, system) -> addGamePadBindingsScreen(pads, enabledPads, system) }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            inputDeviceManager.getEnabledInputsObservable()
                .distinctUntilChanged()
                .collect { refreshGamePadBindingsScreen(it) }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            getSaveSyncScreen()?.let { screen ->
                PendingOperationsMonitor(requireContext())
                    .anySaveOperationInProgress()
                    .safeCollect { syncInProgress ->
                        saveSyncPreferences.updatePreferences(screen, syncInProgress)
                    }
            }
        }
    }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceManager.preferenceDataStore =
            SharedPreferencesHelper.getSharedPreferencesDataStore(requireContext())
        setPreferencesFromResource(R.xml.tv_settings, rootKey)

        findPreference<PreferenceCategory>(getString(R.string.pref_key_performance_profiles))?.let {
            addPerformanceProfiles(it)
        }

        getCoresSelectionScreen()?.let {
            coresSelectionPreferences.addCoresSelectionPreferences(it)
        }

        getBiosInfoPreferenceScreen()?.let {
            biosPreferences.addBiosPreferences(it)
        }

        getAdvancedSettingsPreferenceScreen()?.let {
            AdvancedSettingsPreferences.updateCachePreferences(it)
        }

        getSaveSyncScreen()?.let {
            if (saveSyncManager.isSupported()) {
                saveSyncPreferences.addSaveSyncPreferences(it)
            }
            it.isVisible = saveSyncManager.isSupported()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSaveSyncScreen()
    }

    private fun addPerformanceProfiles(category: PreferenceCategory) {
        val labels = PerformanceProfile.entries.map { getString(it.label) }.toTypedArray()
        val values = PerformanceProfile.entries.map { it.key }.toTypedArray()
        PerformanceProfile.systems.forEach { system ->
            val preference =
                ListPreference(category.context).apply {
                    key = PerformanceProfile.preferenceKey(system)
                    setTitle(GameSystem.findById(system.dbname).titleResId)
                    dialogTitle = title
                    entries = labels
                    entryValues = values
                    setDefaultValue(PerformanceProfile.INHERIT.key)
                    summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
                    isIconSpaceReserved = false
                }
            category.addPreference(preference)
        }
    }

    private fun getGamePadPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_gamepad_settings))
    }

    private fun getSaveSyncScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_save_sync_settings))
    }

    private fun getCoresSelectionScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_cores_selection))
    }

    private fun getBiosInfoPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_display_bios_info))
    }

    private fun getAdvancedSettingsPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_advanced_settings))
    }

    private suspend fun addGamePadBindingsScreen(
        gamePads: List<InputDevice>,
        enabledGamePads: List<InputDevice>,
        system: SystemID?,
    ) {
        val screen = getGamePadPreferenceScreen() ?: return
        screen.removeAll()
        gamePadPreferencesHelper.addGamePadsPreferencesToScreen(
            screen.context,
            screen,
            gamePads,
            enabledGamePads,
            system,
        ) { device, console ->
            lifecycleScope.launch {
                inputDeviceManager.resetConsoleBindings(device, console)
                refreshGamePadBindingsScreen(listOf(device))
            }
        }
    }

    private fun refreshGamePadBindingsScreen(enabledGamePads: List<InputDevice>) {
        lifecycleScope.launch {
            getGamePadPreferenceScreen()?.let {
                gamePadPreferencesHelper.refreshGamePadsPreferencesToScreen(
                    it,
                    enabledGamePads,
                    inputDeviceManager.editingSystem().first(),
                )
            }
        }
    }

    private fun refreshSaveSyncScreen() {
        getSaveSyncScreen()?.let {
            saveSyncPreferences.updatePreferences(it, false)
        }
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (saveSyncPreferences.onPreferenceTreeClick(activity, preference)) {
            return true
        }

        when (preference.key) {
            getString(R.string.pref_key_reset_gamepad_bindings) ->
                lifecycleScope.launch {
                    handleResetGamePadBindings()
                }
            getString(R.string.pref_key_reset_settings) -> handleResetSettings()
        }
        return super.onPreferenceTreeClick(preference)
    }

    private suspend fun handleResetGamePadBindings() {
        inputDeviceManager.resetAllBindings()
        refreshGamePadBindingsScreen(inputDeviceManager.getGamePadsObservable().first())
    }

    private fun handleResetSettings() {
        settingsInteractor.resetAllSettings()
        activity?.finish()
    }

    @dagger.Module
    class Module
}
