package fr.thomas.jellyfintv.data

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Immutable
@Serializable
data class TrackFingerprint(
    val id: String? = null,
    val language: String? = null,
    val label: String? = null,
    val roleFlags: Int = 0,
    val selectionFlags: Int = 0,
    val channels: Int = -1,
    val mimeType: String? = null,
)

@Immutable
@Serializable
data class RememberedTracks(
    val audio: TrackFingerprint? = null,
    val subtitle: TrackFingerprint? = null,
    val subtitlesEnabled: Boolean? = null,
) {
    fun forSeries() = copy(audio = audio?.copy(id = null), subtitle = subtitle?.copy(id = null))
}

@Serializable
enum class SubtitleColor(val label: String, val argb: Int) {
    White("Blanc", 0xFFFFFFFF.toInt()),
    Yellow("Jaune", 0xFFFFEB3B.toInt()),
    Black("Noir", 0xFF000000.toInt()),
    Cyan("Cyan", 0xFF22D3EE.toInt()),
    Green("Vert", 0xFF7EE787.toInt()),
    Pink("Rose", 0xFFFF9BD2.toInt()),
    Blue("Bleu", 0xFF17336B.toInt()),
    Grey("Gris", 0xFF454851.toInt()),
}

@Immutable
@Serializable
data class SubtitleStyle(
    val sizePercent: Int = 100,
    val foreground: SubtitleColor = SubtitleColor.White,
    val background: SubtitleColor = SubtitleColor.Black,
    val opacityPercent: Int = 75,
) {
    val scale get() = sizePercent.coerceIn(75, 200) / 100f
    val backgroundArgb get() = ((opacityPercent.coerceIn(0, 100) * 255 / 100) shl 24) or (background.argb and 0xFFFFFF)
    fun validated() = copy(sizePercent = sizePercent.coerceIn(75, 200), opacityPercent = opacityPercent.coerceIn(0, 100))
}

enum class SubtitlePreset(val label: String, val style: SubtitleStyle) {
    Classic("Classique", SubtitleStyle()),
    Contrast("Contraste", SubtitleStyle(sizePercent = 125, foreground = SubtitleColor.Yellow, opacityPercent = 100)),
    Discreet("Discret", SubtitleStyle(opacityPercent = 0)),
}

interface PlaybackPreferenceStore {
    fun read(key: String): String?
    fun write(key: String, value: String)
}

class PlaybackPreferences(
    private val store: PlaybackPreferenceStore,
    private val accountScope: () -> String,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun tracks(itemId: String, seriesId: String?): RememberedTracks =
        readTracks("item|$itemId") ?: seriesId?.let { readTracks("series|$it") } ?: RememberedTracks()

    fun saveTracks(itemId: String, seriesId: String?, value: RememberedTracks) {
        store.write(key("item|$itemId"), json.encodeToString(value))
        // Les numéros de pistes changent d'un épisode à l'autre : on retient leur identité linguistique.
        if (seriesId != null) store.write(key("series|$seriesId"), json.encodeToString(value.forSeries()))
    }

    fun subtitleStyle(): SubtitleStyle = runCatching {
        json.decodeFromString<SubtitleStyle>(store.read(key("subtitle-style")) ?: return SubtitleStyle()).validated()
    }.getOrDefault(SubtitleStyle())

    fun saveSubtitleStyle(value: SubtitleStyle) {
        store.write(key("subtitle-style"), json.encodeToString(value.validated()))
    }

    private fun key(value: String) = "${accountScope()}|$value"
    private fun readTracks(value: String): RememberedTracks? = store.read(key(value))?.let {
        runCatching { json.decodeFromString<RememberedTracks>(it) }.getOrNull()
    }

    companion object {
        fun create(context: Context, session: SessionStore): PlaybackPreferences {
            val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
            return PlaybackPreferences(object : PlaybackPreferenceStore {
                override fun read(key: String) = prefs.getString(key, null)
                override fun write(key: String, value: String) { prefs.edit().putString(key, value).apply() }
            }) { "${session.serverUrl}|${session.userId}" }
        }
    }
}

fun normalizedLanguage(value: String?): String? {
    val code = value?.trim()?.lowercase()?.replace('_', '-')?.takeIf { it.isNotBlank() && it != "und" } ?: return null
    val primary = code.substringBefore('-')
    val aliases = mapOf("fra" to "fr", "fre" to "fr", "eng" to "en", "deu" to "de", "ger" to "de",
        "spa" to "es", "ita" to "it", "por" to "pt", "jpn" to "ja", "zho" to "zh", "chi" to "zh")
    return (aliases[primary] ?: primary) + code.removePrefix(primary)
}

fun preferredTrackIndex(preference: TrackFingerprint, candidates: List<TrackFingerprint>): Int? {
    val language = normalizedLanguage(preference.language)
    return candidates.indices.filter { index ->
        val candidate = normalizedLanguage(candidates[index].language)
        language == null || candidate?.substringBefore('-') == language.substringBefore('-')
    }.maxByOrNull { index ->
        val candidate = candidates[index]
        (if (preference.id != null && preference.id == candidate.id) 100 else 0) +
            (if (language != null && normalizedLanguage(candidate.language) == language) 40 else 0) +
            (if (preference.label != null && preference.label == candidate.label) 30 else 0) +
            (if (preference.roleFlags == candidate.roleFlags) 20 else 0) +
            (if (preference.selectionFlags == candidate.selectionFlags) 20 else 0) +
            (if (preference.channels > 0 && preference.channels == candidate.channels) 4 else 0) +
            (if (preference.mimeType != null && preference.mimeType == candidate.mimeType) 2 else 0)
    }
}
