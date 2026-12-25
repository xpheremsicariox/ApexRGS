package com.pheremsicario.apexrgs.app.shared.input

import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GamePadBindingsTest {
    private val shared = mapOf(InputKey(1) to RetroKey(2), InputKey(2) to RetroKey(1), InputKey(3) to RetroKey(4))

    @Test
    fun storageKeepsTheLegacyKeyAndSeparatesDevicesAndConsoles() {
        assertEquals("pref_key_gamepad_binding_key_pad", GamePadBindings.key("pad", null))
        val nes = GamePadBindings.key("pad", SystemID.NES)
        assertNotEquals(nes, GamePadBindings.key("pad", SystemID.SNES))
        assertNotEquals(nes, GamePadBindings.key("second", SystemID.NES))
        assertNotEquals(nes, GamePadBindings.key("pad", null))
    }

    @Test
    fun perConsoleOverridesDoNotOverwriteOtherAssignments() {
        val override = mapOf(InputKey(1) to RetroKey(1))
        val effective = GamePadBindings.overlay(shared, override)
        assertEquals(mapOf(InputKey(1) to RetroKey(1), InputKey(3) to RetroKey(4)), effective)
        assertEquals(RetroKey(2), shared[InputKey(1)])
        val updated = GamePadBindings.overlay(shared + (InputKey(5) to RetroKey(6)), override)
        assertEquals(RetroKey(6), updated[InputKey(5)])
        assertEquals(shared, GamePadBindings.overlay(shared, emptyMap()))
    }

    @Test
    fun mappingRoundTripsAndACorruptOverrideFallsBackToSharedButtons() {
        assertEquals(shared, GamePadBindings.decode(GamePadBindings.encode(shared)))
        assertNull(GamePadBindings.decode(null))
        assertEquals(shared, GamePadBindings.overlay(shared, GamePadBindings.decode("invalid").orEmpty()))
    }
}
