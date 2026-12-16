package fr.thomas.prisme.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import coil.compose.AsyncImage
import coil.request.ImageRequest
import android.content.Context
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.theme.PrismeIcons

internal val Ink = Color(0xFF0B0D14)
internal val Surface = Color(0xFF1B1E2A)
internal val Outline = Color(0xFF35394C)
internal val Accent = Color(0xFFD8DCFF)
internal val Air = Color(0xFFF6F4FC)
internal val Muted = Color(0xFFB4B7CA)
internal val shape = RoundedCornerShape(14.dp)
internal val PrismLight = Brush.verticalGradient(listOf(Color(0xFFF3F2FF), Color(0xFFC7CAFA)))
private val PanelLight = Brush.verticalGradient(listOf(Color(0xFF252837), Surface))
private val PanelLine = Color.White.copy(alpha = 0.13f)

internal val Manrope = FontFamily(
    Font(R.font.manrope_350, FontWeight(350)),
    Font(R.font.manrope_400),
    Font(R.font.manrope_600, FontWeight.SemiBold),
)

@Composable
internal fun Label(
    value: String, modifier: Modifier = Modifier, size: Int = 14,
    color: Color = Air, weight: FontWeight = FontWeight.Normal, lines: Int = Int.MAX_VALUE, tracking: Double = 0.0,
) {
    BasicText(value, modifier, style = TextStyle(
        color = color, fontSize = size.sp, fontFamily = Manrope, fontWeight = weight,
        lineHeight = (size * 1.36).sp, letterSpacing = tracking.sp,
    ), maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Glyph(icon: ImageVector, modifier: Modifier = Modifier.size(22.dp), tint: Color = Air) {
    androidx.compose.foundation.Image(rememberVectorPainter(icon), null, modifier, colorFilter = ColorFilter.tint(tint))
}

@Composable
internal fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp).clip(CircleShape).background(Ink.copy(alpha = 0.9f))
        .semantics { contentDescription = "Retour" }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val width = size.width
            val h = size.height
            val tip = androidx.compose.ui.geometry.Offset(width * 0.26f, h * 0.5f)
            drawLine(Air, tip, androidx.compose.ui.geometry.Offset(width * 0.61f, h * 0.2f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(Air, tip, androidx.compose.ui.geometry.Offset(width * 0.61f, h * 0.8f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun Action(
    title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    primary: Boolean = false, enabled: Boolean = true, icon: ImageVector? = null, overImage: Boolean = false,
) {
    val bright = primary && enabled
    val tint = if (bright) Ink else if (enabled) Air else Muted
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reflection by animateFloatAsState(if (bright && pressed) 0.62f else 0.26f, tween(150), label = "Reflet du bouton")
    val fill = when {
        bright -> PrismLight
        overImage -> SolidColor(Ink.copy(alpha = 0.66f))
        else -> PanelLight
    }
    Row(modifier.heightIn(min = 48.dp).clip(shape).background(fill)
        .border(1.dp, if (bright) Color.White.copy(alpha = 0.64f) else PanelLine, shape)
        .then(if (bright) Modifier.drawWithCache {
            val shine = Brush.radialGradient(listOf(Color.White.copy(alpha = reflection), Color.Transparent),
                center = Offset(size.width * 0.36f, 0f), radius = size.width * 0.60f)
            onDrawBehind { drawRect(shine) }
        } else Modifier)
        .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current,
            enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Glyph(icon, Modifier.size(19.dp), tint)
        Label(title, weight = FontWeight.SemiBold, color = tint)
    }
}

/** Cœur des favoris : seul à côté de « Lire », avec son libellé quand il n'y a rien à lire (série). */
@Composable
internal fun FavoriteButton(favorite: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, labelled: Boolean = false) {
    val label = if (favorite) "Retirer des favoris" else "Ajouter aux favoris"
    if (labelled) {
        Action(if (favorite) "Dans tes favoris" else "Ajouter aux favoris", onClick, modifier,
            icon = if (favorite) PrismeIcons.FavoriteOn else PrismeIcons.Favorite)
        return
    }
    Box(modifier.size(48.dp).clip(shape).background(PanelLight).border(1.dp, PanelLine, shape)
        .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
        .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(if (favorite) PrismeIcons.FavoriteOn else PrismeIcons.Favorite, Modifier.size(22.dp), if (favorite) Accent else Air)
    }
}

@Composable
internal fun PrismeSignature(modifier: Modifier = Modifier, large: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (large) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(painterResource(R.drawable.prisme_logo), null,
            Modifier.size(if (large) 44.dp else 24.dp))
        Label("PRISME", size = if (large) 36 else 20, weight = FontWeight(350), tracking = if (large) 5.0 else 3.2)
    }
}

@Composable
internal fun FilmImage(item: Item, modifier: Modifier = Modifier, fadeStart: Float = 0.42f, shadeTop: Boolean = false) {
    Box(modifier) {
        Artwork(item, Modifier.fillMaxSize(), wide = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to if (shadeTop) Ink.copy(alpha = 0.82f) else Color.Transparent,
            fadeStart to Color.Transparent,
            0.76f to Ink.copy(alpha = 0.74f),
            1f to Ink,
        )))
        Box(Modifier.matchParentSize().drawWithCache {
            val glow = Brush.radialGradient(listOf(Color(0xFF767DF2).copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.79f), radius = size.width * 0.72f)
            onDrawBehind { drawRect(glow) }
        })
    }
}

@Composable
internal fun Field(
    label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Label(label, color = Muted)
        BasicTextField(
            value, onValueChange,
            modifier = Modifier.fillMaxWidth().clip(shape).background(Surface).border(1.dp, Outline, shape)
                .padding(horizontal = 16.dp, vertical = 15.dp).semantics { contentDescription = label },
            textStyle = TextStyle(color = Air, fontSize = 16.sp, fontFamily = Manrope),
            singleLine = true,
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
}

@Composable
internal fun Artwork(item: Item, modifier: Modifier = Modifier, wide: Boolean = false) {
    BoxWithConstraints(modifier.background(Surface), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val h = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        val url = remember(item, w, h, wide) {
            if (wide) Graph.client.backdropUrl(item, w, h) ?: Graph.client.landscapeUrl(item, w, h)
            else Graph.client.posterUrl(item, w, h)
        }
        Glyph(PrismeIcons.Play, Modifier.size(32.dp), Outline)
        AsyncImage(url, null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun MediaTitle(
    title: String, logoUrl: (Int, Int) -> String?, modifier: Modifier = Modifier,
    width: Dp = 252.dp, height: Dp = 78.dp, size: Int = 33,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val url = with(density) { logoUrl(LogoWidth.roundToPx(), LogoHeight.roundToPx()) }
    val request = remember(context, density, url) { url?.let { mobileLogoRequest(context, density, it) } }
    var logoVisible by remember(url) { mutableStateOf(false) }
    Box(modifier.heightIn(min = height), contentAlignment = Alignment.BottomStart) {
        if (url != null) {
            AsyncImage(
                model = request, contentDescription = title.takeIf { logoVisible },
                modifier = Modifier.size(width, height), alignment = Alignment.BottomStart,
                contentScale = ContentScale.Fit,
                onSuccess = { logoVisible = true }, onError = { logoVisible = false },
            )
        }
        if (!logoVisible) Label(title, size = size, weight = FontWeight(350), lines = 2, tracking = -0.5)
    }
}

private val LogoWidth = 294.dp
private val LogoHeight = 88.dp

internal fun titleArtworkUrl(item: Item, firstFilm: Item?, width: Int, height: Int): String? {
    val client = Graph.client
    val artworkId = item.artworkItemId
    return when {
        !item.isCollection -> client.titleLogoUrl(item, width, height)
        artworkId != null -> client.titleLogoUrl(item.copy(id = artworkId, type = "Movie"), width, height)
        else -> client.logoUrl(item, width, height) ?: firstFilm?.let { client.titleLogoUrl(it, width, height) }
    }
}

private fun mobileLogoRequest(context: Context, density: Density, url: String): ImageRequest = with(density) {
    ImageRequest.Builder(context).data(url).size(LogoWidth.roundToPx(), LogoHeight.roundToPx()).build()
}

@Composable
internal fun Poster(item: Item, onOpen: (Item) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clickable(role = Role.Button) { onOpen(item) }.padding(bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3).clip(shape).border(1.dp, PanelLine, shape)) {
            Artwork(item, Modifier.fillMaxSize())
            val fraction = if (item.durationMs > 0) (item.resumePositionMs.toFloat() / item.durationMs).coerceIn(0f, 1f) else 0f
            if (fraction > 0f) androidx.compose.foundation.layout.Spacer(
                Modifier.align(Alignment.BottomStart).fillMaxWidth(fraction).size(3.dp).background(Accent),
            )
        }
        Label(item.name, size = 13, weight = FontWeight.SemiBold, lines = 1)
        val tag = if (item.isCollection) "Saga" else item.productionYear?.toString()
        if (tag != null) Label(tag, color = Muted, size = 11)
    }
}
