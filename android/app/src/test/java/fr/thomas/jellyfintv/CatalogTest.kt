package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.catalogLibraries
import fr.thomas.jellyfintv.data.youthLibraries
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val views = listOf(
        Item("films", "Films", collectionType = "movies"),
        Item("series", "Séries", collectionType = "tvshows"),
        Item("kids", "Jeunesse", collectionType = "movies"),
        Item("animation", "Animation", collectionType = "movies"),
        Item("mixte", "Mixte", collectionType = "mixed"),
        Item("musique", "Musique", collectionType = "music"),
    )

    @Test fun `animation ne devient pas automatiquement jeunesse`() {
        assertEquals(setOf("kids"), youthLibraries(views, null))
    }

    @Test fun `le choix explicite prime sur le nom de la bibliothèque`() {
        assertEquals(setOf("animation"), youthLibraries(views, setOf("animation")))
        assertEquals(emptySet<String>(), youthLibraries(views, emptySet()))
    }

    @Test fun `une bibliothèque supprimée ne donne jamais accès à tout le catalogue`() {
        val selected = youthLibraries(views, setOf("supprimee"))
        assertTrue(catalogLibraries(Catalog.Youth, views, selected).isEmpty())
    }

    @Test fun `films et séries respectent leur périmètre et excluent jeunesse`() {
        val selected = setOf("kids")
        assertEquals(listOf("films", "animation", "mixte"), catalogLibraries(Catalog.Movies, views, selected).map { it.id })
        assertEquals(listOf("series", "mixte"), catalogLibraries(Catalog.Shows, views, selected).map { it.id })
        assertEquals(listOf("kids"), catalogLibraries(Catalog.Youth, views, selected).map { it.id })
    }

    @Test fun `un dossier Séries mal typé reste accessible avec ses vidéos`() {
        val misclassified = Item("dossier", " SÉRIES ", collectionType = "homevideos")
        val movieLibrary = misclassified.copy(collectionType = "movies")
        assertEquals(listOf(misclassified), catalogLibraries(Catalog.Shows, listOf(misclassified), emptySet()))
        assertEquals(emptyList<Item>(), catalogLibraries(Catalog.Movies, listOf(movieLibrary), emptySet()))
        assertEquals("Series,Movie,Video", Catalog.Shows.typesIn(misclassified))
        assertEquals("Series", Catalog.Shows.typesIn(views.first { it.id == "mixte" }))
        assertEquals(emptyList<Item>(), catalogLibraries(Catalog.Shows, listOf(misclassified), setOf("dossier")))
    }

    @Test fun `une catégorie du serveur garde ses médiathèques et leur ordre`() {
        val docs = Catalog("docs", "Documentaires", "trailers", Catalog.CONTENT_BOTH,
            libraryIds = listOf("MIXTE", "fil-ms", "supprimee"))
        assertEquals(listOf("mixte", "films"), catalogLibraries(docs, views, setOf("kids")).map { it.id })
    }

    @Test fun `le contenu donne les types demandés à Jellyfin`() {
        val both = Catalog("x", "X", content = Catalog.CONTENT_BOTH)
        assertEquals("Movie,Series", both.itemTypes)
        assertEquals("Movie,Episode", both.resumeTypes)
        assertTrue(both.showsMovies && both.showsSeries)
        assertFalse(Catalog.Shows.showsMovies)
    }

    @Test fun `la liste du plugin se lit et ignore les champs inconnus`() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val list = json.decodeFromString<fr.thomas.jellyfintv.data.CategoryList>(
            """{"IsDefault":false,"Categories":[{"Id":"a","Name":"Docs","Icon":"books","Content":"Both",""" +
                """"LibraryIds":["x"],"ShowOnTv":false,"ShowOnMobile":true,"ShowOnWeb":true,"Futur":1}]}""",
        )
        val docs = list.categories.single()
        assertEquals("Docs", docs.title)
        assertFalse(docs.showOnTv)
        assertEquals(listOf("x"), docs.libraryIds)
    }
}
