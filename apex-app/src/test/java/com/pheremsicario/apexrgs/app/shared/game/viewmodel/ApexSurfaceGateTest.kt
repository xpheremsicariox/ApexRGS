package com.pheremsicario.apexrgs.app.shared.game.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApexSurfaceGateTest {
    @Test
    fun viewportDefersUntilSurfaceChangedWithSaneDimensions() {
        val gate = ApexSurfaceGate()
        assertEquals(ApexSurfaceGate.Decision.Defer, gate.decide(0))
        val generation = gate.surfaceCreated()
        // Created but no dimensions yet: still defer, never apply.
        assertEquals(ApexSurfaceGate.Decision.Defer, gate.decide(generation))
        assertNull(gate.surfaceChanged(0, 960))
        assertEquals(ApexSurfaceGate.Decision.Defer, gate.decide(generation))
        assertEquals(generation, gate.surfaceChanged(430, 960))
        assertEquals(
            ApexSurfaceGate.Decision.Apply(generation),
            gate.decide(generation),
        )
    }

    @Test
    fun staleGenerationWorkIsDroppedAfterRecreate() {
        val gate = ApexSurfaceGate()
        val first = gate.surfaceCreated()
        gate.surfaceChanged(960, 430)
        gate.surfaceDestroyed()
        assertEquals(ApexSurfaceGate.Decision.Defer, gate.decide(first))
        val second = gate.surfaceCreated()
        gate.surfaceChanged(430, 960)
        // Work captured for the dead surface must not land on the new one.
        assertEquals(ApexSurfaceGate.Decision.DropStale, gate.decide(first))
        assertEquals(
            ApexSurfaceGate.Decision.Apply(second),
            gate.decide(second),
        )
        assertEquals(false, gate.isAlive(first))
        assertEquals(true, gate.isAlive(second))
    }

    @Test
    fun destroyBlocksApplyUntilNextChange() {
        val gate = ApexSurfaceGate()
        val generation = gate.surfaceCreated()
        gate.surfaceChanged(430, 960)
        gate.surfaceDestroyed()
        assertEquals(ApexSurfaceGate.Decision.Defer, gate.decide(generation))
        assertEquals(false, gate.isAlive(generation))
    }

    @Test
    fun sanitizeClampsAndRejectsDegenerateRects() {
        assertEquals(
            ApexSurfaceGate.Rect(0f, 0.1f, 1f, 0.9f),
            ApexSurfaceGate.sanitize(ApexSurfaceGate.Rect(-0.2f, 0.1f, 1.4f, 0.9f)),
        )
        assertNull(ApexSurfaceGate.sanitize(ApexSurfaceGate.Rect(0.5f, 0f, 0.5f, 1f)))
        assertNull(ApexSurfaceGate.sanitize(ApexSurfaceGate.Rect(0f, 0f, Float.NaN, 1f)))
        assertNull(
            ApexSurfaceGate.sanitize(
                ApexSurfaceGate.Rect(0f, 0f, Float.POSITIVE_INFINITY, 1f),
            ),
        )
    }

    @Test
    fun sanitizeRejectsSliverTransitionRectsButKeepsPortraitGameArea() {
        // Mid-layout sliver (few px tall) must never reach native.
        assertNull(ApexSurfaceGate.sanitize(ApexSurfaceGate.Rect(0f, 0f, 1f, 0.01f)))
        assertNull(ApexSurfaceGate.sanitize(ApexSurfaceGate.Rect(0f, 0f, 0.02f, 1f)))
        // Portrait game area: full width, top 48% of height.
        assertEquals(
            ApexSurfaceGate.Rect(0f, 0f, 1f, 0.48f),
            ApexSurfaceGate.sanitize(ApexSurfaceGate.Rect(0f, 0f, 1f, 0.48f)),
        )
    }

    @Test
    fun surfaceSizeTracksLiveGeneration() {
        val gate = ApexSurfaceGate()
        assertNull(gate.surfaceSize())
        gate.surfaceCreated()
        assertNull(gate.surfaceSize())
        gate.surfaceChanged(430, 960)
        assertEquals(430 to 960, gate.surfaceSize())
        gate.surfaceDestroyed()
        assertNull(gate.surfaceSize())
    }

    @Test
    fun evenEdgeRoundsDownToEven() {
        assertEquals(430, ApexSurfaceGate.evenEdge(431))
        assertEquals(960, ApexSurfaceGate.evenEdge(960))
        assertEquals(2, ApexSurfaceGate.evenEdge(3))
        assertEquals(2, ApexSurfaceGate.evenEdge(1))
    }
}
