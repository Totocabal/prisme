package fr.thomas.jellyfintv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.theme.Background
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import fr.thomas.jellyfintv.ui.theme.PrismeSurface

enum class CardShape(val width: Dp, val height: Dp, val isLandscape: Boolean = false) {
    Poster(140.dp, 210.dp),
    Landscape(260.dp, 146.dp, true),
    CinemaLandscape(180.dp, 101.dp, true),
    CinemaPoster(128.dp, 192.dp),
    CompactPoster(112.dp, 168.dp),
    DensePoster(92.dp, 138.dp),
}

/**
 * Carte d'affiche. Clic = action directe (lecture ou série), appui long = actions rapides.
 * [requestFocus] permet de redonner le focus à cette carte (retour en arrière, saut par lettre…).
 */
@Composable
fun PosterCard(
    item: Item,
    shape: CardShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    requestFocus: Boolean = false,
    overlayTitle: Boolean = false,
    subtitleOverride: String? = null,
    focusRequestToken: Int = 0,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(requestFocus, focusRequestToken) {
        if (requestFocus) {
            val alreadyFocused = focused
            runCatching {
                focusRequester.requestFocus()
                if (alreadyFocused) onFocused()
            }
        }
    }

    val density = LocalDensity.current
    val context = LocalContext.current
    // Préchargement du logo dès qu'une carte reste un instant sous le focus : la fiche et le grand visuel
    // de l'accueil l'affichent ensuite sans attente.
    LaunchedEffect(focused, item.id) {
        if (focused && (item.type == "Movie" || item.isSeries || item.isEpisode)) {
            kotlinx.coroutines.delay(120)
            prefetchLogo(context, density, item)
        }
    }
    val w = with(density) { shape.width.roundToPx() }
    val h = with(density) { shape.height.roundToPx() }
    val url = remember(item, shape, w, h) {
        if (shape.isLandscape) Graph.client.landscapeUrl(item, w, h)
        else Graph.client.posterUrl(item, w, h)
    }
    val request = remember(url, w, h, context) {
        ImageRequest.Builder(context).data(url).size(w, h).crossfade(150).build()
    }
    val title = if (item.isEpisode) item.seriesName ?: item.name else item.name

    Column(modifier.width(shape.width)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .size(shape.width, shape.height)
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = CardDefaults.shape(RoundedCornerShape(7.dp)),
            scale = CardDefaults.scale(focusedScale = 1.025f),
            border = CardDefaults.border(focusedBorder = Border(BorderStroke(2.dp, PrismeFocus))),
        ) {
            Box(Modifier.fillMaxSize().background(PrismeSurface)) {
                AsyncImage(
                    model = request,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (overlayTitle) {
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().height(64.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)))),
                    )
                    Text(
                        text = listOfNotNull(title, item.episodeLabel).joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 16.dp),
                    )
                }
                val percent = item.userData?.playedPercentage
                    ?: if (item.durationMs > 0) item.resumePositionMs * 100.0 / item.durationMs else null
                if (percent != null && percent > 0 && item.userData?.played != true) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = if (overlayTitle) 10.dp else 0.dp, vertical = if (overlayTitle) 7.dp else 0.dp)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.25f), CircleShape),
                    ) {
                        Box(Modifier.fillMaxWidth((percent / 100.0).toFloat().coerceIn(0.03f, 1f))
                            .height(4.dp).background(MaterialTheme.colorScheme.secondary, CircleShape))
                    }
                }
                if (item.userData?.played == true) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(PrismeIcons.Check, contentDescription = "Vu", modifier = Modifier.size(16.dp), tint = Background)
                    }
                }
            }
        }
        if (overlayTitle) return@Column
        val subtitle = if (subtitleOverride != null) subtitleOverride
        else if (item.isEpisode) listOfNotNull(item.episodeLabel, item.name).joinToString(" · ")
        else if (item.isCollection) "Saga"
        else item.productionYear?.toString()
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (focused) Color.White else PrismeFocus.copy(alpha = 0.86f),
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PrismeMuted,
                maxLines = if (subtitleOverride != null) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
