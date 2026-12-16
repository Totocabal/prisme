package fr.thomas.prisme.mobile

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.FoundServer
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.alphabetical
import fr.thomas.jellyfintv.data.ServerDiscovery
import fr.thomas.jellyfintv.data.UserData
import fr.thomas.jellyfintv.data.catalogLibraries
import fr.thomas.jellyfintv.data.groupUncollectedMovies
import fr.thomas.jellyfintv.data.metadataCollection
import fr.thomas.jellyfintv.data.metadataCollectionId
import fr.thomas.jellyfintv.data.youthLibraries
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

private suspend fun roots(catalog: Catalog): List<Item> {
    val views = Graph.client.views()
    return catalogLibraries(catalog, views, youthLibraries(views, Graph.session.youthLibraryIds))
}

private suspend fun <T> optional(fallback: T, load: suspend () -> T): T = try {
    load()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    fallback
}

private data class PicksKey(val server: String, val user: String?, val item: String?, val catalog: Catalog?)
private data class CachedPicks(val items: List<Item>, val expiresAt: Long)

private val recentPicks = LruCache<PicksKey, CachedPicks>(48)

private suspend fun personalizedPicks(itemId: String?, catalog: Catalog?): List<Item> {
    val engine = Graph.recommendations
    if (!engine.enabled) return emptyList()
    val session = Graph.session
    val key = PicksKey(session.serverUrl, session.userId, itemId, catalog)
    recentPicks.get(key)?.takeIf { it.expiresAt > SystemClock.elapsedRealtime() }?.let { return it.items }
    val items = optional(emptyList()) {
        if (itemId == null) engine.forYou(requireNotNull(catalog)).items else engine.similar(itemId, catalog).items
    }
    if (items.isNotEmpty()) recentPicks.put(key, CachedPicks(items, SystemClock.elapsedRealtime() + 300_000))
    return items
}

class LoginModel : ViewModel() {
    var server by mutableStateOf(Graph.session.serverUrl)
    var user by mutableStateOf("")
    var password by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var found by mutableStateOf<List<FoundServer>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            optional(Unit) {
                ServerDiscovery(leadsTo = Graph.client::leadsTo).servers().collect { found = found + it }
            }
        }
    }

    fun login(onSuccess: () -> Unit) {
        if (busy || server.isBlank() || user.isBlank()) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                Graph.client.login(server.trim(), user.trim(), password)
                password = ""
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Connexion impossible"
            } finally {
                busy = false
            }
        }
    }
}

class HomeModel(app: Application) : AndroidViewModel(app) {
    var latest by mutableStateOf<List<Item>>(emptyList())
        private set
    var resume by mutableStateOf<List<Item>>(emptyList())
        private set
    var picks by mutableStateOf<List<Item>>(emptyList())
        private set
    var favorites by mutableStateOf<List<Item>>(emptyList())
        private set
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var spotlightId by mutableStateOf<String?>(null)
        private set
    var spotlightDay by mutableStateOf(0)
        private set
    private val spotlightPrefs = app.getSharedPreferences("prisme-mobile-spotlight", Context.MODE_PRIVATE)
    private var feed: Job? = null
    private var suggestions: Job? = null
    private val collectionLeads = mutableStateMapOf<String, Item?>()
    val spotlightFilms: Map<String, Item?> get() = collectionLeads

