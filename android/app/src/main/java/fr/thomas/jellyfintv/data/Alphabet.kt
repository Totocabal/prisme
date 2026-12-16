package fr.thomas.jellyfintv.data

import androidx.compose.runtime.Immutable
import java.text.Normalizer

/** Titres triés par lettre, avec le premier titre de chaque lettre pour la barre alphabétique (TV et mobile). */
@Immutable
data class Alphabetical(val items: List<Item>, val letters: List<Pair<Char, String>>)

private val diacritics = Regex("\\p{M}")

// Le tri et la barre partagent la même clé pour garder les titres accentués avec leur lettre.
private fun alphabetKey(item: Item): String =
    Normalizer.normalize((item.sortName ?: item.name).trim(), Normalizer.Form.NFD)
        .replace(diacritics, "").uppercase()

private fun letterOf(key: String): Char = key.firstOrNull()?.takeIf { it in 'A'..'Z' } ?: '#'

fun alphabetical(items: List<Item>): Alphabetical {
    val sorted = items.map { it to alphabetKey(it) }
        .sortedWith(compareBy({ letterOf(it.second) }, { it.second }))
    val firstByLetter = sorted.distinctBy { letterOf(it.second) }
        .map { (item, key) -> letterOf(key) to item.id }
    return Alphabetical(sorted.map { it.first }, firstByLetter)
}
