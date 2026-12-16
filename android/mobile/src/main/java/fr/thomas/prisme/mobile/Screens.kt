package fr.thomas.prisme.mobile

import android.net.Uri
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Catalog
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import kotlinx.coroutines.delay

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Accueil", PrismeIcons.Play),
    Library("library", "Bibliothèque", PrismeIcons.Films),
    Search("search", "Recherche", PrismeIcons.Search),
    Settings("settings", "Réglages", PrismeIcons.Settings),
}

@Composable
internal fun PrismeMobile() {
    val nav = rememberNavController()
    val start = remember { if (Graph.session.isLoggedIn) "home" else "login" }
    val entry by nav.currentBackStackEntryAsState()
    val selected = Tab.entries.firstOrNull { it.route == entry?.destination?.route }
    val landscapePlayer = entry?.destination?.route == "player/{id}?offset={offset}" &&
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val open: (Item, Catalog?) -> Unit = { item, category ->
        Graph.client.rememberItem(item)
        nav.navigate("detail/${Uri.encode(item.id)}?category=${Uri.encode(category?.id.orEmpty())}")
    }
    val play: (Item, Long) -> Unit = { item, offset ->
        Graph.client.rememberItem(item)
        nav.navigate("player/${Uri.encode(item.id)}?offset=$offset")
    }
    val back: () -> Unit = { nav.popBackStack() }

    val insets = if (landscapePlayer) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
    Column(Modifier.fillMaxSize().background(Ink).then(insets)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            NavHost(nav, startDestination = start) {
                composable("login") {
                    LoginScreen(onConnected = { nav.navigate("home") { popUpTo("login") { inclusive = true } } })
                }
                composable("home") { HomeScreen(open, play) }
                composable("library") { LibraryScreen(open) }
                composable("search") { SearchScreen(onOpen = { open(it, null) }) }
                composable("settings") {
                    SettingsScreen {
                        Graph.client.logout()
                        nav.navigate("login") { popUpTo("home") { inclusive = true } }
                    }
                }
                composable("detail/{id}?category={category}", arguments = listOf(
                    navArgument("category") { type = NavType.StringType; defaultValue = "" },
                )) { stack ->
                    val id = checkNotNull(stack.arguments?.getString("id"))
                    val category = Graph.categories.find(stack.arguments?.getString("category"))
                    DetailScreen(id, category, onBack = back, onOpen = { open(it, category) }, onPlay = play)
                }
                composable("player/{id}?offset={offset}", arguments = listOf(
                    navArgument("offset") { type = NavType.LongType; defaultValue = 0L },
                )) { stack ->
                    MobilePlayer(
                        id = checkNotNull(stack.arguments?.getString("id")),
                        offset = stack.arguments?.getLong("offset") ?: 0L, onBack = back,
                    )
                }
            }
        }
        if (selected != null) {
            val dockShape = RoundedCornerShape(24.dp)
            Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 510.dp).fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 5.dp).clip(dockShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF202230), Color(0xFF141620))))
                .border(1.dp, Color.White.copy(alpha = 0.12f), dockShape).padding(5.dp)) {
                Tab.entries.forEach { tab ->
                    val active = tab == selected
                    Column(Modifier.weight(1f).height(53.dp).clip(shape).semantics { this.selected = active }
                        .clickable(role = Role.Tab) {
                            if (!active) nav.navigate(tab.route) {
                                popUpTo("home") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(Modifier.width(43.dp).height(25.dp).clip(CircleShape)
                            .background(if (active) Accent.copy(alpha = 0.17f) else Color.Transparent),
                            contentAlignment = Alignment.Center) {
                            Glyph(tab.icon, Modifier.size(19.dp), if (active) Accent else Muted)
                        }
                        Label(tab.label, size = 10, color = if (active) Accent else Muted, lines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoginScreen(onConnected: () -> Unit, vm: LoginModel = viewModel()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        PrismeSignature(large = true)
        Label("Ta médiathèque Jellyfin", size = 16, color = Muted)
        Spacer(Modifier.height(9.dp))
        vm.found.forEach { server ->
            Action(server.name, { vm.server = server.url }, Modifier.fillMaxWidth(), icon = PrismeIcons.Arrow)
        }
        Field("Adresse du serveur", vm.server, { vm.server = it }, keyboard = KeyboardType.Uri)
        Field("Nom d’utilisateur", vm.user, { vm.user = it })
        Field("Mot de passe", vm.password, { vm.password = it }, password = true)
        vm.error?.let { Label(it, color = Color(0xFFFFB4AB)) }
        Action(if (vm.busy) "Connexion…" else "Se connecter",
            { vm.login(onConnected) }, Modifier.fillMaxWidth(), primary = true,
            enabled = !vm.busy && vm.server.isNotBlank() && vm.user.isNotBlank(),
        )
    }
}

@Composable
private fun HomeScreen(open: (Item, Catalog?) -> Unit, play: (Item, Long) -> Unit, vm: HomeModel = viewModel()) {
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        vm.refresh()
        onPauseOrDispose { resumed = false }
    }
    LaunchedEffect(resumed) {
        if (resumed) {
            while (true) delay(vm.refreshSpotlight())
        }
    }
    val recent = vm.latest.ifEmpty { vm.resume.take(1) }.take(8)
    val daily = vm.latest.firstOrNull { it.id == vm.spotlightId }
    val featured = if (daily == null) recent else listOf(daily) + recent.filterNot { it.id == daily.id }.take(7)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heroHeight = (maxHeight * 0.63f).coerceIn(330.dp, 495.dp)
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(23.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (featured.isNotEmpty()) item("hero") {
                key(vm.spotlightDay) { HomeCarousel(featured, heroHeight, vm, open, play) }
            } else item("brand") {
                PrismeSignature(Modifier.padding(start = 22.dp, top = 20.dp))
            }
            if (vm.resume.isNotEmpty()) item("resume") {
                ResumeShelf(vm.resume, play) { open(it, null) }
            }
            if (vm.favorites.isNotEmpty()) item("favorites") {
                Shelf("Favoris", vm.favorites) { open(it, null) }
            }
            if (vm.latest.isNotEmpty()) item("recent") {
                Shelf("Ajouts récents", vm.latest) { open(it, Graph.categories.movies) }
            }
            if (vm.picks.isNotEmpty()) item("picks") {
                Shelf("Pour toi", vm.picks) { open(it, Graph.categories.movies) }
            }
            if (vm.error != null || featured.isEmpty()) item("status") {
                Status(when {
                    vm.error != null -> vm.error.orEmpty()
                    vm.busy -> "Chargement…"
                    else -> "Ta médiathèque est vide."
                }, if (vm.error != null) vm::refresh else null)
            }
        }
    }
}

@Composable
private fun HomeCarousel(
    items: List<Item>, height: Dp, vm: HomeModel,
    open: (Item, Catalog?) -> Unit, play: (Item, Long) -> Unit,
) {
    val pager = rememberPagerState { items.size }
    val active = items.getOrNull(pager.currentPage)
    LaunchedEffect(active?.id) { if (active != null) vm.loadSpotlightFilm(active) }
    Column {
        HorizontalPager(pager, Modifier.fillMaxWidth(), key = { items[it].id }) { page ->
            val item = items[page]
            HomeSpotlight(item, vm.spotlightFilms[item.id], Modifier.fillMaxWidth().heightIn(min = height), play) {
                open(item, if (item.type == "Movie" || item.isCollection) Graph.categories.movies else null)
            }
        }
        if (items.size > 1) {
            Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).semantics {
                contentDescription = "Film ${pager.currentPage + 1} sur ${items.size}"
            }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(items.size) { page ->
                    val selected = pager.currentPage == page
                    Spacer(Modifier.size(width = if (selected) 16.dp else 5.dp, height = 5.dp)
                        .clip(CircleShape).background(if (selected) Accent else Outline))
                }
            }
        }
    }
}

@Composable
private fun HomeSpotlight(item: Item, firstFilm: Item?, modifier: Modifier, play: (Item, Long) -> Unit, open: () -> Unit) {
    Box(modifier) {
        FilmImage(item, Modifier.matchParentSize(), shadeTop = true)
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 1.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MediaTitle(item.name, { w, h -> titleArtworkUrl(item, firstFilm, w, h) }, width = 294.dp, height = 88.dp, size = 37)
            FilmMetadata(item)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (item.isPlayable) {
                    Action(if (item.resumePositionMs > 0) "Reprendre" else "Lire",
                        { play(item, item.resumePositionMs) }, Modifier.weight(1f), primary = true, icon = PrismeIcons.Play)
                }
                Action("Voir la fiche", open, if (item.isPlayable) Modifier else Modifier.fillMaxWidth(), overImage = true)
            }
        }
        PrismeSignature(Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 16.dp))
    }
}

