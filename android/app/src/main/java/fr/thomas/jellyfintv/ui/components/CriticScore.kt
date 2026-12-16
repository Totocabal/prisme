package fr.thomas.jellyfintv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.data.Item
import fr.thomas.jellyfintv.ui.theme.PrismeIcons
import fr.thomas.jellyfintv.ui.theme.PrismeMuted

/** Note Rotten Tomatoes de la fiche ; rien quand le serveur n'en a pas. Non focalisable : simple information. */
@Composable
fun CriticScore(item: Item, modifier: Modifier = Modifier) {
    val score = item.tomatometer ?: return
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Rotten Tomatoes : $score %" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(if (item.isFresh) PrismeIcons.Tomato else PrismeIcons.Splat, null, Modifier.size(18.dp))
        Text("$score %", style = MaterialTheme.typography.bodyMedium, color = PrismeMuted)
    }
}
