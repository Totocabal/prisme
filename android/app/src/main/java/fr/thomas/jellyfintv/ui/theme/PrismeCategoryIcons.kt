package fr.thomas.jellyfintv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Pictos que l'administration propose pour les catégories (même liste que CATEGORY_ICONS de Prisme Web).
 * Généré depuis src/assets/prisme/icons de Prisme Web : refaire la conversion si un dessin change.
 * Construits à la demande puis gardés : la barre latérale n'en affiche que quelques-uns.
 */
object PrismeCategoryIcons {
    private class Facet(val data: String, val fill: Color?, val stroke: Color?)

    private val sources: Map<String, List<Facet>> = mapOf(
        "films" to listOf(
            Facet("M3.3 8.4h17.4v10.2a1.8 1.8 0 0 1-1.8 1.8H5.1a1.8 1.8 0 0 1-1.8-1.8Z M3.3 8.4l-.6-2.7a1 1 0 0 1 .8-1.2L18.9 1.9a1 1 0 0 1 1.2.8l.6 3.1Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M7 4 9 7.3M13 3l2 3.3", fill = null, stroke = Color(0xFFB7BDF8)),
            Facet("M10 11.6Q10 10.8 10.7 11.2l4.3 2.5q.7.4 0 .8L10.7 17q-.7.4-.7-.4Z", fill = Color(0xFFF0F3FF), stroke = null),
        ),
        "shows" to listOf(
            Facet("M6.5 3.5h11.3a3 3 0 0 1 3 3v9.2", fill = null, stroke = Color(0xFFB7BDF8)),
            Facet("M5.2 7.6h10.6a2.1 2.1 0 0 1 2.1 2.1V18a2.1 2.1 0 0 1-2.1 2.1H5.2A2.1 2.1 0 0 1 3.1 18V9.7a2.1 2.1 0 0 1 2.1-2.1Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M8.8 10.9q0-.6.7-.2l4.1 2.4q.6.4 0 .8l-4.1 2.4q-.7.4-.7-.3Z", fill = Color(0xFFF0F3FF), stroke = null),
        ),
        "youth" to listOf(
            Facet("M12 2.8 15 8.5l6.3 1-4.5 4.7.8 6.4-5.6-2.8-5.6 2.8.8-6.4-4.5-4.7 6.3-1Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M12 6.2 13.8 10l4.2.7-3 3.1.5 4.2-3.5-1.8Z", fill = Color(0xFFB7BDF8), stroke = null),
        ),
        "sagas" to listOf(
            Facet("M5.2 7.5h8.6c1 0 1.8.8 1.8 1.8v9.4c0 1-.8 1.8-1.8 1.8H5.2c-1 0-1.8-.8-1.8-1.8V9.3c0-1 .8-1.8 1.8-1.8Z M6.5 9.9h5.9", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M8.2 3.5h9.5c1.6 0 2.9 1.3 2.9 2.9v10.5", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "mixed" to listOf(
            Facet("M5 4.3h14c1 0 1.8.8 1.8 1.8v11.8c0 1-.8 1.8-1.8 1.8H5c-1 0-1.8-.8-1.8-1.8V6.1c0-1 .8-1.8 1.8-1.8Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M10 8.5v7l5.4-3.5Z", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "trailers" to listOf(
            Facet("M3.4 7.4c0-1 .8-1.8 1.8-1.8h13.6c1 0 1.8.8 1.8 1.8v2.2a2.4 2.4 0 0 0 0 4.8v2.2c0 1-.8 1.8-1.8 1.8H5.2c-1 0-1.8-.8-1.8-1.8v-2.2a2.4 2.4 0 0 0 0-4.8Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M14.4 8.8v1.6m0 3.2v1.6", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "music" to listOf(
            Facet("M10 17.4V6l10-2.3v10.7 M10 7.4l10-2.3 M10 17.2c0 1.7-1.6 3.2-3.7 3.2-1.7 0-2.9-.9-2.9-2.2 0-1.6 1.6-3 3.6-3 1.7 0 3 .8 3 2Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M20 14.2c0 1.7-1.6 3.2-3.7 3.2-1.7 0-2.9-.9-2.9-2.2 0-1.6 1.6-3 3.6-3 1.7 0 3 .8 3 2Z", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "music-videos" to listOf(
            Facet("M5.1 4.2h13.8c1 0 1.8.8 1.8 1.8v11.9c0 1-.8 1.8-1.8 1.8H5.1c-1 0-1.8-.8-1.8-1.8V6c0-1 .8-1.8 1.8-1.8Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M12.6 14.4V8l3.4 1.2 M12.6 14.4c0 1-1 1.9-2.3 1.9-1 0-1.8-.5-1.8-1.3 0-1 1-1.9 2.3-1.9 1 0 1.8.5 1.8 1.3Z", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "photos" to listOf(
            Facet("M5 4.2h14c1 0 1.8.8 1.8 1.8v12c0 1-.8 1.8-1.8 1.8H5c-1 0-1.8-.8-1.8-1.8V6C3.2 5 4 4.2 5 4.2Z M3.3 16.9l5.2-5.3 4.1 4.1 2.8-2.8 5.3 5.3", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M17.9 8.5a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0Z", fill = Color(0xFFB7BDF8), stroke = null),
        ),
        "books" to listOf(
            Facet("M12 6.7C9.4 4.6 6.3 4.6 3.3 5.4v12.7c3-.9 6.1-.9 8.7 1.2 2.6-2.1 5.7-2.1 8.7-1.2V5.4c-3-.8-6.1-.8-8.7 1.3Z M12 6.7v12.6", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M6.3 9.3c1.1-.1 2.1.1 3 .5 M6.3 12.6c1.1-.1 2.1.1 3 .5", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "live-tv" to listOf(
            Facet("M5.1 4.2h13.8c1 0 1.8.8 1.8 1.8v9.1c0 1-.8 1.8-1.8 1.8H5.1c-1 0-1.8-.8-1.8-1.8V6c0-1 .8-1.8 1.8-1.8Z M8.1 20.1h7.8 M12 17v3.1", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M17.8 8.2a1.6 1.6 0 1 1-3.2 0 1.6 1.6 0 0 1 3.2 0Z", fill = Color(0xFFB7BDF8), stroke = null),
        ),
        "playlists" to listOf(
            Facet("M3.4 6.2h16.9 M3.4 12h8.3 M3.4 17.8h8.3", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M15.2 11.6v7.7l5.4-3.8Z", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "favorites" to listOf(
            Facet("M12 20.1 4.9 13c-2.3-2.3-2.2-5.1-.1-7.1 2.2-2 5.2-1.5 7.2.9 2-2.4 5-2.9 7.2-.9 2.1 2 2.2 4.8-.1 7.1Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M16.2 7.7c1.4 0 2.2 1 2 2.3", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "recommendations" to listOf(
            Facet("M10.3 4.6l1.7 4.5 4.5 1.7-4.5 1.7-1.7 4.5-1.7-4.5-4.5-1.7 4.5-1.7Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M18.5 15.3v5.1 M15.9 17.9H21 M18.8 3.4v2.8 M17.4 4.8h2.8", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "home" to listOf(
            Facet("M3.3 10.4 11 4a1.6 1.6 0 0 1 2 0l7.7 6.4 M5.1 9v9.7c0 1 .8 1.8 1.8 1.8h10.2c1 0 1.8-.8 1.8-1.8V9", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M10 20.5v-6.1c0-.7.6-1.3 1.3-1.3h1.4c.7 0 1.3.6 1.3 1.3v6.1", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
        "folder" to listOf(
            Facet("M3.3 7c0-1 .8-1.8 1.8-1.8h4.2c.5 0 .9.2 1.3.5l2 2H19c1 0 1.8.8 1.8 1.8v7.6c0 1-.8 1.8-1.8 1.8H5.1c-1 0-1.8-.8-1.8-1.8Z", fill = null, stroke = Color(0xFFF0F3FF)),
            Facet("M3.3 10h6.9", fill = null, stroke = Color(0xFFB7BDF8)),
        ),
    )

    private val built = HashMap<String, ImageVector>()

    val names: Set<String> get() = sources.keys

    /** Picto d'une catégorie ; un nom inconnu (version plus récente de l'admin) donne le dossier. */
    fun of(name: String): ImageVector = synchronized(built) {
        val key = if (name in sources) name else "folder"
        built.getOrPut(key) { build(key, sources.getValue(key)) }
    }

    private fun build(name: String, facets: List<Facet>): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (facet in facets) {
            builder.addPath(
                pathData = PathParser().parsePathString(facet.data).toNodes(),
                fill = facet.fill?.let(::SolidColor),
                stroke = facet.stroke?.let(::SolidColor),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
