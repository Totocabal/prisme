package fr.thomas.jellyfintv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.youthLibraries
import fr.thomas.jellyfintv.data.SubtitleStyle
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.FixedButtonScale
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.home.HomeScrollPosition
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import fr.thomas.jellyfintv.data.GridDensity
import fr.thomas.jellyfintv.ui.player.SubtitleStyleDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SettingsViewModel : ViewModel() {
    /** Faux quand le serveur a le plugin : Jeunesse se règle alors dans Administration > Prisme > Catégories. */
    var youthEditable by mutableStateOf(false)
        private set
    var libraries by mutableStateOf<List<Item>>(emptyList())
        private set
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var focusedId: String? = null
    var scrollPosition = HomeScrollPosition()
    var subtitleStyle by mutableStateOf(Graph.playbackPreferences.subtitleStyle())
        private set
    var subtitleDialogVisible by mutableStateOf(false)
        private set
    var subtitleFocusKey = "size-${subtitleStyle.sizePercent}"
    var groupCollections by mutableStateOf(Graph.session.groupCollections)
        private set

    /** Le réglage n'a de sens que si le serveur a le plugin Prisme et une clé Gemini. */
    var recommendationsSupported by mutableStateOf(false)
        private set
    var geminiEnabled by mutableStateOf(Graph.session.geminiEnabled)
        private set
    var gridDensity by mutableStateOf(Graph.session.gridDensity)
        private set

    fun selectGridDensity(value: GridDensity) {
        gridDensity = value
        Graph.session.gridDensity = value
    }

    var autoPlayNext by mutableStateOf(Graph.session.autoPlayNext)
        private set

    fun toggleAutoPlayNext() {
        autoPlayNext = !autoPlayNext
        Graph.session.autoPlayNext = autoPlayNext
    }

    fun toggleGemini() {
        geminiEnabled = !geminiEnabled
        Graph.session.geminiEnabled = geminiEnabled
    }

    fun toggleGroupCollections() {
        groupCollections = !groupCollections
        Graph.session.groupCollections = groupCollections
    }

    fun openSubtitleStyle() {
        subtitleStyle = Graph.playbackPreferences.subtitleStyle()
        subtitleDialogVisible = true
    }

    fun closeSubtitleStyle() { subtitleDialogVisible = false }

    fun updateSubtitleStyle(value: SubtitleStyle) {
        subtitleStyle = value.validated()
        Graph.playbackPreferences.saveSubtitleStyle(subtitleStyle)
    }

    init { load() }

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                // Avec le plugin, Jeunesse est une catégorie réglée dans l'administration : plus de choix local.
                youthEditable = Graph.client.prismeCategories() == null
                libraries = if (!youthEditable) emptyList()
                else Graph.client.views().filter { it.collectionType in listOf("movies", "tvshows", "mixed", "", null) }
                selectedIds = youthLibraries(libraries, Graph.session.youthLibraryIds)
                recommendationsSupported = Graph.recommendations.supported()
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Impossible de charger les bibliothèques"
            } finally { loading = false }
        }
    }

    fun toggle(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        Graph.session.saveYouthLibraries(selectedIds)
    }
}

