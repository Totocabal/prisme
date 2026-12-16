package fr.thomas.jellyfintv.data

import java.util.Calendar

/** Film mis en avant pour un jour donné, avec ce qu'il faut garder pour le lendemain. */
data class DailyPick(val id: String?, val day: Int)

/**
 * Même règle que Prisme Mobile : le film du jour ne bouge pas avant minuit, puis on passe
 * au suivant parmi les ajouts récents (les films d'abord) pour que l'accueil change chaque jour.
 */
fun dailyPick(recent: List<Item>, savedId: String?, savedDay: Int, today: Int): DailyPick {
    val featured = recent.take(8)
    val candidates = featured.filter { it.type == "Movie" }.ifEmpty { featured }
    if (savedDay == today && recent.any { it.id == savedId }) return DailyPick(savedId, today)
    if (candidates.isEmpty()) return DailyPick(null, today)
    val previous = candidates.indexOfFirst { it.id == savedId }
    val index = when {
        previous >= 0 -> (previous + 1) % candidates.size
        savedId == null -> 0
        else -> today % candidates.size
    }
    return DailyPick(candidates[index].id, today)
}

/** Le film du jour en tête, puis les autres ajouts récents : huit pages au plus. */
fun carouselItems(recent: List<Item>, pickId: String?): List<Item> {
    val daily = recent.firstOrNull { it.id == pickId } ?: return recent.take(8)
    return listOf(daily) + recent.filterNot { it.id == daily.id }.take(7)
}

fun dayNumber(calendar: Calendar = Calendar.getInstance()): Int =
    calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR)

fun millisUntilMidnight(calendar: Calendar = Calendar.getInstance()): Long {
    val midnight = (calendar.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    return (midnight.timeInMillis - calendar.timeInMillis).coerceAtLeast(1)
}
