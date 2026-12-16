package fr.thomas.jellyfintv.ui.components

import androidx.compose.runtime.Immutable
import fr.thomas.jellyfintv.data.Item

@Immutable
data class MediaPresentation(
    val item: Item,
    val title: String,
    val metadata: String,
    val overview: String?,
    val actionLabel: String,
    val remainingLabel: String?,
    val progress: Float?,
)

fun Item.toPresentation(): MediaPresentation {
    val minutes = durationMs / 60_000L
    val duration = when {
        minutes >= 60 -> "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
        minutes > 0 -> "$minutes min"
        else -> null
    }
    val episode = if (isEpisode) listOfNotNull(
        parentIndexNumber?.let { "Saison $it" },
        indexNumber?.let { "Épisode $it" },
    ).joinToString(" · ").ifBlank { null } else null
    val kind = when {
        isEpisode || isSeries -> "Série"
        type == "Movie" -> "Film"
        isCollection -> "Saga"
        else -> null
    }
    val remainingMs = (durationMs - resumePositionMs).coerceAtLeast(0L)
    val progress = when {
        durationMs > 0 && resumePositionMs > 0 -> resumePositionMs.toFloat() / durationMs
        resumePositionMs > 0 -> userData?.playedPercentage?.div(100)?.toFloat()
        else -> null
    }?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    return MediaPresentation(
        item = this,
        title = if (isEpisode) seriesName ?: name else name,
        metadata = listOfNotNull(productionYear?.toString(), episode ?: genres.take(2).joinToString(", ").ifBlank { kind }, duration)
            .joinToString(" · "),
        overview = overview?.trim()?.takeIf { it.isNotBlank() },
        actionLabel = when {
            isCollection -> "Ouvrir la saga"
            isSeries -> "Ouvrir la série"
            resumePositionMs > 0 -> "Reprendre"
            else -> "Lire"
        },
        remainingLabel = if (resumePositionMs > 0 && remainingMs > 0) {
            "Il reste ${(remainingMs + 59_999L) / 60_000L} min"
        } else null,
        progress = progress,
    )
}
