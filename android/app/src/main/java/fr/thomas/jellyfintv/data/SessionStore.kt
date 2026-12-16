package fr.thomas.jellyfintv.data

import android.content.Context
import java.util.UUID

enum class GridDensity(val label: String) {
    Standard("Standard"), Compact("Compacte"), Dense("Dense"),
}

/** Garde l'adresse du serveur et le jeton de connexion entre deux lancements. */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    val deviceId: String = prefs.getString(KEY_DEVICE, null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE, it).apply() }

    val serverUrl: String get() = prefs.getString(KEY_SERVER, "") ?: ""
    val token: String? get() = prefs.getString(KEY_TOKEN, null)
    val userId: String? get() = prefs.getString(KEY_USER_ID, null)
    val userName: String get() = prefs.getString(KEY_USER_NAME, "") ?: ""

    val isLoggedIn: Boolean get() = !token.isNullOrEmpty() && !userId.isNullOrEmpty()

    // Le choix reste propre au compte et au serveur, sans modifier la bibliothèque distante.
    private val youthKey get() = "youth|$serverUrl|$userId"
    val youthLibraryIds: Set<String>?
        get() = if (prefs.contains(youthKey)) prefs.getStringSet(youthKey, emptySet())?.toSet() else null

    fun saveYouthLibraries(ids: Set<String>) {
        prefs.edit().putStringSet(youthKey, ids.toSet()).apply()
    }

    // Dernières catégories reçues du serveur : le menu s'affiche sans attendre le réseau.
    private val categoriesKey get() = "categories|$serverUrl|$userId"
    fun cachedCategories(): String? = prefs.getString(categoriesKey, null)
    fun saveCategories(value: String) { prefs.edit().putString(categoriesKey, value).apply() }

    // Affichage local, propre au compte et au serveur ; les collections distantes restent intactes.
    private val collectionsKey get() = "collections|$serverUrl|$userId"
    var groupCollections: Boolean
        get() = prefs.getBoolean(collectionsKey, true)
        set(value) { prefs.edit().putBoolean(collectionsKey, value).apply() }

    var autoPlayNext: Boolean
        get() = prefs.getBoolean("autoplay-next|$serverUrl|$userId", true)
        set(value) { prefs.edit().putBoolean("autoplay-next|$serverUrl|$userId", value).apply() }

    var gridDensity: GridDensity
        get() = GridDensity.entries.firstOrNull { it.name == prefs.getString("grid-density", null) } ?: GridDensity.Standard
        set(value) { prefs.edit().putString("grid-density", value.name).apply() }

    /** Recommandations Gemini (« Pour toi », « Dans le même esprit ») : activées par défaut si une clé existe. */
    var geminiEnabled: Boolean
        get() = prefs.getBoolean("gemini|$serverUrl|$userId", true)
        set(value) { prefs.edit().putBoolean("gemini|$serverUrl|$userId", value).apply() }

    /** Film du jour de chaque rubrique : gardé jusqu'à minuit, même après un redémarrage. */
    fun dailyPick(scope: String): DailyPick {
        val key = "daily|$scope|$serverUrl|$userId"
        return DailyPick(prefs.getString(key, null), prefs.getInt("$key|day", 0))
    }

    fun saveDailyPick(scope: String, pick: DailyPick) {
        val key = "daily|$scope|$serverUrl|$userId"
        prefs.edit().putString(key, pick.id).putInt("$key|day", pick.day).apply()
    }

    fun save(server: String, token: String, userId: String, userName: String) {
        prefs.edit()
            .putString(KEY_SERVER, server)
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_USER_NAME, userName)
            .apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USER_ID).apply()
    }

    private companion object {
        const val KEY_DEVICE = "deviceId"
        const val KEY_SERVER = "server"
        const val KEY_TOKEN = "token"
        const val KEY_USER_ID = "userId"
        const val KEY_USER_NAME = "userName"
    }
}
