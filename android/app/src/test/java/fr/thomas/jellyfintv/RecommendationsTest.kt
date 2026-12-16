package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.*
import org.junit.Assert.*
import org.junit.Test

class RecommendationsTest {
    private fun item(id: String) = Item(id = id, type = "Movie")

    @Test fun `l'ordre et les raisons du serveur sont gardés malgré l'écriture des identifiants`() {
        val a = "0c7c9f042ed64a2f8828b93ef654514c"
        val b = "3394be68a89848dda1c95bd12b71a357"
        val result = arrange(
            listOf(Pick("3394be68-a898-48dd-a1c9-5bd12b71a357", "Même réalisateur"), Pick("0c7c9f04-2ed6-4a2f-8828-b93ef654514c")),
            listOf(item(a), item(b)),
        )
        assertEquals(listOf(b, a), result.items.map { it.id })
        assertEquals(mapOf(b to "Même réalisateur"), result.reasons)
    }

    @Test fun `un titre supprimé ou en double est ignoré`() {
        val result = arrange(listOf(Pick("a", "x"), Pick("a", "y"), Pick("absent", "z")), listOf(item("a")))
        assertEquals(listOf("a"), result.items.map { it.id })
        assertEquals(mapOf("a" to "x"), result.reasons)
    }
}
