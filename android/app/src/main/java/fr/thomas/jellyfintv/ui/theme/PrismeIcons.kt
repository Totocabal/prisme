package fr.thomas.jellyfintv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object PrismeIcons {
    private val light = SolidColor(Color(0xFFF0F3FF))
    private val lilac = SolidColor(Color(0xFFB7BDF8))
    private val tomatoRed = SolidColor(Color(0xFFF2453D))
    private val leafGreen = SolidColor(Color(0xFF3FA34D))
    private val splatGreen = SolidColor(Color(0xFF8CC63F))

    // Le menu peut afficher les deux tons, le lecteur applique sa teinte de contraste.
    val Films = icon(
        "Films",
        outline("M3.3 8.4h17.4v10.2a1.8 1.8 0 0 1-1.8 1.8H5.1a1.8 1.8 0 0 1-1.8-1.8Z M3.3 8.4l-.6-2.7a1 1 0 0 1 .8-1.2L18.9 1.9a1 1 0 0 1 1.2.8l.6 3.1Z"),
        accentLine("M7 4 9 7.3M13 3l2 3.3"),
        solid("M10 11.6Q10 10.8 10.7 11.2l4.3 2.5q.7.4 0 .8L10.7 17q-.7.4-.7-.4Z"),
    )

    val Shows = icon(
        "Séries",
        accentLine("M6.5 3.5h11.3a3 3 0 0 1 3 3v9.2"),
        outline("M5.2 7.6h10.6a2.1 2.1 0 0 1 2.1 2.1V18a2.1 2.1 0 0 1-2.1 2.1H5.2A2.1 2.1 0 0 1 3.1 18V9.7a2.1 2.1 0 0 1 2.1-2.1Z"),
        solid("M8.8 10.9q0-.6.7-.2l4.1 2.4q.6.4 0 .8l-4.1 2.4q-.7.4-.7-.3Z"),
    )

    val Youth = icon(
        "Jeunesse",
        outline("M12 2.8 15 8.5l6.3 1-4.5 4.7.8 6.4-5.6-2.8-5.6 2.8.8-6.4-4.5-4.7 6.3-1Z"),
        accentFill("M12 6.2 13.8 10l4.2.7-3 3.1.5 4.2-3.5-1.8Z"),
    )

    val Search = icon(
        "Recherche",
        outline("M17.5 10.2a7.3 7.3 0 1 1-14.6 0 7.3 7.3 0 1 1 14.6 0Z"),
        accentLine("m15.4 15.5 5.2 5.2"),
    )

    val Settings = icon(
        "Réglages",
        outline("M3.5 5.6h3.8m5 0h8M3.5 12h9.2m5.1 0h2.5M3.5 18.4h2.3m5.1 0h9.4"),
        accentFill("M7.3 4.1q0-1 1-1h3q1 0 1 1v3q0 1-1 1h-3q-1 0-1-1Z M12.7 10.5q0-1 1-1h3.1q1 0 1 1v3q0 1-1 1h-3.1q-1 0-1-1Z M5.8 16.9q0-1 1-1h3.1q1 0 1 1v3q0 1-1 1H6.8q-1 0-1-1Z"),
    )

    val Arrow = icon(
        "Ouvrir",
        outline("M3.5 12h16.3"),
        accentLine("m13.5 6 6.6 6-6.6 6"),
        autoMirror = true,
    )

    val Play = icon(
        "Lire",
        solid("M5.4 5.1q0-2 2-1l12.2 6.8q1.6.9.9 1.6L5.4 9.5Z"),
        accentFill("M5.4 11.4l14.4 2.5-12.4 6.9q-2 1-2-1.1Z"),
    )

    val Pause = icon(
        "Pause",
        solid("M5.6 5q0-1.3 1.3-1.3h2.7q.9 0 .9 1v13.6q0 .9-.8 1.2l-2.5 1q-1.6.6-1.6-.8Z"),
        accentFill("M13.5 5q0-1.3 1.3-1.3h2.4q1.2 0 1.2 1.2v10.8q0 .8-.8 1.2l-2.6 1.1q-1.5.6-1.5-.8Z"),
    )

    val SkipBack = icon(
        "Reculer",
        outline("M6.5 5v14"),
        solid("M10 11.3l7.2-4.8q1.3-.8 1.3.6v9.8q0 1.4-1.3.6L10 12.7q-1-.7 0-1.4Z"),
        accentLine("M5 5h3m-3 14h3"),
    )

    val SkipForward = icon(
        "Avancer",
        outline("M17.5 5v14"),
        solid("M14 11.3 6.8 6.5q-1.3-.8-1.3.6v9.8q0 1.4 1.3.6l7.2-4.8q1-.7 0-1.4Z"),
        accentLine("M16 5h3m-3 14h3"),
    )

    val Restart = icon(
        "Depuis le début",
        outline("M4.6 10a8 8 0 1 1 .6 6.7"),
        accentLine("M4 4.5v5.9h5.9"),
    )

    val Speed = icon(
        "Vitesse",
        outline("M4.6 18.7a9.1 9.1 0 1 1 14.8 0Z M6 13h.6m5.4-6v.8m5.4 5.2h.6"),
        accentLine("m11.9 14.8 4.8-4.5"),
        accentFill("M13.4 14.8a1.5 1.5 0 1 1-3 0 1.5 1.5 0 1 1 3 0Z"),
    )

    val Audio = icon(
        "Audio",
        outline("M3 9h3.6l5.5-4.5v15L6.6 15H3Z"),
        accentFill("M7 10.1 10.6 7v9.9L7 13.8Z"),
        accentLine("M15.1 8.6q4 3.4 0 6.8m3-9.2q6.7 5.8 0 11.6"),
    )

    val Subtitles = icon(
        "Sous-titres",
        outline("M4.8 5h14.4a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4.8a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z"),
        accentLine("M6.6 11.2h4.2m3 0h3.6M6.6 15.1h2.2m3 0h5.6"),
    )

    val Appearance = icon(
        "Apparence",
        outline("m2.8 18.1 5-12.2h1l5 12.2m-9.5-3.3h8"),
        accentLine("M19.9 18.3V13a2.5 2.5 0 0 0-4.7-1m4.7 3.1h-2.8a1.6 1.6 0 0 0 0 3.2h1.1a1.7 1.7 0 0 0 1.7-1.7"),
    )

    val Check = icon(
        "Validé",
        accentFill("M3 12.5 8.6 18a1.1 1.1 0 0 0 1.5 0L21 7 19.5 5.4 9.4 15.5l-4.9-4.7Z"),
    )

    val Unwatched = icon(
        "Non vu",
        outline("M19.9 12a7.9 7.9 0 1 1-15.8 0 7.9 7.9 0 1 1 15.8 0Z"),
        accentLine("M8.6 12h6.8"),
    )

    val Plus = icon(
        "Ajouter",
        outline("M12 5.1v13.8"),
        accentLine("M5.1 12h13.8"),
    )

    // Même cœur que la catégorie « Favoris » de Prisme Web : contour pour ajouter, plein quand c'est déjà un favori.
    val Favorite = icon(
        "Favori",
        outline("M12 20.1 4.9 13c-2.3-2.3-2.2-5.1-.1-7.1 2.2-2 5.2-1.5 7.2.9 2-2.4 5-2.9 7.2-.9 2.1 2 2.2 4.8-.1 7.1Z"),
        accentLine("M16.2 7.7c1.4 0 2.2 1 2 2.3"),
    )

    val FavoriteOn = icon(
        "Favori ajouté",
        accentFill("M12 20.1 4.9 13c-2.3-2.3-2.2-5.1-.1-7.1 2.2-2 5.2-1.5 7.2.9 2-2.4 5-2.9 7.2-.9 2.1 2 2.2 4.8-.1 7.1Z"),
    )

    // Note des critiques : tomate rouge si « frais », éclaboussure verte sinon. Couleurs propres, sans teinte.
    val Tomato = icon(
        "Critiques : frais",
        Facet("M12 7.2c4.6 0 8.2 3 8.2 6.7S16.6 20.6 12 20.6s-8.2-3-8.2-6.7S7.4 7.2 12 7.2Z", tomatoRed, filled = true),
        Facet("M12 8.4 9 5.2l2.6.9L12 3.4l.6 2.7 2.6-.9-3 3.2Z", leafGreen, filled = true),
        Facet("M8 11.4q1.4-1.2 3-1.3", SolidColor(Color(0x66FFFFFF)), filled = false),
    )

    val Splat = icon(
        "Critiques : pourri",
        Facet("M12 4.6l1.5 3.3 3-2.1-.6 3.7 3.7-.2-2.6 2.7 3.3 1.8-3.6 1 1.6 3.4-3.4-1.4-.4 3.7L12 17.7l-2.5 2.8-.4-3.7-3.4 1.4 1.6-3.4-3.6-1 3.3-1.8-2.6-2.7 3.7.2-.6-3.7 3 2.1Z", splatGreen, filled = true),
    )

    private class Facet(val data: String, val color: SolidColor, val filled: Boolean)

    private fun outline(data: String) = Facet(data, light, filled = false)
    private fun accentLine(data: String) = Facet(data, lilac, filled = false)
    private fun solid(data: String) = Facet(data, light, filled = true)
    private fun accentFill(data: String) = Facet(data, lilac, filled = true)

    private fun icon(name: String, vararg facets: Facet, autoMirror: Boolean = false): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = autoMirror)
        for (facet in facets) {
            builder.addPath(
                pathData = PathParser().parsePathString(facet.data).toNodes(),
                fill = if (facet.filled) facet.color else null,
                stroke = if (facet.filled) null else facet.color,
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
