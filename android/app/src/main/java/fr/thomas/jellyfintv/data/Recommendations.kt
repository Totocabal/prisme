package fr.thomas.jellyfintv.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Une suggestion du serveur : un titre de la bibliothèque et une raison courte. */
@Serializable
data class Pick(@SerialName("Id") val id: String, @SerialName("Reason") val reason: String = "")

@Serializable
data class PickList(@SerialName("Items") val items: List<Pick> = emptyList())

@Serializable
data class RecommendationStatus(@SerialName("Available") val available: Boolean = false)

@Immutable
data class Recommendations(val items: List<Item> = emptyList(), val reasons: Map<String, String> = emptyMap())

/** Garde l'ordre choisi par le serveur. Les identifiants y sont écrits avec des tirets, ceux des fiches sans. */
fun arrange(picks: List<Pick>, items: List<Item>): Recommendations {
    fun String.plain() = replace("-", "").lowercase()
    val byId = items.associateBy { it.id.plain() }
    val found = picks.mapNotNull { pick -> byId[pick.id.plain()]?.let { it to pick.reason } }.distinctBy { it.first.id }
    return Recommendations(found.map { it.first }, found.filter { it.second.isNotBlank() }.associate { it.first.id to it.second })
}

/**
 * Recommandations « Pour toi » (accueil) et « Dans le même esprit » (fiche film), calculées et gardées en cache par
 * le plugin Prisme du serveur : l'appli ne contient aucune clé. Sans le plugin, les rangées n'apparaissent pas et
 * la fiche film montre les « Films similaires » de Jellyfin.
 */
class RecommendationEngine(private val session: SessionStore, private val client: JellyfinClient) {
    /** Dernier serveur connu pour proposer les recommandations : évite une question de plus à chaque écran. */
    @Volatile private var supportedServer: String? = null

    val enabled: Boolean get() = session.geminiEnabled

    /** Un serveur sans plugin ou sans clé est interrogé de nouveau à l'écran suivant : il a pu être réglé entre-temps. */
    suspend fun supported(): Boolean {
        val server = session.serverUrl
        if (supportedServer == server) return true
        val available = try {
            client.recommendationsAvailable()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (available) supportedServer = server
        return available
    }

    suspend fun forYou(catalog: Catalog): Recommendations {
        if (!enabled || !supported()) return Recommendations()
        val libraries = libraryIds(catalog)
        if (libraries.isEmpty()) return Recommendations()
        return load(client.forYouPicks(libraries, catalog.itemTypes))
    }

    suspend fun similar(itemId: String, catalog: Catalog?): Recommendations {
        if (!enabled || !supported()) return Recommendations()
        val libraries = catalog?.let { libraryIds(it) }
        // Rubrique vide : ne pas élargir en silence à toutes les bibliothèques.
        if (libraries != null && libraries.isEmpty()) return Recommendations()
        return load(client.similarPicks(itemId, libraries.orEmpty()))
    }

    private suspend fun libraryIds(catalog: Catalog): List<String> {
        val views = client.views()
        return catalogLibraries(catalog, views, youthLibraries(views, session.youthLibraryIds)).map { it.id }
    }

    private suspend fun load(picks: List<Pick>): Recommendations =
        if (picks.isEmpty()) Recommendations()
        else arrange(picks, client.queryItems("ids" to picks.joinToString(",") { it.id }, "fields" to "Genres"))
}