@Composable
private fun LibraryScreen(open: (Item, Catalog?) -> Unit, vm: LibraryModel = viewModel()) {
    LifecycleResumeEffect(Unit) { vm.resume(); onPauseOrDispose { } }
    Column(Modifier.fillMaxSize()) {
        Heading("Bibliothèque")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 18.dp)) {
            items(vm.categories + Catalog.Favorites, key = { it.id }) { category ->
                Action(category.title, { vm.select(category) }, primary = vm.catalog.id == category.id)
            }
        }
        Spacer(Modifier.height(13.dp))
        key(vm.catalog) {
            // Index des lettres dès que la rubrique dépasse quelques écrans.
            val grid = rememberLazyGridState()
            val index = vm.letters.size > 1 && vm.items.size >= 40
            Box(Modifier.weight(1f, fill = false)) {
                PosterGrid(vm.items, grid, endPadding = if (index) AlphabetWidth + 4.dp else 18.dp) {
                    // Favoris n'a pas de médiathèques propres : la fiche s'ouvre comme depuis la recherche.
                    open(it, vm.catalog.takeIf { c -> c.id != Catalog.Favorites.id })
                }
                if (index) AlphabetScroller(vm.letters, grid, Modifier.align(Alignment.CenterEnd).padding(end = 2.dp, bottom = 8.dp))
            }
        }
        if (vm.items.isEmpty()) Status(when {
            vm.busy -> "Chargement…"
            vm.error -> "Impossible de charger la bibliothèque."
            vm.catalog.id == Catalog.Favorites.id -> "Aucun favori pour l'instant. Touche le cœur sur la fiche d'un film ou d'une série."
            else -> "Aucun titre dans cette rubrique."
        }, if (vm.error) vm::refresh else null)
    }
}

