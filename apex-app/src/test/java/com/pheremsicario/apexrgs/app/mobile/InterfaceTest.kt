package com.pheremsicario.apexrgs.app.mobile

import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.PauseAction
import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.pauseActions
import com.pheremsicario.apexrgs.app.mobile.feature.home.HomeLayout
import com.pheremsicario.apexrgs.app.mobile.feature.home.HomeSection
import com.pheremsicario.apexrgs.app.mobile.feature.home.controllerLabelRes
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.Accent
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.resolveAccent
import com.pheremsicario.apexrgs.lib.library.MetaSystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceTest {
    @Test
    fun customHomeLayoutRoundTrips() {
        val layout =
            HomeLayout(compact = true, showHeader = false, showFeatured = false)
                .move(HomeSection.RECENT, -1)
                .move(HomeSection.FAVORITES, 1)
                .toggle(HomeSection.DISCOVER)
        assertEquals(HomeSection.RECENT, layout.order.first())
        assertEquals(HomeSection.FAVORITES, layout.order.last())
        assertEquals(setOf(HomeSection.DISCOVER), layout.hidden)
        assertEquals(layout, HomeLayout.decode(layout.encode()))
        assertEquals(layout, layout.move(HomeSection.RECENT, -1))
        assertEquals(layout, layout.move(HomeSection.FAVORITES, 1))
        assertTrue(layout.toggle(HomeSection.DISCOVER).hidden.isEmpty())
    }

    @Test
    fun missingOrOldSettingsKeepEverySectionExactlyOnce() {
        assertEquals(HomeLayout(), HomeLayout.decode(""))
        val legacy = HomeLayout.decode("DISCOVER, OLD, DISCOVER|UNKNOWN, FAVORITES|invalid")
        assertEquals(HomeSection.DISCOVER, legacy.order.first())
        assertEquals(HomeSection.values().size, legacy.order.size)
        assertEquals(HomeSection.values().toSet(), legacy.order.toSet())
        assertEquals(setOf(HomeSection.FAVORITES), legacy.hidden)
        assertFalse(legacy.compact)
        assertTrue(legacy.showHeader && legacy.showFeatured)
    }

    @Test
    fun shortcutsIgnoreUnknownOrUnsupportedActionsAndKeepSelectionOrder() {
        val actions =
            pauseActions(
                states = false,
                audioEnabled = true,
                speedSupported = false,
                fast = false,
                options = false,
                cheats = false,
            ).map { it.action }
        assertEquals(listOf(PauseAction.AUDIO, PauseAction.CONTROLS), actions)
        assertEquals(actions.reversed(), PauseAction.restore("SAVE,CONTROLS,OLD,LOAD,CONTROLS,AUDIO", actions))
        assertTrue(PauseAction.restore("", actions).isEmpty())
        assertEquals(
            listOf(PauseAction.SPEED, PauseAction.CHEATS, PauseAction.LOAD),
            PauseAction.restore("SPEED,CHEATS,LOAD,AUDIO", PauseAction.values().toList()),
        )
    }

    @Test
    fun apexRedIsDefaultAndLegacyCoralAndSystemAccentsMigrate() {
        assertEquals(Accent.APEX, resolveAccent(""))
        assertEquals(Accent.APEX, resolveAccent("CORAL"))
        assertEquals(Accent.APEX, resolveAccent("UNKNOWN"))
        assertEquals(Accent.APEX, resolveAccent("SYSTEM"))
        for (accent in Accent.entries - Accent.SYSTEM) {
            assertEquals(accent, resolveAccent(accent.name))
        }
    }

    @Test
    fun everySystemNamesItsOwnControllerStyle() {
        val labels = MetaSystemID.values().map { controllerLabelRes(it) }
        assertEquals(MetaSystemID.values().size, labels.toSet().size)
        assertTrue(labels.all { it != 0 })
    }
}
