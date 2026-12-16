package fr.thomas.jellyfintv.data

/** L'ordre de sortie reste identique lorsque la collection traverse plusieurs bibliothèques. */
fun orderedCollectionMovies(items: List<Item>): List<Item> = items.filter { it.type == "Movie" }.distinctBy { it.id }
    .sortedWith(compareBy<Item> {
        it.premiereDate?.takeIf { date -> date.length >= 10 }?.take(10)
            ?: it.productionYear?.let { year -> "$year-01-01" } ?: "9999-12-31"
    }.thenBy { it.sortName ?: it.name })

private const val metadataCollectionPrefix = "tmdb-saga-"

fun metadataCollectionId(id: String): String? =
    id.removePrefix(metadataCollectionPrefix).takeIf { id.startsWith(metadataCollectionPrefix) }
        ?.toIntOrNull()?.takeIf { it > 0 }?.toString()

val Item.tmdbCollectionId: String?
    get() = providerIds.entries.firstOrNull { it.key.equals("TmdbCollection", ignoreCase = true) }
        ?.value?.toIntOrNull()?.takeIf { it > 0 }?.toString()

/** Complète les collections Jellyfin avec les appartenances explicites déjà présentes dans ses métadonnées. */
fun groupUncollectedMovies(items: List<Item>): List<Item> {
    val groups = items.asSequence().filter { it.type == "Movie" && it.tmdbCollectionId != null }
        .groupBy { checkNotNull(it.tmdbCollectionId) }
        .filterValues { films -> films.distinctBy { it.id }.size > 1 }
    if (groups.isEmpty()) return items

    val seen = mutableSetOf<String>()
    return items.mapNotNull { item ->
        val collectionId = item.tmdbCollectionId
        val films = if (item.type == "Movie" && collectionId != null) groups[collectionId] else null
        if (collectionId == null || films == null) item
        else if (seen.add(collectionId)) metadataCollection(collectionId, films)
        else null
    }
}

fun metadataCollection(id: String, films: List<Item>): Item? {
    val first = orderedCollectionMovies(films).firstOrNull() ?: return null
    return first.copy(
        id = metadataCollectionPrefix + id,
        type = "BoxSet",
        artworkItemId = first.id,
        productionYear = null,
        overview = null,
        genres = emptyList(),
        people = emptyList(),
        runTimeTicks = null,
        userData = null,
    )
}
