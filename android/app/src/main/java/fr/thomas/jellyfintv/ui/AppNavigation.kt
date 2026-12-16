package fr.thomas.jellyfintv.ui

import android.app.Activity

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.ui.collection.CollectionScreen
import fr.thomas.jellyfintv.ui.login.LoginScreen
import fr.thomas.jellyfintv.ui.main.MainScreen
import fr.thomas.jellyfintv.ui.main.MainViewModel
import fr.thomas.jellyfintv.ui.main.PrismeLayout
import fr.thomas.jellyfintv.ui.main.Section
import fr.thomas.jellyfintv.ui.library.LibraryScreen
import fr.thomas.jellyfintv.ui.movie.MovieScreen
import fr.thomas.jellyfintv.ui.player.PlayerScreen
import fr.thomas.jellyfintv.ui.series.SeriesScreen

/** Actions de navigation partagées par tous les écrans. */
class Navigator(
    val play: (itemId: String, startMs: Long) -> Unit,
    val openSeries: (seriesId: String) -> Unit,
    val logout: () -> Unit,
    val openMovie: (Item) -> Unit,
    val openSection: (Section) -> Unit,
    val browse: (Catalog) -> Unit,
    val back: () -> Unit,
    val openCollection: (Item) -> Unit = {},
    /** Première catégorie de la barre latérale, où Retour ramène avant de quitter. */
    val home: () -> Section? = { null },
) {
    fun isHome(catalog: Catalog) = home()?.catalog?.id == catalog.id

    fun openHome() { home()?.let(openSection) }

    /** Le film ouvre sa fiche ; un épisode reste directement lisible. */
    fun open(item: Item) {
        when {
            item.type == "Movie" -> openMovie(item)
            item.isCollection -> openCollection(item)
            item.isSeries -> openSeries(item.id)
            item.type == "Season" && item.seriesId != null -> openSeries(item.seriesId)
            item.isPlayable -> play(item.id, item.resumePositionMs)
        }
    }
}

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val activity = LocalContext.current as? Activity
    val main: MainViewModel = viewModel()
    val navigator = Navigator(
        play = { id, start -> nav.navigate("player/$id?startMs=$start") { launchSingleTop = true } },
        openSeries = { id -> nav.navigate("series/$id") },
        openMovie = { item ->
            Graph.client.rememberItem(item)
            val catalog = main.section.catalog
            // Une recommandation ouvre une autre fiche et garde la précédente dans la pile.
            nav.navigate("movie/${item.id}" + (catalog?.let { "?catalog=${it.id}" } ?: ""))
        },
        openSection = { section ->
            main.select(section)
            if (nav.currentDestination?.route != "main") nav.popBackStack("main", false)
        },
        openCollection = { item ->
            Graph.client.rememberItem(item)
            val catalog = main.section.catalog ?: Catalog.Movies
            nav.navigate("collection/${item.id}?catalog=${catalog.id}") { launchSingleTop = true }
        },
        browse = { catalog -> nav.navigate("library/${catalog.id}") { launchSingleTop = true } },
        back = { if (!nav.popBackStack()) activity?.finish() },
        home = { main.home },
        logout = {
            Graph.client.logout()
            main.selectHome()
            nav.navigate("login") { popUpTo(nav.graph.id) { inclusive = true } }
        },
    )

    NavHost(
        navController = nav,
        startDestination = if (Graph.session.isLoggedIn) "main" else "login",
        // Transitions courtes : l'animation par défaut (700 ms) donne une impression de lenteur.
        enterTransition = { fadeIn(tween(150)) },
        exitTransition = { fadeOut(tween(150)) },
    ) {
        composable("login") {
            LoginScreen(onLoggedIn = { nav.navigate("main") { popUpTo(nav.graph.id) { inclusive = true } } })
        }
        composable("main") {
            MainScreen(navigator, main)
        }
        composable("movie/{id}?catalog={catalog}", arguments = listOf(
            navArgument("catalog") { type = NavType.StringType; nullable = true; defaultValue = null },
        )) {
            PrismeLayout(navigator, main.section, main.sections) { MovieScreen(navigator) }
        }
        composable("collection/{id}?catalog={catalog}", arguments = listOf(
            navArgument("catalog") { type = NavType.StringType; defaultValue = Catalog.Movies.id },
        )) {
            PrismeLayout(navigator, main.section, main.sections) { CollectionScreen(navigator) }
        }
        composable("library/{catalog}") { entry ->
            val catalog = Graph.categories.find(entry.arguments?.getString("catalog")) ?: Catalog.Movies
            PrismeLayout(navigator, main.section, main.sections) { LibraryScreen(navigator, catalog) }
        }
        composable("series/{id}") {
            SeriesScreen(navigator)
        }
        composable(
            "player/{id}?startMs={startMs}",
            arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("startMs") { type = NavType.LongType; defaultValue = 0L },
            ),
        ) { entry ->
            PlayerScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                startMs = entry.arguments?.getLong("startMs") ?: 0L,
                onBack = navigator.back,
            )
        }
    }
}
