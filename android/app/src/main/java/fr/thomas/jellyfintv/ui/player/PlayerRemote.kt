package fr.thomas.jellyfintv.ui.player

import android.view.KeyEvent

enum class RemoteCommand { Toggle, Play, Pause, Backward, Forward, Controls }
data class RemoteDecision(val consumed: Boolean, val command: RemoteCommand? = null)

/** Un appui ne commande la lecture qu'une fois ; le relâchement est absorbé. */
fun playerRemote(
    code: Int, action: Int, repeat: Int,
    videoFocused: Boolean, playPauseFocused: Boolean, nextFocused: Boolean = false,
): RemoteDecision {
    // La carte « Épisode suivant » ne prend que OK : les flèches gardent leur rôle habituel sur la vidéo.
    val arrows = videoFocused || nextFocused
    val command = when (code) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> RemoteCommand.Toggle
        KeyEvent.KEYCODE_MEDIA_PLAY -> RemoteCommand.Play
        KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> RemoteCommand.Pause
        KeyEvent.KEYCODE_MEDIA_REWIND -> RemoteCommand.Backward
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> RemoteCommand.Forward
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
            if (videoFocused || playPauseFocused) RemoteCommand.Toggle else return RemoteDecision(false)
        KeyEvent.KEYCODE_DPAD_LEFT -> if (arrows) RemoteCommand.Backward else return RemoteDecision(false)
        KeyEvent.KEYCODE_DPAD_RIGHT -> if (arrows) RemoteCommand.Forward else return RemoteDecision(false)
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN ->
            if (arrows) RemoteCommand.Controls else return RemoteDecision(false)
        else -> return RemoteDecision(false)
    }
    val mayRepeat = command == RemoteCommand.Backward || command == RemoteCommand.Forward
    return RemoteDecision(true, command.takeIf { action == KeyEvent.ACTION_DOWN && (repeat == 0 || mayRepeat) })
}
