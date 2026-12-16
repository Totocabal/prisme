package fr.thomas.jellyfintv.ui.components

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Panneau « verre dépoli » : translucide, fin liseré clair, cohérent avec le fondu du lecteur. */
fun Modifier.glassPanel(shape: Shape): Modifier =
    this.background(Color(0xFF0B0F14).copy(alpha = 0.55f), shape)
        .border(1.dp, Color.White.copy(alpha = 0.14f), shape)

/** Supprime l'assombrissement uni que la fenêtre de dialogue pose par défaut. */
@Composable
fun NoDialogDim() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect { window?.setDimAmount(0f) }
}

/**
 * Capture l'image vidéo affichée, en très petite taille : agrandie puis floutée,
 * elle donne le fond flou des menus du lecteur sans coût pour la lecture.
 */
@OptIn(UnstableApi::class)
suspend fun captureVideoFrame(view: PlayerView?): ImageBitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
    val surface = view?.videoSurfaceView as? SurfaceView ?: return null
    if (surface.width == 0 || surface.height == 0 || !surface.holder.surface.isValid) return null
    // Plus petit sans flou matériel : l'agrandissement suffit alors à adoucir l'image.
    val divider = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 8 else 24
    val bitmap = Bitmap.createBitmap(
        (surface.width / divider).coerceAtLeast(1), (surface.height / divider).coerceAtLeast(1), Bitmap.Config.ARGB_8888,
    )
    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(surface, bitmap, { result ->
                if (continuation.isActive) continuation.resume(if (result == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null)
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            if (continuation.isActive) continuation.resume(null)
        }
    }
}

/** Fond plein écran des menus du lecteur : image figée floutée, légèrement assombrie. */
@Composable
fun FrozenBlurBackdrop(frame: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        if (frame != null) {
            Image(
                bitmap = frame, contentDescription = null, contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(24.dp) else Modifier),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (frame != null) 0.30f else 0.55f)))
    }
}

/**
 * Flou de tout l'écran de l'appli pendant qu'un menu (appui long) est ouvert.
 * Le menu étant une fenêtre à part, il reste net au-dessus.
 */
object ScreenBlur {
    var active by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    @Composable
    fun WhileShown() {
        androidx.compose.runtime.DisposableEffect(Unit) {
            active++
            onDispose { active-- }
        }
    }
}

/** À appliquer à la racine de l'interface. */
@Composable
fun BlurredWhenMenuOpen(content: @Composable () -> Unit) {
    val blurred = ScreenBlur.active > 0
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .then(if (blurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(20.dp) else Modifier),
            propagateMinConstraints = true,
        ) { content() }
        if (blurred) {
            Box(Modifier.fillMaxSize().background(
                Color.Black.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.30f else 0.55f),
            ))
        }
    }
}