@Composable
private fun SearchScreen(onOpen: (Item) -> Unit, vm: SearchModel = viewModel()) {
    Column(Modifier.fillMaxSize()) {
        Heading("Recherche")
        Field("Titre du film ou de la série", vm.query, vm::search,
            Modifier.fillMaxWidth().padding(horizontal = 18.dp))
        Spacer(Modifier.height(12.dp))
        if (vm.items.isNotEmpty()) PosterGrid(vm.items, rememberLazyGridState(), onOpen = onOpen)
        else Status(when {
            vm.error -> "Recherche indisponible."
            vm.busy -> "Recherche…"
            vm.query.trim().length < 2 -> "Saisis au moins deux caractères."
            else -> "Aucun résultat."
        }, if (vm.error) ({ vm.search(vm.query) }) else null)
    }
}

@Composable
private fun DetailScreen(id: String, category: Catalog?, onBack: () -> Unit, onOpen: (Item) -> Unit,
                         onPlay: (Item, Long) -> Unit, vm: DetailModel = viewModel { DetailModel(id, category) }) {
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } }
    val item = vm.item
    Box(Modifier.fillMaxSize()) {
        if (item == null) {
            Column(Modifier.align(Alignment.Center)) {
                Status(if (vm.busy) "Chargement…" else "Fiche indisponible.", if (vm.busy) null else vm::refresh)
            }
        } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item("hero") {
                Box(Modifier.fillMaxWidth().heightIn(min = 345.dp)) {
                    FilmImage(item, Modifier.matchParentSize(), shadeTop = true)
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 22.dp, top = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaTitle(item.name, { w, h -> titleArtworkUrl(item, vm.children.firstOrNull(), w, h) },
                            width = 294.dp, height = 88.dp, size = 37)
                        FilmMetadata(item, showScore = true)
                    }
                }
            }
            // Les sagas regroupées par Prisme n'existent pas sur le serveur : pas de favori pour elles.
            val canFavorite = item.type == "Movie" || item.isSeries
            if (item.isPlayable || canFavorite) item("play") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (item.isPlayable) {
                        Action(if (item.resumePositionMs > 0) "Reprendre" else "Lire",
                            { onPlay(item, item.resumePositionMs) }, Modifier.weight(1f), primary = true, icon = PrismeIcons.Play)
                        if (item.resumePositionMs > 0) Action("Au début", { onPlay(item, 0) }, icon = PrismeIcons.Restart)
                    }
                    if (canFavorite) FavoriteButton(item.userData?.isFavorite == true, vm::toggleFavorite,
                        if (item.isPlayable) Modifier else Modifier.weight(1f), labelled = !item.isPlayable)
                }
            }
            item.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                item("summary") {
                    Column(Modifier.padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label("Synopsis", size = 16, weight = FontWeight.SemiBold)
                        Label(overview, size = 15, color = Muted)
                    }
                }
            }
            if (vm.seasons.isNotEmpty()) item("seasons") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 20.dp)) {
                    items(vm.seasons, key = { it.id }) { season ->
                        Action(season.name, { vm.selectSeason(season) }, primary = season.id == vm.seasonId)
                    }
                }
            }
            items(vm.children, key = { "child|${it.id}" }) { child ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(shape)
                    .background(Surface).clickable(role = Role.Button) {
                        if (child.isEpisode) onPlay(child, child.resumePositionMs) else onOpen(child)
                    }.padding(9.dp), horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Artwork(child, Modifier.width(88.dp).height(56.dp).clip(shape), wide = true)
                    Column(Modifier.weight(1f)) {
                        Label(child.name, weight = FontWeight.SemiBold, lines = 2)
                        Label(child.episodeLabel ?: child.metadata(), color = Muted, size = 12)
                    }
                    Glyph(if (child.isEpisode) PrismeIcons.Play else PrismeIcons.Arrow)
                }
            }
            if (vm.recommendations.isNotEmpty()) item("similar") {
                Shelf(if (vm.personalized) "Dans le même esprit" else "Films similaires", vm.recommendations, onOpen)
            }
            if (vm.childrenBusy || vm.error != null) item("status") {
                Status(vm.error ?: "Chargement…", if (vm.error != null) vm::refresh else null)
            }
        }
        BackButton(onBack, Modifier.align(Alignment.TopStart).padding(12.dp))
    }
}

