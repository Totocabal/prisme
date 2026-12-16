package fr.thomas.jellyfintv.data

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Catégories du menu : celles du plugin quand le serveur l'a, sinon celles de départ. La dernière liste reçue est
 * gardée par serveur et par compte, pour que le menu s'affiche tout de suite au lancement suivant.
 */
class CategoryRepository(private val client: JellyfinClient, private val session: SessionStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Catalog.serializer())

    @Volatile
    var all: List<Catalog> = cached()
        private set

    fun find(id: String?): Catalog? = id?.let { wanted -> all.firstOrNull { it.id == wanted } }

    /** Catégorie de films de référence (accueil du Mobile, sagas) : la première qui ne montre que des films. */
    val movies: Catalog get() = all.firstOrNull { it.content == Catalog.CONTENT_MOVIES } ?: Catalog.Movies

    /** Relit le serveur ; garde la liste connue si le serveur ne répond pas. */
    suspend fun refresh(): List<Catalog> {
        all = try {
            val fromServer = client.prismeCategories()?.categories?.takeIf { it.isNotEmpty() } ?: Catalog.defaults
            session.saveCategories(json.encodeToString(serializer, fromServer))
            fromServer
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cached()
        }
        return all
    }

    /** Catégories à montrer sur un support : cochées pour lui et avec au moins une médiathèque accessible. */
    suspend fun visible(onSupport: (Catalog) -> Boolean): List<Catalog> {
        val categories = refresh().filter(onSupport)
        val views = client.views()
        val youth = youthLibraries(views, session.youthLibraryIds)
        return categories.filter { catalogLibraries(it, views, youth).isNotEmpty() }
    }

    /** Liste gardée, filtrée sans réseau : sert à afficher le menu avant la réponse du serveur. */
    fun cachedFor(onSupport: (Catalog) -> Boolean): List<Catalog> = all.filter(onSupport).ifEmpty { Catalog.defaults }

    private fun cached(): List<Catalog> = session.cachedCategories()?.let {
        runCatching { json.decodeFromString(serializer, it) }.getOrNull()
    }?.takeIf { it.isNotEmpty() } ?: Catalog.defaults
}
