package fr.thomas.jellyfintv.data

/** Fin d'épisode pendant laquelle la suite est proposée : 30 s au plus, moins pour les formats courts. */
private const val UP_NEXT_WINDOW_MS = 30_000L
private const val UP_NEXT_WINDOW_PERCENT = 8

/**
 * Épisode qui suit [current] dans la liste ordonnée de la série.
 * Les hors-série (saison 0) sont parfois intercalés par date : ils n'interrompent pas une saison normale.
 * Une seconde version du même épisode n'est pas une suite.
 */
fun followingEpisode(episodes: List<Item>, current: Item): Item? {
    val index = episodes.indexOfFirst { it.id == current.id }
    if (index < 0) return null
    val special = current.parentIndexNumber == 0
    return episodes.drop(index + 1).firstOrNull { candidate ->
        val sameNumber = current.indexNumber != null && candidate.indexNumber == current.indexNumber &&
            candidate.parentIndexNumber == current.parentIndexNumber
        candidate.isEpisode && !sameNumber && (candidate.parentIndexNumber == 0) == special
    }
}

/** Secondes réelles avant la suite, ou null tant qu'il est trop tôt pour la proposer. */
fun upNextSeconds(positionMs: Long, durationMs: Long, speed: Float): Int? {
    if (durationMs <= 0) return null
    val remaining = (durationMs - positionMs).coerceAtLeast(0)
    if (remaining > minOf(UP_NEXT_WINDOW_MS, durationMs * UP_NEXT_WINDOW_PERCENT / 100)) return null
    return kotlin.math.ceil(remaining / 1000.0 / speed.coerceAtLeast(0.1f)).toInt()
}
