package fr.thomas.jellyfintv.ui.series

import fr.thomas.jellyfintv.ui.components.CriticScore
import fr.thomas.jellyfintv.ui.components.TitleLogo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.CenteredMessage
import fr.thomas.jellyfintv.ui.components.ItemActionsHost
import fr.thomas.jellyfintv.ui.components.PivotScroll
import kotlinx.coroutines.Job
import fr.thomas.jellyfintv.ui.components.CinematicBackdrop
import fr.thomas.jellyfintv.ui.theme.Background
import fr.thomas.jellyfintv.ui.theme.PrismeDisplay
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class SeriesViewModel(handle: SavedStateHandle) : ViewModel() {
    private val client = Graph.client
    val seriesId: String = checkNotNull(handle["id"])

    var series by mutableStateOf<Item?>(null)
        private set
    var seasons by mutableStateOf<List<Item>>(emptyList())
        private set
    var selectedSeasonId by mutableStateOf<String?>(null)
        private set
    var episodes by mutableStateOf<List<Item>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Épisode sur lequel placer le focus à l'ouverture : le prochain à regarder. */
    var pendingFocusEpisodeId by mutableStateOf<String?>(null)

    private val cache = mutableMapOf<String, List<Item>>()
    private var seasonJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            try {
                coroutineScope {
                    val s = async { client.item(seriesId) }
                    val ss = async { client.seasons(seriesId) }
                    val next = async { runCatching { client.nextUp(seriesId).firstOrNull() }.getOrNull() }
                    series = s.await()
                    seasons = ss.await()
                    val nextEpisode = next.await()
                    pendingFocusEpisodeId = nextEpisode?.id
                    val startSeason = nextEpisode?.seasonId?.takeIf { id -> seasons.any { it.id == id } }
                        ?: seasons.firstOrNull()?.id
                    if (startSeason != null) selectSeason(startSeason)
                }
                error = null
                preloadSeasons()
            } catch (e: Exception) {
                error = e.message ?: "Impossible de charger la série"
            }
        }
    }

    /** Préchargement des autres saisons : passer de l'une à l'autre devient instantané. */
    private fun preloadSeasons() = seasons.forEach { season ->
        if (season.id !in cache) viewModelScope.launch {
            runCatching { cache[season.id] = client.episodes(seriesId, season.id) }
        }
    }

    fun selectSeason(seasonId: String) {
        if (selectedSeasonId == seasonId && episodes.isNotEmpty()) return
        selectedSeasonId = seasonId
        cache[seasonId]?.let {
            episodes = it
            return
        }
        loadSeason(seasonId)
    }

    private fun loadSeason(seasonId: String) {
        seasonJob?.cancel()
        seasonJob = viewModelScope.launch {
            runCatching { client.episodes(seriesId, seasonId) }.onSuccess { list ->
                cache[seasonId] = list
                if (selectedSeasonId == seasonId) episodes = list
            }
        }
    }

    /** Retour du lecteur : focus sur le dernier épisode lu, même après plusieurs enchaînés ou un changement de saison. */
    fun onResumed() {
        val played = client.lastPlayedEpisode?.takeIf { it.seriesId == seriesId } ?: return
        client.lastPlayedEpisode = null
        val seasonId = played.seasonId ?: selectedSeasonId ?: return
        if (seasons.isEmpty()) return // Première ouverture : load() choisit déjà l'épisode.
        pendingFocusEpisodeId = played.id
        selectedSeasonId = seasonId
        cache[seasonId]?.let { episodes = it }
        refreshEpisodes()
        // Un enchaînement peut traverser plusieurs saisons : leur progression en mémoire est périmée.
        cache.keys.retainAll(setOf(seasonId))
        preloadSeasons()
    }

    /** La liste reste affichée pendant la mise à jour de « Vu » et de la progression : le focus ne bouge pas. */
    fun refreshEpisodes() { selectedSeasonId?.let(::loadSeason) }
}

/**
 * Toute la série sur un seul écran : saisons à gauche (le focus suffit à changer de saison),
 * épisodes à droite, focus placé directement sur le prochain épisode à regarder.
 */
