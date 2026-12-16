package fr.thomas.jellyfintv.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class PublicServerInfo(@SerialName("Id") val id: String = "")

@Serializable
data class AuthResult(
    @SerialName("AccessToken") val accessToken: String,
    @SerialName("User") val user: UserDto,
)

@Serializable
data class UserDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
)

@Serializable
data class PlaybackInfo(
    @SerialName("MediaSources") val mediaSources: List<MediaSource> = emptyList(),
    @SerialName("PlaySessionId") val playSessionId: String? = null,
)

@Immutable
@Serializable
data class MediaSource(
    @SerialName("Id") val id: String,
    @SerialName("MediaStreams") val mediaStreams: List<MediaStream> = emptyList(),
)

@Immutable
@Serializable
data class MediaStream(
    @SerialName("Index") val index: Int,
    @SerialName("Type") val type: String = "",
    @SerialName("Codec") val codec: String? = null,
    @SerialName("Language") val language: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("IsExternal") val isExternal: Boolean = false,
    @SerialName("IsForced") val isForced: Boolean = false,
) {
    val isExternalTextSubtitle get() = type == "Subtitle" && isExternal &&
        codec?.lowercase() in setOf("subrip", "srt", "ass", "ssa", "webvtt", "vtt", "mov_text", "ttml", "dfxp")
}

@Serializable
data class ItemsResult(
    @SerialName("Items") val items: List<Item> = emptyList(),
    @SerialName("TotalRecordCount") val total: Int = 0,
)

@Immutable
@Serializable
data class Item(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("SortName") val sortName: String? = null,
    @SerialName("Type") val type: String = "",
    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("SeasonId") val seasonId: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("PremiereDate") val premiereDate: String? = null,
    @SerialName("Overview") val overview: String? = null,
    @SerialName("Genres") val genres: List<String> = emptyList(),
    @SerialName("People") val people: List<Person> = emptyList(),
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("BackdropImageTags") val backdropImageTags: List<String> = emptyList(),
    @SerialName("ParentBackdropItemId") val parentBackdropItemId: String? = null,
    @SerialName("ParentLogoItemId") val parentLogoItemId: String? = null,
    @SerialName("ParentLogoImageTag") val parentLogoImageTag: String? = null,
    @SerialName("SeriesPrimaryImageTag") val seriesPrimaryImageTag: String? = null,
    @SerialName("UserData") val userData: UserData? = null,
    @SerialName("ProviderIds") val providerIds: Map<String, String> = emptyMap(),
    // Tomatometer de Rotten Tomatoes (0 à 100), écrit par le plugin Prisme Métadonnées depuis OMDb.
    @SerialName("CriticRating") val criticRating: Float? = null,
    @Transient val artworkItemId: String? = null,
) {
    val isEpisode get() = type == "Episode"
    val isSeries get() = type == "Series"
    val isCollection get() = type == "BoxSet"
    val isPlayable get() = type == "Movie" || type == "Episode" || type == "Video" || type == "MusicVideo"

    /** Position de reprise en millisecondes (Jellyfin compte en ticks de 100 ns). */
    val resumePositionMs get() = (userData?.playbackPositionTicks ?: 0L) / 10_000L

    val durationMs get() = (runTimeTicks ?: 0L) / 10_000L

    /** Note Rotten Tomatoes affichable, ou null si absente ou hors bornes. */
    val tomatometer: Int?
        get() = criticRating?.takeIf { it.isFinite() }?.let { kotlin.math.round(it).toInt() }?.takeIf { it in 0..100 }

    /** Même seuil que Rotten Tomatoes : « frais » à partir de 60 %. */
    val isFresh get() = (tomatometer ?: 0) >= 60

    val episodeLabel: String?
        get() = if (isEpisode && indexNumber != null) "S${parentIndexNumber ?: 0}:E$indexNumber" else null
}

@Immutable
@Serializable
data class Person(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("Role") val role: String? = null,
    @SerialName("Type") val type: String = "",
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
)

@Immutable
@Serializable
data class UserData(
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("UnplayedItemCount") val unplayedItemCount: Int? = null,
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
)
