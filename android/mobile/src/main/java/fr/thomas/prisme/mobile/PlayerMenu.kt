@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.thomas.prisme.mobile

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.ui.PlayerView
import fr.thomas.jellyfintv.ui.player.PlayerDialog
import fr.thomas.jellyfintv.ui.player.PlayerTrackOption
import fr.thomas.jellyfintv.ui.player.PlayerViewModel
import fr.thomas.jellyfintv.ui.theme.PrismeIcons

@Composable
internal fun PlayerMenu(vm: PlayerViewModel, dialog: PlayerDialog, video: PlayerView?) {
    val (title, icon) = when (dialog) {
        PlayerDialog.Audio -> "Langue audio" to PrismeIcons.Audio
        PlayerDialog.Subtitles -> "Sous-titres" to PrismeIcons.Subtitles
        PlayerDialog.Speed -> "Vitesse de lecture" to PrismeIcons.Speed
        PlayerDialog.Appearance -> "Apparence" to PrismeIcons.Appearance
    }
    val frame = rememberMenuFrame(video?.videoSurfaceView as? SurfaceView)
    val frameAlpha by animateFloatAsState(if (frame == null) 0f else 0.94f, tween(170), label = "Fondu du décor")
    val panel = RoundedCornerShape(24.dp)
    Dialog(onDismissRequest = vm::closeDialog, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.widthIn(max = 436.dp).fillMaxWidth().padding(16.dp)
            .clip(panel).background(Ink).border(1.dp, Color.White.copy(alpha = 0.24f), panel),
        ) {
            val menuHeight = (maxHeight - 78.dp).coerceIn(48.dp, 320.dp)
            frame?.let {
                Image(it, null, Modifier.matchParentSize().blur(32.dp, BlurredEdgeTreatment.Unbounded),
                    alpha = frameAlpha, contentScale = ContentScale.Crop)
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color(0xFF151929).copy(alpha = 0.78f), Ink.copy(alpha = 0.60f), Ink.copy(alpha = 0.86f),
            ))))
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Glyph(icon, Modifier.size(23.dp), Accent)
                    Label(title, Modifier.weight(1f), size = 21, weight = FontWeight.SemiBold)
                    Box(Modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = "Fermer" }
                        .clickable(role = Role.Button, onClick = vm::closeDialog),
                        contentAlignment = Alignment.Center) {
                        Glyph(CloseMenu, Modifier.size(19.dp))
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.heightIn(max = menuHeight),
                ) {
                    when (dialog) {
                        PlayerDialog.Audio -> items(vm.audioTracks, key = { it.id }) { track ->
                            TrackChoice(track) { vm.chooseAudio(track.id) }
                        }
                        PlayerDialog.Subtitles -> {
                            item("aucun") {
                                MenuChoice("Aucun", "", vm.subtitleTracks.none { it.selected }) { vm.chooseSubtitle(null) }
                            }
                            items(vm.subtitleTracks, key = { it.id }) { track ->
                                TrackChoice(track) { vm.chooseSubtitle(track.id) }
                            }
                        }
                        PlayerDialog.Speed -> items(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f), key = { it }) { speed ->
                            val name = if (speed == 1f) "Normale · 1×" else "${speed.toString().replace('.', ',')}×"
                            MenuChoice(name, "", vm.speed == speed) { vm.changeSpeed(speed) }
                        }
                        PlayerDialog.Appearance -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackChoice(track: PlayerTrackOption, onClick: () -> Unit) =
    MenuChoice(track.title, track.description, track.selected, onClick)

@Composable
private fun MenuChoice(title: String, detail: String, active: Boolean, onClick: () -> Unit) {
    val tint = if (active) Ink else Air
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
        .background(if (active) PrismLight else SolidColor(Ink.copy(alpha = 0.31f)))
        .semantics { selected = active }.clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 13.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label(title, color = tint, weight = FontWeight.SemiBold)
            if (detail.isNotBlank()) Label(detail, color = if (active) Ink.copy(alpha = 0.8f) else Muted, size = 12)
        }
        if (active) Glyph(PrismeIcons.Check, Modifier.size(20.dp), Ink)
    }
}

@Composable
private fun rememberMenuFrame(surface: SurfaceView?): androidx.compose.ui.graphics.ImageBitmap? {
    var frame by remember(surface) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    DisposableEffect(surface) {
        var active = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && surface != null) {
            copyMenuFrame(surface) { bitmap ->
                if (active) frame = bitmap.asImageBitmap() else bitmap.recycle()
            }
        }
        onDispose { active = false }
    }
    return frame
}

@RequiresApi(Build.VERSION_CODES.N)
private fun copyMenuFrame(surface: SurfaceView, onFrame: (Bitmap) -> Unit) {
    if (!surface.holder.surface.isValid || surface.width <= 0 || surface.height <= 0) return
    // Une seule petite image par ouverture suffit, sans toucher à la surface du décodeur.
    val size = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 112 else 15
    val scale = size.toFloat() / maxOf(surface.width, surface.height)
    val bitmap = Bitmap.createBitmap((surface.width * scale).toInt().coerceAtLeast(1),
        (surface.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    try {
        PixelCopy.request(surface, bitmap, { result ->
            if (result == PixelCopy.SUCCESS) onFrame(bitmap) else bitmap.recycle()
        }, Handler(Looper.getMainLooper()))
    } catch (_: IllegalArgumentException) {
        // La surface peut disparaître entre la vérification et la copie.
        bitmap.recycle()
    }
}

internal val EnterFullscreen = playerLine("Plein écran", "M9,4H4V9 M15,4H20V9 M4,15V20H9 M20,15V20H15")
internal val ExitFullscreen = playerLine("Quitter le plein écran", "M4,9H9V4 M20,9H15V4 M9,20V15H4 M15,20V15H20")
internal val FrameZoom = playerLine("Cadrage", "M4,7H20V17H4Z M9,14L15,10 M12,10H15V13")
private val CloseMenu = playerLine("Fermer", "M6,6L18,18 M18,6L6,18")

private fun playerLine(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Air),
            strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .build()