@Composable
fun SettingsScreen(navigator: Navigator, vm: SettingsViewModel = viewModel()) {
    val state = rememberLazyListState(vm.scrollPosition.index, vm.scrollPosition.offset)
    val requester = remember { FocusRequester() }
    val first = vm.focusedId?.takeIf { id ->
        id in setOf("logout", "subtitle-style", "group-collections", "autoplay-next") ||
            (id == "gemini" && vm.recommendationsSupported) ||
            GridDensity.entries.any { id == "grid-${it.name}" } || vm.libraries.any { it.id == id }
    }
        ?: "subtitle-style"
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(vm.loading) {
        if (!vm.loading && !requested) { requester.requestFocus(); requested = true }
    }
    LaunchedEffect(state) {
        snapshotFlow { HomeScrollPosition(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
            .collect { vm.scrollPosition = it }
    }
    PivotScroll(0.25f) {
        LazyColumn(
            state = state, modifier = Modifier.fillMaxSize().focusRestorer(),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Réglages", style = MaterialTheme.typography.headlineSmall)
                    // Lu dans le paquet installé : le numéro suit chaque version sans retouche.
                    val context = LocalContext.current
                    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }
                    Text(listOfNotNull("Prisme", version).joinToString(" · "), color = Color.White.copy(alpha = 0.5f))
                    Text("Serveur : ${Graph.session.serverUrl}", color = Color.White.copy(alpha = 0.7f))
                    Text("Utilisateur : ${Graph.session.userName}", color = Color.White.copy(alpha = 0.7f))
                    Button(
                        onClick = vm::openSubtitleStyle,
                        modifier = Modifier.padding(top = 12.dp)
                            .then(if (first == "subtitle-style") Modifier.focusRequester(requester) else Modifier)
                            .onFocusChanged { if (it.isFocused) vm.focusedId = "subtitle-style" },
                        scale = FixedButtonScale,
                    ) {
                        Icon(PrismeIcons.Appearance, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Apparence des sous-titres")
                    }
                    Text("Les langues choisies dans le lecteur sont mémorisées par film ou série.",
                        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = vm::toggleAutoPlayNext,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                            .semantics { selected = vm.autoPlayNext }
                            .then(if (first == "autoplay-next") Modifier.focusRequester(requester) else Modifier)
                            .onFocusChanged { if (it.isFocused) vm.focusedId = "autoplay-next" },
                        colors = ButtonDefaults.colors(containerColor = PrismeSurface, contentColor = Color.White),
                        scale = FixedButtonScale,
                    ) { SelectionLabel("Enchaîner les épisodes", vm.autoPlayNext) }
                    Text("L'épisode suivant est proposé sur les dernières secondes, puis démarre à la fin.",
                        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                    if (vm.recommendationsSupported) {
                        Text("Recommandations", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp))
                        Button(
                            onClick = vm::toggleGemini,
                            modifier = Modifier.fillMaxWidth()
                                .semantics { selected = vm.geminiEnabled }
                                .then(if (first == "gemini") Modifier.focusRequester(requester) else Modifier)
                                .onFocusChanged { if (it.isFocused) vm.focusedId = "gemini" },
                            colors = ButtonDefaults.colors(containerColor = PrismeSurface, contentColor = Color.White),
                            scale = FixedButtonScale,
                        ) { SelectionLabel("Recommandations Gemini", vm.geminiEnabled) }
                        Text("« Pour toi » sur l'accueil et « Dans le même esprit » sur les fiches. Le serveur envoie tes titres et ton historique à Gemini.",
                            color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("Densité de la grille", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GridDensity.entries.forEach { density ->
                            val id = "grid-${density.name}"
                            val isSelected = vm.gridDensity == density
                            Button(
                                onClick = { vm.selectGridDensity(density) },
                                modifier = Modifier.semantics { selected = isSelected }
                                    .then(if (first == id) Modifier.focusRequester(requester) else Modifier)
                                    .onFocusChanged { if (it.isFocused) vm.focusedId = id },
                                colors = ButtonDefaults.colors(containerColor = PrismeSurface, contentColor = Color.White),
                                scale = FixedButtonScale,
                            ) { SelectionLabel(density.label, isSelected) }
                        }
                    }
                    Text("Sur « Tout voir », des affiches plus petites libèrent de la place pour plus de titres.",
                        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                    Text("Sagas", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp))
                    Button(
                        onClick = vm::toggleGroupCollections,
                        modifier = Modifier.fillMaxWidth()
                            .semantics { selected = vm.groupCollections }
                            .then(if (first == "group-collections") Modifier.focusRequester(requester) else Modifier)
                            .onFocusChanged { if (it.isFocused) vm.focusedId = "group-collections" },
                        colors = ButtonDefaults.colors(containerColor = PrismeSurface, contentColor = Color.White),
                        scale = FixedButtonScale,
                    ) { SelectionLabel("Regrouper les sagas", vm.groupCollections) }
                    Text("Les films d'une même saga apparaissent sous une seule carte dans les catégories de films. " +
                        "Activé par défaut. Utilise les collections et les métadonnées de saga de Jellyfin. " +
                        "La reprise et la recherche donnent toujours accès à chaque film.",
                        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                    if (vm.youthEditable) {
                        Text("Bibliothèques Jeunesse", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp))
                        Text("Sélectionne les bibliothèques à afficher dans Jeunesse.", color = Color.White.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    if (vm.loading) Text("Chargement…", color = Color.White.copy(alpha = 0.5f))
                }
            }
            items(vm.libraries, key = { it.id }) { library ->
                val isSelected = library.id in vm.selectedIds
                Button(
                    onClick = { vm.toggle(library.id) },
                    modifier = Modifier.fillMaxWidth()
                        .semantics { selected = isSelected }
                        .then(if (first == library.id) Modifier.focusRequester(requester) else Modifier)
                        .onFocusChanged { if (it.isFocused) vm.focusedId = library.id },
                    colors = ButtonDefaults.colors(containerColor = PrismeSurface, contentColor = Color.White),
                    scale = FixedButtonScale,
                ) {
                    SelectionLabel(library.name, isSelected)
                }
            }
            if (vm.error != null) item(key = "error") {
                Column {
                    Text(vm.error!!, color = Color(0xFFFFB4AB))
                    Button(
                        onClick = { vm.load() },
                        modifier = if (first == "retry") Modifier.focusRequester(requester) else Modifier,
                        scale = FixedButtonScale,
                    ) { Text("Réessayer") }
                }
            }
            item(key = "logout") {
                Button(
                    onClick = navigator.logout,
                    modifier = Modifier.padding(top = 16.dp)
                        .then(if (first == "logout") Modifier.focusRequester(requester) else Modifier)
                        .onFocusChanged { if (it.isFocused) vm.focusedId = "logout" },
                    scale = FixedButtonScale,
                ) { Text("Se déconnecter") }
            }
        }
    }
    if (vm.subtitleDialogVisible) SubtitleStyleDialog(
        style = vm.subtitleStyle, onChange = vm::updateSubtitleStyle, onDismiss = vm::closeSubtitleStyle,
        initialFocusKey = vm.subtitleFocusKey, onFocused = { vm.subtitleFocusKey = it },
    )
}

@Composable
private fun SelectionLabel(label: String, isSelected: Boolean) {
    Icon(if (isSelected) PrismeIcons.Check else PrismeIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.size(8.dp))
    Text(label)
}
