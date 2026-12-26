package com.pheremsicario.apexrgs.app.tv.input

import android.os.Bundle
import android.view.KeyEvent
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.lifecycle.lifecycleScope
import com.pheremsicario.apexrgs.app.shared.input.InputDeviceManager
import com.pheremsicario.apexrgs.app.shared.input.ShortcutBindingUpdater
import com.pheremsicario.apexrgs.app.tv.shared.BaseTVActivity
import javax.inject.Inject

class TVGamePadShortcutBindingActivity : BaseTVActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    private lateinit var shortcutBindingUpdater: ShortcutBindingUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        shortcutBindingUpdater = ShortcutBindingUpdater(inputDeviceManager, intent)

        if (null == savedInstanceState) {
            val fragment =
                TVGamePadBindingFragment.create(
                    shortcutBindingUpdater.getTitle(applicationContext),
                    shortcutBindingUpdater.getMessage(applicationContext),
                )
            GuidedStepSupportFragment.addAsRoot(this, fragment, android.R.id.content)
        }
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        return shortcutBindingUpdater.handleKeyEvent(event, lifecycleScope) { finish() } ||
            super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        return shortcutBindingUpdater.handleKeyEvent(event, lifecycleScope) { finish() } ||
            super.onKeyUp(keyCode, event)
    }
}
