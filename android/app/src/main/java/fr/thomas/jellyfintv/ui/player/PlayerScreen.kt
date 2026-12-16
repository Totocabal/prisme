@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.thomas.jellyfintv.ui.player

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import fr.thomas.jellyfintv.ui.theme.PrismeLightButton
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.components.FixedButtonScale
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.theme.Background
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import fr.thomas.jellyfintv.ui.components.FrozenBlurBackdrop
import fr.thomas.jellyfintv.ui.components.NoDialogDim
import fr.thomas.jellyfintv.ui.components.captureVideoFrame
import fr.thomas.jellyfintv.ui.components.glassPanel
import androidx.compose.ui.graphics.ImageBitmap
import fr.thomas.jellyfintv.ui.theme.PrismeAction
import fr.thomas.jellyfintv.ui.theme.PrismeDisplay

private data class PlayerOption(val id: String, val label: String, val icon: ImageVector, val dialog: PlayerDialog)

private val playerOptions = listOf(
    PlayerOption("audio", "Audio", PrismeIcons.Audio, PlayerDialog.Audio),
    PlayerOption("subtitles", "Sous-titres", PrismeIcons.Subtitles, PlayerDialog.Subtitles),
    PlayerOption("appearance", "Apparence", PrismeIcons.Appearance, PlayerDialog.Appearance),
    PlayerOption("speed", "Vitesse", PrismeIcons.Speed, PlayerDialog.Speed),
)
private val controlIds = listOf("backward", "play", "forward", "retry", "next") + playerOptions.map { it.id }

