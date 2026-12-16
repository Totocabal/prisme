package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CriticScoreTest {
    private fun item(rating: Float?) = Item(id = "1", criticRating = rating)

    @Test
    fun arrondiLaNote() = assertEquals(94, item(93.6f).tomatometer)

    @Test
    fun ignoreLesNotesAbsentesOuHorsBornes() {
        assertNull(item(null).tomatometer)
        assertNull(item(140f).tomatometer)
        assertNull(item(-3f).tomatometer)
        assertNull(item(Float.NaN).tomatometer)
    }

    @Test
    fun fraisAPartirDeSoixante() {
        assertTrue(item(60f).isFresh)
        assertFalse(item(59f).isFresh)
        assertFalse(item(null).isFresh)
    }
}
