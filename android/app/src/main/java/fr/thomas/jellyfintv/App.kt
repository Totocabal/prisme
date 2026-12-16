package fr.thomas.jellyfintv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import fr.thomas.jellyfintv.data.CategoryRepository
import fr.thomas.jellyfintv.data.JellyfinClient
import fr.thomas.jellyfintv.data.SessionStore
import fr.thomas.jellyfintv.data.PlaybackPreferences
import fr.thomas.jellyfintv.data.RecommendationEngine

/** Point d'accès unique aux services de l'appli. */
object Graph {
    lateinit var session: SessionStore
        private set
    lateinit var client: JellyfinClient
        private set
    lateinit var playbackPreferences: PlaybackPreferences
        private set
    lateinit var recommendations: RecommendationEngine
        private set
    lateinit var categories: CategoryRepository
        private set

    fun init(app: Application) {
        session = SessionStore(app)
        client = JellyfinClient(session)
        playbackPreferences = PlaybackPreferences.create(app, session)
        recommendations = RecommendationEngine(session, client)
        categories = CategoryRepository(client, session)
    }
}

class App : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }

    /** Cache d'images généreux : les affiches déjà vues s'affichent instantanément. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(300L * 1024 * 1024)
                .build()
        }
        // Les URLs contiennent le « tag » de l'image : elles ne changent jamais de contenu.
        .respectCacheHeaders(false)
        .crossfade(120)
        .build()
}
