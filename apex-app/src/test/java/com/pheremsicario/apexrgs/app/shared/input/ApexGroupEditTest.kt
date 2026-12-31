package com.pheremsicario.apexrgs.app.shared.input

import com.pheremsicario.apexrgs.touchinput.apex.ApexButtonStyle
import com.pheremsicario.apexrgs.touchinput.apex.ApexControlGroup
import com.pheremsicario.apexrgs.touchinput.apex.ApexEditBox
import com.pheremsicario.apexrgs.touchinput.apex.ApexSpecs
import com.pheremsicario.apexrgs.touchinput.apex.apexVisibleControls
import com.pheremsicario.apexrgs.touchinput.apex.controlBounds
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControlOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexGroupEditTest {
    private val ps = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK)
    private val faces = ps.filter { it.label in listOf("○", "×", "△", "□") }

    @Test
    fun resetRestoresEveryControllerAndKeepsShortcutsAndFeel() {
        val original =
            Settings(
                comboFirst = 96,
                comboSecond = 97,
                extraComboFirst = 99,
                extraComboSecond = 100,
                numberedShortcuts = true,
                opacity = 0.7f,
                floatingLeftStick = true,
                stickSensitivity = 1.4f,
                buttonStyle = "arcade",
            ).normalized()
        for (id in TouchControllerID.entries) {
            val controls = ApexSpecs.controls(id)
            val changed =
                original.copy(
                    scale = 0.8f,
                    hiddenLeft = true,
                    right = original.pad(TouchControllerSettingsManager.Side.RIGHT).copy(scale = 0.1f, offsetX = 0.3f),
                    controlScales = controls.associate { it.id to 1.5f },
                    controlOffsets = controls.associate { it.id to TouchControlOffset(-0.2f, 0.1f) },
                    hiddenControls = controls.map { it.id }.toSet(),
                    hideAll = true,
                    classicN64Anchors = true,
                )
            val restored = changed.resetButtonLayout().normalized()
            assertEquals(id.name, original, restored)
            assertEquals(controls, apexVisibleControls(controls, restored))
        }
    }

    @Test
    fun reverseBoxSelectsVisibleFaceCentersOnly() {
        val hidden = faces.first()
        val settings = Settings(hiddenControls = setOf(hidden.id))
        val visible = apexVisibleControls(ps, settings).map { settings.controlBounds(it, 800f, 360f) }
        val box = ApexEditBox.between(760f, 245f, 640f, 120f)
        assertEquals(faces.drop(1).map { it.id }.toSet(), box.select(visible))
    }

    @Test
    fun snapAndEdgeClampingMoveTheDiamondAsOne() {
        val settings = Settings()
        val keys = faces.map { settings.controlBounds(it, 800f, 360f) }
        val group = ApexControlGroup(settings, 800f, 360f, keys)
        val snapped = group.move(-111f, 20f, true)
        val box = ApexControlGroup(snapped, 800f, 360f, faces.map { snapped.controlBounds(it, 800f, 360f) }).box
        assertEquals(580f, (box.left + box.right) / 2, 0.001f)
        assertEquals(207f, (box.top + box.bottom) / 2, 0.001f)
        val edge = group.move(900f, -900f, true)
        for (key in keys) {
            val moved = edge.controlBounds(key.control, 800f, 360f)
            assertEquals(794f - group.box.right, moved.centerXDp - key.centerXDp, 0.001f)
            assertEquals(6f - group.box.top, moved.centerYDp - key.centerYDp, 0.001f)
        }
        assertEquals(faces.map { it.id }.toSet(), edge.controlOffsets.keys)
    }

    @Test
    fun resizeRespectsSmallestAndLargestMemberAndKeepsProportions() {
        val settings = Settings().withControlScale(faces[0].id, 1.5f).withControlScale(faces[1].id, 0.75f)
        val keys = faces.map { settings.controlBounds(it, 800f, 360f) }
        val group = ApexControlGroup(settings, 800f, 360f, keys)
        val larger = group.resize(3f)
        val smaller = group.resize(0.1f)
        assertEquals(1.8f, larger.scaleFor(faces[0].id), 0.001f)
        assertEquals(0.9f, larger.scaleFor(faces[1].id), 0.001f)
        assertEquals(0.6f, smaller.scaleFor(faces[1].id), 0.001f)
        assertEquals(1.2f, smaller.scaleFor(faces[0].id), 0.001f)
    }

    @Test
    fun allDefaultPadsCanShrinkAndMoveAsOneWithoutChangingMappings() {
        for (id in TouchControllerID.entries) {
            for ((width, height) in listOf(800f to 360f, 320f to 640f)) {
                for (style in ApexButtonStyle.entries) {
                    val before = Settings(buttonStyle = style.settingValue)
                    val keys = ApexSpecs.controls(id).map { before.controlBounds(it, width, height) }
                    val smaller = ApexControlGroup(before, width, height, keys).resize(0.8f)
                    val resized = keys.map { smaller.controlBounds(it.control, width, height) }
                    val group = ApexControlGroup(smaller, width, height, resized)
                    val after = group.move(-width, height, false)
                    val first = keys.first()
                    val ref = after.controlBounds(first.control, width, height)
                    for (key in keys) {
                        val result = after.controlBounds(key.control, width, height)
                        assertEquals(key.radiusDp * 0.8f, result.radiusDp, 0.001f)
                        assertEquals((key.centerXDp - first.centerXDp) * 0.8f, result.centerXDp - ref.centerXDp, 0.001f)
                        assertEquals((key.centerYDp - first.centerYDp) * 0.8f, result.centerYDp - ref.centerYDp, 0.001f)
                        assertTrue(result.leftDp >= 5.99f && result.bottomDp <= height - 5.99f)
                    }
                }
            }
        }
    }

    @Test
    fun swapUsesActualCentersAndPreservesScaleAndLegacyMappings() {
        val keys = ApexSpecs.controls(TouchControllerID.N64).filter { it.label == "A" || it.label == "B" }
        val a = keys.first()
        val legacy = requireNotNull(a.legacyId)
        val start = Settings().withControlOffset(legacy, TouchControlOffset(-0.14f, 0.1f)).withControlScale(a.id, 1.2f)
        for ((width, height) in listOf(800f to 360f, 360f to 800f)) {
            val before = keys.map { start.controlBounds(it, width, height) }
            val swapped = requireNotNull(ApexControlGroup(start, width, height, before).swap())
            assertEquals(start.controlScales, swapped.controlScales)
            assertTrue(legacy !in swapped.controlOffsets)
            for ((key, target) in keys.zip(before.reversed())) {
                val moved = swapped.controlBounds(key, width, height)
                assertEquals(target.centerXDp, moved.centerXDp, 0.001f)
                assertEquals(target.centerYDp, moved.centerYDp, 0.001f)
            }
        }
    }

    @Test
    fun impossibleSwapLeavesSettingsAlone() {
        val settings = Settings().withControlOffset(faces.first().id, TouchControlOffset(1f, 0f))
        val pair = listOf(faces.first(), ps.single { it.id == "apex:dpad" })
        val keys = pair.map { settings.controlBounds(it, 800f, 360f) }
        assertNull(ApexControlGroup(settings, 800f, 360f, keys).swap())
        assertEquals(1, settings.controlOffsets.size)
    }
}
