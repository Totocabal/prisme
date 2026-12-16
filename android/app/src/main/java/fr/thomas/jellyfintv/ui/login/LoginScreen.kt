package fr.thomas.jellyfintv.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.R
import fr.thomas.jellyfintv.data.FoundServer
import fr.thomas.jellyfintv.data.ServerDiscovery
import fr.thomas.jellyfintv.ui.components.FixedButtonScale
import fr.thomas.jellyfintv.ui.components.TvTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Ajoute un serveur trouvé. Le dernier utilisé, d'abord connu par sa seule adresse, prend alors son vrai nom. */
fun mergeServer(servers: List<FoundServer>, found: FoundServer): List<FoundServer> {
    val index = servers.indexOfFirst { it.id == found.id || it.url == found.url }
    return if (index < 0) servers + found else servers.toMutableList().also { it[index] = found }
}

class LoginViewModel : ViewModel() {
    var servers by mutableStateOf(
        Graph.session.serverUrl.takeIf { it.isNotEmpty() }?.let { listOf(FoundServer(id = "", name = it.address(), url = it)) }.orEmpty()
    )
        private set
    var serverUrl by mutableStateOf(Graph.session.serverUrl)
        private set
    /** Saisie à la main, quand le serveur n'est pas sur le même réseau. */
    var manual by mutableStateOf(false)
        private set
    var username by mutableStateOf(Graph.session.userName)
    var password by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val discovery = ServerDiscovery(leadsTo = Graph.client::leadsTo)

    suspend fun search() = discovery.servers().collect { servers = mergeServer(servers, it) }

    fun choose(server: FoundServer) {
        serverUrl = server.url
        error = null
    }

    fun typeAddress(value: String) { serverUrl = value }

    fun showManual() {
        manual = true
        if (serverUrl.isEmpty()) serverUrl = "http://"
    }

    /** Une adresse saisie puis abandonnée ne doit pas rester choisie sans être visible. */
    fun hideManual() {
        manual = false
        if (servers.none { it.url == serverUrl }) serverUrl = servers.singleOrNull()?.url.orEmpty()
    }

    fun submit(onLoggedIn: () -> Unit) {
        if (busy) return
        if (serverUrl.substringAfter("://").isBlank()) {
            error = "Choisis un serveur ou saisis son adresse"
            return
        }
        busy = true
        error = null
        viewModelScope.launch {
            try {
                Graph.client.login(serverUrl, username, password)
                onLoggedIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Connexion impossible"
            } finally {
                busy = false
            }
        }
    }
}

private fun String.address() = substringAfter("://")

