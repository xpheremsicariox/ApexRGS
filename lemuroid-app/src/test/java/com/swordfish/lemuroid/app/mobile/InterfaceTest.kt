package com.swordfish.lemuroid.app.mobile

import com.swordfish.lemuroid.app.mobile.feature.gamemenu.PauseAction
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.pauseActions
import com.swordfish.lemuroid.app.mobile.feature.home.HomeLayout
import com.swordfish.lemuroid.app.mobile.feature.home.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceTest {
    @Test
    fun customHomeLayoutRoundTrips() {
        val layout =
            HomeLayout(compact = true)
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
}