@Composable
fun PlayerScreen(itemId: String, startMs: Long, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val vm: PlayerViewModel = viewModel { PlayerViewModel(context, itemId, startMs) }
    val videoFocus = remember { FocusRequester() }
    var controlsHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val subtitleGap = with(density) { 12.dp.toPx() }
    val controls = remember { controlIds.associateWith { FocusRequester() } }
    val playerHolder = remember { object { var view: PlayerView? = null } }
    var frozenFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val dialogOpen = vm.dialog != null
    // Menus (audio, sous-titres, apparence, vitesse) : fond flou de l'image en cours plutôt qu'un aplat.
    LaunchedEffect(dialogOpen) { frozenFrame = if (dialogOpen) captureVideoFrame(playerHolder.view) else null }
    LifecycleResumeEffect(Unit) {
        vm.focusPicture()
        onPauseOrDispose { vm.pauseForBackground() }
    }
    LaunchedEffect(vm.focusToken) {
        withFrameNanos { }
        val requester = if (vm.focusTarget == "video") videoFocus else controls[vm.focusTarget]
        requester?.requestFocus()
    }
    LaunchedEffect(vm.error) { if (vm.error != null) vm.requestFocus("retry") }
    val goBack: () -> Unit = {
        when {
            vm.dialog != null -> vm.closeDialog()
            vm.controlsVisible -> vm.hideControls()
            vm.upNextIn != null -> vm.dismissUpNext()
            else -> onBack()
        }
    }
    BackHandler(onBack = goBack)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { key ->
            val event = key.nativeKeyEvent
            if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK && vm.dialog == null) {
                // Les boutons TV peuvent absorber Retour pour libérer leur focus : traiter la touche avant eux.
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) goBack()
                true
            } else {
                val decision = playerRemote(event.keyCode, event.action, event.repeatCount,
                    videoFocused = vm.focusedControl == "video", playPauseFocused = vm.focusedControl == "play",
                    nextFocused = vm.focusedControl == "next")
                decision.command?.let(vm::command)
                decision.consumed
            }
        }.focusRequester(videoFocus).onFocusChanged { if (it.isFocused) vm.onFocused("video") }.focusable(),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    playerHolder.view = this
                    player = vm.player
                    // Les commandes TV ont un seul propriétaire, même lorsque la barre est visible.
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    keepScreenOn = true
                }
            },
            update = { view ->
                view.subtitleView?.apply {
                    applyPrismeStyle(vm.style)
                    // La hauteur réelle de la barre laisse les sous-titres visibles au-dessus des commandes.
                    val padding = if (height > 0 && controlsHeight > 0) {
                        ((controlsHeight + subtitleGap) / height).coerceIn(0.08f, 0.65f)
                    } else 0.38f
                    setBottomPaddingFraction(if (vm.controlsVisible) padding else 0.08f)
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (vm.controlsVisible) {
            val shadeHeight = with(density) { controlsHeight.toDp() } + 104.dp
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(shadeHeight.coerceAtMost(maxHeight))
                .background(Brush.verticalGradient(
                    0f to Color.Transparent, 0.43f to Color.Black.copy(alpha = 0.60f),
                    0.76f to Color.Black.copy(alpha = 0.88f), 1f to Color.Black,
                )))
        }
        if (vm.buffering) Text("Chargement…", color = Color.White, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp)).padding(16.dp))
        vm.error?.let { message ->
            Column(
                Modifier.align(Alignment.Center).width(520.dp).background(PrismeSurface, RoundedCornerShape(12.dp)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(message, style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { vm.retry(); vm.requestFocus("video") },
                    modifier = Modifier.focusRequester(checkNotNull(controls["retry"])).onFocusChanged { if (it.isFocused) vm.onFocused("retry") },
                    scale = FixedButtonScale) {
                    Text("Réessayer")
                }
            }
        }
        if (vm.controlsVisible) PlayerControls(
            vm, controls, videoFocus, wide = maxWidth >= 940.dp, onHeightChanged = { controlsHeight = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        val next = vm.nextEpisode
        val seconds = vm.upNextIn
        if (next != null && seconds != null) UpNextCard(
            next, seconds, onClick = vm::playNext,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 44.dp, bottom = if (vm.controlsVisible) with(density) { controlsHeight.toDp() } + 12.dp else 40.dp)
                .focusRequester(controls.getValue("next"))
                .onFocusChanged { if (it.isFocused) vm.onFocused("next") },
        )
        if (dialogOpen) FrozenBlurBackdrop(frozenFrame)
    }

    val mediaKey: (KeyEvent) -> Boolean = { key ->
        val event = key.nativeKeyEvent
        val decision = playerRemote(event.keyCode, event.action, event.repeatCount, videoFocused = false, playPauseFocused = false)
        decision.command?.let(vm::command)
        decision.consumed
    }
    when (vm.dialog) {
        PlayerDialog.Audio -> {
            val options = vm.audioTracks.map { DialogChoice(it.id, it.title, it.description, it.selected) }
            PlayerChoiceDialog("Langue audio", options, vm::chooseAudio, vm::closeDialog, mediaKey)
        }
        PlayerDialog.Subtitles -> {
            val options = listOf(DialogChoice("off", "Aucun", "", vm.subtitleTracks.none { it.selected })) +
                vm.subtitleTracks.map { DialogChoice(it.id, it.title, it.description, it.selected) }
            PlayerChoiceDialog("Sous-titres", options, { vm.chooseSubtitle(it.takeUnless { id -> id == "off" }) }, vm::closeDialog, mediaKey)
        }
        PlayerDialog.Appearance -> SubtitleStyleDialog(
            style = vm.style, onChange = vm::updateStyle, onDismiss = vm::closeDialog,
            initialFocusKey = vm.styleFocusKey, onFocused = { vm.styleFocusKey = it },
            bitmapSelected = vm.subtitleTracks.any { it.selected && it.bitmap }, onMediaKey = mediaKey, glass = true,
        )
        PlayerDialog.Speed -> {
            val options = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map {
                DialogChoice(it.toString(), "${it.toString().replace('.', ',')}×", "", it == vm.speed)
            }
            PlayerChoiceDialog("Vitesse de lecture", options, { vm.changeSpeed(it.toFloat()) }, vm::closeDialog, mediaKey)
        }
        null -> Unit
    }
}

