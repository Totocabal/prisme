@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.thomas.jellyfintv.ui.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.data.RememberedTracks
import fr.thomas.jellyfintv.data.SubtitleStyle
import fr.thomas.jellyfintv.data.TrackFingerprint
import fr.thomas.jellyfintv.data.normalizedLanguage
import fr.thomas.jellyfintv.data.preferredTrackIndex
import fr.thomas.jellyfintv.data.upNextSeconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

enum class PlayerDialog { Audio, Subtitles, Appearance, Speed }

@Immutable
data class PlayerTrackOption(
    val id: String, val title: String, val description: String,
    val selected: Boolean, val bitmap: Boolean,
)

private data class AvailableTrack(val id: String, val group: Tracks.Group, val index: Int, val fingerprint: TrackFingerprint)

class PlayerViewModel(context: Context, initialItemId: String, startMs: Long) : ViewModel() {
    private val client = Graph.client
    private var itemId = initialItemId
    private val prefs = Graph.playbackPreferences
    private val dataSource = DefaultHttpDataSource.Factory()
        .setDefaultRequestProperties(mapOf("Authorization" to client.authHeader()))
        .setAllowCrossProtocolRedirects(true)
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(30_000)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .build().apply { playWhenReady = true }

    var title by mutableStateOf(client.cachedItem(itemId)?.name.orEmpty())
        private set
    var playWhenReady by mutableStateOf(true)
        private set
    var buffering by mutableStateOf(true)
        private set
    var ended by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var positionMs by mutableLongStateOf(startMs)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var seekable by mutableStateOf(false)
        private set
    var audioTracks by mutableStateOf<List<PlayerTrackOption>>(emptyList())
        private set
    var subtitleTracks by mutableStateOf<List<PlayerTrackOption>>(emptyList())
        private set
    var style by mutableStateOf(prefs.subtitleStyle())
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var controlsVisible by mutableStateOf(false)
        private set
    var dialog by mutableStateOf<PlayerDialog?>(null)
        private set
    /** Suite de la série, cherchée pendant la lecture pour être prête à la fin. */
    var nextEpisode by mutableStateOf<Item?>(null)
        private set
    /** Compte à rebours de la carte « Épisode suivant » ; null quand elle est masquée. */
    var upNextIn by mutableStateOf<Int?>(null)
        private set
    private var upNextDismissed = false
    var focusTarget by mutableStateOf("video")
        private set
    var focusToken by mutableIntStateOf(0)
        private set
    var focusedControl = "video"
        private set
    var styleFocusKey = "size-${style.sizePercent}"

    private var item by mutableStateOf(client.cachedItem(itemId))

    fun logoUrl(widthPx: Int, heightPx: Int): String? =
        item?.let { client.logoUrl(it, widthPx, heightPx) }