@Composable
private fun SettingsScreen(onLogout: () -> Unit) {
    var sagas by remember { mutableStateOf(Graph.session.groupCollections) }
    var recommendations by remember { mutableStateOf(Graph.session.geminiEnabled) }
    var autoplay by remember { mutableStateOf(Graph.session.autoPlayNext) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label("Réglages", Modifier.padding(vertical = 18.dp), size = 30, weight = FontWeight(350))
        Label(Graph.session.userName, color = Muted)
        Toggle("Regrouper les sagas", sagas) { sagas = !sagas; Graph.session.groupCollections = sagas }
        Toggle("Recommandations Prisme", recommendations) {
            recommendations = !recommendations
            Graph.session.geminiEnabled = recommendations
        }
        Toggle("Enchaîner les épisodes", autoplay) { autoplay = !autoplay; Graph.session.autoPlayNext = autoplay }
        Spacer(Modifier.height(10.dp))
        Action("Se déconnecter", onLogout)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Toggle(title: String, isOn: Boolean, change: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(58.dp).clip(shape).background(Surface)
        .toggleable(value = isOn, role = Role.Switch, onValueChange = { change() }).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, Modifier.weight(1f), weight = FontWeight.SemiBold)
        Label(if (isOn) "Activé" else "Désactivé", color = if (isOn) Accent else Muted, size = 12)
    }
}

@Composable
private fun Heading(label: String) {
    Label(label, Modifier.padding(start = 21.dp, top = 18.dp, bottom = 17.dp), size = 34, weight = FontWeight(350), tracking = -0.5)
}

