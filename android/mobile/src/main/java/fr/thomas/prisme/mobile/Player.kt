@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.thomas.prisme.mobile

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.widget.Toast
import android.widget.SeekBar
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import fr.thomas.jellyfintv.ui.player.PlayerDialog
import fr.thomas.jellyfintv.ui.player.PlayerViewModel
import fr.thomas.jellyfintv.ui.player.RemoteCommand
import fr.thomas.jellyfintv.ui.player.applyPrismeStyle
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import kotlin.math.roundToInt

private enum class Framing(val title: String, val resizeMode: Int, val zoom: Float = 1f) {
    Original("Format original", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    Fill("Remplir l’écran", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    Extra("Zoom renforcé", AspectRatioFrameLayout.RESIZE_MODE_ZOOM, 1.15f);

    fun next(): Framing = entries[(ordinal + 1) % entries.size]
}

@Composable
internal fun MobilePlayer(id: String, offset: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val vm: PlayerViewModel = viewModel { PlayerViewModel(context.applicationContext, id, offset) }
    val owner = activity as? LifecycleOwner ?: LocalLifecycleOwner.current
    var manualLandscape by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var framing by rememberSaveable { mutableStateOf(Framing.Original) }
    var framingToast by remember { mutableStateOf<Toast?>(null) }
    DisposableEffect(Unit) { onDispose { framingToast?.cancel() } }

    DisposableEffect(owner, activity, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && activity?.isChangingConfigurations != true) {
                vm.pauseForBackground()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        onDispose { if (activity != null && previous != null) activity.requestedOrientation = previous }
    }
    LaunchedEffect(activity, manualLandscape) {
        val landscape = manualLandscape
        if (activity != null && landscape != null) {
            activity.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val close = {
        vm.pauseForBackground()
        onBack()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val landscape = maxWidth > maxHeight
        LaunchedEffect(vm, landscape) { vm.setControlsAutoHide(landscape) }
        PlayerSystemBars(activity, landscape)

        val fullscreen = { manualLandscape = !landscape; vm.showControls() }
        val back = {
            if (manualLandscape == true) {
                manualLandscape = false
                vm.showControls()
            } else close()
        }
        BackHandler(enabled = vm.dialog == null, onBack = back)

        val activeFraming = if (landscape) framing else Framing.Original
        Video(vm, back, landscape, fullscreen, activeFraming) {
            framing = framing.next()
            framingToast?.cancel()
            framingToast = Toast.makeText(context, framing.title, Toast.LENGTH_SHORT).also { it.show() }
            vm.showControls()
        }
    }
}

@Composable
private fun Video(
    vm: PlayerViewModel,
    onBack: () -> Unit,
    landscape: Boolean,
    onFullscreen: () -> Unit,
    framing: Framing,
    onFraming: () -> Unit,
) {
    var videoView by remember { mutableStateOf<PlayerView?>(null) }
    Box(Modifier.fillMaxSize().clip(RectangleShape).background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = vm.player
                    // Compose possède les commandes tactiles et leur temporisation.
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    videoView = this
                }
            },
            update = { view ->
                view.resizeMode = framing.resizeMode
                view.videoSurfaceView?.apply {
                    if (scaleX != framing.zoom) scaleX = framing.zoom
                    if (scaleY != framing.zoom) scaleY = framing.zoom
                }
                view.subtitleView?.applyPrismeStyle(vm.style)
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        val playing = vm.playWhenReady && !vm.ended
        val show = !landscape || vm.controlsVisible || !playing
        val pictureAction = when {
            !landscape && playing -> "Mettre en pause la vidéo"
            !landscape -> "Lire la vidéo"
            show && playing -> "Masquer les commandes"
            else -> "Afficher les commandes"
        }
        Box(Modifier.fillMaxSize().semantics { contentDescription = pictureAction }.clickable(
            enabled = vm.error == null, interactionSource = remember { MutableInteractionSource() },
            indication = null, role = Role.Button,
        ) {
            when {
                !landscape -> vm.command(RemoteCommand.Toggle)
                show && playing -> vm.hideControls()
                else -> vm.showControls()
            }
        })
        AnimatedVisibility(show, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            val insets = if (landscape) Modifier.windowInsetsPadding(WindowInsets.displayCutout) else Modifier
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Ink.copy(alpha = 0.90f), 0.23f to Color.Transparent,
                0.60f to Color.Transparent, 1f to Ink.copy(alpha = 0.95f),
            )).then(insets)) {
                OverlayControls(vm, onBack, onFullscreen, landscape, framing, onFraming)
            }
        }
        if (!show && vm.upNextIn != null) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp)) { UpNext(vm) }
        if (vm.buffering) Label("Chargement…", Modifier.align(Alignment.Center)
            .background(Ink.copy(alpha = 0.9f), shape).padding(10.dp))
        vm.error?.let { message ->
            Box(Modifier.align(Alignment.Center).widthIn(max = 430.dp).padding(horizontal = 24.dp)
                .clip(shape).background(Ink).clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) {},
            ) {
                Status(message, vm::retry)
            }
        }
    }
    vm.dialog?.let { PlayerMenu(vm, it, videoView) }
}

@Composable
private fun BoxScope.OverlayControls(
    vm: PlayerViewModel, onBack: () -> Unit, onFullscreen: () -> Unit,
    landscape: Boolean, framing: Framing, onFraming: () -> Unit,
) {
    if (landscape) {
        BackButton(onBack, Modifier.align(Alignment.TopStart).padding(10.dp))
        Transport(vm, Modifier.align(Alignment.Center))
    } else {
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            MediaTitle(vm.title, vm::titleLogoUrl, Modifier.weight(1f), width = 188.dp, height = 50.dp, size = 22)
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 920.dp).fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = if (landscape) 6.dp else 12.dp)) {
        if (vm.upNextIn != null) UpNext(vm)
        else if (landscape) MediaTitle(vm.title, vm::titleLogoUrl, width = 160.dp, height = 34.dp, size = 18)
        if (!landscape) Transport(vm, Modifier.fillMaxWidth().padding(bottom = 2.dp))
        Progress(vm)
        PlayerOptions(vm, onFullscreen, landscape, framing, onFraming)
    }
}

