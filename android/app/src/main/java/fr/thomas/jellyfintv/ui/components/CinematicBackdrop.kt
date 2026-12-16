package fr.thomas.jellyfintv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil.compose.AsyncImage
import coil.request.ImageRequest
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.theme.Background

/** Un seul fond, dimensionné en pixels ; les dégradés assurent la lisibilité sans flou. */
@Composable
fun CinematicBackdrop(item: Item, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val w = with(density) { maxWidth.roundToPx() }
        val h = with(density) { maxHeight.roundToPx() }
        val url = remember(item.id, item.backdropImageTags, item.parentBackdropItemId, item.imageTags, w, h) {
            Graph.client.backdropUrl(item, w, h) ?: Graph.client.landscapeUrl(item, w, h)
        }
        val request = remember(url, w, h, context) {
            ImageRequest.Builder(context).data(url).size(w, h).crossfade(150).build()
        }
        AsyncImage(
            model = request, contentDescription = null, contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd, modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to Background, 0.22f to Background.copy(alpha = 0.94f),
            0.54f to Color(0xA6172034), 0.9f to Color(0x25303762), 1f to Color.Transparent,
        )))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Background.copy(alpha = 0.22f), 0.53f to Color.Transparent, 1f to Background,
        )))
    }
}
