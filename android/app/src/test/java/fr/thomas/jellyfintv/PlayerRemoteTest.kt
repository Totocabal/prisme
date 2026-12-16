package fr.thomas.jellyfintv

import android.view.KeyEvent
import fr.thomas.jellyfintv.ui.player.*
import org.junit.Assert.*
import org.junit.Test

class PlayerRemoteTest {
    @Test fun `OK commande une seule bascule lors du cycle appui répétition relâchement`() {
        val down = playerRemote(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0, true, false)
        val held = playerRemote(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 1, true, false)
        val up = playerRemote(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP, 0, true, false)
        assertEquals(RemoteCommand.Toggle, down.command)
        assertTrue(listOf(down, held, up).all { it.consumed })
        assertNull(held.command)
        assertNull(up.command)
    }

    @Test fun `la même commande OK reste valable sur le bouton pause visible`() {
        assertEquals(RemoteCommand.Toggle,
            playerRemote(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0, false, true).command)
    }

    @Test fun `OK sur audio ou un choix de menu reste une validation`() {
        assertFalse(playerRemote(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0, false, false).consumed)
    }

    @Test fun `les touches média fonctionnent aussi dans les menus`() {
        assertEquals(RemoteCommand.Pause, playerRemote(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.ACTION_DOWN, 0, false, false).command)
        assertEquals(RemoteCommand.Play, playerRemote(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.ACTION_DOWN, 0, false, false).command)
        assertEquals(RemoteCommand.Toggle, playerRemote(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.ACTION_DOWN, 0, false, false).command)
    }

    @Test fun `les flèches ne cherchent que sur la vidéo`() {
        assertEquals(RemoteCommand.Forward, playerRemote(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, 0, true, false).command)
        assertFalse(playerRemote(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, 0, false, true).consumed)
        assertEquals(RemoteCommand.Controls, playerRemote(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.ACTION_DOWN, 0, true, false).command)
    }
}

