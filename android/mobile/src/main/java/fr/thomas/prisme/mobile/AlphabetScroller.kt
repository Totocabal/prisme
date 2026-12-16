package fr.thomas.prisme.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Largeur réservée à droite de la grille quand l'index est affiché. */
internal val AlphabetWidth = 30.dp

/**
 * Index alphabétique du défilement rapide : on pose le doigt sur une lettre ou on glisse le long de la barre,
 * la grille saute au premier titre de la lettre et une bulle montre la lettre sous le doigt.
 */
@Composable
internal fun AlphabetScroller(letters: List<Pair<Char, Int>>, grid: LazyGridState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(letters)
    var height by remember { mutableStateOf(0) }
    var touched by remember { mutableStateOf<Int?>(null) }
    var fingerY by remember { mutableStateOf(0f) }
    // Lettre du premier titre visible, mise en avant quand on ne touche pas la barre.
    val visible by remember(letters) {
        derivedStateOf { letters.indexOfLast { it.second <= grid.firstVisibleItemIndex }.coerceAtLeast(0) }
    }

    fun jump(y: Float) {
        val list = current
        if (list.isEmpty() || height <= 0) return
        fingerY = y.coerceIn(0f, height.toFloat())
        val index = (fingerY / height * list.size).toInt().coerceIn(0, list.lastIndex)
        if (index == touched) return
        touched = index
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { grid.scrollToItem(list[index].second) }
    }

    Box(modifier.width(AlphabetWidth).fillMaxHeight()) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth()
                .onSizeChanged { height = it.height }
                .semantics { contentDescription = "Index alphabétique" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        jump(down.position.y)
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed) {
                                change.consume()
                                jump(change.position.y)
                            }
                        } while (change.pressed)
                        touched = null
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val highlighted = touched ?: visible
            // Écran bas (paysage) : une lettre sur deux ou trois, un point entre elles ; le doigt atteint toujours toutes les lettres.
            val room = with(LocalDensity.current) { (height / 15.dp.toPx()).toInt() }.coerceAtLeast(1)
            val step = if (height == 0) 1 else (letters.size + room - 1) / room
            letters.forEachIndexed { index, (letter, _) ->
                val here = highlighted in index until index + step
                if (index % step == 0) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Label(if (index == 0 || step == 1 || here) letters[if (here) highlighted else index].first.toString() else "•",
                        size = 11, lines = 1,
                        color = if (here) Accent else Muted,
                        weight = if (here) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
        // Bulle à gauche du doigt : la lettre reste lisible même sous le pouce.
        touched?.let { index ->
            val bubble = 58.dp
            val offsetY = with(LocalDensity.current) { (fingerY - bubble.toPx() / 2).toInt() }
            Box(
                Modifier.offset { IntOffset(-(bubble + 14.dp).roundToPx(), offsetY) }
                    .requiredSize(bubble).background(Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Label(letters.getOrNull(index)?.first?.toString().orEmpty(), size = 26, color = Ink, weight = FontWeight.Bold)
            }
        }
    }
}
