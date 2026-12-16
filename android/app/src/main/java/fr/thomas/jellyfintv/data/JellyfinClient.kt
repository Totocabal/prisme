package fr.thomas.jellyfintv.data

import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Accès direct à l'API REST de Jellyfin (serveur 10.9 ou plus récent).
 * Volontairement léger : on ne demande que les champs dont l'interface a besoin.
 */
class JellyfinClient(private val session: SessionStore) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Une adresse annoncée mais injoignable ne doit pas retarder l'essai de la suivante. */
    private val discoveryHttp by lazy { http.newBuilder().callTimeout(3, TimeUnit.SECONDS).build() }

    /** Le premier calcul d'une recommandation par Gemini peut dépasser trente secondes ; il n'est jamais attendu à l'écran. */
    private val patientHttp by lazy { http.newBuilder().readTimeout(110, TimeUnit.SECONDS).build() }

    /** Pour les appels « fire and forget » (suivi de lecture) qui doivent survivre à l'écran. */
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val jsonType = "application/json".toMediaType()
    private val itemCache = LruCache<String, Item>(40)
    private data class Report(val url: String, val auth: String, val body: String, val done: CompletableDeferred<Unit>?)
    private val reports = Channel<Report>(Channel.UNLIMITED)
    private var pendingStop: CompletableDeferred<Unit>? = null

    init {
        backgroundScope.launch {
            // Une pause ou un arrêt ne doit pas être dépassé par un ancien rapport de progression.
            for (report in reports) {
                try {
                    runCatching {
                        val request = Request.Builder().url(report.url).header("Authorization", report.auth)
                            .post(report.body.toRequestBody(jsonType)).build()
                        http.newCall(request).execute().close()
                    }
                } finally { report.done?.complete(Unit) }
            }
        }
    }

    val baseUrl: String get() = session.serverUrl
    private val userId: String get() = session.userId.orEmpty()

    fun authHeader(token: String? = session.token): String = buildString {
        val device = Build.MODEL.replace("\"", "")
        append("MediaBrowser Client=\"Prisme\", Device=\"$device\", ")
        append("DeviceId=\"${session.deviceId}\", Version=\"0.9.1\"")
        if (!token.isNullOrEmpty()) append(", Token=\"$token\"")
    }

    // ---------- Connexion ----------

    /** Vrai si cette adresse répond et mène bien au serveur annoncé sur le réseau. */
    suspend fun leadsTo(url: String, serverId: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url("$url/System/Info/Public").build()
            discoveryHttp.newCall(request).execute().use { response ->
                response.isSuccessful &&
                    json.decodeFromString<PublicServerInfo>(response.body!!.string()).id.equals(serverId, ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    suspend fun login(server: String, username: String, password: String) {
        val url = normalizeServerUrl(server)
        val body = buildJsonObject {
            put("Username", username)
            put("Pw", password)
        }.toString()
        val request = Request.Builder()
            .url("$url/Users/AuthenticateByName")
            .header("Authorization", authHeader(token = null))
            .post(body.toRequestBody(jsonType))
            .build()
        val result = withContext(Dispatchers.IO) {
            http.newCall(request).execute().use { response ->
                if (response.code == 401) throw IOException("Identifiants incorrects")
                if (!response.isSuccessful) throw IOException("Erreur serveur (${response.code})")
                json.decodeFromString<AuthResult>(response.body!!.string())
            }
        }
        itemCache.evictAll()
        session.save(url, result.accessToken, result.user.id, result.user.name)
    }

    fun logout() {
        fireAndForget("/Sessions/Logout", null)
        itemCache.evictAll()
        session.clear()
    }

    // ---------- Contenus ----------

    suspend fun resume(parentId: String? = null, itemTypes: String? = null): List<Item> {
        pendingStop?.await()
        return get<ItemsResult>(
            "/UserItems/Resume",
            "userId" to userId, "limit" to 24, "mediaTypes" to "Video", "fields" to FIELDS,
            "parentId" to parentId, "includeItemTypes" to itemTypes,
        ).items
    }

    suspend fun nextUp(seriesId: String? = null, parentId: String? = null): List<Item> = get<ItemsResult>(
        "/Shows/NextUp",
        "userId" to userId, "limit" to 24, "seriesId" to seriesId, "fields" to FIELDS,
        "parentId" to parentId,
    ).items

    suspend fun views(): List<Item> = get<ItemsResult>("/UserViews", "userId" to userId).items

    // Interroger la bibliothèque directement : les ajouts récents de Jellyfin peuvent exclure des séries déjà vues.
    suspend fun latest(parentId: String, itemTypes: String, collapseCollections: Boolean): List<Item> = get<ItemsResult>(
        "/Items", "userId" to userId, "parentId" to parentId, "recursive" to true,
        "includeItemTypes" to itemTypes, "collapseBoxSetItems" to collapseCollections,
        "sortBy" to "DateCreated,SortName", "sortOrder" to "Descending", "limit" to 24,
        "fields" to if (collapseCollections) "$FIELDS,ProviderIds" else FIELDS, "imageTypeLimit" to 1,
    ).items

    /** Toute une bibliothèque d'un coup, avec le strict minimum : permet le saut par lettre instantané. */
    suspend fun allOfType(
        type: String, parentId: String? = null, collapseCollections: Boolean = false,
        includeCollectionMetadata: Boolean = collapseCollections,
    ): List<Item> = get<ItemsResult>(
        "/Items",
        "userId" to userId,
        "includeItemTypes" to type,
        "parentId" to parentId,
        // Le serveur remplace les films d'une même saga par une seule entrée « BoxSet ».
        "collapseBoxSetItems" to (collapseCollections && type.split(',').contains("Movie")),
        "recursive" to true,
        "sortBy" to "SortName",
        "sortOrder" to "Ascending",
        "fields" to if (includeCollectionMetadata) "SortName,ProviderIds" else "SortName",
        "enableImageTypes" to if (includeCollectionMetadata) "Primary,Backdrop" else "Primary",
        "imageTypeLimit" to 1,
    ).items

    suspend fun search(query: String): List<Item> = get<ItemsResult>(
        "/Items",
        "userId" to userId,
        "searchTerm" to query,
        "recursive" to true,
        "includeItemTypes" to "Movie,Series,Episode",
        "collapseBoxSetItems" to false,
        "limit" to 60,
        "fields" to FIELDS,
    ).items

    /** Requête /Items libre (utilisée par les recommandations). */
    suspend fun queryItems(vararg params: Pair<String, Any?>): List<Item> =
        get<ItemsResult>("/Items", "userId" to userId, "recursive" to true, *params).items

    // Recommandations : routes du plugin Prisme, absentes d'un serveur Jellyfin ordinaire.

    /** Catégories du menu ; null quand le serveur n'a pas le plugin Prisme Métadonnées (404). */
    suspend fun prismeCategories(): CategoryList? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$baseUrl/Prisme/Categories").header("Authorization", authHeader()).build()
        http.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> null
                !response.isSuccessful -> throw IOException("Erreur serveur (${response.code})")
                else -> json.decodeFromString<CategoryList>(response.body!!.string())
            }
        }
    }

    suspend fun recommendationsAvailable(): Boolean = get<RecommendationStatus>("/Prisme/Recommendations").available

    suspend fun forYouPicks(libraryIds: List<String>, types: String): List<Pick> = get<PickList>(
        "/Prisme/Recommendations/ForYou", "libraryIds" to libraryIds.joinToString(","), "types" to types, with = patientHttp,
    ).items

    suspend fun similarPicks(itemId: String, libraryIds: List<String>): List<Pick> = get<PickList>(
        "/Prisme/Recommendations/Similar/$itemId", "libraryIds" to libraryIds.joinToString(",").ifEmpty { null }, with = patientHttp,
    ).items

    fun cachedItem(id: String): Item? = itemCache.get(id)

    fun rememberItem(item: Item) {
        val cached = itemCache.get(item.id)
        itemCache.put(item.id, cached?.copy(userData = item.userData ?: cached.userData) ?: item)
    }

    suspend fun item(id: String): Item {
        pendingStop?.await()
        return get<Item>("/Items/$id", "userId" to userId).also { itemCache.put(id, it) }
    }

    suspend fun similarMovies(itemId: String, catalog: Catalog?): List<Item> = coroutineScope {
        val similar = async {
            get<ItemsResult>("/Items/$itemId/Similar", "userId" to userId, "limit" to 24)
                .items.filter { it.type == "Movie" && it.id != itemId }.distinctBy { it.id }
        }
        val roots = if (catalog != null) async {
            val views = views()
            catalogLibraries(catalog, views, youthLibraries(views, session.youthLibraryIds)).map { it.id }.toSet()
        } else null
        val films = similar.await()
        if (roots == null || films.isEmpty()) films.take(12)
        else {
            val accessible = moviesAmong(films.map { it.id }, roots.await()).map { it.id }.toSet()
            films.filter { it.id in accessible }.take(12)
        }
    }

    suspend fun metadataCollectionItems(collectionId: String, libraryIds: Set<String>): List<Item> = coroutineScope {
        val films = libraryIds.map { root -> async {
            allOfType("Movie", root, includeCollectionMetadata = true).filter { it.tmdbCollectionId == collectionId }
        } }.awaitAll().flatten()
        orderedCollectionMovies(films)
    }

    /** Films d'une saga, dans l'ordre de sortie. */
    suspend fun collectionItems(collectionId: String, libraryIds: Set<String>): List<Item> {
        if (libraryIds.isEmpty()) return emptyList()
        val members = get<ItemsResult>(
            "/Items", "userId" to userId, "parentId" to collectionId, "recursive" to true,
            "includeItemTypes" to "Movie", "collapseBoxSetItems" to false, "enableImages" to false,
            "enableUserData" to false,
        ).items.filter { it.type == "Movie" }.map { it.id }.distinct()
        if (members.isEmpty()) return emptyList()
        // Une collection peut traverser plusieurs bibliothèques : préserver la séparation Films / Jeunesse.
        return orderedCollectionMovies(moviesAmong(members, libraryIds))
    }

    private suspend fun moviesAmong(members: List<String>, libraryIds: Set<String>): List<Item> =
        coroutineScope {
            libraryIds.map { root -> async {
                get<ItemsResult>(
                    "/Items", "userId" to userId, "parentId" to root, "recursive" to true,
                    "ids" to members.joinToString(","), "includeItemTypes" to "Movie", "collapseBoxSetItems" to false,
                    "sortBy" to "PremiereDate,SortName", "sortOrder" to "Ascending", "fields" to "SortName",
                    "enableImageTypes" to "Primary,Backdrop", "imageTypeLimit" to 1,
                ).items
            } }.awaitAll().flatten()
        }

    suspend fun seasons(seriesId: String): List<Item> =
        get<ItemsResult>("/Shows/$seriesId/Seasons", "userId" to userId).items

    suspend fun episodes(seriesId: String, seasonId: String): List<Item> {
        // Attendre l'arrêt signalé par le lecteur : « Vu » et la progression sont justes au retour.
        pendingStop?.await()
        return get<ItemsResult>(
            "/Shows/$seriesId/Episodes",
            "userId" to userId, "seasonId" to seasonId, "fields" to FIELDS,
        ).items
    }

    /** Dernier épisode ouvert dans le lecteur : la page série y replace le focus au retour. */
    var lastPlayedEpisode: Item? = null

    /** Suite de l'épisode, saison suivante comprise ; quelques entrées suffisent pour sauter les hors-série. */
    suspend fun nextEpisode(current: Item): Item? {
        val seriesId = current.seriesId ?: return null
        return followingEpisode(get<ItemsResult>(
            "/Shows/$seriesId/Episodes",
            "userId" to userId, "startItemId" to current.id, "isMissing" to false, "limit" to 12,
        ).items, current)
    }

    /** Retire un titre de « Continuer à regarder » en remettant sa position de lecture à zéro. */
    suspend fun removeFromResume(itemId: String) {
        withContext(Dispatchers.IO) {
            val body = buildJsonObject { put("PlaybackPositionTicks", 0) }.toString()
            val request = Request.Builder().url("$baseUrl/UserItems/$itemId/UserData?userId=$userId")
                .header("Authorization", authHeader()).post(body.toRequestBody(jsonType)).build()
            val ok = http.newCall(request).execute().use { it.isSuccessful }
            // Serveur plus ancien : « non vu » remet aussi la position à zéro.
            if (!ok) setPlayed(itemId, false)
        }
        rememberPosition(itemId, 0)
    }

    suspend fun setPlayed(itemId: String, played: Boolean) = withContext(Dispatchers.IO) {
        val url = "$baseUrl/UserPlayedItems/$itemId?userId=$userId"
        val builder = Request.Builder().url(url).header("Authorization", authHeader())
        val request = if (played) builder.post(ByteArray(0).toRequestBody()).build() else builder.delete().build()
        http.newCall(request).execute().close()
    }

    /** Favoris Jellyfin : partagés avec le Web et les autres applis du compte. */
    suspend fun setFavorite(itemId: String, favorite: Boolean) {
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url("$baseUrl/UserFavoriteItems/$itemId?userId=$userId")
                .header("Authorization", authHeader())
            val request = if (favorite) builder.post(ByteArray(0).toRequestBody()).build() else builder.delete().build()
            http.newCall(request).execute().use { check(it.isSuccessful) { "Favori non enregistré (${it.code})" } }
        }
        // La fiche relue depuis le cache montre tout de suite le bon cœur.
        itemCache.get(itemId)?.let { item ->
            itemCache.put(itemId, item.copy(userData = (item.userData ?: UserData()).copy(isFavorite = favorite)))
        }
    }

    /** Favoris d'une bibliothèque (ou de tout le serveur), les derniers arrivés en premier : Jellyfin ne date pas les favoris. */
    suspend fun favorites(parentId: String?, itemTypes: String, limit: Int? = 48): List<Item> = get<ItemsResult>(
        "/Items", "userId" to userId, "parentId" to parentId, "recursive" to true,
        "includeItemTypes" to itemTypes, "filters" to "IsFavorite", "collapseBoxSetItems" to false,
        "sortBy" to "DateCreated,SortName", "sortOrder" to "Descending", "limit" to limit,
        "fields" to FIELDS, "imageTypeLimit" to 1,
    ).items

    // ---------- Lecture ----------

    /** Lecture directe : le fichier est envoyé tel quel, sans transcodage. */
    fun streamUrl(itemId: String, mediaSourceId: String = itemId) =
        "$baseUrl/Videos/$itemId/stream?static=true&mediaSourceId=$mediaSourceId"

    suspend fun playbackInfo(itemId: String): PlaybackInfo =
        get("/Items/$itemId/PlaybackInfo", "userId" to userId)

    fun subtitleUrl(itemId: String, mediaSourceId: String, index: Int) =
        "$baseUrl/Videos/$itemId/$mediaSourceId/Subtitles/$index/0/Stream.srt"

    fun reportStart(itemId: String, positionMs: Long, mediaSourceId: String? = null, playSessionId: String? = null) =
        fireAndForget("/Sessions/Playing", playbackBody(itemId, positionMs, false, mediaSourceId, playSessionId))

    fun reportProgress(itemId: String, positionMs: Long, paused: Boolean, mediaSourceId: String? = null, playSessionId: String? = null) {
        rememberPosition(itemId, positionMs)
        fireAndForget("/Sessions/Playing/Progress", playbackBody(itemId, positionMs, paused, mediaSourceId, playSessionId))
    }

    fun reportStopped(itemId: String, positionMs: Long, mediaSourceId: String? = null, playSessionId: String? = null) {
        rememberPosition(itemId, positionMs)
        val done = CompletableDeferred<Unit>()
        pendingStop = done
        fireAndForget("/Sessions/Playing/Stopped", playbackBody(itemId, positionMs, false, mediaSourceId, playSessionId), done)
    }

    private fun rememberPosition(itemId: String, positionMs: Long) {
        val item = itemCache.get(itemId) ?: return
        val percent = if (item.durationMs > 0) (positionMs * 100.0 / item.durationMs).coerceIn(0.0, 100.0) else null
        itemCache.put(itemId, item.copy(userData = (item.userData ?: UserData()).copy(
            playbackPositionTicks = positionMs.coerceAtLeast(0) * 10_000L, playedPercentage = percent,
        )))
    }

    private fun playbackBody(itemId: String, positionMs: Long, paused: Boolean, mediaSourceId: String?, playSessionId: String?) = buildJsonObject {
        put("ItemId", itemId)
        put("PositionTicks", positionMs * 10_000L)
        put("IsPaused", paused)
        put("CanSeek", true)
        put("PlayMethod", "DirectPlay")
        if (mediaSourceId != null) put("MediaSourceId", mediaSourceId)
        if (playSessionId != null) put("PlaySessionId", playSessionId)
    }.toString()

    // ---------- Images ----------

    /**
     * Logo de la fiche film : URL stable (sans « tag ») pour pouvoir le précharger dès qu'une carte
     * a le focus, avant même d'ouvrir la fiche. Les films sans logo sont mémorisés pour afficher le titre aussitôt.
     */
    fun movieLogoUrl(itemId: String, widthPx: Int, heightPx: Int) =
        "$baseUrl/Items/$itemId/Images/Logo?maxWidth=$widthPx&maxHeight=$heightPx&format=Png"

    val moviesWithoutLogo: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    fun logoUrl(item: Item, widthPx: Int, heightPx: Int): String? {
        val ownTag = item.imageTags["Logo"]
        val id = if (ownTag != null) item.id else item.parentLogoItemId ?: return null
        val tag = ownTag ?: item.parentLogoImageTag ?: return null
        // Conserver les proportions et la transparence du logo.
        return "$baseUrl/Items/$id/Images/Logo?maxWidth=$widthPx&maxHeight=$heightPx&format=Png&tag=$tag"
    }

    fun titleLogoUrl(item: Item, widthPx: Int, heightPx: Int): String? =
        logoUrl(item, widthPx, heightPx) ?: when {
            item.isEpisode -> item.seriesId
            item.type == "Movie" || item.isSeries -> item.id
            else -> null
        }?.let { movieLogoUrl(it, widthPx, heightPx) }

    /** Image demandée à la taille exacte d'affichage (en pixels) : beaucoup plus léger à charger. */
    fun imageUrl(itemId: String, type: String, widthPx: Int, heightPx: Int, tag: String? = null, index: Int? = null): String {
        val path = if (index != null) "$type/$index" else type
        val tagParam = if (tag != null) "&tag=$tag" else ""
        return "$baseUrl/Items/$itemId/Images/$path?fillWidth=$widthPx&fillHeight=$heightPx&quality=90$tagParam"
    }

    fun posterUrl(item: Item, widthPx: Int, heightPx: Int): String =
        if (item.isEpisode && item.seriesId != null) {
            imageUrl(item.seriesId, "Primary", widthPx, heightPx, item.seriesPrimaryImageTag)
        } else {
            imageUrl(item.artworkItemId ?: item.id, "Primary", widthPx, heightPx, item.imageTags["Primary"])
        }

    fun landscapeUrl(item: Item, widthPx: Int, heightPx: Int): String = when {
        item.isEpisode && item.imageTags.containsKey("Primary") ->
            imageUrl(item.id, "Primary", widthPx, heightPx, item.imageTags["Primary"])
        item.imageTags.containsKey("Thumb") ->
            imageUrl(item.artworkItemId ?: item.id, "Thumb", widthPx, heightPx, item.imageTags["Thumb"])
        item.backdropImageTags.isNotEmpty() ->
            imageUrl(item.artworkItemId ?: item.id, "Backdrop", widthPx, heightPx, item.backdropImageTags.first(), 0)
        item.parentBackdropItemId != null ->
            imageUrl(item.parentBackdropItemId, "Backdrop", widthPx, heightPx, index = 0)
        else -> imageUrl(item.artworkItemId ?: item.id, "Primary", widthPx, heightPx, item.imageTags["Primary"])
    }

    fun backdropUrl(item: Item, widthPx: Int, heightPx: Int): String? = when {
        item.backdropImageTags.isNotEmpty() ->
            imageUrl(item.artworkItemId ?: item.id, "Backdrop", widthPx, heightPx, item.backdropImageTags.first(), 0)
        item.parentBackdropItemId != null ->
            imageUrl(item.parentBackdropItemId, "Backdrop", widthPx, heightPx, index = 0)
        else -> null
    }

    fun personUrl(person: Person, widthPx: Int, heightPx: Int): String? =
        person.primaryImageTag?.let { imageUrl(person.id, "Primary", widthPx, heightPx, it) }

    // ---------- Plomberie HTTP ----------

    private suspend inline fun <reified T> get(path: String, vararg params: Pair<String, Any?>, with: OkHttpClient = http): T =
        withContext(Dispatchers.IO) {
            val url = "$baseUrl$path".toHttpUrl().newBuilder().apply {
                params.forEach { (key, value) -> if (value != null) addQueryParameter(key, value.toString()) }
            }.build()
            val request = Request.Builder().url(url).header("Authorization", authHeader()).build()
            with.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Erreur serveur (${response.code})")
                json.decodeFromString<T>(response.body!!.string())
            }
        }

    private fun fireAndForget(path: String, body: String?, done: CompletableDeferred<Unit>? = null) {
        reports.trySend(Report("$baseUrl$path", authHeader(), body ?: "", done))
    }

    companion object {
        private const val FIELDS = "Overview,Genres"

        fun normalizeServerUrl(input: String): String {
            var url = input.trim().trimEnd('/')
            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
            return url
        }
    }
}
