package com.pheremsicario.apexrgs.app.shared.input

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import com.pheremsicario.apexrgs.app.mobile.feature.game.COMBO_CONTROL_ID
import com.pheremsicario.apexrgs.app.mobile.feature.game.EXTRA_COMBO_CONTROL_ID
import com.pheremsicario.apexrgs.app.mobile.feature.game.touchComboButtons
import com.pheremsicario.apexrgs.app.mobile.feature.game.touchLayoutControls
import com.pheremsicario.apexrgs.touchinput.apex.ApexButtonStyle
import com.pheremsicario.apexrgs.touchinput.apex.ApexControlDrag
import com.pheremsicario.apexrgs.touchinput.apex.ApexControlKind
import com.pheremsicario.apexrgs.touchinput.apex.ApexEvent
import com.pheremsicario.apexrgs.touchinput.apex.ApexGeometry
import com.pheremsicario.apexrgs.touchinput.apex.ApexInputEngine
import com.pheremsicario.apexrgs.touchinput.apex.ApexLayoutMath
import com.pheremsicario.apexrgs.touchinput.apex.ApexMotionSource
import com.pheremsicario.apexrgs.touchinput.apex.ApexSpecs
import com.pheremsicario.apexrgs.touchinput.apex.ApexStickMath
import com.pheremsicario.apexrgs.touchinput.apex.ApexStyle
import com.pheremsicario.apexrgs.touchinput.apex.apexHidden
import com.pheremsicario.apexrgs.touchinput.apex.apexOffset
import com.pheremsicario.apexrgs.touchinput.apex.apexVisibleControls
import com.pheremsicario.apexrgs.touchinput.apex.withApexOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControlOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ApexControllerEngineTest {
    @Test
    fun everySystemHasMappedUniqueControlsAndOneMenu() {
        for (id in TouchControllerID.entries) {
            val controls = ApexSpecs.controls(id)
            assertTrue("$id has no controls", controls.isNotEmpty())
            assertEquals(
                "$id duplicate control ids",
                controls.size,
                controls.map { it.id }.toSet().size,
            )
            controls.forEach { control ->
                assertTrue("$id ${control.id} is decorative/unmapped", control.isMapped)
            }
            assertEquals("$id menu count", 1, controls.count { it.isMenu })
        }
    }

    @Test
    fun keySystemsExposeRealSticksAndButtons() {
        val dualShock = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK)
        assertTrue(dualShock.any { it.motionSource == ApexMotionSource.LEFT_STICK })
        assertTrue(dualShock.any { it.motionSource == ApexMotionSource.RIGHT_STICK })
        assertTrue(dualShock.any { it.motionSource == ApexMotionSource.DPAD })
        assertTrue(dualShock.any { it.stickPressKey == KeyEvent.KEYCODE_BUTTON_THUMBL })
        assertTrue(dualShock.any { it.stickPressKey == KeyEvent.KEYCODE_BUTTON_THUMBR })
        // Reference layout: stacked shoulders, visible L3/R3 pills.
        val l1 = dualShock.single { it.id == "apex:btn:l1" }
        val l2 = dualShock.single { it.id == "apex:btn:l2" }
        val r1 = dualShock.single { it.id == "apex:btn:r1" }
        val r2 = dualShock.single { it.id == "apex:btn:r2" }
        assertTrue(l2.anchorY < l1.anchorY && r2.anchorY < r1.anchorY)
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_THUMBL,
            dualShock.single { it.id == "apex:btn:l3" }.keyCode,
        )
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_THUMBR,
            dualShock.single { it.id == "apex:btn:r3" }.keyCode,
        )
        assertTrue(ApexSpecs.supportsStickDpadMirror(TouchControllerID.PSX_DUALSHOCK))
        assertTrue(ApexSpecs.supportsStickDpadMirror(TouchControllerID.PSP))

        val n64 = ApexSpecs.controls(TouchControllerID.N64)
        assertTrue(n64.any { it.motionSource == ApexMotionSource.RIGHT_DPAD })
        assertEquals(2, n64.count { it.keyCode == KeyEvent.KEYCODE_BUTTON_L2 })

        val psp = ApexSpecs.controls(TouchControllerID.PSP)
        val nub = psp.single { it.motionSource == ApexMotionSource.LEFT_STICK }
        assertEquals(null, nub.stickPressKey)

        val cube = ApexSpecs.controls(TouchControllerID.GAMECUBE)
        assertTrue(cube.any { it.label == "Z" && it.keyCode == KeyEvent.KEYCODE_BUTTON_R1 })
        assertTrue(cube.any { it.label == "L soft" })
        assertTrue(cube.any { it.label == "R soft" })
        assertTrue(cube.any { it.motionSource == ApexMotionSource.RIGHT_STICK })
        // Sticks near-equal (was 128 vs 88), face A on-screen at 800dp:
        // center + spacing + radius must stay inside the edge margin.
        val controlStick = cube.single { it.label == "Control stick" }
        val cStick = cube.single { it.label == "C-stick" }
        assertTrue(controlStick.sizeDp - cStick.sizeDp <= 8f)
        val faceA = cube.single { it.id == "apex:btn:face-right" }
        assertTrue(faceA.anchorX * 800f + faceA.offsetXDp + faceA.sizeDp / 2f < 794f)
        // N64 places Menu beside C. All other pads keep it above the game.
        TouchControllerID.entries.forEach { id ->
            val menu = ApexSpecs.controls(id).single { it.isMenu }
            if (id == TouchControllerID.N64) {
                val bounds = ApexLayoutMath.bounds(menu, 800f, 360f)
                assertTrue(bounds.centerXDp > 740f && bounds.centerYDp > 215f)
            } else {
                assertTrue("$id menu x", menu.anchorX in 0.65f..0.80f)
            }
            assertTrue("$id menu size", menu.sizeDp in 40f..44f)
        }

        val dc = ApexSpecs.controls(TouchControllerID.DREAMCAST)
        assertTrue(dc.any { it.motionSource == ApexMotionSource.LEFT_STICK })
        assertTrue(dc.any { it.motionSource == ApexMotionSource.DPAD })
        assertFalse(dc.any { it.motionSource == ApexMotionSource.RIGHT_STICK })
        assertFalse(dc.any { it.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT })
        // Diamond: bottom A, right B, top Y, left X (Flycast
        // RetroPad mapping DC A=B, B=A, X=Y, Y=X).
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_B,
            dc.single { it.id == "apex:btn:face-bottom" }.keyCode,
        )
        assertEquals("A", dc.single { it.id == "apex:btn:face-bottom" }.label)
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_A,
            dc.single { it.id == "apex:btn:face-right" }.keyCode,
        )
        assertEquals("B", dc.single { it.id == "apex:btn:face-right" }.label)
        assertEquals("Y", dc.single { it.id == "apex:btn:face-top" }.label)
        assertEquals("X", dc.single { it.id == "apex:btn:face-left" }.label)
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_L2,
            dc.single { it.id == "apex:btn:l" }.keyCode,
        )
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_R2,
            dc.single { it.id == "apex:btn:r" }.keyCode,
        )
        assertTrue(dc.any { it.label == "START" })

        val dos = ApexSpecs.controls(TouchControllerID.DOS)
        assertTrue(dos.any { it.label == "⌨" })
    }

    @Test
    fun stickMathDeadzoneAndDiscreteDiagonals() {
        assertEquals(0f to 0f, ApexStickMath.process(0.05f, 0f, 0.15f, 1f))
        val full = ApexStickMath.process(1f, 0f, 0.15f, 1f)
        assertEquals(1f, full.first, 0.001f)
        assertEquals(1f to -1f, ApexStickMath.discreteDirection(0.7f, -0.7f, true))
        assertEquals(1f to 0f, ApexStickMath.discreteDirection(0.7f, -0.7f, false))
        assertEquals(0f to 0f, ApexStickMath.discreteDirection(0.05f, 0.05f, true))
    }

    @Test
    fun dpadCardinalSectorsWideDiagonalBandNarrowWithHysteresis() {
        // Slightly off-cardinal touches stay cardinal: Mike hit two
        // directions at once with the old 45-degree sectors.
        // 20 degrees off right (ratio 0.36) and 30 degrees (0.58).
        assertEquals(1f to 0f, ApexStickMath.discreteDirection(0.94f, -0.34f, true))
        assertEquals(1f to 0f, ApexStickMath.discreteDirection(0.87f, -0.50f, true))
        // Deliberate diagonal near the 45-degree axis still works.
        assertEquals(1f to -1f, ApexStickMath.discreteDirection(0.71f, -0.71f, true))
        assertEquals(1f to -1f, ApexStickMath.discreteDirection(0.80f, -0.60f, true))
        // Hysteresis from a cardinal: ratio 0.65 is not enough to add
        // a second direction; 0.75 (near axis) is.
        assertEquals(
            1f to 0f,
            ApexStickMath.discreteDirection(0.84f, -0.55f, true, previous = 1f to 0f),
        )
        assertEquals(
            1f to -1f,
            ApexStickMath.discreteDirection(0.80f, -0.60f, true, previous = 1f to 0f),
        )
        // Hysteresis holding a diagonal: ratio 0.55 keeps it, 0.40
        // (clearly cardinal) releases to the cardinal.
        assertEquals(
            1f to -1f,
            ApexStickMath.discreteDirection(0.88f, -0.48f, true, previous = 1f to -1f),
        )
        assertEquals(
            1f to 0f,
            ApexStickMath.discreteDirection(0.93f, -0.37f, true, previous = 1f to -1f),
        )
        // Center deadzone: small offsets near the pivot are neutral.
        assertEquals(0f to 0f, ApexStickMath.discreteDirection(0.15f, -0.10f, true))
        assertEquals(0f to 0f, ApexStickMath.discreteDirection(0f, 0f, true))
    }

    @Test
    fun gameCubeDpadBigEnoughAndMenuButtonMovableWithinBounds() {
        val gc = ApexSpecs.controls(TouchControllerID.GAMECUBE)
        val dpad = gc.single { it.kind == ApexControlKind.DPAD }
        assertTrue("GC dpad ${dpad.sizeDp}dp too small", dpad.sizeDp >= 108f)
        // Menu button dragged to extremes stays fully on-screen in
        // both orientations (saved per-game offset, clamped bounds).
        val menu = gc.single { it.isMenu }
        for ((w, h) in listOf(800f to 360f, 360f to 800f, 320f to 640f)) {
            for ((ox, oy) in listOf(-1f to -1f, 1f to 1f, -1f to 1f, 1f to -1f)) {
                val bounds =
                    com.pheremsicario.apexrgs.touchinput.apex.ApexLayoutMath.bounds(
                        menu,
                        w,
                        h,
                        offsetX = ox,
                        offsetY = oy,
                    )
                assertTrue("menu left ${bounds.leftDp} at ${w}x$h", bounds.leftDp >= 0f)
                assertTrue("menu top ${bounds.topDp} at ${w}x$h", bounds.topDp >= 0f)
                assertTrue("menu right ${bounds.rightDp} at ${w}x$h", bounds.rightDp <= w)
                assertTrue("menu bottom ${bounds.bottomDp} at ${w}x$h", bounds.bottomDp <= h)
            }
        }
    }

    private fun geometry(
        id: TouchControllerID,
        controlId: String,
        x: Float,
        y: Float,
        radius: Float = 60f,
    ): ApexGeometry {
        val control = ApexSpecs.controls(id).single { it.id == controlId }
        return ApexGeometry(control, x, y, radius)
    }

    @Test
    fun leftStickMirrorsDpadDiagonallyAndReleasesClean() {
        val id = TouchControllerID.PSX_DUALSHOCK
        val controls = ApexSpecs.controls(id)
        // Mirror defaults OFF on analog pads (double-move); this
        // test covers the explicit toggle-on behavior.
        val engine = ApexInputEngine(controls)
        assertFalse(engine.mirrorStickToDpad)
        engine.mirrorStickToDpad = true
        val geometries =
            listOf(
                geometry(id, "apex:dpad", 100f, 300f),
                geometry(id, "apex:stick:left", 100f, 520f),
            )
        engine.onDown(1L, 100f, 520f, geometries, emptySet())
        val events = engine.onMove(1L, 160f, 460f, geometries, emptySet())
        val stick =
            events
                .filterIsInstance<ApexEvent.Direction>()
                .single { it.source == ApexMotionSource.LEFT_STICK }
        assertTrue(stick.x > 0f && stick.y < 0f)
        val mirrored =
            events
                .filterIsInstance<ApexEvent.Direction>()
                .single { it.source == ApexMotionSource.DPAD }
        assertEquals(1f, mirrored.x, 0.001f)
        assertEquals(-1f, mirrored.y, 0.001f)

        val released = engine.onUp(1L, 160f, 460f)
        assertTrue(
            released
                .filterIsInstance<ApexEvent.Direction>()
                .all { it.x == 0f && it.y == 0f },
        )
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun multitouchStickShoulderFaceAndButtonSlide() {
        val id = TouchControllerID.PSX_DUALSHOCK
        val engine = ApexInputEngine(ApexSpecs.controls(id))
        val geometries =
            listOf(
                geometry(id, "apex:stick:left", 100f, 520f),
                geometry(id, "apex:btn:l1", 100f, 80f, radius = 30f),
                geometry(id, "apex:btn:face-right", 700f, 500f, radius = 30f),
                geometry(id, "apex:btn:face-bottom", 640f, 560f, radius = 30f),
            )
        engine.onDown(1L, 100f, 520f, geometries, emptySet())
        engine.onMove(1L, 150f, 520f, geometries, emptySet())
        val shoulder = engine.onDown(2L, 100f, 80f, geometries, emptySet())
        assertTrue(
            shoulder.contains(
                ApexEvent.Button(KeyEvent.KEYCODE_BUTTON_L1, true),
            ),
        )
        val face = engine.onDown(3L, 700f, 500f, geometries, emptySet())
        assertTrue(face.contains(ApexEvent.Button(KeyEvent.KEYCODE_BUTTON_A, true)))
        assertEquals(3, engine.pressedControlIds().size)

        // Slide face finger from circle (A key) to cross (B key).
        val slid = engine.onMove(3L, 640f, 560f, geometries, emptySet())
        assertTrue(slid.contains(ApexEvent.Button(KeyEvent.KEYCODE_BUTTON_A, false)))
        assertTrue(slid.contains(ApexEvent.Button(KeyEvent.KEYCODE_BUTTON_B, true)))
        // Stick and shoulder are still held through the slide.
        assertEquals(3, engine.pressedControlIds().size)

        val released = engine.releaseAll()
        assertTrue(released.contains(ApexEvent.Button(KeyEvent.KEYCODE_BUTTON_L1, false)))
        assertTrue(released.contains(ApexEvent.Button(KeyEvent.KEYCODE_BUTTON_B, false)))
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun n64RoundGroupsStaySeparateAndKeepMappedTouchTargets() {
        val controls = ApexSpecs.controls(TouchControllerID.N64)
        val engine = ApexInputEngine(controls)
        for ((w, h) in listOf(800f to 360f, 640f to 320f, 320f to 640f, 360f to 800f, 412f to 915f)) {
            for (style in ApexButtonStyle.entries) {
                val layout = controls.map { ApexLayoutMath.bounds(it, w, h, style = style) }

                fun button(id: String) = layout.single { it.control.id == "apex:btn:$id" }
                val a = button("a")
                val b = button("b")
                val z = button("z-right")
                val c = layout.single { it.control.kind == ApexControlKind.C_BUTTONS }
                val pad = layout.single { it.control.kind == ApexControlKind.DPAD }
                val stick = layout.single { it.control.kind == ApexControlKind.STICK }
                assertTrue(pad.bottomDp < stick.topDp)
                assertTrue(b.centerXDp < a.centerXDp && a.centerXDp < z.centerXDp)
                assertEquals(b.centerYDp, z.centerYDp, 0.001f)
                assertTrue(a.centerYDp > b.centerYDp && a.bottomDp < c.topDp)
                assertTrue(button("menu").centerXDp > c.centerXDp)
                val targets = layout.map { ApexGeometry(it.control, it.centerXDp, it.centerYDp, it.radiusDp) }
                for (key in layout) {
                    assertFalse(ApexLayoutMath.isPill(key.control))
                    for (other in layout) {
                        if (key == other) continue
                        val distance = hypot(key.centerXDp - other.centerXDp, key.centerYDp - other.centerYDp)
                        assertTrue(
                            "$w x $h $style ${key.control.id} touches ${other.control.id}",
                            distance > key.radiusDp + other.radiusDp,
                        )
                    }
                    val code = key.control.keyCode ?: continue
                    assertEquals(
                        listOf(ApexEvent.Button(code, true)),
                        engine.onDown(1L, key.centerXDp, key.centerYDp, targets, emptySet()),
                    )
                    engine.onUp(1L, key.centerXDp, key.centerYDp)
                }
            }
        }
    }

    @Test
    fun n64SavedPositionsKeepTheirOriginalAnchorsAndNewDragsKeepTheRoundLayout() {
        val id = TouchControllerID.N64
        val key = "apex:btn:a"
        val offset = TouchControlOffset(-0.05f, 0.04f)
        val old = Settings(controlOffsets = mapOf(key to offset))
        val moved = Settings().withControlOffset(key, offset)
        val previous = touchLayoutControls(id, old).single { it.id == key }
        val current = touchLayoutControls(id, moved).single { it.id == key }
        assertEquals(0.80f, previous.anchorY, 0.001f)
        assertFalse(previous.compactN64)
        assertTrue(current.compactN64)
        assertEquals(previous.keyCode, current.keyCode)
        assertEquals(old.apexOffset(previous), moved.apexOffset(current))
    }

    @Test
    fun n64HasOneDpadAndFourDistinctCButtonTargets() {
        val id = TouchControllerID.N64
        val controls = ApexSpecs.controls(id)
        assertEquals(ApexMotionSource.DPAD, controls.single { it.kind == ApexControlKind.DPAD }.motionSource)
        val cluster = controls.single { it.kind == ApexControlKind.C_BUTTONS }
        assertEquals("apex:cbuttons", cluster.id)
        assertEquals("cross:cbuttons", cluster.legacyId)
        val engine = ApexInputEngine(controls)
        for ((width, height) in listOf(800f to 360f, 360f to 800f, 640f to 320f, 320f to 640f)) {
            for (style in ApexButtonStyle.entries) {
                val layout =
                    controls.map {
                        val bounds = ApexLayoutMath.bounds(it, width, height, style = style)
                        ApexGeometry(it, bounds.centerXDp, bounds.centerYDp, bounds.radiusDp)
                    }
                val c = layout.single { it.control == cluster }
                for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
                    val x = c.centerX + dx * c.radiusPx * 0.62f
                    val y = c.centerY + dy * c.radiusPx * 0.62f
                    assertEquals(
                        "$width x $height $style C($dx,$dy)",
                        listOf(ApexEvent.Direction(ApexMotionSource.RIGHT_DPAD, dx, dy)),
                        engine.onDown(1L, x, y, layout, emptySet()),
                    )
                    assertEquals(
                        listOf(ApexEvent.Direction(ApexMotionSource.RIGHT_DPAD, 0f, 0f)),
                        engine.onUp(1L, x, y),
                    )
                }
            }
        }
    }

    @Test
    fun n64CButtonsCombineIndependentTouchesAndReleaseWithoutMovingTheDpad() {
        val id = TouchControllerID.N64
        val engine = ApexInputEngine(ApexSpecs.controls(id), allowDiagonals = false)
        val c = geometry(id, "apex:cbuttons", 400f, 100f, radius = 50f)
        val layout = listOf(c, geometry(id, "apex:dpad", 100f, 100f))
        val source = ApexMotionSource.RIGHT_DPAD
        assertTrue(engine.onDown(1L, 400f, 100f, layout, emptySet()).isEmpty())
        assertFalse(engine.ownsPointer(1L))
        assertTrue(engine.onDown(1L, 431f, 100f, layout, setOf(c.control.id)).isEmpty())
        assertEquals(
            listOf(ApexEvent.Direction(ApexMotionSource.DPAD, -1f, 0f)),
            engine.onDown(1L, 60f, 100f, layout, emptySet()),
        )
        assertEquals(listOf(ApexEvent.Direction(source, 1f, 0f)), engine.onDown(2L, 431f, 100f, layout, emptySet()))
        assertEquals(listOf(ApexEvent.Direction(source, 1f, -1f)), engine.onDown(3L, 400f, 69f, layout, emptySet()))
        assertEquals(listOf(ApexEvent.Direction(source, 0f, -1f)), engine.onCancel(2L))
        assertEquals(listOf(ApexEvent.Direction(source, 0f, 1f)), engine.onMove(3L, 400f, 131f, layout, emptySet()))
        assertEquals(listOf(ApexEvent.Direction(source, 0f, 0f)), engine.onUp(3L, 400f, 131f))
        assertEquals(-1f to 0f, engine.dpadDirection("apex:dpad"))
        assertEquals(listOf(ApexEvent.Direction(ApexMotionSource.DPAD, 0f, 0f)), engine.releaseAll())
    }

    @Test
    fun dpadSlidesThroughDirectionsWithoutLifting() {
        val id = TouchControllerID.SNES
        val engine = ApexInputEngine(ApexSpecs.controls(id))
        val geometries = listOf(geometry(id, "apex:dpad", 100f, 400f, radius = 70f))
        engine.onDown(1L, 100f, 400f, geometries, emptySet())
        val right = engine.onMove(1L, 160f, 400f, geometries, emptySet())
        assertTrue(right.contains(ApexEvent.Direction(ApexMotionSource.DPAD, 1f, 0f)))
        val diagonal = engine.onMove(1L, 150f, 350f, geometries, emptySet())
        assertTrue(diagonal.contains(ApexEvent.Direction(ApexMotionSource.DPAD, 1f, -1f)))
        val center = engine.onMove(1L, 100f, 400f, geometries, emptySet())
        assertTrue(center.contains(ApexEvent.Direction(ApexMotionSource.DPAD, 0f, 0f)))
        engine.onCancel(1L)
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun floatingStickBaseIsWhereThumbLandsFixedIsCenter() {
        val id = TouchControllerID.PSP
        val geometries = listOf(geometry(id, "apex:stick:nub", 100f, 520f))
        val floating = ApexInputEngine(ApexSpecs.controls(id), floatingLeftStick = true)
        floating.onDown(1L, 130f, 500f, geometries, emptySet())
        assertEquals(130f to 500f, floating.stickBase("apex:stick:nub"))

        val fixed = ApexInputEngine(ApexSpecs.controls(id), floatingLeftStick = false)
        fixed.onDown(1L, 130f, 500f, geometries, emptySet())
        assertEquals(100f to 520f, fixed.stickBase("apex:stick:nub"))
    }

    @Test
    fun hiddenControlsDoNotTakePointers() {
        val id = TouchControllerID.GB
        val engine = ApexInputEngine(ApexSpecs.controls(id))
        val geometries = listOf(geometry(id, "apex:btn:a", 700f, 500f, radius = 30f))
        val events =
            engine.onDown(1L, 700f, 500f, geometries, setOf("apex:btn:a"))
        assertTrue(events.isEmpty())
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun ps2SticksMoveAndReleaseIndependently() {
        val id = TouchControllerID.PS2_DISC
        val controls = ApexSpecs.controls(id)
        val engine = ApexInputEngine(controls)
        val sticks =
            listOf(
                ApexGeometry(controls.single { it.motionSource == ApexMotionSource.LEFT_STICK }, 100f, 300f, 60f),
                ApexGeometry(controls.single { it.motionSource == ApexMotionSource.RIGHT_STICK }, 600f, 300f, 60f),
            )
        assertTrue(controls.any { it.motionSource == ApexMotionSource.DPAD })
        for ((stick, label) in sticks.zip(listOf("L3", "R3"))) {
            val key = controls.single { it.label == label }.keyCode
            assertEquals(if (label == "L3") KeyEvent.KEYCODE_BUTTON_THUMBL else KeyEvent.KEYCODE_BUTTON_THUMBR, key)
            assertEquals(key, stick.control.stickPressKey)
            assertEquals(label, touchComboButtons(id)[key])
        }
        engine.onDown(1L, 100f, 300f, sticks, emptySet())
        engine.onDown(2L, 600f, 300f, sticks, emptySet())
        val left = engine.onMove(1L, 150f, 300f, sticks, emptySet()).filterIsInstance<ApexEvent.Direction>().single()
        val right = engine.onMove(2L, 600f, 250f, sticks, emptySet()).filterIsInstance<ApexEvent.Direction>().single()
        assertTrue(left.source == ApexMotionSource.LEFT_STICK && left.x > 0f)
        assertTrue(right.source == ApexMotionSource.RIGHT_STICK && right.y < 0f)
        val release = engine.onUp(1L, 150f, 300f).filterIsInstance<ApexEvent.Direction>().single()
        assertTrue(release.source == ApexMotionSource.LEFT_STICK && release.x == 0f)
        assertTrue(sticks.last().control.id in engine.pressedControlIds())
        engine.onUp(2L, 600f, 250f)
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun ps2StickRimsStayPlayableBesideButtonsAndDpad() {
        val sizes = listOf(800f to 360f, 640f to 360f, 720f to 320f, 360f to 800f, 360f to 720f, 320f to 640f)
        val settings = Settings(comboFirst = KeyEvent.KEYCODE_BUTTON_A, comboSecond = KeyEvent.KEYCODE_BUTTON_B)
        val controls = touchLayoutControls(TouchControllerID.PS2_DISC, settings)
        val engine = ApexInputEngine(controls)
        for ((width, height) in sizes) {
            for (style in ApexButtonStyle.entries) {
                val layout =
                    controls.map {
                        val b = ApexLayoutMath.bounds(it, width, height, style = style)
                        ApexGeometry(it, b.centerXDp, b.centerYDp, b.radiusDp, b.halfWidthDp, b.halfHeightDp)
                    }
                for (stick in layout.filter { it.control.kind == ApexControlKind.STICK }) {
                    // Probe the edge nearest every competing hit target, including its touch padding.
                    for (other in layout.filter { it != stick }) {
                        val dx = other.centerX - stick.centerX
                        val dy = other.centerY - stick.centerY
                        val scale = stick.radiusPx / hypot(dx, dy)
                        engine.onDown(1, stick.centerX + dx * scale, stick.centerY + dy * scale, layout, emptySet())
                        assertEquals(
                            "${stick.control.label} toward ${other.control.label} at ${width}x$height in $style",
                            setOf(stick.control.id),
                            engine.pressedControlIds(),
                        )
                        engine.onCancel(1)
                    }
                }
            }
        }
    }

    @Test
    fun ps2StickTapIgnoresReturnSwipesAndHeldClicks() {
        val controls = ApexSpecs.controls(TouchControllerID.PS2_DISC)
        val engine = ApexInputEngine(controls)
        for (stick in controls.filter { it.kind == ApexControlKind.STICK }) {
            val key = requireNotNull(stick.stickPressKey)
            val button = controls.single { it.keyCode == key }
            val layout = listOf(ApexGeometry(stick, 100f, 100f, 50f), ApexGeometry(button, 250f, 100f, 21f))
            val press = ApexEvent.Button(key, true)
            val release = ApexEvent.Button(key, false)
            engine.onDown(1, 100f, 100f, layout, emptySet(), 10)
            engine.onMove(1, 145f, 100f, layout, emptySet())
            engine.onMove(1, 100f, 100f, layout, emptySet())
            assertTrue(engine.onUp(1, 100f, 100f, 110).isEmpty())

            assertEquals(listOf(press), engine.onDown(2, 250f, 100f, layout, emptySet(), 120))
            engine.onDown(1, 100f, 100f, layout, emptySet(), 130)
            assertTrue(engine.onUp(1, 100f, 100f, 210).isEmpty())
            assertEquals(listOf(release), engine.onCancel(2))

            engine.onDown(1, 100f, 100f, layout, emptySet(), 220)
            assertEquals(listOf(press, release), engine.onUp(1, 100f, 100f, 290))
        }
    }

    @Test
    fun playStationComboMovesResizesAndHidesIndependently() {
        for (id in listOf(TouchControllerID.PSP, TouchControllerID.PS2_DISC)) {
            checkPlayStationComboEdits(id)
        }
    }

    private fun checkPlayStationComboEdits(id: TouchControllerID) {
        val settings = Settings(comboFirst = KeyEvent.KEYCODE_BUTTON_A, comboSecond = KeyEvent.KEYCODE_BUTTON_B)
        val controls = touchLayoutControls(id, settings)
        val combo = controls.single { it.id == COMBO_CONTROL_ID }
        assertEquals("○ + ×", combo.label)
        val drag = ApexControlDrag(settings, combo, Offset(600f, 112f), 800f, 360f)
        val moved =
            settings
                .withApexOffset(combo, drag.offsetAt(Offset(400f, 202f), snap = false))
                .withControlScale(combo.id, 1.3f)
                .normalized()
        assertEquals(-0.25f to 0.25f, moved.apexOffset(combo))
        assertEquals(1.3f, moved.scaleFor(combo.id), 0.001f)
        assertTrue(ApexSpecs.controls(id).all { moved.apexOffset(it) == (0f to 0f) })
        val hidden = moved.withControlHidden(combo.id, true)
        assertTrue(hidden.apexHidden(combo))
        assertTrue(ApexSpecs.controls(id).none { hidden.apexHidden(it) })
        assertFalse(hidden.withControlHidden(combo.id, false).apexHidden(combo))
        assertEquals(controls, touchLayoutControls(id, moved))
        assertEquals(ApexSpecs.controls(id), touchLayoutControls(id, settings.copy(comboSecond = null)))
        assertEquals(ApexSpecs.controls(id), touchLayoutControls(id, settings.copy(comboSecond = settings.comboFirst)))
        val circleHidden = settings.withControlHidden("apex:btn:face-right", true)
        assertEquals(ApexSpecs.controls(id), touchLayoutControls(id, circleHidden))
    }

    @Test
    fun comboSharesHeldKeysAndReleasesOnCancel() {
        val a = KeyEvent.KEYCODE_BUTTON_A
        val b = KeyEvent.KEYCODE_BUTTON_B
        val controls = touchLayoutControls(TouchControllerID.PSP, Settings(comboFirst = a, comboSecond = b))
        val combo = controls.single { it.id == COMBO_CONTROL_ID }
        val circle = controls.single { it.id == "apex:btn:face-right" }
        val engine = ApexInputEngine(controls)
        val buttons =
            listOf(
                ApexGeometry(combo, 100f, 100f, 36f, 45f, 20f),
                ApexGeometry(circle, 300f, 100f, 27f),
            )
        val both = engine.onDown(1, 142f, 100f, buttons, emptySet())
        assertEquals(setOf(ApexEvent.Button(a, true), ApexEvent.Button(b, true)), both.toSet())
        assertTrue(engine.onDown(2, 300f, 100f, buttons, emptySet()).isEmpty())
        assertTrue(engine.onMove(1, 300f, 100f, buttons, emptySet()).isEmpty())
        assertEquals(listOf(ApexEvent.Button(b, false)), engine.onUp(1, 300f, 100f))
        assertEquals(listOf(ApexEvent.Button(a, false)), engine.onUp(2, 300f, 100f))
        engine.onDown(3, 100f, 100f, buttons, emptySet())
        assertEquals(setOf(ApexEvent.Button(a, false), ApexEvent.Button(b, false)), engine.onCancel(3).toSet())
        assertTrue(engine.releaseAll().isEmpty())
    }

    @Test
    fun twoShortcutsCanShareAKeyAndKeepSeparateLayoutSettings() {
        val a = KeyEvent.KEYCODE_BUTTON_A
        val b = KeyEvent.KEYCODE_BUTTON_B
        val x = KeyEvent.KEYCODE_BUTTON_X
        val id = TouchControllerID.PSP
        val settings = Settings(comboFirst = a, comboSecond = b, extraComboFirst = b, extraComboSecond = x)
        val controls = touchLayoutControls(id, settings)
        val first = controls.single { it.id == COMBO_CONTROL_ID }
        val extra = controls.single { it.id == EXTRA_COMBO_CONTROL_ID }
        assertEquals("× + △", extra.label)
        val engine = ApexInputEngine(controls)
        val layout = listOf(ApexGeometry(first, 80f, 90f, 36f), ApexGeometry(extra, 220f, 90f, 36f))
        assertEquals(2, engine.onDown(1, 80f, 90f, layout, emptySet()).size)
        assertEquals(listOf(ApexEvent.Button(x, true)), engine.onDown(2, 220f, 90f, layout, emptySet()))
        assertEquals(listOf(ApexEvent.Button(a, false)), engine.onCancel(1))
        assertEquals(setOf(ApexEvent.Button(b, false), ApexEvent.Button(x, false)), engine.onCancel(2).toSet())
        val edited =
            settings.withApexOffset(extra, TouchControlOffset(0.1f, 0.2f))
                .withControlScale(extra.id, 1.2f).withControlHidden(extra.id, true).normalized()
        assertEquals(0f to 0f, edited.apexOffset(first))
        assertEquals(0.1f to 0.2f, edited.apexOffset(extra))
        assertEquals(1f, edited.scaleFor(first.id), 0.001f)
        assertEquals(1.2f, edited.scaleFor(extra.id), 0.001f)
        assertTrue(edited.apexHidden(extra))
        assertFalse(edited.apexHidden(first))
        val onlyExtra = touchLayoutControls(id, settings.copy(comboFirst = null, numberedShortcuts = true))
        assertEquals("2", onlyExtra.single { it.comboKeyCode != null }.label)
        assertEquals(controls - first, touchLayoutControls(id, settings.withControlHidden("apex:btn:face-right", true)))
    }

    @Test
    fun shortcutStartsClearOfOtherControls() {
        val sizes =
            listOf(
                800f to 360f,
                640f to 360f,
                720f to 320f,
                915f to 412f,
                360f to 800f,
                320f to 640f,
                360f to 720f,
                412f to 915f,
            )
        for (id in TouchControllerID.entries) {
            val keys = touchComboButtons(id).keys.toList()
            if (keys.size < 2) continue
            val settings =
                Settings(
                    comboFirst = keys[0],
                    comboSecond = keys[1],
                    extraComboFirst = keys[1],
                    extraComboSecond = keys.last(),
                )
            val controls = touchLayoutControls(id, settings)
            val shortcuts = controls.filter { it.comboKeyCode != null }
            assertEquals(2, shortcuts.size)
            for (combo in shortcuts) {
                for ((width, height) in sizes) {
                    for (style in ApexButtonStyle.entries) {
                        val a = ApexLayoutMath.bounds(combo, width, height, style = style)
                        for (other in controls.filterNot { it == combo }) {
                            val b = ApexLayoutMath.bounds(other, width, height, style = style)
                            assertFalse(
                                "$id shortcut overlaps ${other.label} at ${width}x$height in $style",
                                a.leftDp < b.rightDp && a.rightDp > b.leftDp &&
                                    a.topDp < b.bottomDp && a.bottomDp > b.topDp,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun slowDragCrossesGridLinesAndReturnsToStart() {
        val control = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK).first { !it.isMenu }
        val down = Offset(200f, 300f)
        val drag = ApexControlDrag(Settings(), control, down, 1000f, 500f)
        var layout = Settings()
        // Each individual move is smaller than half a grid step.
        for (step in 1..50) {
            val position = Offset(200f + step, 300f - step)
            layout = layout.withApexOffset(control, drag.offsetAt(position, snap = true))
        }
        assertEquals(0.05f, layout.offsetFor(control.id).x, 0.0001f)
        assertEquals(-0.1f, layout.offsetFor(control.id).y, 0.0001f)
        assertTrue(drag.offsetAt(down, snap = true).isZero())
        assertEquals(0.007f, drag.offsetAt(Offset(207f, 300f), snap = false).x, 0.0001f)
    }

    @Test
    fun dragAcrossScreenKeepsTheMenuReachable() {
        val menu = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK).single { it.isMenu }
        val drag = ApexControlDrag(Settings(), menu, Offset(600f, 35f), 800f, 400f)
        val offset = drag.offsetAt(Offset(600f, 390f), snap = false)
        assertTrue(offset.y > 0.85f)
        val bounds = ApexLayoutMath.bounds(menu, 800f, 400f, offsetY = offset.y)
        assertTrue(bounds.bottomDp <= 400f)
        assertTrue(bounds.centerYDp > 350f)
    }

    @Test
    fun layoutHideResizeAndLegacyMigrationStayPerControl() {
        val controls = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK)
        val circle = controls.single { it.id == "apex:btn:face-right" }
        val cross = controls.single { it.id == "apex:btn:face-bottom" }

        // Legacy PR #35-#37 layout: offset/hidden stored under key:<code>.
        val legacy =
            Settings(
                hiddenControls = setOf("key:${KeyEvent.KEYCODE_BUTTON_A}"),
                controlOffsets =
                    mapOf(
                        "key:${KeyEvent.KEYCODE_BUTTON_A}" to
                            com.pheremsicario.apexrgs.touchinput.radial.settings
                                .TouchControlOffset(0.1f, -0.05f),
                    ),
            )
        assertTrue(legacy.apexHidden(circle))
        assertFalse(legacy.apexHidden(cross))
        assertEquals(0.1f to -0.05f, legacy.apexOffset(circle))
        assertEquals(0f to 0f, legacy.apexOffset(cross))
        val drag = ApexControlDrag(legacy, circle, Offset(20f, 20f), 1000f, 500f)
        val moved = legacy.withApexOffset(circle, drag.offsetAt(Offset(30f, 45f), snap = false))
        assertEquals(0.11f, moved.offsetFor(circle.id).x, 0.0001f)
        assertEquals(0f, moved.offsetFor(circle.id).y, 0.0001f)
        assertEquals(setOf(circle.id), moved.controlOffsets.keys)
        assertEquals(0f to 0f, legacy.withApexOffset(circle, TouchControlOffset()).apexOffset(circle))

        val resized = Settings().withControlScale(circle.id, 1.5f)
        assertEquals(1.5f, resized.scaleFor(circle.id), 0.001f)
        assertEquals(1f, resized.scaleFor(cross.id), 0.001f)
        // A different game's settings object is untouched.
        assertEquals(1f, Settings().scaleFor(circle.id), 0.001f)
        assertTrue(controls.all { it.kind != ApexControlKind.BUTTON || it.keyCode != null })
    }

    @Test
    fun joystickStyleDefaultsFixedAndFloatingIsPerStick() {
        // Default: fixed visible joysticks, no floating pop-up.
        assertFalse(Settings().floatingLeftStick)
        assertFalse(Settings().floatingRightStick)

        val id = TouchControllerID.PSX_DUALSHOCK
        val geometries =
            listOf(
                geometry(id, "apex:stick:left", 100f, 520f),
                geometry(id, "apex:stick:right", 700f, 520f),
            )
        // Left floating pop-up, right fixed: bases follow that choice.
        val engine =
            ApexInputEngine(
                ApexSpecs.controls(id),
                floatingLeftStick = true,
                floatingRightStick = false,
            )
        engine.onDown(1L, 140f, 490f, geometries, emptySet())
        assertEquals(140f to 490f, engine.stickBase("apex:stick:left"))
        engine.onDown(2L, 740f, 490f, geometries, emptySet())
        assertEquals(700f to 520f, engine.stickBase("apex:stick:right"))
        engine.releaseAll()
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun hiddenRendersNothingInPlayOrEditAndNoOutlines() {
        val controls = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK)
        val circle = controls.single { it.id == "apex:btn:face-right" }
        val settings = Settings(hiddenControls = setOf(circle.id))
        // Same visible list drives play and edit rendering: hidden is
        // absent from both, no ghost/placeholder.
        val visible = apexVisibleControls(controls, settings)
        assertFalse(visible.any { it.id == circle.id })
        assertTrue(visible.any { it.isMenu })
        // Hide-all still keeps only the menu.
        val hideAll = apexVisibleControls(controls, Settings(hideAll = true))
        assertEquals(listOf("apex:btn:menu"), hideAll.map { it.id })
        // Apex look has no outline rings anywhere.
        assertEquals(0f, ApexStyle.OUTLINE_WIDTH, 0f)
    }

    @Test
    fun missedPointerIsNotOwnedAndCancelReleases() {
        val id = TouchControllerID.SNES
        val controls = ApexSpecs.controls(id)
        val engine = ApexInputEngine(controls)
        val geometries = listOf(geometry(id, "apex:dpad", 100f, 300f))
        // A finger missing every control is not
        // owned, so the renderer leaves it unconsumed.
        engine.onDown(7L, 500f, 120f, geometries, emptySet())
        assertFalse(engine.ownsPointer(7L))
        engine.onDown(8L, 100f, 300f, geometries, emptySet())
        assertTrue(engine.ownsPointer(8L))
        // Pointer cancel (shade pull/palm) releases like a lift.
        engine.onMove(8L, 160f, 300f, geometries, emptySet())
        val released = engine.onCancel(8L)
        assertTrue(
            released
                .filterIsInstance<ApexEvent.Direction>()
                .all { it.x == 0f && it.y == 0f },
        )
        assertFalse(engine.ownsPointer(8L))
        assertTrue(engine.pressedControlIds().isEmpty())
    }

    @Test
    fun feelMergeKeepsLayoutAndSyncsStickBehavior() {
        // Portrait layout with its own size/hidden state, landscape
        // feel: merging feel must not touch layout fields.
        val portrait =
            Settings(
                scale = 0.8f,
                hiddenControls = setOf("apex:btn:l1"),
                mirrorStickToDpad = false,
                stickDeadzone = 0.35f,
            )
        val feel =
            Settings(
                mirrorStickToDpad = true,
                stickDeadzone = 0.1f,
                stickSensitivity = 1.4f,
                floatingLeftStick = true,
                skin = "ghost",
            ).feelOnly()
        val merged = portrait.withFeel(feel)
        assertEquals(0.8f, merged.scale, 0.001f)
        assertEquals(setOf("apex:btn:l1"), merged.hiddenControls)
        assertTrue(merged.mirrorStickToDpad)
        assertEquals(0.1f, merged.stickDeadzone, 0.001f)
        assertEquals(1.4f, merged.stickSensitivity, 0.001f)
        assertTrue(merged.floatingLeftStick)
        assertEquals("ghost", merged.skin)
        // feelOnly strips layout so drags never rewrite the feel entry.
        assertEquals(Settings().scale, feel.scale, 0.001f)
        assertTrue(feel.hiddenControls.isEmpty())
    }

    @Test
    fun apexBlackRedIsDefaultSkinAndLegacyGhostMigratesOnce() {
        assertEquals("apex", Settings().skin)
        assertEquals("apex", Settings(skin = "bogus").normalized().skin)
        assertEquals("apex", Settings(skin = "apex").normalized().skin)
        // Legacy entry saved while Ghost was the default (version 0)
        // migrates to Apex black/red once...
        val migrated = Settings(skin = "ghost").normalized()
        assertEquals("apex", migrated.skin)
        // ...but an explicit Ghost/Console choice after the migration
        // carries the current version and sticks.
        assertEquals("ghost", migrated.copy(skin = "ghost").normalized().skin)
        assertEquals("console", migrated.copy(skin = "console").normalized().skin)
        // Legacy Console was an explicit choice, never a default: kept.
        assertEquals("console", Settings(skin = "console").normalized().skin)
    }

    @Test
    fun defaultControlsStayInsideSafeAreaAtPhoneSizes() {
        // Mike's phone class: 800x360dp landscape (1600x720 @2.0),
        // plus shorter/narrower variants and both portrait sizes.
        // Bounds are the drawn shape (pill width included), default
        // pad scale, no saved offsets: nothing may touch an edge.
        val sizes =
            listOf(
                800f to 360f,
                711f to 320f,
                640f to 360f,
                360f to 800f,
                320f to 640f,
            )
        for (id in TouchControllerID.entries) {
            for ((width, height) in sizes) {
                for (style in ApexButtonStyle.entries) {
                    for (control in ApexSpecs.controls(id)) {
                        val bounds =
                            ApexLayoutMath.bounds(control, width, height, style = style)
                        assertTrue(
                            "$id $style ${control.id} left ${bounds.leftDp} at ${width}x$height",
                            bounds.leftDp >= 4f,
                        )
                        assertTrue(
                            "$id $style ${control.id} top ${bounds.topDp} at ${width}x$height",
                            bounds.topDp >= 4f,
                        )
                        assertTrue(
                            "$id $style ${control.id} right ${bounds.rightDp} at ${width}x$height",
                            bounds.rightDp <= width - 4f,
                        )
                        assertTrue(
                            "$id $style ${control.id} bottom ${bounds.bottomDp} at ${width}x$height",
                            bounds.bottomDp <= height - 4f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun defaultButtonsDoNotOverlapEachOther() {
        // Button-vs-button drawn bounds may touch but never
        // substantially overlap, landscape or portrait. (Stick wells
        // and D-pad crosses are underlays drawn beneath buttons.)
        val sizes =
            listOf(
                800f to 360f,
                640f to 360f,
                720f to 320f,
                915f to 412f,
                360f to 800f,
                320f to 640f,
                360f to 720f,
                412f to 915f,
            )
        for (id in TouchControllerID.entries) {
            for ((width, height) in sizes) {
                for (style in ApexButtonStyle.entries) {
                    val buttons =
                        ApexSpecs
                            .controls(id)
                            .filter { it.kind == ApexControlKind.BUTTON }
                            .map { ApexLayoutMath.bounds(it, width, height, style = style) }
                    for (i in buttons.indices) {
                        for (j in i + 1 until buttons.size) {
                            val a = buttons[i]
                            val b = buttons[j]
                            val overlapW =
                                minOf(a.rightDp, b.rightDp) - maxOf(a.leftDp, b.leftDp)
                            val overlapH =
                                minOf(a.bottomDp, b.bottomDp) - maxOf(a.topDp, b.topDp)
                            assertFalse(
                                "$id $style ${a.control.id} overlaps ${b.control.id} " +
                                    "by ${overlapW}x$overlapH at ${width}x$height",
                                overlapW > 4f && overlapH > 4f,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun buttonStyleDefaultsConsoleInvalidMigratesAndFeelCarriesIt() {
        // Migration default is Console (current look, separated
        // D-pad); unknown values fall back, explicit choices stick.
        assertEquals("console", Settings().buttonStyle)
        assertEquals("console", Settings(buttonStyle = "bogus").normalized().buttonStyle)
        for (style in listOf("retro", "arcade", "console", "mobile")) {
            assertEquals(style, Settings(buttonStyle = style).normalized().buttonStyle)
            assertEquals(style, ApexButtonStyle.fromSetting(style).settingValue)
        }
        assertEquals(ApexButtonStyle.CONSOLE, ApexButtonStyle.fromSetting(null))
        assertEquals(ApexButtonStyle.CONSOLE, ApexButtonStyle.fromSetting("bogus"))
        // Style rides the orientation-independent feel entry with
        // skin, so rotate/relaunch cannot silently change it, and
        // merging feel never touches layout fields.
        val portrait =
            Settings(
                scale = 0.7f,
                hiddenControls = setOf("apex:btn:face-top"),
            ).withControlOffset(
                "apex:btn:menu",
                com.pheremsicario.apexrgs.touchinput.radial.settings
                    .TouchControlOffset(0.1f, -0.05f),
            )
        val feel = Settings(buttonStyle = "arcade", skin = "ghost").feelOnly()
        val merged = portrait.withFeel(feel)
        assertEquals("arcade", merged.buttonStyle)
        assertEquals("ghost", merged.skin)
        assertEquals(0.7f, merged.scale, 0.001f)
        assertEquals(portrait.hiddenControls, merged.hiddenControls)
        assertEquals(portrait.controlOffsets, merged.controlOffsets)
        // Switching style alone preserves saved offsets/hidden/scales.
        val switched = portrait.copy(buttonStyle = "mobile").normalized()
        assertEquals(portrait.controlOffsets, switched.controlOffsets)
        assertEquals(portrait.hiddenControls, switched.hiddenControls)
        assertEquals(portrait.controlScales, switched.controlScales)
    }

    @Test
    fun dpadArmsSeparatedWithGapsInEveryStyle() {
        // Mike, three builds running: arrows too close together.
        // Every style must draw four separated arms/buttons: real
        // corner gap, arrow centers farther apart than the old
        // connected cross (GC arrows sat 0.70 x 54dp radius from
        // center = 53.5dp neighbor spacing), arm inner edge clear
        // of the visible center deadzone.
        val gc = ApexSpecs.controls(TouchControllerID.GAMECUBE)
        val dpad = gc.single { it.kind == ApexControlKind.DPAD }
        for (style in ApexButtonStyle.entries) {
            val bounds = ApexLayoutMath.bounds(dpad, 800f, 360f, style = style)
            val geometry = ApexLayoutMath.dpadGeometry(bounds.radiusDp, style)
            assertTrue(
                "$style GC footprint ${geometry.footprintDp}dp not bigger than spec",
                geometry.footprintDp > dpad.sizeDp,
            )
            assertTrue(
                "$style GC corner gap ${geometry.cornerGapDp}dp too small",
                geometry.cornerGapDp >= 6f,
            )
            assertTrue(
                "$style GC arrow spacing ${geometry.arrowSpacingDp}dp still crowded",
                geometry.arrowSpacingDp >= 57f,
            )
            assertTrue(
                "$style GC arm width ${geometry.armWidthDp}dp too narrow",
                geometry.armWidthDp >= 32f,
            )
            val innerEdge =
                geometry.armCenterDistanceDp - geometry.armLengthDp / 2f
            assertTrue(
                "$style arm inner edge $innerEdge inside deadzone " +
                    "${geometry.deadzoneRadiusDp}",
                innerEdge > geometry.deadzoneRadiusDp,
            )
            // Portrait footprint still separated at phone width.
            val portraitBounds = ApexLayoutMath.bounds(dpad, 360f, 800f, style = style)
            val portraitGeometry =
                ApexLayoutMath.dpadGeometry(portraitBounds.radiusDp, style)
            assertTrue(
                "$style portrait corner gap ${portraitGeometry.cornerGapDp}dp too small",
                portraitGeometry.cornerGapDp >= 5f,
            )
            assertTrue(
                "$style portrait arrow spacing ${portraitGeometry.arrowSpacingDp}dp crowded",
                portraitGeometry.arrowSpacingDp >= 50f,
            )
        }
        // Arcade round arrow buttons get the widest gaps of all.
        val arcade =
            ApexLayoutMath.dpadGeometry(
                ApexLayoutMath
                    .bounds(dpad, 800f, 360f, style = ApexButtonStyle.ARCADE)
                    .radiusDp,
                ApexButtonStyle.ARCADE,
            )
        assertTrue("arcade gap ${arcade.cornerGapDp}", arcade.cornerGapDp >= 14f)
    }

    @Test
    fun portraitDiamondKeepsItsShapeAndMenuClearsShoulders() {
        // Portrait used to clamp the right face button on top of the
        // diamond center; spacing must survive the anchor remap.
        val ps = ApexSpecs.controls(TouchControllerID.PSX_DUALSHOCK)

        fun boundsOf(
            controls: List<com.pheremsicario.apexrgs.touchinput.apex.ApexControl>,
            controlId: String,
            width: Float,
            height: Float,
        ) = ApexLayoutMath.bounds(controls.single { it.id == controlId }, width, height)
        val top = boundsOf(ps, "apex:btn:face-top", 360f, 800f)
        val right = boundsOf(ps, "apex:btn:face-right", 360f, 800f)
        val left = boundsOf(ps, "apex:btn:face-left", 360f, 800f)
        assertTrue(
            "portrait diamond squashed: right-top dx=${right.centerXDp - top.centerXDp}",
            right.centerXDp - top.centerXDp >= 38f,
        )
        assertTrue(
            "portrait diamond squashed: top-left dx=${top.centerXDp - left.centerXDp}",
            top.centerXDp - left.centerXDp >= 38f,
        )
        // Menu disc clear of the right shoulder pills in landscape.
        for (
        id in
        listOf(
            TouchControllerID.PSX_DUALSHOCK,
            TouchControllerID.GAMECUBE,
            TouchControllerID.DOS,
        )
        ) {
            val controls = ApexSpecs.controls(id)
            val menu = boundsOf(controls, "apex:btn:menu", 800f, 360f)
            val shoulders =
                controls
                    .filter { it.id in setOf("apex:btn:r2", "apex:btn:zr", "apex:btn:r-half") }
                    .map { ApexLayoutMath.bounds(it, 800f, 360f) }
            shoulders.forEach { shoulder ->
                assertTrue(
                    "$id menu overlaps ${shoulder.control.id}",
                    menu.rightDp <= shoulder.leftDp + 2f ||
                        menu.bottomDp <= shoulder.topDp + 2f,
                )
            }
        }
        // Default spec dp is rendered dp at default pad scale.
        assertEquals(1f, ApexLayoutMath.padScaleFactor(0.5f), 0.001f)
        // Size slider reads 50-150%, 100% at the stored 0.5 default.
        assertEquals(100f, ApexLayoutMath.padScalePercent(0.5f), 0.001f)
        assertEquals(50f, ApexLayoutMath.padScalePercent(0f), 0.001f)
        assertEquals(150f, ApexLayoutMath.padScalePercent(1f), 0.001f)
        assertEquals(0.5f, ApexLayoutMath.percentToPadScale(100f), 0.001f)
        assertEquals(0f, ApexLayoutMath.percentToPadScale(10f), 0.001f)
        assertEquals(1f, ApexLayoutMath.percentToPadScale(999f), 0.001f)
        // Legacy migration preserves rendered size: old factor
        // 0.7 + 0.6x equals new factor of the migrated value, and
        // the 0.5 default is the fixed point. Mike's saved 0.19
        // (old 81.4% rendered) migrates to 0.314 (81.4% label).
        for (legacy in listOf(0f, 0.19f, 0.5f, 0.75f, 1f)) {
            val migrated = ApexLayoutMath.migrateLegacyPadScale(legacy)
            assertEquals(
                0.7f + 0.6f * legacy,
                ApexLayoutMath.padScaleFactor(migrated),
                0.001f,
            )
        }
        assertEquals(0.5f, ApexLayoutMath.migrateLegacyPadScale(0.5f), 0.001f)
        assertEquals(
            81.4f,
            ApexLayoutMath.padScalePercent(
                ApexLayoutMath.migrateLegacyPadScale(0.19f),
            ),
            0.1f,
        )
        assertEquals(1f, ApexLayoutMath.fitScale(800f, 360f), 0.001f)
        assertTrue(ApexLayoutMath.fitScale(640f, 360f) < 1f)
    }
}