    fun titleLogoUrl(widthPx: Int, heightPx: Int): String? =
        item?.let { client.titleLogoUrl(it, widthPx, heightPx) }
    private var choice = prefs.tracks(itemId, item?.seriesId)
    private var sourceId: String? = null
    private var sessionId: String? = null
    private var started = false
    private var restoredAudio = false
    private var restoredText = false
    private var audio = emptyList<AvailableTrack>()
    private var subtitles = emptyList<AvailableTrack>()
    private var hideJob: Job? = null
    private var controlsAutoHide = true
    private var loadJob: Job? = null
    private var seekReportJob: Job? = null
    private var nextJob: Job? = null
    private var lastControl = "play"

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
            playWhenReady = ready
            if (started) reportProgress()
            showControls()
        }

        override fun onPlaybackStateChanged(state: Int) {
            // L'état IDLE entre deux épisodes ne doit pas effacer « Chargement… ».
            if (state != Player.STATE_IDLE) buffering = state == Player.STATE_BUFFERING
            ended = state == Player.STATE_ENDED
            updatePosition()
            if (state == Player.STATE_READY && !started) {
                started = true
                client.reportStart(itemId, player.currentPosition, sourceId, sessionId)
                reportProgress()
            }
            if (ended) {
                if (player.playWhenReady && nextEpisode != null && !upNextDismissed) playNext()
                else showControls()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            audio = availableTracks(tracks, C.TRACK_TYPE_AUDIO)
            subtitles = availableTracks(tracks, C.TRACK_TYPE_TEXT)
            updateTrackOptions()
            restoreTracks()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            updatePosition()
            seekReportJob?.cancel()
            seekReportJob = viewModelScope.launch {
                delay(500)
                if (started) reportProgress()
            }
        }

        override fun onPlayerError(failure: PlaybackException) {
            buffering = false
            error = if (failure.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
                "Ce format n’est pas pris en charge par cet appareil."
            else "La lecture a été interrompue. Vérifie la connexion au serveur, puis réessaie."
            showControls()
        }
    }

    init {
        player.addListener(listener)
        load()
        viewModelScope.launch {
            var elapsed = 0
            while (true) {
                delay(500)
                if (controlsVisible) updatePosition()
                updateUpNext()
                elapsed++
                if (elapsed % 20 == 0 && started) reportProgress()
            }
        }
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            error = null
            buffering = true
            try {
                coroutineScope {
                    val details = async { client.item(itemId) }
                    val info = async { client.playbackInfo(itemId) }
                    item = details.await()
                    title = item?.playerTitle().orEmpty()
                    findNextEpisode()
                    val playback = info.await()
                    val source = playback.mediaSources.firstOrNull() ?: throw IllegalStateException("Aucune source lisible")
                    sourceId = source.id
                    sessionId = playback.playSessionId
                    choice = prefs.tracks(itemId, item?.seriesId)
                    val parameters = player.trackSelectionParameters.buildUpon()
                    choice.audio?.language?.let { parameters.setPreferredAudioLanguage(normalizedLanguage(it)) }
                    choice.subtitle?.language?.let { parameters.setPreferredTextLanguage(normalizedLanguage(it)) }
                    if (choice.subtitlesEnabled == false) parameters.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    player.trackSelectionParameters = parameters.build()
                    val external = source.mediaStreams.filter { it.isExternalTextSubtitle }.map { stream ->
                        MediaItem.SubtitleConfiguration.Builder(Uri.parse(client.subtitleUrl(itemId, source.id, stream.index)))
                            .setId("external-${stream.index}").setMimeType(MimeTypes.APPLICATION_SUBRIP)
                            .setLanguage(normalizedLanguage(stream.language))
                            .setLabel(stream.displayTitle ?: stream.title ?: languageName(stream.language))
                            .setSelectionFlags(if (stream.isForced) C.SELECTION_FLAG_FORCED else 0)
                            .build()
                    }
                    val media = MediaItem.Builder().setMediaId(itemId).setUri(client.streamUrl(itemId, source.id))
                        .setSubtitleConfigurations(external).build()
                    player.setMediaItem(media, positionMs)
                    // Ne pas réactiver la lecture si l'utilisateur a déjà mis en pause pendant le chargement.
                    player.prepare()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                buffering = false
                error = "Impossible de préparer la lecture. Vérifie la connexion au serveur."
                showControls()
            }
        }
    }

    private fun findNextEpisode() {
        val current = item?.takeIf { it.isEpisode } ?: return
        client.lastPlayedEpisode = current
        if (!Graph.session.autoPlayNext) return
        nextJob?.cancel()
        nextJob = viewModelScope.launch {
            nextEpisode = try {
                client.nextEpisode(current)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // Sans réponse, l'épisode se termine simplement.
            }
        }
    }

    private fun updateUpNext() {
        val seconds = if (nextEpisode == null || upNextDismissed || !started || error != null) null
            else upNextSeconds(player.currentPosition, durationOrZero(), speed)
        if (seconds == upNextIn) return
        val appears = upNextIn == null
        upNextIn = seconds
        if (seconds == null) { if (focusedControl == "next") requestFocus("video") }
        // Ne jamais prendre le focus à un bouton ou à un menu en cours d'utilisation.
        else if (appears && dialog == null && focusedControl == "video") requestFocus("next")
    }

    /** Retour sur la carte : on reste sur cet épisode jusqu'au bout, générique compris. */
    fun dismissUpNext() {
        upNextDismissed = true
        updateUpNext()
    }

    /**
     * Enchaîne dans le même lecteur : pas de second décodeur vidéo sur les petits boîtiers,
     * et Retour mène toujours à l'écran de départ.
     */
    fun playNext() {
        val next = nextEpisode ?: return
        nextEpisode = null
        if (started) client.reportStopped(itemId, player.currentPosition, sourceId, sessionId)
        started = false
        seekReportJob?.cancel()
        loadJob?.cancel()
        player.stop()
        player.clearMediaItems()
        // Les choix de pistes sont rattachés au fichier quitté ; load() rétablit ceux de la série.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        restoredAudio = false
        restoredText = false
        sourceId = null
        sessionId = null
        client.rememberItem(next)
        itemId = next.id
        item = next
        title = next.playerTitle()
        positionMs = next.resumePositionMs
        durationMs = 0L
        seekable = false
        ended = false
        upNextDismissed = false
        upNextIn = null
        dialog = null
        player.playWhenReady = true
        hideControls()
        load()
    }

    fun retry() {
        if (player.mediaItemCount == 0) load()
        else { error = null; player.prepare() }
    }

    fun command(command: RemoteCommand) {
        val wasPlaying = player.playWhenReady
        when (command) {
            RemoteCommand.Toggle -> {
                if (player.playbackState == Player.STATE_ENDED) {
                    upNextDismissed = false
                    player.seekTo(0)
                    player.playWhenReady = true
                }
                else player.playWhenReady = !player.playWhenReady
            }
            RemoteCommand.Play -> player.playWhenReady = true
            RemoteCommand.Pause -> player.playWhenReady = false
            RemoteCommand.Backward -> player.seekBack()
            RemoteCommand.Forward -> player.seekForward()
            RemoteCommand.Controls -> { showControls(); requestFocus("play") }
        }
        updatePosition()
        showControls()
        if (wasPlaying && !player.playWhenReady && focusedControl in setOf("video", "next") && dialog == null) {
            requestFocus("play")
        }
    }

    fun onFocused(id: String) {
        // La suppression de la barre peut déplacer brièvement le focus entre ses boutons.
        // Ce déplacement ne doit pas rouvrir les commandes après Retour.
        if (id !in setOf("video", "retry", "next") && !controlsVisible) return
        focusedControl = id
        if (id == "video" || id == "next") return
        lastControl = id
        showControls()
    }

    fun seekTo(position: Long) {
        val duration = durationOrZero()
        if (duration <= 0L || !player.isCurrentMediaItemSeekable) return
        player.seekTo(position.coerceIn(0L, duration))
        updatePosition()
        showControls()
    }

    fun setControlsAutoHide(value: Boolean) {
        controlsAutoHide = value
        showControls()
    }

    fun showControls(autoHide: Boolean = true) {
        controlsVisible = true
        hideJob?.cancel()
        if (controlsAutoHide && autoHide && player.playWhenReady && !ended && dialog == null && error == null) hideJob = viewModelScope.launch {
            delay(3_000)
            hideControls()
        }
    }

    fun hideControls() {
        controlsVisible = false
        hideJob?.cancel()
        focusPicture()
    }

    /** Sans commande à l'écran, le focus va à la carte de fin d'épisode si elle est là, sinon à la vidéo. */
    fun focusPicture() = requestFocus(if (upNextIn != null) "next" else "video")

    fun requestFocus(id: String) { focusTarget = id; focusToken++ }

    fun openDialog(value: PlayerDialog) {
        dialog = value
        hideJob?.cancel()
        controlsVisible = true
    }

    fun closeDialog() {
        dialog = null
        showControls()
        requestFocus(lastControl)
    }

    fun pauseForBackground() { player.playWhenReady = false }

    fun chooseAudio(id: String) {
        val track = audio.firstOrNull { it.id == id } ?: return
        restoredAudio = true
        choice = choice.copy(audio = track.fingerprint)
        saveChoice()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, listOf(track.index))).build()
        closeDialog()
    }

    fun chooseSubtitle(id: String?) {
        val track = subtitles.firstOrNull { it.id == id }
        restoredText = true
        choice = choice.copy(subtitle = track?.fingerprint, subtitlesEnabled = track != null)
        saveChoice()
        val parameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, track == null)
        if (track != null) parameters.setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, listOf(track.index)))
        player.trackSelectionParameters = parameters.build()
        closeDialog()
    }

    fun updateStyle(value: SubtitleStyle) {
        style = value.validated()
        prefs.saveSubtitleStyle(style)
    }

    fun changeSpeed(value: Float) { speed = value; player.setPlaybackSpeed(value); closeDialog() }

    private fun saveChoice() = prefs.saveTracks(itemId, item?.seriesId, choice)

    private fun restoreTracks() {
        val parameters = player.trackSelectionParameters.buildUpon()
        var changed = false
        if (!restoredAudio) choice.audio?.let { saved ->
            preferredTrackIndex(saved, audio.map { it.fingerprint })?.let { index ->
                val track = audio[index]
                restoredAudio = true
                changed = true
                parameters.setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, listOf(track.index)))
            }
        }
        if (!restoredText && choice.subtitlesEnabled == true) choice.subtitle?.let { saved ->
            preferredTrackIndex(saved, subtitles.map { it.fingerprint })?.let { index ->
                val track = subtitles[index]
                restoredText = true
                changed = true
                parameters.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(track.group.mediaTrackGroup, listOf(track.index)))
            }
        }
        if (changed) player.trackSelectionParameters = parameters.build()
    }

    private fun availableTracks(tracks: Tracks, type: Int): List<AvailableTrack> = buildList {
        tracks.groups.filter { it.type == type }.forEachIndexed { groupIndex, group ->
            for (index in 0 until group.length) if (group.isTrackSupported(index)) {
                val format = group.getTrackFormat(index)
                add(AvailableTrack("$type|$groupIndex|$index", group, index, format.fingerprint()))
            }
        }
    }

    private fun updateTrackOptions() {
        fun options(values: List<AvailableTrack>) = values.map { entry ->
            val format = entry.group.getTrackFormat(entry.index)
            val detail = listOfNotNull(
                format.label?.takeIf { it.isNotBlank() && it != languageName(format.language) },
                format.sampleMimeType?.substringAfter('/')?.uppercase()?.takeIf { entry.group.type == C.TRACK_TYPE_AUDIO },
                if (format.channelCount == 2) "Stéréo" else if (format.channelCount > 2) "${format.channelCount} canaux" else null,
                if (format.selectionFlags and C.SELECTION_FLAG_FORCED != 0) "Forcés" else null,
                if (format.roleFlags and C.ROLE_FLAG_COMMENTARY != 0) "Commentaires" else null,
                if (format.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0) "Audiodescription" else null,
            ).joinToString(" · ")
            PlayerTrackOption(entry.id, languageName(format.language), detail, entry.group.isTrackSelected(entry.index),
                format.sampleMimeType in setOf(MimeTypes.APPLICATION_PGS, MimeTypes.APPLICATION_VOBSUB, MimeTypes.APPLICATION_DVBSUBS))
        }
        audioTracks = options(audio)
        subtitleTracks = options(subtitles)
    }

    private fun updatePosition() {
        positionMs = player.currentPosition.coerceAtLeast(0)
        durationMs = durationOrZero()
        seekable = durationMs > 0L && player.isCurrentMediaItemSeekable
    }

    private fun durationOrZero() = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L

    private fun reportProgress() = client.reportProgress(itemId, player.currentPosition, !player.playWhenReady, sourceId, sessionId)

    override fun onCleared() {
        if (started) client.reportStopped(itemId, player.currentPosition, sourceId, sessionId)
        player.removeListener(listener)
        player.release()
        super.onCleared()
    }
}

private fun Item.playerTitle() =
    if (isEpisode) listOfNotNull(seriesName, episodeLabel).joinToString(" · ") else name

private fun Format.fingerprint() = TrackFingerprint(
    id = id, language = normalizedLanguage(language), label = label,
    roleFlags = roleFlags, selectionFlags = selectionFlags, channels = channelCount, mimeType = sampleMimeType,
)

private fun languageName(language: String?): String =
    normalizedLanguage(language)?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.FRENCH) }
        ?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() } ?: "Langue non indiquée"
