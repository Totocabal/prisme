package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.UserData
import fr.thomas.jellyfintv.ui.components.toPresentation
import org.junit.Assert.*
import org.junit.Test

class MediaPresentationTest {
    @Test fun `la fiche calcule la reprise et la durée restante depuis les ticks`() {
        val media = Item(
            "film", "Les Confins", type = "Movie", productionYear = 2025,
            genres = listOf("Science-fiction"), runTimeTicks = 134L * 60 * 10_000_000,
            userData = UserData(playbackPositionTicks = 92L * 60 * 10_000_000),
        ).toPresentation()
        assertEquals("2025 · Science-fiction · 2 h 14", media.metadata)
        assertEquals("Reprendre", media.actionLabel)
        assertEquals("Il reste 42 min", media.remainingLabel)
        assertEquals(92f / 134f, media.progress!!, 0.0001f)
    }

    @Test fun `une durée inconnue ne crée pas de progression ni de temps restant`() {
        val media = Item("film", type = "Movie", overview = "  ").toPresentation()
        assertNull(media.progress)
        assertNull(media.remainingLabel)
        assertNull(media.overview)
        assertEquals("Lire", media.actionLabel)
    }

    @Test fun `une reprise dépassant la durée reste bornée`() {
        val media = Item("film", type = "Movie", runTimeTicks = 600_000_000,
            userData = UserData(playbackPositionTicks = 900_000_000)).toPresentation()
        assertEquals(1f, media.progress!!, 0f)
        assertNull(media.remainingLabel)
    }

    @Test fun `un épisode affiche la série et les numéros de saison et épisode`() {
        val media = Item("episode", "Le refuge", type = "Episode", seriesName = "Nord",
            parentIndexNumber = 1, indexNumber = 4).toPresentation()
        assertEquals("Nord", media.title)
        assertEquals("Saison 1 · Épisode 4", media.metadata)
    }
}

