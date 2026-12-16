package fr.thomas.jellyfintv.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.CardShape
import fr.thomas.jellyfintv.ui.components.ItemActionsHost
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.components.PosterCard
import fr.thomas.jellyfintv.ui.components.TvTextField
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class SearchViewModel : ViewModel() {
    var query by mutableStateOf("")
    var focusedId: String? = null
    var results by mutableStateOf<List<Item>>(emptyList())
        private set

    init {
        // Recherche au fil de la frappe, avec un léger délai pour ne pas surcharger le serveur.
        viewModelScope.launch {
            snapshotFlow { query.trim() }
                .debounce(350)
                .distinctUntilChanged()
                .collectLatest { q ->
                    focusedId = null
                    results = if (q.length < 2) emptyList()
                    else runCatching { Graph.client.search(q) }.getOrDefault(emptyList())
                }
        }
    }
}

@Composable
fun SearchScreen(navigator: Navigator, vm: SearchViewModel = viewModel()) {
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var target by remember { mutableStateOf(vm.focusedId) }
    var focusRequestToken by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        target = vm.focusedId
        focusRequestToken++
        onPauseOrDispose { }
    }
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = vm.results.indexOfFirst { it.id == target }.coerceAtLeast(0))
    LaunchedEffect(focusRequestToken) { if (target == null) requester.requestFocus() }
    ItemActionsHost(navigator, onChanged = {}) { showActions ->
        Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
            TvTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                label = "Rechercher un film, une série, un épisode",
                fieldModifier = Modifier.focusRequester(requester),
                imeAction = ImeAction.Search,
                keyboardActions = KeyboardActions(onSearch = { focusManager.moveFocus(FocusDirection.Down) }),
                width = 640.dp,
                modifier = Modifier.padding(start = 48.dp),
                leadingIcon = PrismeIcons.Search,
            )
            if (vm.query.trim().length >= 2 && vm.results.isEmpty()) {
                Text(
                    "Aucun résultat pour l'instant",
                    color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 48.dp, top = 24.dp),
                )
            }
            PivotScroll(fraction = 0.2f) {
                LazyVerticalGrid(
                    state = grid,
                    columns = GridCells.Adaptive(CardShape.Poster.width + 8.dp),
                    modifier = Modifier.fillMaxSize().focusRestorer(),
                    contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 24.dp, bottom = 64.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    items(vm.results, key = { it.id }) { item ->
                        PosterCard(
                            item = item,
                            shape = CardShape.Poster,
                            onClick = { navigator.open(item) },
                            onLongClick = { showActions(item) },
                            onFocused = { vm.focusedId = item.id; target = null },
                            requestFocus = target == item.id,
                            focusRequestToken = focusRequestToken,
                        )
                    }
                }
            }
        }
    }
}
