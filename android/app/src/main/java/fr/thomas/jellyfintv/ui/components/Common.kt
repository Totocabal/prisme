package fr.thomas.jellyfintv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ButtonScale
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import kotlin.math.abs

/**
 * Défilement « à pivot » : l'élément qui a le focus reste à une position fixe de l'écran
 * (au lieu de coller au bord), comme sur les interfaces TV des grands services.
 */
@Composable
fun PivotScroll(fraction: Float, isEnabled: () -> Boolean = { true }, content: @Composable () -> Unit) {
    val enabled by rememberUpdatedState(isEnabled)
    val spec = remember(fraction) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                if (!enabled()) return 0f
                val target = fraction * containerSize
                val leading = if (size <= containerSize && target + size > containerSize) containerSize - size else target
                val distance = offset - leading
                return if (abs(distance) < 0.5f) 0f else distance
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

@Composable
fun CenteredMessage(text: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.8f))
            if (actionLabel != null) {
                val fr = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                Button(onClick = onAction, modifier = Modifier.focusRequester(fr), scale = FixedButtonScale) { Text(actionLabel) }
            }
        }
    }
}

/** Champ texte utilisable à la télécommande (OK ouvre le clavier). */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    width: Dp = 440.dp,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: ImageVector? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(8.dp)
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.7f))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = keyboardActions,
            decorationBox = { field ->
                if (leadingIcon == null) {
                    field()
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp), tint = PrismeMuted)
                        Box(Modifier.weight(1f)) { field() }
                    }
                }
            },
            modifier = fieldModifier
                // Compose ne sort d'un champ avec les flèches que pour une télécommande physique :
                // sans ceci, une télécommande virtuelle (téléphone, HDMI-CEC) y reste bloquée.
                .onPreviewKeyEvent { key ->
                    val direction = when (key.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_DPAD_UP -> FocusDirection.Up
                        android.view.KeyEvent.KEYCODE_DPAD_DOWN -> FocusDirection.Down
                        else -> null
                    }
                    direction != null && key.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN &&
                        focusManager.moveFocus(direction)
                }
                .padding(top = 6.dp)
                .width(width)
                .onFocusChanged { focused = it.isFocused }
                .background(Color.White.copy(alpha = if (focused) 0.18f else 0.08f), shape)
                .border(2.dp, if (focused) Color.White else Color.Transparent, shape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

data class QuickAction(val label: String, val icon: ImageVector, val run: () -> Unit)

/** Au focus, un bouton change de couleur mais jamais de taille. */
val FixedButtonScale = ButtonScale.None

/** Menu d'actions rapides, ouvert par un appui long sur une carte. */
@Composable
fun QuickActionsDialog(title: String, actions: List<QuickAction>, onDismiss: () -> Unit) {
    // Le menu s'ouvre sur un appui long : la touche OK est encore enfoncée. Sans ce verrou, ses répétitions
    // et son relâchement « cliquaient » la première action (Reprendre) et lançaient le film aussitôt.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(700); armed = true }
    ScreenBlur.WhileShown()
    Dialog(onDismissRequest = onDismiss) {
        NoDialogDim()
        Column(
            Modifier
                .onPreviewKeyEvent { key ->
                    val event = key.nativeKeyEvent
                    val confirm = event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        event.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                        event.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (!armed && confirm) {
                        if (event.action == android.view.KeyEvent.ACTION_UP) armed = true
                        true
                    } else false
                }
                .width(420.dp)
                .glassPanel(RoundedCornerShape(14.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
            actions.forEachIndexed { index, action ->
                val fr = remember { FocusRequester() }
                if (index == 0) LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                Button(
                    onClick = { onDismiss(); action.run() },
                    modifier = Modifier.fillMaxWidth().focusRequester(fr),
                    // Couleur pleine : la teinte par défaut laisse voir le fond flouté à travers le bouton.
                    colors = ButtonDefaults.colors(containerColor = PrismeSurface, contentColor = Color.White),
                    scale = FixedButtonScale,
                ) {
                    Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(action.label)
                }
            }
        }
    }
}
