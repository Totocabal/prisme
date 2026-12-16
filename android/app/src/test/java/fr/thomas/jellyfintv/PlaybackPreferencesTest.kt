package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.*
import org.junit.Assert.*
import org.junit.Test

class PlaybackPreferencesTest {
    private val values = mutableMapOf<String, String>()
    private val store = object : PlaybackPreferenceStore {
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }
    private var account = "serveur-A|thomas"
    private fun prefs() = PlaybackPreferences(store) { account }

    @Test fun `une nouvelle instance retrouve les pistes du film`() {
        val choice = RememberedTracks(TrackFingerprint("audio-2", "en", "Anglais"),
            TrackFingerprint("sub-1", "fr", "Français"), true)
        prefs().saveTracks("film-A", null, choice)
        assertEquals(choice, prefs().tracks("film-A", null))
        assertEquals(RememberedTracks(), prefs().tracks("film-B", null))
    }

    @Test fun `le choix aucun sous-titre est explicite et durable`() {
        prefs().saveTracks("film", null, RememberedTracks(subtitlesEnabled = false))
        assertEquals(false, prefs().tracks("film", null).subtitlesEnabled)
    }

    @Test fun `la série transmet les langues sans les identifiants de pistes`() {
        val choice = RememberedTracks(TrackFingerprint("2", "fr", roleFlags = 512),
            TrackFingerprint("8", "en", selectionFlags = 2), true)
        prefs().saveTracks("episode-1", "serie", choice)
        assertEquals(choice, prefs().tracks("episode-1", "serie"))
        assertEquals(choice.forSeries(), prefs().tracks("episode-2", "serie"))
        assertNull(prefs().tracks("episode-2", "serie").audio!!.id)
    }

    @Test fun `la préférence propre à un épisode reste prioritaire`() {
        val first = RememberedTracks(audio = TrackFingerprint(language = "fr"))
        val second = RememberedTracks(audio = TrackFingerprint(language = "en"))
        prefs().saveTracks("episode-1", "serie", first)
        prefs().saveTracks("episode-2", "serie", second)
        assertEquals(first, prefs().tracks("episode-1", "serie"))
        assertEquals(second.forSeries(), prefs().tracks("episode-3", "serie"))
    }

    @Test fun `comptes et serveurs ne partagent pas les choix`() {
        prefs().saveTracks("film", null, RememberedTracks(subtitlesEnabled = false))
        prefs().saveSubtitleStyle(SubtitlePreset.Contrast.style)
        account = "serveur-A|autre"
        assertEquals(RememberedTracks(), prefs().tracks("film", null))
        assertEquals(SubtitleStyle(), prefs().subtitleStyle())
        account = "serveur-B|thomas"
        assertEquals(RememberedTracks(), prefs().tracks("film", null))
    }

    @Test fun `apparence personnalisée restaurée et valeurs bornées`() {
        val custom = SubtitleStyle(150, SubtitleColor.Yellow, SubtitleColor.Blue, 50)
        prefs().saveSubtitleStyle(custom)
        assertEquals(custom, prefs().subtitleStyle())
        assertEquals(0x7F17336B, custom.backgroundArgb)
        prefs().saveSubtitleStyle(custom.copy(sizePercent = 500, opacityPercent = -12))
        assertEquals(200, prefs().subtitleStyle().sizePercent)
        assertEquals(0, prefs().subtitleStyle().opacityPercent)
    }

    @Test fun `une préférence abîmée ne bloque pas la lecture`() {
        values["serveur-A|thomas|subtitle-style"] = "{invalide"
        values["serveur-A|thomas|item|film"] = "invalide"
        assertEquals(SubtitleStyle(), prefs().subtitleStyle())
        assertEquals(RememberedTracks(), prefs().tracks("film", null))
    }

    @Test fun `le français est retrouvé même si les pistes ont changé de numéro`() {
        val saved = TrackFingerprint("2", "fre")
        val options = listOf(TrackFingerprint("2", "eng"), TrackFingerprint("1", "fra"))
        assertEquals(1, preferredTrackIndex(saved, options))
    }

    @Test fun `une langue absente ne remplace pas la préférence enregistrée`() {
        assertNull(preferredTrackIndex(TrackFingerprint(language = "fr"), listOf(TrackFingerprint(language = "en"))))
    }

    @Test fun `les sous-titres complets ne deviennent pas des sous-titres forcés`() {
        val saved = TrackFingerprint(language = "fr")
        val options = listOf(TrackFingerprint(language = "fr", selectionFlags = 2), TrackFingerprint(language = "fr"))
        assertEquals(1, preferredTrackIndex(saved, options))
    }

    @Test fun `le rôle audiodescription est conservé`() {
        val options = listOf(TrackFingerprint(language = "fr"), TrackFingerprint(language = "fr", roleFlags = 512))
        assertEquals(1, preferredTrackIndex(TrackFingerprint(language = "fr", roleFlags = 512), options))
    }
}

