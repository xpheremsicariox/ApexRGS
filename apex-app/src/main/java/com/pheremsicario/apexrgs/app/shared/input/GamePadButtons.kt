package com.pheremsicario.apexrgs.app.shared.input

import android.view.KeyEvent
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcut
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcutType

/** Track only this player's held buttons, including which presses reached the emulator. */
internal class GamePadButtons(
    val port: Int,
    val bindings: Map<InputKey, RetroKey>,
    val shortcuts: List<GameShortcut>,
    val supportedKeys: Set<InputKey> = bindings.keys,
) {
    private val held = mutableMapOf<Int, Int?>()

    fun update(
        key: Int,
        down: Boolean,
        send: (Int, Boolean) -> Unit,
        shortcut: (GameShortcutType) -> Unit,
    ) {
        if (!down) {
            val released = held.remove(key) ?: return
            if (released !in held.values) send(released, false)
            return
        }
        if (key in held) return
        held[key] = null
        val mapped = bindings[InputKey(key)]?.keyCode
        if (port == 0) {
            if (mapped == KeyEvent.KEYCODE_BUTTON_MODE) {
                shortcut(GameShortcutType.MENU)
                return
            }
            val combo = shortcuts.firstOrNull { key in it.keys && held.keys.containsAll(it.keys) }
            if (combo != null) {
                shortcut(combo.type)
                return
            }
        }
        if (mapped == null || mapped == KeyEvent.KEYCODE_UNKNOWN) return
        if (mapped !in held.values) send(mapped, true)
        held[key] = mapped
    }

    fun release(sendUp: (Int) -> Unit) {
        held.values.filterNotNull().distinct().forEach(sendUp)
        held.clear()
    }
}