@Composable
fun LoginScreen(onLoggedIn: () -> Unit) {
    val vm = viewModel<LoginViewModel>()
    val focusManager = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val userField = remember { FocusRequester() }
    val passwordField = remember { FocusRequester() }
    val addressField = remember { FocusRequester() }
    val manualButton = remember { FocusRequester() }
    val serverButton = remember { FocusRequester() }
    // Dès la première touche, l'utilisateur a la main : une réponse tardive ne déplace plus le focus.
    var touched by remember { mutableStateOf(false) }

    fun focusCredentials() {
        runCatching { (if (vm.username.isEmpty()) userField else passwordField).requestFocus() }
    }

    // L'écran en arrière-plan n'interroge plus le réseau.
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.search() } }

    LaunchedEffect(Unit) {
        // Après une déconnexion, l'écran quitté reprend le focus en disparaissant : attendre la fin de la transition.
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        if (touched) return@LaunchedEffect
        when {
            vm.manual -> runCatching { addressField.requestFocus() }
            vm.serverUrl.isNotEmpty() -> focusCredentials()
            else -> runCatching { manualButton.requestFocus() }
        }
    }

    LaunchedEffect(vm.servers.isNotEmpty()) {
        if (vm.servers.isEmpty() || vm.serverUrl.isNotEmpty()) return@LaunchedEffect
        // Laisser le temps aux autres serveurs de répondre : on ne choisit à la place de l'utilisateur que sans ambiguïté.
        delay(600)
        if (vm.manual || vm.serverUrl.isNotEmpty()) return@LaunchedEffect
        val only = vm.servers.singleOrNull()
        if (only != null) vm.choose(only)
        if (touched) return@LaunchedEffect
        if (only != null) focusCredentials() else runCatching { serverButton.requestFocus() }
    }

    BackHandler(enabled = vm.manual) { vm.hideManual() }
    var wasManual by remember { mutableStateOf(vm.manual) }
    LaunchedEffect(vm.manual) {
        if (vm.manual == wasManual) return@LaunchedEffect
        wasManual = vm.manual
        withFrameNanos { }
        val target = if (vm.manual) addressField else if (vm.servers.isEmpty()) manualButton else serverButton
        runCatching { target.requestFocus() }
    }

    val next = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })

    Box(Modifier.fillMaxSize().onPreviewKeyEvent { touched = true; false }, contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.prisme_logo), contentDescription = null, modifier = Modifier.size(40.dp))
                Text("Prisme", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            }
            // L'erreur prend la place du sous-titre : sous le bouton, le clavier la cachait.
            Text(
                vm.error ?: "Connecte ton serveur Prisme ou Jellyfin",
                style = MaterialTheme.typography.bodyLarge,
                color = if (vm.error != null) Color(0xFFFF6B6B) else Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(440.dp),
            )
            if (vm.manual) {
                TvTextField(
                    value = vm.serverUrl,
                    onValueChange = vm::typeAddress,
                    label = "Adresse du serveur (ex. http://192.168.1.20:8096)",
                    keyboardType = KeyboardType.Uri,
                    keyboardActions = next,
                    fieldModifier = Modifier.focusRequester(addressField),
                )
            } else {
                ServerChoice(
                    servers = vm.servers,
                    selectedUrl = vm.serverUrl,
                    serverButton = serverButton,
                    manualButton = manualButton,
                    onChoose = { vm.choose(it); focusCredentials() },
                    onManual = vm::showManual,
                )
            }
            TvTextField(
                value = vm.username,
                onValueChange = { vm.username = it },
                label = "Utilisateur",
                keyboardActions = next,
                // Remonter mène au serveur choisi, pas au bouton le plus proche du centre.
                fieldModifier = Modifier.focusRequester(userField)
                    .focusProperties { if (!vm.manual && vm.servers.isNotEmpty()) up = serverButton },
            )
            TvTextField(
                value = vm.password,
                onValueChange = { vm.password = it },
                label = "Mot de passe",
                password = true,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { vm.submit(onLoggedIn) }),
                fieldModifier = Modifier.focusRequester(passwordField),
            )
            Button(onClick = { vm.submit(onLoggedIn) }, enabled = !vm.busy, modifier = Modifier.padding(top = 8.dp), scale = FixedButtonScale) {
                Text(if (vm.busy) "Connexion…" else "Se connecter")
            }
        }
    }
}

/** Même place que le champ d'adresse : l'écran ne bouge pas quand un serveur apparaît. */
@Composable
private fun ServerChoice(
    servers: List<FoundServer>,
    selectedUrl: String,
    serverButton: FocusRequester,
    manualButton: FocusRequester,
    onChoose: (FoundServer) -> Unit,
    onManual: () -> Unit,
) {
    val selected = servers.firstOrNull { it.url == selectedUrl }
    Column(Modifier.width(440.dp)) {
        Text(
            when {
                selected != null -> "Serveur · ${selected.url.address()}"
                servers.isEmpty() -> "Recherche du serveur sur le réseau…"
                else -> "Choisis ton serveur"
            },
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            servers.forEach { server ->
                key(server.url) {
                    ServerButton(
                        server.name,
                        selected = server == selected,
                        onClick = { onChoose(server) },
                        modifier = if (server == (selected ?: servers.first())) Modifier.focusRequester(serverButton) else Modifier,
                    )
                }
            }
            ServerButton("Autre adresse", selected = false, onClick = onManual, modifier = Modifier.focusRequester(manualButton))
        }
    }
}

@Composable
private fun ServerButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = if (selected) 0.24f else 0.08f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        // Pas d'agrandissement : la rangée défilante couperait les bords.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Box(Modifier.height(50.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 230.dp),
            )
        }
    }
}
