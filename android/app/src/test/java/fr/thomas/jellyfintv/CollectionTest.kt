package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.UserData
import fr.thomas.jellyfintv.data.groupUncollectedMovies
import fr.thomas.jellyfintv.data.metadataCollectionId
import fr.thomas.jellyfintv.data.orderedCollectionMovies
import fr.thomas.jellyfintv.ui.collection.nextToWatchIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionTest {
    private fun movie(id: String, played: Boolean) = Item(id, type = "Movie", userData = UserData(played = played))

    @Test fun `le focus va au premier film non vu`() {
        assertEquals(2, nextToWatchIndex(listOf(movie("1", true), movie("2", true), movie("3", false), movie("4", false))))
    }

    @Test fun `saga entièrement vue ou sans données donne le premier film`() {
        assertEquals(0, nextToWatchIndex(listOf(movie("1", true), movie("2", true))))
        assertEquals(0, nextToWatchIndex(emptyList()))
    }

    @Test fun `films triés par sortie et non par ordre alphabétique`() {
        val first = Item("1", "Z premier", type = "Movie", productionYear = 2009)
        val second = Item("2", "A suite", type = "Movie", premiereDate = "2022-12-14T00:00:00Z")
        val third = Item("3", "B suite", type = "Movie", premiereDate = "2022-12-21T00:00:00Z")
        assertEquals(listOf("1", "2", "3"), orderedCollectionMovies(listOf(third, second, first)).map { it.id })
    }

    @Test fun `une saga ne contient que des films uniques et les dates inconnues viennent à la fin`() {
        val dated = Item("1", type = "Movie", productionYear = 2022)
        val unknown = Item("2", type = "Movie")
        assertEquals(listOf("1", "2"), orderedCollectionMovies(listOf(unknown, dated, dated, Item("s", type = "Series"))).map { it.id })
    }

    @Test fun `les métadonnées réunissent les suites en gardant la première affiche`() {
        val first = Item("avatar", "Avatar", type = "Movie", productionYear = 2009, providerIds = mapOf("TmdbCollection" to "87096"))
        val second = Item("suite", "La Voie de l’eau", type = "Movie", productionYear = 2022, providerIds = mapOf("tmdbcollection" to "87096"))
        val existing = Item("collection", "Autre saga", type = "BoxSet")
        val items = groupUncollectedMovies(listOf(second, existing, first))
        assertEquals(2, items.size)
        assertEquals("87096", metadataCollectionId(items.first().id))
        assertEquals("Avatar", items.first().name)
        assertEquals(first.id, items.first().artworkItemId)
        assertEquals(existing, items.last())
    }

    @Test fun `les doublons et les titres identiques ne créent pas de saga`() {
        val first = Item("1", "Avatar", type = "Movie", providerIds = mapOf("TmdbCollection" to "87096"))
        val second = Item("2", "Avatar", type = "Movie", providerIds = mapOf("TmdbCollection" to "37"))
        val third = Item("3", "Avatar", type = "Movie")
        val items = listOf(first, first, second, third)
        assertEquals(items, groupUncollectedMovies(items))
    }
}
