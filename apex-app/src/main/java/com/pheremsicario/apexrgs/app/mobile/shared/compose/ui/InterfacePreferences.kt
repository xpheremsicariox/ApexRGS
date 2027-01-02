package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper

internal enum class Accent(
    val label: Int,
    val color: Color,
) {
    APEX(R.string.accent_apex, Color(0xFFE1062C)),
    MINT(R.string.accent_mint, Color(0xFF60E8C0)),
    SKY(R.string.accent_sky, Color(0xFF82CAFF)),
    IRIS(R.string.accent_iris, Color(0xFFBBA6FF)),
    SUNSET(R.string.accent_coral, Color(0xFFFF7185)),
    AMBER(R.string.accent_amber, Color(0xFFFFBC52)),
    LIME(R.string.accent_lime, Color(0xFFC3F574)),
    SYSTEM(R.string.accent_system, Color.Unspecified),
}

// The library and the game menu run in separate processes. Use the existing Harmony store for both.
internal class InterfacePreference(
    private val store: SharedPreferences,
    private val key: String,
    private val default: String,
) {
    var value by mutableStateOf(read())
        private set

    private fun read() = store.getString(key, default) ?: default

    fun set(newValue: String) {
        value = newValue
        store.edit().putString(key, newValue).commit()
    }

    fun observe(): () -> Unit {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
                if (changed == key || changed == null) value = read()
            }
        store.registerOnSharedPreferenceChangeListener(listener)
        value = read()
        return { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}

@Composable
internal fun rememberInterfacePreference(
    key: String,
    default: String,
): InterfacePreference {
    val context = LocalContext.current.applicationContext
    val setting =
        remember(context, key, default) {
            InterfacePreference(SharedPreferencesHelper.getSharedPreferences(context), key, default)
        }
    DisposableEffect(setting) {
        onDispose(setting.observe())
    }
    return setting
}

internal fun resolveAccent(selected: String): Accent =
    when (selected) {
        // Coral was the old pink default; Apex black/red replaces it.
        "CORAL", "SYSTEM" -> Accent.APEX
        else -> Accent.values().firstOrNull { it.name == selected } ?: Accent.APEX
    }

@Composable
internal fun rememberAccent() = rememberInterfacePreference("interface_accent", Accent.APEX.name)
