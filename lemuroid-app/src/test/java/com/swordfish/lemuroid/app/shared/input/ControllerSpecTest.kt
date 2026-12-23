package com.swordfish.lemuroid.app.shared.input

import com.swordfish.touchinput.radial.settings.ControllerSpec
import com.swordfish.touchinput.radial.settings.TouchControllerID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerSpecTest {
    @Test
    fun everyLayoutHasASpec() {
        assertEquals(TouchControllerID.entries.toSet(), ControllerSpec.controls.keys)
        ControllerSpec.controls.values.forEach { assertTrue(it.isNotEmpty()) }
    }

    @Test
    fun pspHasEveryGameplayControl() {
        assertEquals(
            setOf(
                "D-pad",
                "Analog nub",
                "Triangle",
                "Circle",
                "Cross",
                "Square",
                "L",
                "R",
                "Select",
                "Start",
            ),
            ControllerSpec.controls.getValue(TouchControllerID.PSP),
        )
    }

    @Test
    fun nintendo3dsHasNew3dsControls() {
        val controls = ControllerSpec.controls.getValue(TouchControllerID.NINTENDO_3DS)
        assertTrue(controls.containsAll(setOf("Circle Pad", "C-stick", "ZL", "ZR", "Home")))
    }

    @Test
    fun wonderSwanHasBothPadsInBothOrientations() {
        val expected =
            setOf(
                "X1",
                "X2",
                "X3",
                "X4",
                "Y1",
                "Y2",
                "Y3",
                "Y4",
                "A",
                "B",
                "Start",
                "Rotate",
            )
        assertEquals(expected, ControllerSpec.controls.getValue(TouchControllerID.WS_LANDSCAPE))
        assertEquals(expected, ControllerSpec.controls.getValue(TouchControllerID.WS_PORTRAIT))
    }

    @Test
    fun genesis3HasNoModeOrSelectButton() {
        val controls = ControllerSpec.controls.getValue(TouchControllerID.GENESIS_3)
        assertFalse(controls.contains("Mode"))
        assertFalse(controls.contains("Select"))
        assertTrue(ControllerSpec.controls.getValue(TouchControllerID.GENESIS_6).contains("Mode"))
    }

    @Test
    fun dualShockLayoutsHaveStickClicksButPspAnd3dsSticksDoNot() {
        assertTrue(
            ControllerSpec.controls.getValue(TouchControllerID.PSX_DUALSHOCK)
                .containsAll(setOf("L3", "R3")),
        )
        assertFalse(ControllerSpec.controls.getValue(TouchControllerID.PSP).contains("L3"))
        assertFalse(ControllerSpec.controls.getValue(TouchControllerID.NINTENDO_3DS).contains("L3"))
    }
}