@Composable
private fun PlayerControls(
    vm: PlayerViewModel,
    requesters: Map<String, FocusRequester>,
    videoFocus: FocusRequester,
    wide: Boolean,
    onHeightChanged: (Int) -> Unit,
    modifier: Modifier,
) {
    val playFocus = requesters.getValue("play")
    val optionsFocus = requesters.getValue(if (vm.audioTracks.isEmpty()) "subtitles" else "audio")
    val aboveControls = if (vm.upNextIn != null) requesters.getValue("next") else videoFocus
    val primaryDirection = Modifier.focusProperties { up = aboveControls; down = optionsFocus }
    val (playLabel, playIcon) = when {
        vm.ended -> "Revoir" to PrismeIcons.Restart
        vm.playWhenReady -> "Pause" to PrismeIcons.Pause
        else -> "Lire" to PrismeIcons.Play
    }
    Column(
        modifier.fillMaxWidth().onSizeChanged { onHeightChanged(it.height) }
            .padding(start = if (wide) 44.dp else 24.dp, end = if (wide) 44.dp else 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { PlaybackTitle(vm) }
            val status = when {
                vm.ended -> "Lecture terminée"
                !vm.playWhenReady -> "En pause"
                else -> "Lecture"
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!vm.playWhenReady && !vm.ended) {
                    Icon(PrismeIcons.Pause, null, modifier = Modifier.size(14.dp), tint = Color.White)
                }
                Text(status, style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val clockStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
            Text(playbackTime(vm.positionMs), style = clockStyle, color = Color.White)
            val progress = if (vm.durationMs > 0) (vm.positionMs.toFloat() / vm.durationMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.weight(1f).height(10.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.32f), CircleShape))
                if (progress > 0f) {
                    Box(Modifier.fillMaxWidth(progress).height(10.dp), contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White, CircleShape))
                        if (!vm.playWhenReady) Box(Modifier.align(Alignment.CenterEnd).size(7.dp).background(Color.White, CircleShape))
                    }
                }
            }
            Text(if (vm.durationMs > 0) playbackTime(vm.durationMs) else "--:--",
                style = clockStyle, color = PrismeMuted)
        }
        // Libellé du picto sélectionné : état local, le ViewModel (partagé avec le mobile) reste inchangé.
        var focusedOption by remember { mutableStateOf<PlayerOption?>(null) }
        Box(Modifier.fillMaxWidth().height(if (wide) 60.dp else 112.dp)) {
            // Commandes compactes de Prisme Mobile : trois boutons ronds, la lecture au centre.
            Row(
                Modifier.align(if (wide) Alignment.Center else Alignment.TopCenter),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundControl(vm, "backward", "Reculer de 10 secondes", PrismeIcons.SkipBack, requesters.getValue("backward"),
                    size = 52.dp, badge = "10 s", modifier = primaryDirection) {
                    vm.command(RemoteCommand.Backward)
                }
                RoundControl(vm, "play", playLabel, playIcon, playFocus, size = 60.dp, primary = true,
                    enabled = vm.error == null, modifier = primaryDirection) { vm.command(RemoteCommand.Toggle) }
                RoundControl(vm, "forward", "Avancer de 30 secondes", PrismeIcons.SkipForward, requesters.getValue("forward"),
                    size = 52.dp, badge = "30 s",
                    modifier = Modifier.focusProperties { if (wide) right = optionsFocus }.then(primaryDirection)) {
                    vm.command(RemoteCommand.Forward)
                }
            }
            Row(
                Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pictos seuls, comme sur mobile : le libellé du picto sélectionné s'affiche à côté, à place fixe.
                Text(focusedOption?.label.orEmpty(), style = MaterialTheme.typography.labelLarge, color = Color.White,
                    textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(92.dp))
                Row(
                    Modifier.focusRestorer().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    playerOptions.forEach { option ->
                        val requester = requesters.getValue(option.id)
                        RoundControl(vm, option.id, option.label, option.icon, requester, size = 46.dp,
                            modifier = Modifier.focusProperties {
                                up = playFocus
                                if (wide && requester == optionsFocus) left = requesters.getValue("forward")
                            },
                            enabled = option.id != "audio" || vm.audioTracks.isNotEmpty(),
                            onFocus = { has -> if (has) focusedOption = option else if (focusedOption == option) focusedOption = null },
                        ) { vm.openDialog(option.dialog) }
                    }
                }
            }
        }
    }
}

/** Proposée sur les dernières secondes : OK enchaîne tout de suite, Retour laisse finir l'épisode. */
@Composable
private fun UpNextCard(episode: Item, seconds: Int, onClick: () -> Unit, modifier: Modifier) {
    val density = LocalDensity.current
    val thumb = remember(episode.id) {
        with(density) { Graph.client.landscapeUrl(episode, 128.dp.roundToPx(), 72.dp.roundToPx()) }
    }
    Surface(
        onClick = onClick,
        modifier = modifier.width(380.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = PrismeSurface, contentColor = Color.White,
            focusedContainerColor = PrismeSurface, focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, PrismeFocus))),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = thumb, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(6.dp)).background(Background),
            )
            Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Épisode suivant", style = MaterialTheme.typography.titleSmall)
                Text(listOfNotNull(episode.episodeLabel, episode.name).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (seconds > 0) "Dans $seconds s" else "OK pour lancer",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = PrismeMuted)
            }
        }
    }
}