    suspend fun loadSpotlightFilm(item: Item) {
        if (!item.isCollection || item.artworkItemId != null || "Logo" in item.imageTags ||
            collectionLeads.containsKey(item.id)) return
        collectionLeads[item.id] = optional(null) {
            val libraries = roots(Graph.categories.movies).map { it.id }.toSet()
            Graph.client.collectionItems(item.id, libraries).firstOrNull()
        }
    }
    fun refresh() {
        feed?.cancel()
        refreshSpotlight()
        error = null
        feed = viewModelScope.launch {
            try {
                val client = Graph.client
                val grouped = Graph.session.groupCollections
                coroutineScope {
                    val recent = async {
                        roots(Graph.categories.movies).map { library ->
                            async { client.latest(library.id, "Movie", grouped) }
                        }.awaitAll().flatten().distinctBy { it.id }
                    }
                    val continuing = async { optional(emptyList()) { client.resume() } }
                    val liked = async { optional(emptyList()) { client.favorites(null, "Movie,Series") } }
                    val items = recent.await()
                    latest = if (grouped) groupUncollectedMovies(items) else items
                    refreshSpotlight()
                    resume = continuing.await()
                    favorites = liked.await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Le catalogue est indisponible."
            } finally {
                busy = false
            }
        }
        if (!Graph.recommendations.enabled) {
            suggestions?.cancel()
            picks = emptyList()
        } else if (suggestions?.isActive != true) suggestions = viewModelScope.launch {
            val fresh = personalizedPicks(null, Graph.categories.movies)
            if (fresh.isNotEmpty()) picks = fresh
        }
    }

    fun refreshSpotlight(): Long {
        val now = Calendar.getInstance()
        val day = now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR)
        val session = Graph.session
        val key = "${session.serverUrl}|${session.userId}"
        val savedId = spotlightPrefs.getString(key, null)
        val savedDay = spotlightPrefs.getInt("$key|day", 0)
        val featured = latest.take(8)
        val candidates = featured.filter { it.type == "Movie" }.ifEmpty { featured }
        val sameDay = savedDay == day
        val existing = if (sameDay) latest.firstOrNull { it.id == savedId } else null
        val previousIndex = candidates.indexOfFirst { it.id == savedId }
        val next = existing ?: if (candidates.isEmpty()) null else {
            val index = if (previousIndex >= 0) (previousIndex + 1) % candidates.size
                else (if (savedId == null) 0 else day % candidates.size)
            candidates[index]
        }
        if (next != null && (!sameDay || savedId != next.id)) {
            spotlightPrefs.edit().putString(key, next.id).putInt("$key|day", day).apply()
        }
        spotlightId = next?.id
        spotlightDay = day

        val midnight = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return (midnight.timeInMillis - now.timeInMillis).coerceAtLeast(1)
    }
}

class LibraryModel : ViewModel() {
    /** Rubriques réglées dans Administration > Prisme > Catégories ; la liste gardée s'affiche d'abord. */
    var categories by mutableStateOf(Graph.categories.cachedFor { it.showOnMobile })
        private set
    var catalog by mutableStateOf(categories.first())
        private set
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    /** Lettre et position du premier titre, pour l'index du défilement rapide. */
    var letters by mutableStateOf<List<Pair<Char, Int>>>(emptyList())
        private set
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf(false)
        private set
    private var request: Job? = null

    fun select(value: Catalog) {
        if (catalog != value) {
            catalog = value
            items = emptyList()
            letters = emptyList()
        }
        refresh()
    }

    private fun refreshCategories() {
        viewModelScope.launch {
            val visible = optional(emptyList()) { Graph.categories.visible { it.showOnMobile } }
            if (visible.isEmpty() || visible == categories) return@launch
            categories = visible
            if (catalog.id == Catalog.Favorites.id) return@launch
            val current = visible.firstOrNull { it.id == catalog.id }
            if (current == null || current != catalog) select(current ?: visible.first())
        }
    }

    /** Retour sur l'écran : relit les rubriques (l'administrateur a pu les changer), puis les titres. */
    fun resume() {
        refreshCategories()
        refresh()
    }