@Composable
private fun ResumeShelf(items: List<Item>, play: (Item, Long) -> Unit, onOpen: (Item) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label("Continuer à regarder", Modifier.padding(horizontal = 22.dp), size = 21, weight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 22.dp)) {
            items(items, key = { it.id }) { item ->
                val title = if (item.isEpisode) item.seriesName ?: item.name else item.name
                val fraction = if (item.durationMs > 0) {
                    (item.resumePositionMs.toFloat() / item.durationMs).coerceIn(0f, 1f)
                } else 0f
                val remaining = item.durationMs - item.resumePositionMs
                val progress = if (remaining > 0 && item.resumePositionMs > 0) {
                    "${(remaining + 59_999) / 60_000} min restantes"
                } else null
                Column(Modifier.width(214.dp).clip(shape).background(Surface).border(1.dp, Outline, shape)
                    .clickable(role = Role.Button) { onOpen(item) }) {
                    Box(Modifier.fillMaxWidth().height(115.dp)) {
                        Artwork(item, Modifier.fillMaxSize(), wide = true)
                        if (item.isPlayable) {
                            Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(48.dp).clip(CircleShape)
                                .background(PrismLight).semantics { contentDescription = "Reprendre $title" }
                                .clickable(role = Role.Button) { play(item, item.resumePositionMs) },
                                contentAlignment = Alignment.Center) {
                                Glyph(PrismeIcons.Play, Modifier.size(20.dp), Ink)
                            }
                        }
                    }
                    if (fraction > 0f) {
                        Box(Modifier.fillMaxWidth().height(2.dp).background(Outline)) {
                            Spacer(Modifier.fillMaxWidth(fraction).height(2.dp).background(Accent))
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Label(title, weight = FontWeight.SemiBold, lines = 1)
                        listOfNotNull(item.episodeLabel, progress).takeIf { it.isNotEmpty() }?.let {
                            Label(it.joinToString(" · "), size = 11, color = Muted, lines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Shelf(title: String, items: List<Item>, onOpen: (Item) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(title, Modifier.padding(horizontal = 22.dp), size = 21, weight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 22.dp)) {
            items(items, key = { it.id }) { Poster(it, onOpen, Modifier.width(119.dp)) }
        }
    }
}

@Composable
private fun PosterGrid(items: List<Item>, state: LazyGridState, endPadding: Dp = 18.dp, onOpen: (Item) -> Unit) {
    if (items.isEmpty()) return
    LazyVerticalGrid(GridCells.Adaptive(minSize = 100.dp), state = state,
        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = 18.dp, end = endPadding, bottom = 18.dp),
    ) { items(items, key = { it.id }) { Poster(it, onOpen) } }
}

@Composable
internal fun Status(text: String, retry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(text, color = Muted)
        if (retry != null) Action("Réessayer", retry)
    }
}

private fun Item.metadata(): String =
    listOfNotNull(productionYear?.toString(), genres.firstOrNull(), (durationMs / 60_000).takeIf { it > 0 }?.let { "$it min" })
        .joinToString(" · ")

@Composable
private fun FilmMetadata(item: Item, showScore: Boolean = false) {
    val facts = item.metadata()
    val score = item.tomatometer.takeIf { showScore }
    if (facts.isEmpty() && score == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (facts.isNotEmpty()) {
            Label(facts, Modifier.weight(1f, fill = false), size = 13, weight = FontWeight.SemiBold, color = Muted, lines = 2)
        }
        if (score != null) CriticScore(score, item.isFresh)
    }
}

/** Note Rotten Tomatoes de la fiche (tomate rouge si « frais », éclaboussure verte sinon). */
@Composable
private fun CriticScore(score: Int, fresh: Boolean) {
    Row(Modifier.clearAndSetSemantics { contentDescription = "Rotten Tomatoes : $score %" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Image(if (fresh) PrismeIcons.Tomato else PrismeIcons.Splat, null, Modifier.size(16.dp))
        Label("$score %", size = 13, weight = FontWeight.SemiBold, color = Muted, lines = 1)
    }
}
