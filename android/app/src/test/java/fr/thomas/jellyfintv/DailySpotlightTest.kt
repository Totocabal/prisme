package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.DailyPick
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.carouselItems
import fr.thomas.jellyfintv.data.dailyPick
import org.junit.Assert.assertEquals
import org.junit.Test

class DailySpotlightTest {
    private val recent = listOf(
        Item("serie", type = "Series"), Item("a", type = "Movie"), Item("b", type = "Movie"), Item("c", type = "Movie"),
    )

    @Test fun `au premier lancement, premier film récent`() {
        assertEquals(DailyPick("a", 2026349), dailyPick(recent, null, 0, 2026349))
    }

    @Test fun `le même jour, le film ne change pas`() {
        assertEquals(DailyPick("b", 2026349), dailyPick(recent, "b", 2026349, 2026349))
    }

    @Test fun `le lendemain, film suivant`() {
        assertEquals("c", dailyPick(recent, "b", 2026349, 2026350).id)
        assertEquals("a", dailyPick(recent, "c", 2026349, 2026350).id)
    }

    @Test fun `un film retiré est remplacé, même le jour même`() {
        assertEquals("c", dailyPick(recent, "disparu", 2026349, 2026349).id) // 2026349 % 3 = 2
    }

    @Test fun `le film du jour ouvre le carrousel, sans doublon`() {
        assertEquals(listOf("b", "serie", "a", "c"), carouselItems(recent, "b").map { it.id })
        assertEquals(listOf("serie", "a", "b", "c"), carouselItems(recent, null).map { it.id })
    }
}
