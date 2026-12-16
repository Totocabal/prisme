package fr.thomas.jellyfintv.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.Normalizer

/**
 * Catégorie du menu (Films, Séries, Jeunesse… ou une catégorie créée par l'administrateur), servie par le plugin
 * Prisme Métadonnées (/Prisme/Categories). Sans plugin, les trois catégories de départ reprennent les règles locales.
 */
@Immutable
@Serializable
data class Catalog(
    @SerialName("Id") val id: String,
    @SerialName("Name") val title: String,
    @SerialName("Icon") val icon: String = "folder",
    @SerialName("Content") val content: String = CONTENT_MOVIES,
    /** null : catégorie de départ sans plugin, médiathèques choisies par les règles locales. */
    @SerialName("LibraryIds") val libraryIds: List<String>? = null,
    @SerialName("ShowOnTv") val showOnTv: Boolean = true,
    @SerialName("ShowOnMobile") val showOnMobile: Boolean = true,
    @SerialName("ShowOnWeb") val showOnWeb: Boolean = true,
) {
    val showsMovies get() = content != CONTENT_SHOWS
    val showsSeries get() = content != CONTENT_MOVIES

    val itemTypes: String get() = when (content) {
        CONTENT_MOVIES -> "Movie"
        CONTENT_SHOWS -> "Series"
        else -> "Movie,Series"
    }

    val resumeTypes: String get() = when (content) {
        CONTENT_MOVIES -> "Movie"
        CONTENT_SHOWS -> "Episode"
        else -> "Movie,Episode"
    }

    fun typesIn(library: Item): String =
        if (content == CONTENT_SHOWS && library.isNamedSeriesLibrary()) "Series,Movie,Video" else itemTypes

    companion object {
        const val CONTENT_MOVIES = "Movies"
        const val CONTENT_SHOWS = "Shows"
        const val CONTENT_BOTH = "Both"

        val Movies = Catalog("Movies", "Films", "films", CONTENT_MOVIES)
        val Shows = Catalog("Shows", "Séries", "shows", CONTENT_SHOWS)
        val Youth = Catalog("Youth", "Jeunesse", "youth", CONTENT_BOTH)
        /** Entrée « Favoris » du menu TV : tous les films et séries favoris du compte, sans regroupement. */
        val Favorites = Catalog("Favorites", "Favoris", "favorites", CONTENT_BOTH, showOnMobile = false, showOnWeb = false)

        /** Menu d'avant les catégories, utilisé quand le serveur n'a pas le plugin. */
        val defaults = listOf(Movies, Shows, Youth)
    }
}

@Serializable
data class CategoryList(
    @SerialName("IsDefault") val isDefault: Boolean = false,
    @SerialName("Categories") val categories: List<Catalog> = emptyList(),
)

private fun normalizedName(name: String): String =
    Normalizer.normalize(name.trim(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

/** Même forme que les identifiants de /UserViews : sans tiret, en minuscules. */
fun normalizeLibraryId(id: String): String = id.replace("-", "").lowercase()

private val seriesLibraryNames = setOf("serie", "series", "series tv", "tv shows", "tvshows")
private fun Item.isNamedSeriesLibrary(): Boolean =
    normalizedName(name) in seriesLibraryNames &&
        collectionType?.lowercase() in listOf("tvshows", "movies", "mixed", "homevideos", "", null)

fun youthLibraries(views: List<Item>, configuredIds: Set<String>?): Set<String> {
    val available = views.map { it.id }.toSet()
    if (configuredIds != null) return configuredIds.intersect(available)
    // Seuls des noms explicites sont reconnus ; le genre « Animation » ne détermine pas le public.
    val names = setOf("jeunesse", "enfants", "kids", "children")
    return views.filter {
        normalizedName(it.name) in names
    }.map { it.id }.toSet()
}

/**
 * Médiathèques d'une catégorie que l'utilisateur peut ouvrir. Une catégorie du serveur donne sa liste, dans son ordre ;
 * une catégorie de départ sans plugin suit les règles locales (noms, type de médiathèque, choix Jeunesse enregistré).
 */
fun catalogLibraries(catalog: Catalog, views: List<Item>, youthIds: Set<String>): List<Item> {
    catalog.libraryIds?.let { ids ->
        val byId = views.associateBy { normalizeLibraryId(it.id) }
        return ids.mapNotNull { byId[normalizeLibraryId(it)] }.distinctBy { it.id }
    }
    return views.filter { view ->
        when (catalog.id) {
            Catalog.Youth.id -> view.id in youthIds
            Catalog.Movies.id -> view.id !in youthIds && !view.isNamedSeriesLibrary() &&
                view.collectionType?.lowercase() in listOf("movies", "mixed", "", null)
            Catalog.Shows.id -> view.id !in youthIds &&
                (view.isNamedSeriesLibrary() || view.collectionType?.lowercase() in listOf("tvshows", "mixed", "", null))
            else -> false
        }
    }
}
