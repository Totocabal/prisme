@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.thomas.jellyfintv.ui.player

import fr.thomas.jellyfintv.ui.components.FixedButtonScale
import fr.thomas.jellyfintv.ui.components.NoDialogDim
import fr.thomas.jellyfintv.ui.components.glassPanel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.text.Cue
import androidx.media3.ui.SubtitleView
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.data.SubtitleColor
import fr.thomas.jellyfintv.data.SubtitlePreset
import fr.thomas.jellyfintv.data.SubtitleStyle
import fr.thomas.jellyfintv.ui.components.PivotScroll
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import fr.thomas.jellyfintv.ui.theme.PrismeAction

@Composable
fun SubtitleStyleDialog(
    style: SubtitleStyle, onChange: (SubtitleStyle) -> Unit, onDismiss: () -> Unit,
    initialFocusKey: String = "size-100", onFocused: (String) -> Unit = {},
    bitmapSelected: Boolean = false, onMediaKey: (KeyEvent) -> Boolean = { false },
    /** Dans le lecteur : panneau translucide sur le fond flou de la vidéo. */
    glass: Boolean = false,
) {
    val requester = remember { FocusRequester() }
    val initialKey = remember { initialFocusKey }
    val rowIndex = remember {
        when (initialKey.substringBefore('-')) {
            "preset" -> 0; "size" -> 1; "foreground" -> 2; "background" -> 3; "opacity" -> 4; else -> 1
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (rowIndex - 1).coerceAtLeast(0))
    LaunchedEffect(Unit) { withFrameNanos { }; requester.requestFocus() }
    val density = LocalDensity.current
    val screenHeight = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        if (glass) NoDialogDim()
        Column(
            Modifier.width(736.dp).height(488.dp)
                .then(if (glass) Modifier.glassPanel(RoundedCornerShape(14.dp)) else Modifier.background(PrismeSurface, RoundedCornerShape(14.dp)))
                .onPreviewKeyEvent(onMediaKey).padding(24.dp),
        ) {
            Text("Apparence des sous-titres", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(114.dp).background(
                Brush.linearGradient(listOf(Color(0xFF3A453D), Color(0xFF171D19))),
                RoundedCornerShape(8.dp),
            )) {
                AndroidView(
                    factory = { context -> SubtitleView(context).apply {
                        setCues(listOf(Cue.Builder().setText("Voici les sous-titres.").build()))
                    } },
                    update = { it.applyPrismeStyle(style, screenHeight) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (bitmapSelected) {
                Text("Cette piste contient des images : son style est fixé. Ces réglages s'appliquent aux pistes texte.",
                    style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(12.dp))
            PivotScroll(0.12f) {
                LazyColumn(
                    state = listState, modifier = Modifier.weight(1f).fillMaxWidth().focusRestorer(),
                    verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 10.dp),
                ) {
                    item(key = "preset") {
                        StyleOptions("Préréglages", SubtitlePreset.entries.map { "preset-${it.name}" to it.label },
                            selected = SubtitlePreset.entries.firstOrNull { it.style == style }?.let { "preset-${it.name}" },
                            initialKey, requester, onFocused) { key ->
                            onChange(SubtitlePreset.entries.first { "preset-${it.name}" == key }.style)
                        }
                    }
                    item(key = "size") {
                        StyleOptions("Taille", listOf(75, 100, 125, 150, 200).map { "size-$it" to "$it %" },
                            "size-${style.sizePercent}", initialKey, requester, onFocused) { key ->
                            onChange(style.copy(sizePercent = key.substringAfter('-').toInt()))
                        }
                    }
                    item(key = "foreground") {
                        val colors = listOf(SubtitleColor.White, SubtitleColor.Yellow, SubtitleColor.Black,
                            SubtitleColor.Cyan, SubtitleColor.Green, SubtitleColor.Pink)
                        StyleOptions("Couleur du texte", colors.map { "foreground-${it.name}" to it.label },
                            "foreground-${style.foreground.name}", initialKey, requester, onFocused) { key ->
                            onChange(style.copy(foreground = SubtitleColor.valueOf(key.substringAfter('-'))))
                        }
                    }
                    item(key = "background") {
                        val colors = listOf(SubtitleColor.Black, SubtitleColor.Grey, SubtitleColor.White, SubtitleColor.Blue)
                        val transparent = "background-transparent"
                        val choices = listOf(transparent to "Transparent") + colors.map { "background-${it.name}" to it.label }
                        val selected = if (style.opacityPercent == 0) transparent else "background-${style.background.name}"
                        StyleOptions("Couleur du fond", choices, selected, initialKey, requester, onFocused) { key ->
                            if (key == transparent) {
                                onChange(style.copy(opacityPercent = 0))
                            } else {
                                val opacity = style.opacityPercent.takeIf { it > 0 } ?: SubtitleStyle().opacityPercent
                                onChange(style.copy(
                                    background = SubtitleColor.valueOf(key.substringAfter('-')),
                                    opacityPercent = opacity,
                                ))
                            }
                        }
                    }
                    item(key = "opacity") {
                        StyleOptions("Opacité du fond", listOf(0, 25, 50, 75, 100).map {
                            "opacity-$it" to "$it %"
                        }, "opacity-${style.opacityPercent}", initialKey, requester, onFocused) { key ->
                            onChange(style.copy(opacityPercent = key.substringAfter('-').toInt()))
                        }
                    }
                }
            }
            Text("OK pour appliquer · Retour pour fermer", style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Couleur pleine, lisible sur le fond flouté du lecteur comme sur le panneau uni des réglages. */
private val optionColor = Color(0xFF2B3344)

@Composable
private fun StyleOptions(
    title: String, options: List<Pair<String, String>>, selected: String?,
    initialKey: String, requester: FocusRequester, onFocused: (String) -> Unit, onSelect: (String) -> Unit,
) {
    val index = options.indexOfFirst { it.first == initialKey }.takeIf { it >= 0 }
        ?: options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = index)
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.75f))
        Spacer(Modifier.height(6.dp))
        PivotScroll(0.02f) {
            LazyRow(
                state = state, modifier = Modifier.fillMaxWidth().focusRestorer(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            ) {
                itemsIndexed(options, key = { _, value -> value.first }) { _, (key, label) ->
                    val isSelected = key == selected
                    Button(
                        onClick = { onSelect(key) },
                        modifier = Modifier.height(36.dp)
                            .semantics { this.selected = isSelected }
                            .then(if (key == initialKey) Modifier.focusRequester(requester) else Modifier)
                            .onFocusChanged { if (it.isFocused) onFocused(key) },
                        colors = ButtonDefaults.colors(
                            containerColor = if (key == selected) PrismeAction else optionColor,
                            contentColor = Color.White, focusedContainerColor = PrismeAction, focusedContentColor = Color.White,
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(7.dp)),
                        scale = FixedButtonScale,
                        border = ButtonDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White))),
                    ) { Text(label, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
    }
}
