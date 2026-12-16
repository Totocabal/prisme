package fr.thomas.jellyfintv.ui.movie

import fr.thomas.jellyfintv.ui.components.CriticScore
import fr.thomas.jellyfintv.ui.components.PrismeActionButton
import fr.thomas.jellyfintv.ui.components.FixedButtonScale
import fr.thomas.jellyfintv.ui.components.TitleLogo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.Person
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.CardShape
import fr.thomas.jellyfintv.ui.components.CenteredMessage
import fr.thomas.jellyfintv.ui.components.CinematicBackdrop
import fr.thomas.jellyfintv.ui.components.ItemActionsHost
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.components.PosterCard
import fr.thomas.jellyfintv.ui.components.toPresentation
import fr.thomas.jellyfintv.ui.home.HomeScrollPosition
import fr.thomas.jellyfintv.ui.theme.PrismeAccent
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import fr.thomas.jellyfintv.ui.theme.Background
import fr.thomas.jellyfintv.ui.theme.PrismeDisplay
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import fr.thomas.jellyfintv.ui.theme.PrismeRule
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MovieViewModel(handle: SavedStateHandle) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    private val catalog = Graph.categories.find(handle.get<String>("catalog"))
    var movie by mutableStateOf(Graph.client.cachedItem(id))
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var recommendations by mutableStateOf<List<Item>>(emptyList())
        private set
    /** Raisons Gemini ; vide quand la rangée vient de Jellyfin (Gemini désactivé ou indisponible). */
    var recommendationReasons by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var focusedAction = "play"
    var focusedRecommendationId: String? = null
    var actionsHaveFocus = true
    var scrollPosition = HomeScrollPosition()
    var castPosition = HomeScrollPosition()
    var recommendationPosition = HomeScrollPosition()
    private var job: Job? = null

    val presentation get() = movie?.toPresentation()
    val actors get() = movie?.people.orEmpty().filter { it.type == "Actor" }.distinctBy { it.id }

    init {
        refresh()
        viewModelScope.launch {
            try {
                val gemini = if (Graph.recommendations.enabled) {
                    try { Graph.recommendations.similar(id, catalog) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                } else null
                if (gemini != null && gemini.items.isNotEmpty()) {
                    recommendationReasons = gemini.reasons
                    recommendations = gemini.items
                } else {
                    recommendations = Graph.client.similarMovies(id, catalog)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // La fiche reste disponible indépendamment des recommandations.
            }
        }
    }

    fun refresh() {
        job?.cancel()
        movie = Graph.client.cachedItem(id) ?: movie
        job = viewModelScope.launch {
            loading = true
            try {
                movie = Graph.client.item(id)
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Impossible de charger le film"
            } finally { loading = false }
        }
    }
}

@Composable
fun MovieScreen(navigator: Navigator, vm: MovieViewModel = viewModel()) {
    LaunchedEffect(Unit) { if (!vm.loading) vm.refresh() }
    val media = vm.presentation
    if (media == null) {
        if (vm.error != null) CenteredMessage(vm.error!!, "Réessayer") { vm.refresh() }
        else CenteredMessage("Chargement…")
        return
    }
    val actors = vm.actors
    val recommendations = vm.recommendations
    val hasShelves = actors.isNotEmpty() || recommendations.isNotEmpty()
    val listState = rememberLazyListState(vm.scrollPosition.index, vm.scrollPosition.offset)
    val castState = rememberLazyListState(vm.castPosition.index, vm.castPosition.offset)
    val recommendationState = rememberLazyListState(vm.recommendationPosition.index, vm.recommendationPosition.offset)
    val scope = rememberCoroutineScope()
    var focusTarget by remember { mutableStateOf<String?>(vm.focusedRecommendationId ?: vm.focusedAction) }
    var focusRequestToken by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        focusTarget = vm.focusedRecommendationId
            ?: if (vm.focusedAction == "restart" && media.item.resumePositionMs == 0L) "play" else vm.focusedAction
        focusRequestToken++
        onPauseOrDispose { }
    }
    LaunchedEffect(media.item.resumePositionMs) {
        if (media.item.resumePositionMs == 0L && focusTarget == "restart") focusTarget = "play"
    }
    LaunchedEffect(listState) {
        snapshotFlow { HomeScrollPosition(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
            .collect { vm.scrollPosition = it }
    }
    LaunchedEffect(castState) {
        snapshotFlow { HomeScrollPosition(castState.firstVisibleItemIndex, castState.firstVisibleItemScrollOffset) }
            .collect { vm.castPosition = it }
    }
    LaunchedEffect(recommendationState) {
        snapshotFlow { HomeScrollPosition(recommendationState.firstVisibleItemIndex, recommendationState.firstVisibleItemScrollOffset) }
            .collect { vm.recommendationPosition = it }
    }
    val recommendationKey = "similar|${media.item.id}"
    LaunchedEffect(focusTarget, focusRequestToken) {
        val index = recommendations.indexOfFirst { it.id == focusTarget }
        if (index >= 0) {
            if (listState.layoutInfo.visibleItemsInfo.none { it.key == recommendationKey }) {
                listState.scrollToItem(if (actors.isEmpty()) 1 else 2)
            }
            snapshotFlow { recommendationState.layoutInfo.totalItemsCount }.first { it > 0 }
            if (recommendationState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                recommendationState.scrollToItem(index)
            }
        }
    }
    BackHandler {
        if (!vm.actionsHaveFocus || listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            scope.launch { listState.scrollToItem(0); focusTarget = "play"; focusRequestToken++ }
        } else navigator.back()
    }
    ItemActionsHost(navigator, onChanged = { vm.refresh() }) { showActions ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            CinematicBackdrop(media.item, Modifier.fillMaxSize())
            val compact = maxHeight < 500.dp
            // Une suggestion tardive ne doit pas déplacer les boutons de lecture.
            val heroHeight = if (actors.isEmpty()) maxHeight else (maxHeight * 0.70f).coerceIn(310.dp.coerceAtMost(maxHeight), maxHeight)
            PivotScroll(fraction = 0.25f, isEnabled = { !vm.actionsHaveFocus }) {
                LazyColumn(
                    state = listState, modifier = Modifier.fillMaxSize().focusRestorer(),
                    contentPadding = PaddingValues(bottom = if (hasShelves) 32.dp else 0.dp),
                ) {
                    item(key = "information|${media.item.id}") {
                        Box(Modifier.fillMaxWidth().height(heroHeight)) {
                            Column(
                                Modifier.align(if (actors.isEmpty()) Alignment.CenterStart else Alignment.BottomStart)
                                    .padding(start = 40.dp, top = 18.dp, end = 24.dp, bottom = 24.dp)
                                    .widthIn(max = 510.dp).fillMaxWidth(0.92f),
                            ) {
                                Text("Fiche du film", style = MaterialTheme.typography.labelMedium, color = PrismeMuted)
                                Spacer(Modifier.height(7.dp))
                                TitleLogo(media.item, media.title,
                                    if (compact) PrismeDisplay.copy(fontSize = 36.sp, lineHeight = 40.sp) else PrismeDisplay,
                                    scale = if (compact) 0.79f else 1f)
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Text(media.metadata, style = MaterialTheme.typography.bodyMedium, color = PrismeMuted,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    CriticScore(media.item)
                                }
                                media.overview?.let {
                                    Spacer(Modifier.height(14.dp))
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = PrismeFocus,
                                        maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.height(20.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    MovieAction(
                                        media.actionLabel, primary = true, requestFocus = focusTarget == "play", focusRequestToken = focusRequestToken,
                                        onFocused = {
                                            if (focusTarget == null || focusTarget == "play") {
                                                vm.focusedAction = "play"
                                                vm.focusedRecommendationId = null
                                                vm.actionsHaveFocus = true
                                                focusTarget = null
                                                scope.launch { listState.scrollToItem(0) }
                                            }
                                        },
                                        onClick = { navigator.play(media.item.id, media.item.resumePositionMs) },
                                        onLongClick = { showActions(media.item) },
                                    )
                                    if (media.item.resumePositionMs > 0) MovieAction(
                                        "Depuis le début", primary = false, requestFocus = focusTarget == "restart", focusRequestToken = focusRequestToken,
                                        onFocused = {
                                            if (focusTarget == null || focusTarget == "restart") {
                                                vm.focusedAction = "restart"
                                                vm.focusedRecommendationId = null
                                                vm.actionsHaveFocus = true
                                                focusTarget = null
                                                scope.launch { listState.scrollToItem(0) }
                                            }
                                        },
                                        onClick = { navigator.play(media.item.id, 0) },
                                        onLongClick = { showActions(media.item) },
                                    )
                                }
                                if (media.progress != null || media.remainingLabel != null) {
                                    Spacer(Modifier.height(18.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        media.progress?.let { progress ->
                                            Box(Modifier.width(200.dp).height(4.dp).background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(2.dp))) {
                                                Box(Modifier.fillMaxWidth(progress).height(4.dp).background(PrismeAccent, RoundedCornerShape(2.dp)))
                                            }
                                        }
                                        media.remainingLabel?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f)) }
                                    }
                                }
                                if (vm.error != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Text("Informations non actualisées", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFB4AB))
                                }
                            }
                        }
                    }
                    if (actors.isNotEmpty()) item(key = "cast|${media.item.id}") {
                        Column(Modifier.fillMaxWidth().background(Background.copy(alpha = 0.94f))) {
                            Spacer(Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(1.dp).background(PrismeRule))
                            Text("Distribution", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 40.dp, top = 14.dp, bottom = 10.dp))
                            PivotScroll(fraction = 0.04f) {
                                LazyRow(
                                    state = castState, modifier = Modifier.focusRestorer(),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 4.dp, bottom = 12.dp),
                                ) {
                                    items(actors, key = { it.id }) { person ->
                                        ActorCard(person, onFocused = {
                                            if (focusTarget == null) {
                                                vm.actionsHaveFocus = false
                                                vm.focusedRecommendationId = null
                                            }
                                        })
                                    }
                                }
                            }
                        }
                    }
                    if (recommendations.isNotEmpty()) item(key = recommendationKey) {
                        Column(Modifier.fillMaxWidth().background(Background.copy(alpha = 0.94f))) {
                            Spacer(Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(1.dp).background(PrismeRule))
                            Text(if (vm.recommendationReasons.isEmpty()) "Films similaires" else "Dans le même esprit", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 40.dp, top = 14.dp, bottom = 10.dp))
                            PivotScroll(fraction = 0.04f) {
                                LazyRow(
                                    state = recommendationState, modifier = Modifier.fillMaxWidth().focusRestorer(),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 4.dp, bottom = 12.dp),
                                ) {
                                    items(recommendations, key = { it.id }) { item ->
                                        PosterCard(
                                            item = item, shape = CardShape.CinemaPoster,
                                            subtitleOverride = vm.recommendationReasons[item.id],
                                            onClick = { navigator.open(item) },
                                            onLongClick = { showActions(item) },
                                            onFocused = {
                                                if (focusTarget == null || focusTarget == item.id) {
                                                    vm.focusedRecommendationId = item.id
                                                    vm.actionsHaveFocus = false
                                                    focusTarget = null
                                                }
                                            },
                                            requestFocus = focusTarget == item.id,
                                            focusRequestToken = focusRequestToken,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieAction(
    label: String, primary: Boolean, requestFocus: Boolean, focusRequestToken: Int, onFocused: () -> Unit,
    onClick: () -> Unit, onLongClick: () -> Unit,
) {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(requestFocus, focusRequestToken) {
        if (requestFocus) {
            val alreadyFocused = focused
            requester.requestFocus()
            if (alreadyFocused) onFocused()
        }
    }
    PrismeActionButton(
        label, if (primary) PrismeIcons.Play else PrismeIcons.Restart, onClick,
        modifier = Modifier.focusRequester(requester)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() },
        onLongClick = onLongClick,
    )
}

@Composable
private fun ActorCard(person: Person, onFocused: () -> Unit) {
    val density = LocalDensity.current
    val image = remember(person, density) { with(density) { Graph.client.personUrl(person, 76.dp.roundToPx(), 84.dp.roundToPx()) } }
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier.width(80.dp).onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }.focusable(),
    ) {
        Box(
            Modifier.size(76.dp, 84.dp).clip(RoundedCornerShape(6.dp)).background(PrismeSurface)
                .border(2.dp, if (focused) PrismeAccent else Color.Transparent, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(person.name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString(""), color = PrismeAccent, fontSize = 20.sp)
        }
        Text(person.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
        person.role?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = PrismeMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
