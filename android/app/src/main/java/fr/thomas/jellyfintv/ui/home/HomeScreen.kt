package fr.thomas.jellyfintv.ui.home

import fr.thomas.jellyfintv.ui.components.TitleLogo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.components.PrismeActionButton
import fr.thomas.jellyfintv.ui.theme.PrismeRule
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.components.CardShape
import fr.thomas.jellyfintv.ui.components.CenteredMessage
import fr.thomas.jellyfintv.ui.components.CinematicBackdrop
import fr.thomas.jellyfintv.ui.components.ItemActionsHost
import fr.thomas.jellyfintv.ui.components.MediaPresentation
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.components.PosterCard
import fr.thomas.jellyfintv.ui.main.Section
import fr.thomas.jellyfintv.ui.theme.PrismeAccent
import fr.thomas.jellyfintv.ui.theme.PrismeDisplay
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(navigator: Navigator, catalog: Catalog) {
    val vm: HomeViewModel = viewModel(key = "home-${catalog.id}") { HomeViewModel(catalog) }
    LaunchedEffect(Unit) { if (!vm.loading) vm.refresh() }

    val rows = vm.rows
    val carousel = vm.carousel
    when {
        rows.isEmpty() && vm.loading -> { CenteredMessage("Chargement…"); return }
        rows.isEmpty() && vm.error != null -> {
            CenteredMessage(vm.error!!, "Réessayer") { vm.refresh() }
            return
        }
        vm.youthNeedsSetup -> {
            CenteredMessage("Choisis les bibliothèques de la rubrique Jeunesse", "Choisir les bibliothèques") {
                navigator.openSection(Section.Settings)
            }
            return
        }
        rows.isEmpty() || carousel.isEmpty() -> {
            CenteredMessage("Aucun contenu dans cette rubrique", "Actualiser") { vm.refresh() }
            return
        }
    }

    val firstKey = checkNotNull(vm.firstFocusKey)
    val listState = rememberLazyListState(vm.scrollPosition.index, vm.scrollPosition.offset)
    val scope = rememberCoroutineScope()
    val browseRequester = remember { FocusRequester() }
    val heroRequester = remember { FocusRequester() }
    val firstRowRequester = remember { FocusRequester() }
    var targetKey by remember { mutableStateOf(vm.focusedKey?.takeIf(vm::containsFocusKey) ?: firstKey) }
    var restored by remember { mutableStateOf(false) }
    var focusRequestToken by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        // Navigation Compose rend le focus fiable une fois la transition terminée.
        targetKey = vm.focusedKey?.takeIf(vm::containsFocusKey) ?: firstKey
        restored = false
        focusRequestToken++
        onPauseOrDispose { }
    }
    LaunchedEffect(listState) {
        snapshotFlow { HomeScrollPosition(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
            .collect { vm.scrollPosition = it }
    }
    LaunchedEffect(rows) {
        if (!vm.containsFocusKey(vm.focusedKey)) {
            targetKey = firstKey
            restored = false
            listState.scrollToItem(0)
        } else if (vm.focusedKey != "browse" && vm.focusedKey != "hero") {
            // Une rangée ajoutée au-dessus (Favoris…) pousse la carte focalisée : l'écran la suit.
            val index = vm.focusRowIndex(vm.focusedKey) ?: return@LaunchedEffect
            val info = listState.layoutInfo
            val shown = info.visibleItemsInfo.firstOrNull { it.index == index }
            if (shown == null || shown.offset < 0 || shown.offset + shown.size > info.viewportEndOffset) {
                listState.scrollToItem(index)
            }
        }
    }
    LaunchedEffect(targetKey, restored) {
        if (!restored) {
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
            val index = vm.focusRowIndex(targetKey) ?: 0
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) listState.scrollToItem(index)
        }
    }
    BackHandler {
        // Le focus fait foi, même si Retour arrive avant la première image du défilement.
        val belowFirstRow = vm.focusedRowId?.let { it != rows.first().id } == true
        if (belowFirstRow || listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            scope.launch {
                listState.scrollToItem(0)
                targetKey = vm.focusedKeyByRow[rows.first().id]?.takeIf(vm::containsFocusKey) ?: firstKey
                restored = false
                focusRequestToken++
            }
        } else if (!navigator.isHome(catalog)) {
            navigator.openHome()
        } else {
            navigator.back()
        }
    }

    ItemActionsHost(navigator, onChanged = { vm.refresh() }) { showActions ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val heroHeight = maxHeight * 0.49f
            // Le premier rang reste sous le visuel ; les rangs suivants défilent au pivot.
            PivotScroll(fraction = 0.12f, isEnabled = {
                vm.focusedRowId != rows.first().id && vm.focusedKey != "browse" && vm.focusedKey != "hero"
            }) {
                LazyColumn(
                    state = listState, modifier = Modifier.fillMaxSize().focusRestorer {
                        // Au retour du menu, viser une carte visible si le dernier focus a été recyclé.
                        when {
                            vm.focusedKey == "browse" && listState.firstVisibleItemIndex == 0 -> browseRequester
                            vm.focusedKey == "hero" && listState.firstVisibleItemIndex == 0 -> heroRequester
                            listState.layoutInfo.visibleItemsInfo.any { it.index == 1 } -> firstRowRequester
                            else -> FocusRequester.Default
                        }
                    },
                    contentPadding = PaddingValues(bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(key = "hero") {
                        HomeCarousel(
                            carousel, vm.carouselIndex, heroHeight, vm.sagaFirstFilms,
                            browseRequester, heroRequester, firstRowRequester, focusRequestToken,
                            focusTarget = targetKey.takeIf { !restored && (it == "browse" || it == "hero") },
                            onFocused = { key ->
                                vm.rememberFocus(key)
                                restored = true
                                scope.launch { listState.scrollToItem(0) }
                            },
                            onPage = vm::showCarouselPage,
                            onOpen = { navigator.open(it.item) },
                            onBrowse = { navigator.browse(catalog) },
                        )
                    }
                    items(rows, key = { it.id }) { row ->
                        val position = vm.rowScrollPositions[row.id] ?: HomeScrollPosition()
                        val rowState = rememberLazyListState(position.index, position.offset)
                        val localRequester = remember { FocusRequester() }
                        val rowFocusRequester = if (row.id == rows.first().id) firstRowRequester else localRequester
                        val rememberedKey = vm.focusedKeyByRow[row.id]
                        val fallbackItem = row.items.firstOrNull { "${row.id}|${it.id}" == rememberedKey } ?: row.items.first()
                        LaunchedEffect(rowState, row.id) {
                            snapshotFlow { HomeScrollPosition(rowState.firstVisibleItemIndex, rowState.firstVisibleItemScrollOffset) }
                                .collect { vm.rowScrollPositions[row.id] = it }
                        }
                        LaunchedEffect(targetKey, restored, row.items) {
                            if (!restored) {
                                val index = row.items.indexOfFirst { "${row.id}|${it.id}" == targetKey }
                                if (index >= 0) {
                                    snapshotFlow { rowState.layoutInfo.totalItemsCount }.first { it > 0 }
                                    if (rowState.layoutInfo.visibleItemsInfo.none { it.index == index }) rowState.scrollToItem(index)
                                }
                            }
                        }
                        Column {
                            Text(row.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 40.dp, bottom = 9.dp))
                            PivotScroll(fraction = 0.04f) {
                                LazyRow(
                                    state = rowState,
                                    modifier = Modifier.focusRestorer {
                                        if (rowState.layoutInfo.visibleItemsInfo.any { it.key == fallbackItem.id }) rowFocusRequester
                                        else FocusRequester.Default
                                    },
                                    contentPadding = PaddingValues(horizontal = 40.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    items(row.items, key = { it.id }) { item ->
                                        val key = "${row.id}|${item.id}"
                                        PosterCard(
                                            item = item,
                                            shape = if (row.shape.isLandscape) CardShape.CinemaLandscape else CardShape.CinemaPoster,
                                            modifier = (if (item.id == fallbackItem.id) Modifier.focusRequester(rowFocusRequester) else Modifier)
                                                .then(if (row.id == rows.first().id) Modifier.focusProperties { up = heroRequester } else Modifier),
                                            overlayTitle = row.shape.isLandscape,
                                            subtitleOverride = row.reasons[item.id],
                                            onClick = { navigator.open(item) },
                                            onLongClick = { showActions(item) },
                                            onFocused = {
                                                vm.rememberFocus(key, row.id, item)
                                                restored = true
                                                if (row.id == rows.first().id) scope.launch { listState.scrollToItem(0) }
                                            },
                                            requestFocus = !restored && key == targetKey,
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

/**
 * Carrousel de l'accueil, comme sur Prisme Mobile. Gauche/Droite changent de film tant qu'il en reste ;
 * sur le premier, Gauche rejoint le menu, pour que le carrousel ne retienne jamais le focus.
 */
@Composable
private fun HomeCarousel(
    pages: List<MediaPresentation>, index: Int, height: Dp, sagaFirstFilms: Map<String, String?>,
    browseRequester: FocusRequester, heroRequester: FocusRequester, firstRowRequester: FocusRequester,
    focusRequestToken: Int, focusTarget: String?,
    onFocused: (String) -> Unit, onPage: (Int) -> Unit,
    onOpen: (MediaPresentation) -> Unit, onBrowse: () -> Unit,
) {
    val page = pages[index.coerceIn(0, pages.lastIndex)]
    var focusedKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(focusTarget, focusRequestToken) {
        if (focusTarget != null) {
            val alreadyFocused = focusedKey == focusTarget
            (if (focusTarget == "hero") heroRequester else browseRequester).requestFocus()
            if (alreadyFocused) onFocused(focusTarget)
        }
    }
    Box(Modifier.fillMaxWidth().height(height)) {
        CinematicBackdrop(page.item, Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.88f).height(height))
        PrismeActionButton(
            "Tout voir", PrismeIcons.Arrow, onBrowse, iconAtEnd = true,
            modifier = Modifier.align(Alignment.TopEnd).padding(horizontal = 40.dp, vertical = 20.dp)
                .focusRequester(browseRequester)
                .focusProperties { down = heroRequester }
                .onFocusChanged { if (it.isFocused) { focusedKey = "browse"; onFocused("browse") } },
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 40.dp, end = 16.dp, bottom = 16.dp)
            .widthIn(max = 495.dp).fillMaxWidth(0.78f)) {
            TitleLogo(page.item, page.title, PrismeDisplay, scale = 0.9f, firstFilmId = sagaFirstFilms[page.item.id])
            if (page.metadata.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(page.metadata, style = MaterialTheme.typography.bodyMedium, color = PrismeMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            page.overview?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = PrismeFocus,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PrismeActionButton(
                    openLabel(page.item), if (opensDetails(page.item)) PrismeIcons.Arrow else PrismeIcons.Play, { onOpen(page) },
                    iconAtEnd = opensDetails(page.item),
                    modifier = Modifier.focusRequester(heroRequester)
                        .focusProperties { up = browseRequester; down = firstRowRequester }
                        .onFocusChanged { if (it.isFocused) { focusedKey = "hero"; onFocused("hero") } }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.DirectionLeft -> if (index > 0) { onPage(index - 1); true } else false
                                // Dernier film : Droite ne mène nulle part, on reste sur place.
                                Key.DirectionRight -> { if (index < pages.lastIndex) onPage(index + 1); true }
                                else -> false
                            }
                        }
                        .semantics { stateDescription = "Film ${index + 1} sur ${pages.size}" },
                )
                if (pages.size > 1) CarouselDots(pages.size, index, showArrows = focusedKey == "hero")
            }
        }
    }
}

private fun opensDetails(item: Item) = item.isCollection || item.isSeries || item.type == "Movie"

private fun openLabel(item: Item) = when {
    item.isCollection -> "Voir la saga"
    item.isSeries -> "Voir la série"
    item.type == "Movie" -> "Voir la fiche"
    item.resumePositionMs > 0 -> "Reprendre"
    else -> "Lire"
}

/** Position dans le carrousel ; les flèches rappellent Gauche/Droite quand le bouton a le focus. */
@Composable
private fun CarouselDots(count: Int, index: Int, showArrows: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("‹", color = if (showArrows && index > 0) PrismeFocus else Color.Transparent,
            style = MaterialTheme.typography.titleMedium)
        repeat(count) { page ->
            val selected = page == index
            Box(Modifier.size(width = if (selected) 16.dp else 5.dp, height = 5.dp)
                .background(if (selected) PrismeAccent else PrismeRule, CircleShape))
        }
        Text("›", color = if (showArrows && index < count - 1) PrismeFocus else Color.Transparent,
            style = MaterialTheme.typography.titleMedium)
    }
}
