package fr.thomas.jellyfintv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.alphabetical
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.catalogLibraries
import fr.thomas.jellyfintv.data.groupUncollectedMovies
import fr.thomas.jellyfintv.data.youthLibraries
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.CardShape
import fr.thomas.jellyfintv.data.GridDensity
import fr.thomas.jellyfintv.ui.components.CenteredMessage
import fr.thomas.jellyfintv.ui.components.ItemActionsHost
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.components.PosterCard
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

class LibraryViewModel(private val catalog: Catalog) : ViewModel() {
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var letters by mutableStateOf<List<Pair<Char, String>>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var focusedItemId: String? = null
    /** Position de la dernière carte focalisée : la voisine prend le relais si elle disparaît (favori retiré). */
    var focusedIndex = 0
    private var job: Job? = null

    /** Réglage « Regrouper les sagas » utilisé au dernier chargement. */
    var grouped = Graph.session.groupCollections
        private set

    init {
        load()
    }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            try {
                grouped = Graph.session.groupCollections
                val favorites = catalog.id == Catalog.Favorites.id
                val collapse = grouped && catalog.showsMovies && !favorites
                val all = if (favorites) Graph.client.favorites(null, "Movie,Series", limit = null) else {
                    val views = Graph.client.views()
                    val roots = catalogLibraries(catalog, views, youthLibraries(views, Graph.session.youthLibraryIds))
                    coroutineScope {
                        roots.map { root -> async { Graph.client.allOfType(catalog.typesIn(root), root.id, collapse) } }
                            .awaitAll().flatten().distinctBy { it.id }
                    }
                }
                val ordered = withContext(Dispatchers.Default) {
                    alphabetical(if (collapse) groupUncollectedMovies(all) else all)
                }
                items = ordered.items
                letters = ordered.letters
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Impossible de charger la bibliothèque"
            } finally {
                loading = false
            }
        }
    }
}

@Composable
fun LibraryScreen(navigator: Navigator, catalog: Catalog) {
    val vm: LibraryViewModel = viewModel(key = "library-${catalog.id}") { LibraryViewModel(catalog) }

    when {
        vm.items.isEmpty() && vm.loading -> { CenteredMessage("Chargement…"); return }
        vm.items.isEmpty() && vm.error != null -> { CenteredMessage(vm.error!!, "Réessayer") { vm.load() }; return }
        vm.items.isEmpty() && catalog.id == Catalog.Favorites.id -> {
            CenteredMessage("Aucun favori pour l'instant. Appui long sur un film ou une série, puis « Ajouter aux favoris ».",
                "Retour à l'accueil") { navigator.openHome() }
            return
        }
        vm.items.isEmpty() -> { CenteredMessage("Aucun élément", "Revenir") { navigator.back() }; return }
    }

    val gridState = rememberLazyGridState()
    var density by remember { mutableStateOf(Graph.session.gridDensity) }
    val cardShape = when (density) {
        GridDensity.Standard -> CardShape.Poster
        GridDensity.Compact -> CardShape.CompactPoster
        GridDensity.Dense -> CardShape.DensePoster
    }
    val scope = rememberCoroutineScope()
    var focusTarget by remember { mutableStateOf<String?>(vm.focusedItemId ?: vm.items.first().id) }
    var focusRequestToken by remember { mutableIntStateOf(0) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    LifecycleResumeEffect(Unit) {
        // Le réglage a changé depuis le dernier affichage : on recharge la grille.
        // Les favoris changent ailleurs (accueil, téléphone, Web) : relus à chaque affichage, l'ancienne grille reste visible.
        if (vm.grouped != Graph.session.groupCollections || catalog.id == Catalog.Favorites.id) vm.load()
        density = Graph.session.gridDensity
        focusTarget = vm.focusedItemId?.takeIf { id -> vm.items.any { it.id == id } } ?: vm.items.first().id
        focusRequestToken++
        onPauseOrDispose { previewJob?.cancel() }
    }
    LaunchedEffect(vm.items) {
        // La carte focalisée a disparu (retirée des favoris, marquée vue…) : sa voisine prend le focus.
        val id = vm.focusedItemId ?: return@LaunchedEffect
        if (vm.items.none { it.id == id }) {
            val next = vm.items[vm.focusedIndex.coerceIn(0, vm.items.lastIndex)].id
            vm.focusedItemId = next
            focusTarget = next
            focusRequestToken++
        }
    }
    LaunchedEffect(focusTarget, focusRequestToken, vm.items) {
        val target = focusTarget ?: return@LaunchedEffect
        val index = vm.items.indexOfFirst { it.id == target }
        if (index >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.key == target }) {
            gridState.scrollToItem(index)
        }
    }

    ItemActionsHost(navigator, onChanged = { vm.load() }) { showActions ->
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                Text(
                    catalog.title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 48.dp, top = 28.dp, bottom = 12.dp),
                )
                PivotScroll(fraction = 0.2f) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(cardShape.width + 8.dp),
                        modifier = Modifier.fillMaxSize()
                            // Un saut explicite prime sur la dernière affiche mémorisée.
                            .then(if (focusTarget != null) Modifier.focusProperties { enter = { FocusRequester.Default } } else Modifier)
                            .focusRestorer(),
                        contentPadding = PaddingValues(start = 48.dp, end = 24.dp, top = 12.dp, bottom = 64.dp),
                        horizontalArrangement = Arrangement.spacedBy(when (density) {
                            GridDensity.Standard -> 20.dp
                            GridDensity.Compact -> 16.dp
                            GridDensity.Dense -> 14.dp
                        }),
                        verticalArrangement = Arrangement.spacedBy(if (density == GridDensity.Standard) 24.dp else 18.dp),
                    ) {
                        items(vm.items, key = { it.id }) { item ->
                            PosterCard(
                                item = item,
                                shape = cardShape,
                                onClick = { navigator.open(item) },
                                onLongClick = { showActions(item) },
                                onFocused = {
                                    vm.focusedItemId = item.id
                                    vm.focusedIndex = vm.items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                    if (focusTarget == item.id) focusTarget = null
                                },
                                requestFocus = focusTarget == item.id,
                                focusRequestToken = focusRequestToken,
                            )
                        }
                    }
                }
            }

            // Barre alphabétique : survoler une lettre fait défiler la grille, OK y place le focus.
            AlphabetBar(
                letters = vm.letters,
                onHover = { itemId ->
                    previewJob?.cancel()
                    previewJob = scope.launch {
                        val index = vm.items.indexOfFirst { it.id == itemId }
                        if (index >= 0) gridState.scrollToItem(index)
                    }
                },
                onSelect = { itemId ->
                    previewJob?.cancel()
                    focusTarget = itemId
                    focusRequestToken++
                },
            )
        }
    }
}

@Composable
private fun AlphabetBar(
    letters: List<Pair<Char, String>>,
    onHover: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxHeight()
            .width(56.dp)
            .focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(vertical = 24.dp),
    ) {
        items(letters, key = { it.first }) { (letter, itemId) ->
            Surface(
                onClick = { onSelect(itemId) },
                modifier = Modifier
                    .size(36.dp)
                    .onFocusChanged { if (it.isFocused) onHover(itemId) },
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = Color.White.copy(alpha = 0.6f),
                    focusedContainerColor = Color.White,
                    focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(letter.toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
