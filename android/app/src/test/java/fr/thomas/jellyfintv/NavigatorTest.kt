package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.UserData
import fr.thomas.jellyfintv.ui.Navigator
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigatorTest {
    private val actions = mutableListOf<String>()
    private val navigator = Navigator(
        play = { id, position -> actions.add("lecture:$id:$position") },
        openSeries = { actions.add("serie:$it") },
        logout = {}, openMovie = { actions.add("fiche:${it.id}") },
        openCollection = { actions.add("saga:${it.id}") },
        openSection = {}, browse = {}, back = {},
    )

    @Test fun `un film ouvre sa fiche sans démarrer la lecture`() {
        navigator.open(Item("film", type = "Movie", userData = UserData(playbackPositionTicks = 120_000_000)))
        assertEquals(listOf("fiche:film"), actions)
    }

    @Test fun `un épisode conserve sa lecture directe avec reprise en millisecondes`() {
        navigator.open(Item("episode", type = "Episode", userData = UserData(playbackPositionTicks = 120_000_000)))
        assertEquals(listOf("lecture:episode:12000"), actions)
    }

    @Test fun `série et saison ouvrent la série`() {
        navigator.open(Item("serie", type = "Series"))
        navigator.open(Item("saison", type = "Season", seriesId = "serie"))
        assertEquals(listOf("serie:serie", "serie:serie"), actions)
    }

    @Test fun `une saga ouvre son écran de collection`() {
        navigator.open(Item("saga", type = "BoxSet"))
        assertEquals(listOf("saga:saga"), actions)
    }
}
