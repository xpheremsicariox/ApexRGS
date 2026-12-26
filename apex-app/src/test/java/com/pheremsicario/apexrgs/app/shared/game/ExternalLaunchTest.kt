package com.pheremsicario.apexrgs.app.shared.game

import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalLaunchTest {
    private fun game(
        systemId: String,
        fileName: String,
    ) = Game(
        fileName = fileName,
        fileUri = "content://example/document/$fileName",
        title = fileName,
        systemId = systemId,
        developer = null,
        coverFrontUrl = null,
        lastIndexedAt = 0,
    )

    @Test
    fun onlyPs2GamesOfferExternalLaunch() {
        assertTrue(ExternalLaunch.isSupported(game("ps2", "Tekken Tag Tournament.iso")))
        assertFalse(ExternalLaunch.isSupported(game("psx", "Resident Evil.bin")))
        assertFalse(ExternalLaunch.isSupported(game("ngc", "Luigi.rvz")))
    }

    @Test
    fun mimeTypesByDiscExtension() {
        assertEquals(
            "application/x-iso9660-image",
            ExternalLaunch.mimeTypeFor("Tekken Tag Tournament.ISO"),
        )
        assertEquals("application/x-cue", ExternalLaunch.mimeTypeFor("game.cue"))
        assertEquals("application/octet-stream", ExternalLaunch.mimeTypeFor("game.chd"))
        assertEquals("application/octet-stream", ExternalLaunch.mimeTypeFor("game.cso"))
        assertEquals("application/octet-stream", ExternalLaunch.mimeTypeFor("noextension"))
    }

    @Test
    fun viewSpecGrantsTemporaryReadOnly() {
        val spec = ExternalLaunch.viewSpec("Tekken Tag Tournament.iso")
        assertEquals("application/x-iso9660-image", spec.mimeType)
        assertTrue(spec.grantRead)
        assertFalse(spec.grantWrite)
        assertEquals("Tekken Tag Tournament.iso", spec.title)
    }
}
