package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatibilityGuardTest {
    @Test fun detectsUnambiguousExtensionsCaseInsensitively() {
        assertEquals("gba", CompatibilityGuard.systemHintForFileName("Game.GBA"))
        assertEquals("snes", CompatibilityGuard.systemHintForFileName("game.sfc"))
    }

    @Test fun sharedOrMissingExtensionsAreNotGuessed() {
        assertNull(CompatibilityGuard.systemHintForFileName("game.iso"))
        assertNull(CompatibilityGuard.systemHintForFileName("game.cso"))
        assertNull(CompatibilityGuard.systemHintForFileName("game.pbp"))
        assertNull(CompatibilityGuard.systemHintForFileName("game.zip"))
        assertNull(CompatibilityGuard.systemHintForFileName("game"))
        assertNull(CompatibilityGuard.systemHintForFileName(""))
    }

    @Test fun recognisesControllerSourcesOnly() {
        assertTrue(CompatibilityGuard.isControllerSource(CompatibilityGuard.SOURCE_GAMEPAD))
        assertTrue(CompatibilityGuard.isControllerSource(CompatibilityGuard.SOURCE_JOYSTICK))
        assertFalse(CompatibilityGuard.isControllerSource(0x1002)) // touchscreen
        assertFalse(CompatibilityGuard.isControllerSource(0))
    }

    @Test fun crashRecoveryIsBounded() {
        assertEquals(CompatibilityGuard.CrashAction.RETRY_SAFE_PROFILE, CompatibilityGuard.crashAction(1))
        assertEquals(CompatibilityGuard.CrashAction.CLEAR_SAVED_STATE, CompatibilityGuard.crashAction(2))
        assertEquals(CompatibilityGuard.CrashAction.GIVE_UP, CompatibilityGuard.crashAction(3))
    }
}
