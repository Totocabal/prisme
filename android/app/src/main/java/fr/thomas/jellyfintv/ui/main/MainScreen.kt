package fr.thomas.jellyfintv.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.ui.theme.PrismeCategoryIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.home.HomeScreen
import fr.thomas.jellyfintv.ui.library.LibraryScreen
import fr.thomas.jellyfintv.ui.search.SearchScreen
import fr.thomas.jellyfintv.ui.settings.SettingsScreen
import fr.thomas.jellyfintv.ui.theme.PrismeIcons

/** Entrée de la barre latérale : les catégories du serveur, puis Favoris, Recherche et Réglages, toujours en bas. */
@Immutable
sealed class Section(val key: String, val label: String, val icon: ImageVector) {
    data class Category(override val catalog: Catalog) :
        Section("category|${catalog.id}", catalog.title, PrismeCategoryIcons.of(catalog.icon))
    data object Favorites : Section("favorites", "Favoris", PrismeCategoryIcons.of("favorites"))
    data object Search : Section("search", "Recherche", PrismeIcons.Search)
    data object Settings : Section("settings", "Réglages", PrismeIcons.Settings)

    open val catalog: Catalog? get() = null
}

private fun sectionsOf(categories: List<Catalog>): List<Section> =
    categories.map { Section.Category(it) } + Section.Favorites + Section.Search + Section.Settings

class MainViewModel : ViewModel() {
    // Liste gardée d'abord : le menu s'affiche sans attendre le serveur.
    var sections by mutableStateOf(sectionsOf(Graph.categories.cachedFor { it.showOnTv }))
        private set
    var section by mutableStateOf(sections.first())
        private set

    /** Première catégorie : l'accueil, où Retour ramène. */
    val home: Section get() = sections.first()

    fun select(section: Section) { this.section = section }

    fun selectHome() { section = home }

    /** Relit les catégories (réglées dans Administration > Prisme > Catégories) sans déplacer la sélection. */
    fun refresh() {
        viewModelScope.launch {
            val visible = try {
                Graph.categories.visible { it.showOnTv }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            val next = sectionsOf(visible.ifEmpty { Graph.categories.cachedFor { it.showOnTv } })
            if (next == sections) return@launch
            sections = next
            section = next.firstOrNull { it.key == section.key } ?: next.first()
        }
    }
}

@Composable
fun MainScreen(navigator: Navigator, vm: MainViewModel) {
    LaunchedEffect(Unit) { vm.refresh() }
    BackHandler(enabled = vm.section != vm.home) { vm.selectHome() }
    PrismeLayout(navigator, vm.section, vm.sections) {
        val catalog = vm.section.catalog
        when {
            catalog != null -> key(catalog) { HomeScreen(navigator, catalog) }
            vm.section == Section.Favorites -> key(Section.Favorites) { LibraryScreen(navigator, Catalog.Favorites) }
            vm.section == Section.Search -> SearchScreen(navigator)
            else -> SettingsScreen(navigator)
        }
    }
}
