package fr.thomas.jellyfintv.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import fr.thomas.jellyfintv.R
import fr.thomas.jellyfintv.ui.Navigator
import fr.thomas.jellyfintv.ui.theme.Background
import fr.thomas.jellyfintv.ui.theme.PrismeSurface
import fr.thomas.jellyfintv.ui.theme.PrismeAccent
import fr.thomas.jellyfintv.ui.theme.PrismeAction
import fr.thomas.jellyfintv.ui.theme.PrismeFocus
import fr.thomas.jellyfintv.ui.theme.PrismeMuted
import fr.thomas.jellyfintv.ui.theme.PrismeRule

private val sidebarBackground = Brush.verticalGradient(
    0f to Color(0xFF2C3350), 0.39f to Color(0xFF1A2133), 1f to Background,
)
private val sidebarSelection = Brush.horizontalGradient(listOf(Color(0xFF384569), Color(0xFF20283D)))

/** Le menu reste accessible depuis la fiche d’un film. */
@Composable
fun PrismeLayout(navigator: Navigator, section: Section, sections: List<Section>, content: @Composable () -> Unit) {
    val initialFocus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        // Pendant le premier chargement, le menu offre déjà un focus utilisable.
        if (!hasFocus) initialFocus.requestFocus()
    }
    Row(Modifier.fillMaxSize().background(Background).onFocusChanged { hasFocus = it.hasFocus }.focusGroup()) {
        Column(
            // 200 dp : un nom de catégorie comme « Documentaires » tient en entier, même en gras.
            Modifier.width(200.dp).fillMaxHeight().background(sidebarBackground)
                .padding(horizontal = 12.dp, vertical = 24.dp).focusRestorer().focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.prisme_logo), contentDescription = null, modifier = Modifier.size(26.dp))
                Text("PRISME", color = PrismeFocus, style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp, fontWeight = FontWeight(350), letterSpacing = 3.2.sp,
                ), maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(34.dp))
            sections.forEach { entry ->
                SidebarItem(
                    entry, selected = entry == section,
                    modifier = if (entry == section) Modifier.focusRequester(initialFocus) else Modifier,
                    onClick = { navigator.openSection(entry) },
                )
                Spacer(Modifier.height(5.dp))
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(PrismeRule))
        Box(
            Modifier.weight(1f).fillMaxHeight().focusProperties {
                // Quitter le contenu à gauche vise la rubrique active, quelle que soit la hauteur du rang.
                exit = { if (it == FocusDirection.Left) initialFocus else FocusRequester.Default }
            }.focusGroup(),
        ) { content() }
    }
}

@Composable
private fun SidebarItem(
    entry: Section, selected: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .fillMaxWidth().height(44.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) PrismeSurface else Color.Transparent,
            contentColor = if (selected) PrismeFocus else PrismeMuted,
            focusedContainerColor = PrismeFocus,
            focusedContentColor = Background,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (selected) Border(BorderStroke(1.dp, PrismeRule)) else Border.None,
            focusedBorder = Border(BorderStroke(1.dp, PrismeFocus)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        val background = when {
            focused -> Modifier
            selected -> Modifier.background(sidebarSelection)
            else -> Modifier
        }
        Box(Modifier.fillMaxSize().then(background)) {
            if (selected) {
                Box(Modifier.align(Alignment.CenterStart).padding(start = 1.dp).width(2.dp).height(18.dp)
                    .background(if (focused) PrismeAction else PrismeAccent, RoundedCornerShape(1.dp)))
            }
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    entry.icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = when {
                        focused -> Background
                        selected -> PrismeAccent
                        else -> PrismeMuted
                    },
                )
                Text(entry.label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
