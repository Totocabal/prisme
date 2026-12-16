package fr.thomas.jellyfintv

import android.view.KeyEvent
import fr.thomas.jellyfintv.data.*
import fr.thomas.jellyfintv.ui.player.*
import org.junit.Assert.*
import org.junit.Test

class NextEpisodeTest {
    private fun episode(season: Int, number: Int, id: String = "s${season}e$number") =
        Item(id = id, type = "Episode", seriesId = "serie", parentIndexNumber = season, indexNumber = number)

    @Test fun `la suite passe à la saison suivante`() {
        val list = listOf(episode(1, 9), episode(1, 10), episode(2, 1))
        assertEquals("s1e10", followingEpisode(list, list[0])?.id)
        assertEquals("s2e1", followingEpisode(list, list[1])?.id)
        assertNull(followingEpisode(list, list[2]))
    }

    @Test fun `un hors-série intercalé n'interrompt pas la saison`() {
        val list = listOf(episode(1, 1), episode(0, 1), episode(1, 2), episode(0, 2))
        assertEquals("s1e2", followingEpisode(list, list[0])?.id)
        assertEquals("s0e2", followingEpisode(list, list[1])?.id)
    }

    @Test fun `une autre version du même épisode n'est pas une suite`() {
        val list = listOf(episode(1, 1), episode(1, 1, "version-4k"), episode(1, 2))
        assertEquals("s1e2", followingEpisode(list, list[0])?.id)
    }

    @Test fun `un épisode absent de la réponse n'enchaîne rien`() {
        assertNull(followingEpisode(listOf(episode(1, 2)), episode(1, 1)))
    }

    @Test fun `la carte apparaît sur les trente dernières secondes d'un épisode long`() {
        val duration = 42 * 60_000L
        assertNull(upNextSeconds(duration - 30_001, duration, 1f))
        assertEquals(30, upNextSeconds(duration - 30_000, duration, 1f))
        assertEquals(15, upNextSeconds(duration - 30_000, duration, 2f))
        assertEquals(0, upNextSeconds(duration + 50, duration, 1f))
    }

    @Test fun `un format court garde au moins 92 pour cent de lecture avant la carte`() {
        assertNull(upNextSeconds(270_000, 300_000, 1f))
        assertEquals(24, upNextSeconds(276_000, 300_000, 1f))
        assertNull(upNextSeconds(0, 0, 1f))
    }

    @Test fun `sur la carte OK valide et les flèches pilotent toujours la vidéo`() {
        fun press(code: Int) = playerRemote(code, KeyEvent.ACTION_DOWN, 0, false, false, nextFocused = true)
        assertFalse(press(KeyEvent.KEYCODE_DPAD_CENTER).consumed)
        assertEquals(RemoteCommand.Backward, press(KeyEvent.KEYCODE_DPAD_LEFT).command)
        assertEquals(RemoteCommand.Forward, press(KeyEvent.KEYCODE_DPAD_RIGHT).command)
        assertEquals(RemoteCommand.Controls, press(KeyEvent.KEYCODE_DPAD_UP).command)
    }
}