@Composable
fun SeriesScreen(navigator: Navigator, vm: SeriesViewModel = viewModel()) {
    LifecycleResumeEffect(Unit) {
        vm.onResumed()
        onPauseOrDispose { }
    }
    val series = vm.series
    if (series == null) {
        if (vm.error != null) CenteredMessage(vm.error!!, "Réessayer") { vm.load() } else CenteredMessage("Chargement…")
        return
    }
    ItemActionsHost(navigator, onChanged = { vm.refreshEpisodes() }) { showActions ->
        Box(Modifier.fillMaxSize()) {
            CinematicBackdrop(series, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Background.copy(alpha = 0.64f)))

            Row(Modifier.fillMaxSize().padding(start = 48.dp, top = 36.dp, end = 32.dp)) {
                // Colonne de gauche : titre + saisons
                Column(Modifier.width(300.dp).fillMaxHeight()) {
                    // Logo de la série quand Jellyfin en a un, comme sur l'accueil ; sinon son nom.
                    TitleLogo(series, series.name, PrismeDisplay, scale = 0.78f)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        series.productionYear?.let {
                            Text(it.toString(), style = MaterialTheme.typography.bodyMedium, color = PrismeMuted)
                        }
                        CriticScore(series)
                    }
                    LazyColumn(
                        modifier = Modifier.padding(top = 24.dp).focusRestorer(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(vm.seasons, key = { _, it -> it.id }) { _, season ->
                            SeasonItem(
                                season = season,
                                selected = season.id == vm.selectedSeasonId,
                                onFocused = { vm.selectSeason(season.id) },
                            )
                        }
                    }
                }

                // Colonne de droite : épisodes
                Box(Modifier.weight(1f).padding(start = 32.dp)) {
                    // Une liste par saison : focusRestorer retient la carte quittée et fait planter l'appli
                    // (« Release should only be called once ») si ses éléments sont remplacés entre-temps.
                    key(vm.episodes.firstOrNull()?.seasonId) {
                        EpisodeList(
                            episodes = vm.episodes,
                            pendingFocusId = vm.pendingFocusEpisodeId,
                            onFocusConsumed = { vm.pendingFocusEpisodeId = null },
                            onPlay = { navigator.play(it.id, it.resumePositionMs) },
                            onLongClick = showActions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonItem(season: Item, selected: Boolean, onFocused: () -> Unit) {
    Surface(
        onClick = onFocused,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(season.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

@Composable
private fun EpisodeList(
    episodes: List<Item>,
    pendingFocusId: String?,
    onFocusConsumed: () -> Unit,
    onPlay: (Item) -> Unit,
    onLongClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    // Se placer sur l'épisode visé ; une simple mise à jour ne fait pas défiler.
    LaunchedEffect(episodes, pendingFocusId) {
        val target = episodes.indexOfFirst { it.id == pendingFocusId }
        if (target >= 0) listState.scrollToItem(target)
    }

    PivotScroll(fraction = 0.3f) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxHeight().focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            // La marge haute laisse la place au contour de focus du premier épisode.
            contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
        ) {
            itemsIndexed(episodes, key = { _, it -> it.id }) { _, episode ->
                val requester = remember { FocusRequester() }
                if (episode.id == pendingFocusId) {
                    LaunchedEffect(Unit) {
                        runCatching { requester.requestFocus() }
                        onFocusConsumed()
                    }
                }
                EpisodeRow(
                    episode = episode,
                    onClick = { onPlay(episode) },
                    onLongClick = { onLongClick(episode) },
                    modifier = Modifier.focusRequester(requester),
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: Item, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val thumb = remember(episode.id) {
        with(density) { Graph.client.landscapeUrl(episode, 224.dp.roundToPx(), 126.dp.roundToPx()) }
    }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = PrismeSurface.copy(alpha = 0.90f),
            contentColor = Color.White,
            focusedContainerColor = PrismeSurface,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, PrismeFocus))),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(224.dp, 126.dp).clip(RoundedCornerShape(6.dp)).background(PrismeSurface)) {
                AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                val percent = episode.userData?.playedPercentage
                if (percent != null && percent > 0 && episode.userData?.played != true) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth((percent / 100.0).toFloat().coerceIn(0.03f, 1f))
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Column(Modifier.padding(start = 20.dp).weight(1f)) {
                val label = listOfNotNull(episode.indexNumber?.let { "Épisode $it" }, if (episode.userData?.played == true) "Vu" else null)
                    .joinToString(" · ")
                Text(label, style = MaterialTheme.typography.labelMedium, color = PrismeMuted)
                Text(episode.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                episode.overview?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
