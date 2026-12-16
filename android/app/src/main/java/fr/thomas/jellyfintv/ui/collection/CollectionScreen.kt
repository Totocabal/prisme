package fr.thomas.jellyfintv.ui.collection

import fr.thomas.jellyfintv.ui.components.TitleLogo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.catalogLibraries
import fr.thomas.jellyfintv.data.metadataCollection
import fr.thomas.jellyfintv.data.metadataCollectionId
import fr.thomas.jellyfintv.data.youthLibraries
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.CardShape
import fr.thomas.jellyfintv.ui.components.CenteredMessage
import fr.thomas.jellyfintv.ui.components.CinematicBackdrop
import fr.thomas.jellyfintv.ui.components.ItemActionsHost
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.components.PosterCard
import fr.thomas.jellyfintv.ui.theme.PrismeDisplay
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Index du film sur lequel placer le focus : le premier non vu, sinon le premier. */
fun nextToWatchIndex(movies: List<Item>): Int =
    movies.indexOfFirst { it.userData?.played != true }.takeIf { it >= 0 } ?: 0

class CollectionViewModel(handle: SavedStateHandle) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    private val metadataId = metadataCollectionId(id)
    private val catalog = Graph.categories.find(handle.get<String>("catalog")) ?: Catalog.Movies
    var collection by mutableStateOf(Graph.client.cachedItem(id))
        private set
    var movies by mutableStateOf<List<Item>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Dernier film focalisé ; null tant que l'utilisateur n'a rien choisi. */
    var focusedId: String? = null
    private var job: Job? = null

    init { refresh() }

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            try {
                coroutineScope {
                    val details = if (metadataId == null) async { Graph.client.item(id) } else null
                    val views = Graph.client.views()
                    val roots = catalogLibraries(catalog, views, youthLibraries(views, Graph.session.youthLibraryIds))
                        .map { it.id }.toSet()
                    if (metadataId == null) {
                        movies = Graph.client.collectionItems(id, roots)
                        collection = details?.await()
                    } else {
                        movies = Graph.client.metadataCollectionItems(metadataId, roots)
                        collection = metadataCollection(metadataId, movies) ?: collection
                    }
                }
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Impossible de charger la saga"
            } finally { loading = false }
        }
    }

    fun focusIndex(): Int =
        movies.indexOfFirst { it.id == focusedId }.takeIf { it >= 0 } ?: nextToWatchIndex(movies)
}

/**
 * Une saga : ses films dans l'ordre de sortie, focus placé sur le prochain à regarder.
 * OK ouvre la fiche du film, comme partout ailleurs.
 */
@Composable
fun CollectionScreen(navigator: Navigator, vm: CollectionViewModel = viewModel()) {
    val collection = vm.collection
    if (vm.movies.isEmpty()) {
        when {
            vm.loading -> CenteredMessage("Chargement…")
            vm.error != null -> CenteredMessage(vm.error!!, "Réessayer") { vm.refresh() }
            else -> CenteredMessage("Cette saga est vide", "Revenir") { navigator.back() }
        }
        return
    }

    val rowState = rememberLazyListState(initialFirstVisibleItemIndex = (vm.focusIndex() - 1).coerceAtLeast(0))
    var focusTarget by remember { mutableStateOf<Int?>(vm.focusIndex()) }
    var focusRequestToken by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        // Retour depuis une fiche ou une lecture : état « vu » à jour, focus restauré.
        if (!vm.loading) vm.refresh()
        focusTarget = vm.focusIndex()
        focusRequestToken++
        onPauseOrDispose { }
    }
    LaunchedEffect(vm.movies) { focusTarget = vm.focusIndex(); focusRequestToken++ }

    val seen = vm.movies.count { it.userData?.played == true }

    ItemActionsHost(navigator, onChanged = { vm.refresh() }) { showActions ->
        Box(Modifier.fillMaxSize()) {
            val backdrop = collection?.takeIf { it.backdropImageTags.isNotEmpty() || it.parentBackdropItemId != null }
                ?: vm.movies.first()
            CinematicBackdrop(backdrop, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().padding(top = 40.dp), verticalArrangement = Arrangement.Bottom) {
                Column(Modifier.padding(start = 32.dp, end = 32.dp).fillMaxWidth(0.7f)) {
                    Text("Saga", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.5f))
                    Spacer(Modifier.height(8.dp))
                    val saga = collection
                    if (saga != null) {
                        // Logo de la saga, sinon celui de son premier film, comme sur mobile.
                        TitleLogo(saga, saga.name, PrismeDisplay, scale = 0.8f, firstFilmId = vm.movies.firstOrNull()?.id)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${vm.movies.size} film${if (vm.movies.size > 1) "s" else ""} · Ordre de sortie · $seen vu${if (seen > 1) "s" else ""}",
                        style = MaterialTheme.typography.bodyMedium, color = PrismeMuted,
                    )
                    collection?.overview?.trim()?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f),
                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                PivotScroll(fraction = 0.04f) {
                    LazyRow(
                        state = rowState,
                        modifier = Modifier.focusRestorer(),
                        contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 40.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        itemsIndexed(vm.movies, key = { _, it -> it.id }) { index, movie ->
                            PosterCard(
                                item = movie,
                                shape = CardShape.Poster,
                                onClick = { navigator.open(movie) },
                                onLongClick = { showActions(movie) },
                                onFocused = { vm.focusedId = movie.id; focusTarget = null },
                                requestFocus = focusTarget == index,
                                focusRequestToken = focusRequestToken,
                            )
                        }
                    }
                }
            }
        }
    }
}
