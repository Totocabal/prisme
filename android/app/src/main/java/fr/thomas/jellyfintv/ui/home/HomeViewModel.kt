package fr.thomas.jellyfintv.ui.home

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.carouselItems
import fr.thomas.jellyfintv.data.catalogLibraries
import fr.thomas.jellyfintv.data.dailyPick
import fr.thomas.jellyfintv.data.dayNumber
import fr.thomas.jellyfintv.data.millisUntilMidnight
import fr.thomas.jellyfintv.data.groupUncollectedMovies
import fr.thomas.jellyfintv.data.youthLibraries
import fr.thomas.jellyfintv.ui.components.CardShape
import fr.thomas.jellyfintv.ui.components.MediaPresentation
import fr.thomas.jellyfintv.ui.components.toPresentation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

@Immutable
data class HomeRow(
    val id: String, val title: String, val items: List<Item>, val shape: CardShape,
    /** Raison affichée sous chaque carte (recommandations Gemini). */
    val reasons: Map<String, String> = emptyMap(),
)

@Immutable
data class HomeScrollPosition(val index: Int = 0, val offset: Int = 0)

private data class LibraryFeed(
    val library: Item, val resume: List<Item>, val next: List<Item>, val latest: List<Item>, val favorites: List<Item>,
)

private const val FOR_YOU = "foryou"

class HomeViewModel(val catalog: Catalog) : ViewModel() {
    private val client = Graph.client
    var rows by mutableStateOf<List<HomeRow>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Pages du carrousel : le film du jour, puis les autres ajouts récents. */
    var carousel by mutableStateOf<List<MediaPresentation>>(emptyList())
        private set
    /** Page affichée, gardée ici pour la retrouver au retour d'une fiche. */
    var carouselIndex by mutableIntStateOf(0)
        private set
    private var carouselDay = 0
    /** Premier film des sagas sans logo propre : leur logo de repli, comme sur mobile. */
    val sagaFirstFilms = mutableStateMapOf<String, String?>()
    private var recent = emptyList<Item>()
    var youthNeedsSetup by mutableStateOf(false)
        private set

    var focusedKey: String? = null
        private set
    var focusedRowId: String? = null
        private set
    val focusedKeyByRow = mutableStateMapOf<String, String>()
    var scrollPosition = HomeScrollPosition()
    val rowScrollPositions = mutableMapOf<String, HomeScrollPosition>()
    private var scopeIds: Set<String>? = null
    private var youthSelection = Graph.session.youthLibraryIds
    private var job: Job? = null
    private var midnightJob: Job? = null
    private var forYouJob: Job? = null
    /** Dernière rangée « Pour toi » : réaffichée immédiatement à chaque rafraîchissement. */
    private var forYou: HomeRow? = null

    val firstFocusKey: String?
        get() = rows.firstOrNull()?.let { row -> row.items.firstOrNull()?.let { "${row.id}|${it.id}" } }

    fun rememberFocus(key: String, row: String? = null, item: Item? = null) {
        focusedKey = key
        focusedRowId = row
        if (row != null) focusedKeyByRow[row] = key
    }

    fun showCarouselPage(index: Int) {
        carouselIndex = index.coerceIn(0, (carousel.size - 1).coerceAtLeast(0))
        carousel.getOrNull(carouselIndex)?.item?.let(::loadSagaFirstFilm)
    }

    private fun loadSagaFirstFilm(item: Item) {
        if (!item.isCollection || item.artworkItemId != null || "Logo" in item.imageTags ||
            sagaFirstFilms.containsKey(item.id)) return
        sagaFirstFilms[item.id] = null
        viewModelScope.launch {
            sagaFirstFilms[item.id] = try {
                client.collectionItems(item.id, scopeIds.orEmpty()).firstOrNull()?.id
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // Sans réponse, la saga garde son nom en texte.
            }
        }
    }

    /** Choisit le film du jour ; la page affichée reste la même tant que son film est encore là. */
    private fun refreshCarousel() {
        val today = dayNumber()
        val saved = Graph.session.dailyPick(catalog.id)
        val pick = dailyPick(recent, saved.id, saved.day, today)
        if (pick.id != null && pick != saved) Graph.session.saveDailyPick(catalog.id, pick)
        val items = carouselItems(recent, pick.id)
        val currentId = carousel.getOrNull(carouselIndex)?.item?.id
        if (items.map { it.id } != carousel.map { it.item.id }) carousel = items.map { it.toPresentation() }
        carouselIndex = if (today != carouselDay) 0 else items.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        carouselDay = today
        items.getOrNull(carouselIndex)?.let(::loadSagaFirstFilm)
    }

    fun containsFocusKey(key: String?): Boolean = focusRowIndex(key) != null

    fun focusRowIndex(key: String?): Int? {
        if (key == null) return null
        if (key == "browse" || key == "hero") return 0
        val index = rows.indexOfFirst { row -> row.items.any { "${row.id}|${it.id}" == key } }
        return if (index >= 0) index + 1 else null
    }