    fun refresh() {
        request?.cancel()
        val category = catalog
        val favorites = category.id == Catalog.Favorites.id
        val group = Graph.session.groupCollections && category.showsMovies && !favorites
        error = false
        busy = items.isEmpty()
        request = viewModelScope.launch {
            try {
                // Favoris : films et séries du compte, toutes médiathèques, sagas jamais regroupées.
                val all = if (favorites) Graph.client.favorites(null, "Movie,Series", limit = null) else coroutineScope {
                    roots(category).map { library ->
                        async { Graph.client.allOfType(category.typesIn(library), library.id, group) }
                    }.awaitAll().flatten().distinctBy { it.id }
                }
                val sorted = withContext(Dispatchers.Default) {
                    val ordered = alphabetical(if (group) groupUncollectedMovies(all) else all)
                    val positions = ordered.items.withIndex().associate { it.value.id to it.index }
                    ordered.items to ordered.letters.map { (letter, id) -> letter to positions.getValue(id) }
                }
                items = sorted.first
                letters = sorted.second
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }
}

class SearchModel : ViewModel() {
    var query by mutableStateOf("")
        private set
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf(false)
        private set
    private var request: Job? = null

    fun search(value: String) {
        query = value
        request?.cancel()
        val term = value.trim()
        items = emptyList()
        error = false
        busy = term.length >= 2
        if (!busy) return
        request = viewModelScope.launch {
            try {
                delay(280)
                items = Graph.client.search(term).filter { it.isPlayable || it.isSeries }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }
}

class DetailModel(private val id: String, val category: Catalog?) : ViewModel() {
    var item by mutableStateOf(Graph.client.cachedItem(id))
        private set
    var seasons by mutableStateOf<List<Item>>(emptyList())
        private set
    var seasonId by mutableStateOf<String?>(null)
        private set
    var children by mutableStateOf<List<Item>>(emptyList())
        private set
    var recommendations by mutableStateOf<List<Item>>(emptyList())
        private set
    var personalized by mutableStateOf(false)
        private set
    var busy by mutableStateOf(true)
        private set
    var childrenBusy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var request: Job? = null
    private var episodes: Job? = null
    private var related: Job? = null

    /** Le cœur change tout de suite ; il revient en arrière si le serveur refuse. */
    fun toggleFavorite() {
        val current = item ?: return
        val favorite = current.userData?.isFavorite != true
        fun withFavorite(value: Boolean) = current.copy(userData = (current.userData ?: UserData()).copy(isFavorite = value))
        item = withFavorite(favorite)
        viewModelScope.launch {
            try {
                Graph.client.setFavorite(current.id, favorite)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (item?.id == current.id) item = withFavorite(!favorite)
                error = "Favori non enregistré."
            }
        }
    }

    fun refresh() {
        request?.cancel()
        item = Graph.client.cachedItem(id) ?: item
        if (item?.type == "Movie") refreshRelated()
        error = null
        request = viewModelScope.launch {
            try {
                val client = Graph.client
                val metadataId = metadataCollectionId(id)
                if (metadataId == null) item = client.item(id)
                when {
                    metadataId != null || item?.isCollection == true -> {
                        val libraries = roots(category ?: Graph.categories.movies).map { it.id }.toSet()
                        if (metadataId != null) {
                            children = client.metadataCollectionItems(metadataId, libraries)
                            item = metadataCollection(metadataId, children) ?: item
                        } else children = client.collectionItems(id, libraries)
                    }
                    item?.isSeries == true -> {
                        seasons = client.seasons(id)
                        val selected = seasons.firstOrNull { it.id == seasonId } ?: seasons.firstOrNull()
                        if (selected != null) selectSeason(selected)
                    }
                    item?.type == "Movie" -> refreshRelated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Certaines informations sont indisponibles."
            } finally {
                busy = false
            }
        }
    }

    private fun refreshRelated() {
        if (related?.isActive == true || (personalized && Graph.recommendations.enabled)) return
        if (!Graph.recommendations.enabled && personalized) {
            personalized = false
            recommendations = emptyList()
        }
        related = viewModelScope.launch {
            // Afficher les résultats Jellyfin pendant le calcul du plugin, sans écraser ses suggestions s’il répond en premier.
            val plugin = async { personalizedPicks(id, category) }
            val similar = launch {
                if (recommendations.isEmpty()) {
                    val items = optional(emptyList()) { Graph.client.similarMovies(id, category) }
                    if (!personalized) recommendations = items
                }
            }
            val picks = plugin.await()
            if (picks.isNotEmpty() && Graph.recommendations.enabled) {
                personalized = true
                recommendations = picks
                similar.cancel()
            }
        }
    }

    fun selectSeason(season: Item) {
        if (season.id != seasonId) children = emptyList()
        seasonId = season.id
        episodes?.cancel()
        childrenBusy = true
        episodes = viewModelScope.launch {
            error = null
            try {
                children = Graph.client.episodes(id, season.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Les épisodes sont indisponibles."
            } finally {
                childrenBusy = false
            }
        }
    }
}
