package com.pheremsicario.apexrgs.app.shared.gamecrash

import com.pheremsicario.apexrgs.app.shared.game.viewmodel.ApexMotionGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexBreadcrumbsTest {
    @Test
    fun ringKeepsOnlyLastActionsInOrder() {
        val ring = ApexBreadcrumbRing(capacity = 3)
        ring.add(100, "menu opened")
        ring.add(200, "menu tab DISPLAY")
        ring.add(300, "rotated portrait")
        val snapshot = ring.add(400, "activity paused (12ms)")
        assertEquals(
            listOf(
                "+200 ms menu tab DISPLAY",
                "+300 ms rotated portrait",
                "+400 ms activity paused (12ms)",
            ),
            snapshot,
        )
    }

    @Test
    fun formatParseRoundTripAndStaleSessionRejected() {
        val body = ApexBreadcrumbRing.format(5_000, listOf("+10 ms menu opened"))
        assertEquals(listOf("+10 ms menu opened"), ApexBreadcrumbRing.parse(body, 4_000))
        // Written before this launch: previous session, must not leak in.
        assertTrue(ApexBreadcrumbRing.parse(body, 6_000).isEmpty())
        assertTrue(ApexBreadcrumbRing.parse(null, 0).isEmpty())
        assertTrue(ApexBreadcrumbRing.parse("garbage", 0).isEmpty())
    }

    @Test
    fun actionLabelsAreSingleLineAndCapped() {
        val ring = ApexBreadcrumbRing()
        val snapshot = ring.add(1, "menu\nopened " + "x".repeat(200))
        assertFalse(snapshot.single().contains("\n"))
        assertTrue(snapshot.single().length <= 90)
    }

    @Test
    fun motionGateQuantizesAndAlwaysPassesRelease() {
        assertEquals(0f, ApexMotionGate.quantize(0.001f), 0.0001f)
        assertEquals(0.515625f, ApexMotionGate.quantize(0.51f), 0.0001f)
        assertEquals(1f, ApexMotionGate.quantize(2f), 0.0001f)
        // First send always passes.
        assertTrue(ApexMotionGate.shouldSend(null, 0.5f, 0f))
        // Sub-step jitter is coalesced away.
        assertFalse(ApexMotionGate.shouldSend(0.5f to 0f, 0.505f, 0.002f))
        // A real move passes.
        assertTrue(ApexMotionGate.shouldSend(0.5f to 0f, 0.75f, 0f))
        // Release passes when anything was held, dedupes when centered.
        assertTrue(ApexMotionGate.shouldSend(0.5f to 0f, 0f, 0f))
        assertFalse(ApexMotionGate.shouldSend(0f to 0f, 0f, 0f))
    }
}