@Composable
private fun Transport(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    val primary = when {
        vm.ended -> "Revoir" to PrismeIcons.Restart
        vm.playWhenReady -> "Pause" to PrismeIcons.Pause
        else -> "Lire" to PrismeIcons.Play
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportButton("Reculer de 10 secondes", PrismeIcons.SkipBack, enabled = vm.seekable, badge = "10 s") {
            vm.command(RemoteCommand.Backward)
        }
        TransportButton(primary.first, primary.second, primary = true, enabled = vm.error == null) {
            vm.command(RemoteCommand.Toggle)
        }
        TransportButton("Avancer de 30 secondes", PrismeIcons.SkipForward, enabled = vm.seekable, badge = "30 s") {
            vm.command(RemoteCommand.Forward)
        }
    }
}

@Composable
private fun TransportButton(
    title: String, icon: ImageVector, primary: Boolean = false, enabled: Boolean = true,
    badge: String? = null, onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> Muted.copy(alpha = 0.65f)
        primary -> Ink
        else -> Air
    }
    Column(
        Modifier.size(if (primary) 60.dp else 54.dp).clip(CircleShape)
            .background(if (primary && enabled) PrismLight else SolidColor(Surface.copy(alpha = 0.72f)))
            .border(1.dp, Color.White.copy(alpha = if (primary && enabled) 0.56f else 0.18f), CircleShape)
            .semantics { contentDescription = title }.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Glyph(icon, Modifier.size(if (primary) 28.dp else 19.dp), tint)
        if (badge != null) Label(badge, color = tint, size = 10)
    }
}

@Composable
private fun Progress(vm: PlayerViewModel) {
    val range = 10_000
    var preview by remember { mutableLongStateOf(-1L) }
    val duration by rememberUpdatedState(vm.durationMs)
    fun position(progress: Int) = (duration.toDouble() * progress / range).toLong()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(clock(if (preview >= 0L) preview else vm.positionMs), size = 12)
        AndroidView(
            factory = { context ->
                SeekBar(context).apply {
                    max = range
                    contentDescription = "Progression"
                    progressTintList = ColorStateList.valueOf(Accent.toArgb())
                    thumbTintList = ColorStateList.valueOf(Accent.toArgb())
                    progressBackgroundTintList = ColorStateList.valueOf(Outline.toArgb())
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onStartTrackingTouch(bar: SeekBar) {
                            preview = position(bar.progress)
                            vm.showControls(autoHide = false)
                        }

                        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            if (preview >= 0L) preview = position(progress) else vm.seekTo(position(progress))
                        }

                        override fun onStopTrackingTouch(bar: SeekBar) {
                            vm.seekTo(position(bar.progress))
                            preview = -1L
                        }
                    })
                }
            },
            update = { bar ->
                bar.isEnabled = vm.seekable
                if (preview < 0L) {
                    val fraction = if (vm.durationMs > 0) vm.positionMs.toDouble() / vm.durationMs else 0.0
                    bar.progress = (fraction.coerceIn(0.0, 1.0) * range).roundToInt()
                }
            },
            onRelease = { it.setOnSeekBarChangeListener(null) },
            modifier = Modifier.weight(1f).height(44.dp),
        )
        Label(if (vm.durationMs > 0L) clock(vm.durationMs) else "–:––", color = Muted, size = 12)
    }
}

@Composable
private fun PlayerOptions(
    vm: PlayerViewModel, onFullscreen: () -> Unit, landscape: Boolean, framing: Framing, onFraming: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PlayerIcon("Audio", PrismeIcons.Audio, vm.audioTracks.isNotEmpty()) { vm.openDialog(PlayerDialog.Audio) }
            PlayerIcon("Sous-titres", PrismeIcons.Subtitles) { vm.openDialog(PlayerDialog.Subtitles) }
            PlayerIcon("Vitesse", PrismeIcons.Speed, vm.durationMs > 0L) { vm.openDialog(PlayerDialog.Speed) }
        }
        Row {
            if (landscape) PlayerIcon(framing.next().title, FrameZoom, tint = if (framing == Framing.Original) Air else Accent) {
                onFraming()
            }
            PlayerIcon(if (landscape) "Quitter le plein écran" else "Plein écran",
                if (landscape) ExitFullscreen else EnterFullscreen, onClick = onFullscreen)
        }
    }
}

@Composable
private fun PlayerIcon(title: String, icon: ImageVector, enabled: Boolean = true, tint: Color = Air, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = title }
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Glyph(icon, Modifier.size(23.dp), if (enabled) tint else Muted.copy(alpha = 0.42f))
    }
}

@Composable
private fun UpNext(vm: PlayerViewModel) {
    val seconds = vm.upNextIn ?: return
    Row(Modifier.clip(shape).background(Surface).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Action("Épisode suivant · ${seconds}s", vm::playNext, primary = true, icon = PrismeIcons.Play)
        Action("Masquer", vm::dismissUpNext)
    }
}

@Composable
private fun PlayerSystemBars(activity: Activity?, landscape: Boolean) {
    DisposableEffect(activity, landscape) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val formerBehavior = controller?.systemBarsBehavior
        if (landscape) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (landscape) {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                if (formerBehavior != null) controller?.systemBarsBehavior = formerBehavior
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun clock(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    val part = "%02d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$part" else part
}
