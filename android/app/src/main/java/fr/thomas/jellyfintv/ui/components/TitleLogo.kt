package fr.thomas.jellyfintv.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.imageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import kotlinx.coroutines.delay

/** Taille unique de téléchargement des logos : préchargement et affichage partagent le même cache. */
private val LogoWidth = 380.dp
private val LogoHeight = 118.dp

/**
 * Logos à essayer, dans l'ordre (même règle que Prisme Mobile) :
 * un épisode prend celui de sa série ; une saga le sien, sinon celui du film qui la représente
 * (films regroupés par Prisme) ou de son premier film.
 */
private fun logoCandidates(item: Item, firstFilmId: String?): List<String> = when {
    item.isEpisode -> listOf(item.seriesId ?: item.id)
    item.isCollection -> item.artworkItemId?.let(::listOf) ?: listOfNotNull(item.id, firstFilmId)
    else -> listOf(item.id)
}

private fun logoRequest(context: Context, density: Density, itemId: String): ImageRequest = with(density) {
    val w = LogoWidth.roundToPx()
    val h = LogoHeight.roundToPx()
    ImageRequest.Builder(context).data(Graph.client.movieLogoUrl(itemId, w, h))
        .size(w, h).scale(Scale.FIT).crossfade(false).build()
}

/** Télécharge le logo en avance (au focus d'une carte) pour qu'il s'affiche sans délai ensuite. */
fun prefetchLogo(context: Context, density: Density, item: Item) {
    val id = logoCandidates(item, null).first()
    if (id in Graph.client.moviesWithoutLogo) return
    context.imageLoader.enqueue(logoRequest(context, density, id))
}

/**
 * Logo du titre (fourni par Jellyfin, transparent) s'il existe ; sinon le titre en texte.
 * Pendant un court instant on n'affiche rien, plutôt qu'un titre aussitôt remplacé par le logo.
 */
@Composable
fun TitleLogo(
    item: Item, title: String, style: TextStyle, scale: Float = 1f, maxLines: Int = 2,
    firstFilmId: String? = null,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val candidates = remember(item.id, item.seriesId, item.artworkItemId, firstFilmId) {
        logoCandidates(item, firstFilmId).filterNot { it in Graph.client.moviesWithoutLogo }
    }
    // Logo essayé ; au-delà de la liste, le titre en texte.
    var index by remember(candidates) { mutableIntStateOf(0) }
    var loaded by remember(candidates) { mutableStateOf(false) }
    val id = candidates.getOrNull(index)
    val request = remember(id, density) { id?.let { logoRequest(context, density, it) } }
    var waited by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { delay(350); waited = true }
    Box(contentAlignment = Alignment.BottomStart) {
        if (request != null) {
            AsyncImage(
                model = request, contentDescription = title.takeIf { loaded },
                modifier = Modifier.size(LogoWidth * scale, LogoHeight * scale),
                alignment = Alignment.BottomStart, contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                onError = { Graph.client.moviesWithoutLogo.add(id!!); loaded = false; index++ },
            )
        }
        if (id == null || (!loaded && waited)) {
            Text(title, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
    }
}
