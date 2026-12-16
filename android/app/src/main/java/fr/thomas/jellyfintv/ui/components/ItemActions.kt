package fr.thomas.jellyfintv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import fr.thomas.jellyfintv.Graph
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import kotlinx.coroutines.launch

/**
 * Fournit à [content] une fonction pour ouvrir le menu d'actions rapides d'un élément.
 * [onChanged] est appelé quand l'état « vu » ou « favori » change, pour rafraîchir l'écran.
 */
@Composable
fun ItemActionsHost(
    navigator: Navigator,
    onChanged: () -> Unit,
    content: @Composable (showActions: (Item) -> Unit) -> Unit,
) {
    var target by remember { mutableStateOf<Item?>(null) }
    val scope = rememberCoroutineScope()

    content { target = it }

    val item = target ?: return
    val played = item.userData?.played == true
    val actions = buildList {
        if (item.isPlayable) {
            if (item.resumePositionMs > 0) {
                add(QuickAction("Reprendre", PrismeIcons.Play) { navigator.play(item.id, item.resumePositionMs) })
            }
            add(QuickAction("Lire depuis le début", PrismeIcons.Restart) { navigator.play(item.id, 0L) })
            if (item.resumePositionMs > 0) {
                add(QuickAction("Retirer de « Continuer »", PrismeIcons.Unwatched) {
                    scope.launch {
                        runCatching { Graph.client.removeFromResume(item.id) }
                        onChanged()
                    }
                })
            }
        }
        if (item.isCollection) add(QuickAction("Ouvrir la saga", PrismeIcons.Shows) { navigator.openCollection(item) })
        if (item.isSeries) add(QuickAction("Ouvrir la série", PrismeIcons.Shows) { navigator.openSeries(item.id) })
        if (item.isEpisode && item.seriesId != null) {
            add(QuickAction("Aller à la série", PrismeIcons.Shows) { navigator.openSeries(item.seriesId) })
        }
        // Films et séries : les sagas regroupées par Prisme n'existent pas sur le serveur.
        if (!item.isEpisode && !item.isCollection) {
            val favorite = item.userData?.isFavorite == true
            add(QuickAction(if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                if (favorite) PrismeIcons.FavoriteOn else PrismeIcons.Favorite) {
                scope.launch {
                    runCatching { Graph.client.setFavorite(item.id, !favorite) }
                    onChanged()
                }
            })
        }
        if (!item.isCollection) {
            val label = if (played) "Marquer comme non vu" else "Marquer comme vu"
            val icon = if (played) PrismeIcons.Unwatched else PrismeIcons.Check
            add(QuickAction(label, icon) {
                scope.launch {
                    runCatching { Graph.client.setPlayed(item.id, !played) }
                    onChanged()
                }
            })
        }
    }
    val title = if (item.isEpisode) listOfNotNull(item.seriesName, item.episodeLabel).joinToString(" · ") else item.name
    QuickActionsDialog(title = title, actions = actions, onDismiss = { target = null })
}