@Composable
private fun PlaybackTitle(vm: PlayerViewModel) {
    val density = LocalDensity.current
    // Un épisode reprend le logo de sa série, même si Jellyfin ne l'a pas joint à l'épisode.
    val url = with(density) { vm.titleLogoUrl(208.dp.roundToPx(), 60.dp.roundToPx()) }
    var logoVisible by remember(url) { mutableStateOf(false) }
    Box(Modifier.height(60.dp), contentAlignment = Alignment.BottomStart) {
        if (url != null) {
            AsyncImage(
                model = url, contentDescription = vm.title.takeIf { logoVisible },
                modifier = Modifier.size(208.dp, 60.dp), alignment = Alignment.BottomStart, contentScale = ContentScale.Fit,
                onSuccess = { logoVisible = true }, onError = { logoVisible = false },
            )
        }
        if (!logoVisible) {
            Text(vm.title, style = PrismeDisplay.copy(fontSize = 31.sp, lineHeight = 34.sp),
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Bouton rond du lecteur. Sa taille ne change jamais : le focus se voit à l'anneau blanc
 * et, pour les boutons secondaires, au fond qui devient clair.
 */
@Composable
private fun RoundControl(
    vm: PlayerViewModel,
    id: String,
    label: String,
    icon: ImageVector,
    requester: FocusRequester,
    size: Dp,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    badge: String? = null,
    onFocus: (Boolean) -> Unit = {},
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(size).focusRequester(requester)
            .onFocusChanged { focused = it.isFocused; onFocus(it.isFocused); if (it.isFocused) vm.onFocused(id) }
            .semantics { contentDescription = label },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, contentColor = Color.White,
            focusedContainerColor = Color.Transparent, focusedContentColor = Color.White,
            disabledContainerColor = Color.Transparent, disabledContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        val fill = when {
            primary && enabled -> PrismeLightButton
            focused -> SolidColor(Color.White)
            else -> SolidColor(PrismeSurface.copy(alpha = 0.72f))
        }
        val tint = when {
            !enabled -> PrismeMuted.copy(alpha = 0.55f)
            primary || focused -> Background
            else -> Color.White
        }
        Box(
            Modifier.fillMaxSize()
                .then(if (focused) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
                .padding(4.dp).clip(CircleShape).background(fill)
                .border(1.dp, Color.White.copy(alpha = if (primary && enabled) 0.56f else 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, contentDescription = null, tint = tint,
                    modifier = Modifier.size(if (primary) 26.dp else if (badge != null) 17.dp else 20.dp))
                if (badge != null) Text(badge, color = tint, fontSize = 9.sp, lineHeight = 10.sp, maxLines = 1)
            }
        }
    }
}

private data class DialogChoice(val id: String, val title: String, val description: String, val selected: Boolean)

@Composable
private fun PlayerChoiceDialog(
    title: String, choices: List<DialogChoice>, onChoose: (String) -> Unit, onDismiss: () -> Unit,
    onMediaKey: (KeyEvent) -> Boolean,
) {
    val options = choices.ifEmpty { listOf(DialogChoice("close", "Fermer", "Aucune piste disponible", true)) }
    val initialId = remember { options.firstOrNull { it.selected }?.id ?: options.first().id }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = options.indexOfFirst { it.id == initialId }.coerceAtLeast(0))
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; requester.requestFocus() }
    Dialog(onDismissRequest = onDismiss) {
        NoDialogDim()
        Column(
            Modifier.width(480.dp).glassPanel(RoundedCornerShape(14.dp)).onPreviewKeyEvent(onMediaKey).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            PivotScroll(0.2f) {
                LazyColumn(
                    state = state, modifier = Modifier.fillMaxWidth().height(280.dp).focusRestorer(),
                    verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(options, key = { it.id }) { option ->
                        Button(
                            onClick = { if (option.id == "close") onDismiss() else onChoose(option.id) },
                            modifier = Modifier.fillMaxWidth()
                                .semantics { selected = option.selected }
                                .then(if (option.id == initialId) Modifier.focusRequester(requester) else Modifier),
                            colors = ButtonDefaults.colors(
                                containerColor = if (option.selected) PrismeAction else PrismeSurface,
                                contentColor = Color.White, focusedContainerColor = PrismeAction, focusedContentColor = Color.White,
                            ),
                            scale = FixedButtonScale,
                            // Sans ce contour, le choix actif aurait la même apparence avec ou sans le focus.
                            border = ButtonDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White))),
                        ) {
                            Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
                                if (option.selected) Icon(PrismeIcons.Check, contentDescription = null,
                                    modifier = Modifier.width(16.dp).height(16.dp))
                            }
                            Column {
                                Text(option.title, style = MaterialTheme.typography.labelLarge)
                                if (option.description.isNotBlank()) Text(option.description, style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Text("OK pour sélectionner · Retour pour fermer", style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.5f))
        }
    }
}

private fun playbackTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%02d:%02d".format(seconds / 60, seconds % 60)
}
