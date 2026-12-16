package fr.thomas.jellyfintv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.ui.theme.Background
import fr.thomas.jellyfintv.ui.theme.PrismeDarkButton
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeLightButton
import fr.thomas.jellyfintv.ui.theme.PrismeRule

/** Bouton des fiches : même taille au focus, seul le fond passe du dégradé sombre au dégradé clair. */
@Composable
fun PrismeActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** Picto après le libellé, comme la flèche de « Tout voir ». */
    iconAtEnd: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.height(44.dp).onFocusChanged { focused = it.isFocused },
        contentPadding = PaddingValues(0.dp),
        shape = ButtonDefaults.shape(RoundedCornerShape(7.dp)),
        colors = ButtonDefaults.colors(
            containerColor = Color.Transparent, contentColor = PrismeFocus,
            focusedContainerColor = Color.Transparent, focusedContentColor = Background,
        ),
        border = ButtonDefaults.border(
            border = Border(BorderStroke(1.dp, PrismeRule)),
            focusedBorder = Border(BorderStroke(1.dp, PrismeFocus)),
        ),
        scale = FixedButtonScale,
    ) {
        Row(
            Modifier.fillMaxHeight().background(if (focused) PrismeLightButton else PrismeDarkButton)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!iconAtEnd) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (iconAtEnd) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}