    init {
        refresh()
        // L'appli peut rester ouverte la nuit : le film du jour change à minuit sans attendre un retour.
        midnightJob = viewModelScope.launch {
            while (true) {
                delay(millisUntilMidnight() + 1_000)
                refreshCarousel()
            }
        }
    }

    private fun clearScope() {
        forYouJob?.cancel()
        rows = emptyList()
        forYou = null
        recent = emptyList()
        carousel = emptyList()
        carouselIndex = 0
        sagaFirstFilms.clear()
        focusedKey = null
        focusedRowId = null
        focusedKeyByRow.clear()
        rowScrollPositions.clear()
        scrollPosition = HomeScrollPosition()
    }

    fun refresh() {
        job?.cancel()
        val selection = Graph.session.youthLibraryIds
        if (selection != youthSelection) {
            clearScope()
            scopeIds = null
            youthSelection = selection
        }
        job = viewModelScope.launch {
            if (rows.isEmpty()) loading = true
            try {
                val views = client.views()
                val roots = catalogLibraries(catalog, views, youthLibraries(views, Graph.session.youthLibraryIds))
                val ids = roots.map { it.id }.toSet()
                if (scopeIds != null && scopeIds != ids) {
                    // Un choix Jeunesse modifié ne doit pas laisser les anciens contenus à l'écran.
                    clearScope()
                }
                scopeIds = ids
                youthNeedsSetup = catalog.libraryIds == null && catalog.id == Catalog.Youth.id && roots.isEmpty()
                val collapse = catalog.showsMovies && Graph.session.groupCollections
                val feeds = coroutineScope {
                    roots.map { library -> async {
                        coroutineScope {
                            val resume = async { optionalFeed { client.resume(library.id, catalog.resumeTypes) } }
                            val next = async {
                                if (catalog.showsSeries && library.collectionType != "movies") {
                                    optionalFeed { client.nextUp(parentId = library.id) }
                                }
                                else emptyList()
                            }
                            val latest = async { client.latest(library.id, catalog.typesIn(library), collapse) }
                            val favorites = async { optionalFeed { client.favorites(library.id, catalog.typesIn(library)) } }
                            LibraryFeed(library, resume.await(), next.await(), latest.await(), favorites.await())
                        }
                    } }.awaitAll()
                }
                val refreshed = buildList {
                    val resume = feeds.flatMap { it.resume }.distinctBy { it.id }
                    if (resume.isNotEmpty()) add(HomeRow("resume", "Continuer à regarder", resume, CardShape.Landscape))
                    val resumeIds = resume.map { it.id }.toSet()
                    val next = feeds.flatMap { it.next }.distinctBy { it.id }.filter { it.id !in resumeIds }
                    if (next.isNotEmpty()) add(HomeRow("next", "À suivre", next, CardShape.Landscape))
                    // Favoris de toutes les bibliothèques de la rubrique, en une rangée.
                    val favorites = feeds.flatMap { it.favorites }.distinctBy { it.id }
                    if (favorites.isNotEmpty()) add(HomeRow("favorites", "Favoris", favorites, CardShape.Poster))
                    feeds.forEach { feed ->
                        val recent = feed.latest.distinctBy { it.id }
                        val latest = if (collapse) groupUncollectedMovies(recent) else recent
                        if (latest.isNotEmpty()) add(HomeRow(
                            "latest|${feed.library.id}",
                            if (feeds.size == 1) "Ajoutés récemment" else "Ajouts récents · ${feed.library.name}",
                            latest, CardShape.Poster,
                        ))
                    }
                    forYou?.takeIf { Graph.recommendations.enabled }?.let { add(it) }
                }
                // Le carrousel montre les ajouts récents ; à défaut, la première rangée.
                recent = refreshed.filter { it.id.startsWith("latest|") }.flatMap { it.items }.distinctBy { it.id }
                    .ifEmpty { refreshed.firstOrNull()?.items.orEmpty() }
                refreshCarousel()
                rows = refreshed
                loadForYou()
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Impossible de joindre le serveur"
            } finally {
                loading = false
            }
        }
    }

    /** Calcul en arrière-plan : l'accueil s'affiche sans attendre le serveur, la rangée s'insère ensuite. */
    private fun loadForYou() {
        if (!Graph.recommendations.enabled) {
            forYouJob?.cancel()
            forYou = null
            rows = rows.filterNot { it.id == FOR_YOU }
            return
        }
        if (forYouJob?.isActive == true) return
        forYouJob = viewModelScope.launch {
            val result = try {
                Graph.recommendations.forYou(catalog)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch // Recommandations indisponibles : l'accueil reste tel quel.
            }
            val current = rows.filterNot { it.id == FOR_YOU }
            if (!Graph.recommendations.enabled || result.items.isEmpty() || current.isEmpty()) return@launch
            val row = HomeRow(FOR_YOU, "Pour toi", result.items, CardShape.Poster, result.reasons)
            forYou = row
            // Ajouter la rangée après les autres évite de décaler la carte focalisée.
            rows = current + row
        }
    }

    private suspend fun optionalFeed(load: suspend () -> List<Item>): List<Item> =
        try {
            load()
        } catch (_: IOException) {
            // Une rangée facultative ne doit pas masquer la bibliothèque.
            emptyList()
        }
}
