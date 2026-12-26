package com.pheremsicario.apexrgs.app.shared.input

import com.pheremsicario.apexrgs.lib.library.SystemID
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.json.Json

internal object GamePadBindings {
    const val PREFIX = "pref_key_gamepad_binding_key"
    private val serializer = MapSerializer(InputKey.serializer(), RetroKey.serializer())

    fun key(
        descriptor: String,
        system: SystemID?,
    ): String {
        val base = "${PREFIX}_$descriptor"
        return if (system == null) base else "${base}_system_${system.dbname}"
    }

    fun encode(mapping: Map<InputKey, RetroKey>) = Json.encodeToString(serializer, mapping)

    fun decode(value: String?): Map<InputKey, RetroKey>? =
        value?.takeIf { it.isNotEmpty() }?.let { runCatching { Json.decodeFromString(serializer, it) }.getOrNull() }

    // One physical key maps to one button. A new assignment also frees the old key for that button.
    fun overlay(
        shared: Map<InputKey, RetroKey>,
        overrides: Map<InputKey, RetroKey>,
    ): Map<InputKey, RetroKey> {
        if (overrides.isEmpty()) return shared
        return shared.filterValues { it !in overrides.values } + overrides
    }
}
