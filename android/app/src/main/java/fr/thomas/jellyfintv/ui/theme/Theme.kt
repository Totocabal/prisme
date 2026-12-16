package fr.thomas.jellyfintv.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import fr.thomas.jellyfintv.R

val PrismeAccent = Color(0xFFCCD7FB)
val PrismeAction = Color(0xFF364568)
val PrismeFocus = Color(0xFFF0F3FF)
val PrismeMuted = Color(0xFFBFC8D8)
val Background = Color(0xFF11141C)
val PrismeSurface = Color(0xFF1E2638)
val PrismeRule = Color(0xFF323B51)
val PrismeLightButton = Brush.verticalGradient(listOf(Color(0xFFFAFBFF), PrismeAccent))
val PrismeDarkButton = Brush.verticalGradient(listOf(Color(0xFF303D5E), PrismeSurface))

private val manrope = FontFamily(
    Font(R.font.manrope_350, FontWeight(350)),
    Font(R.font.manrope_400, FontWeight.Normal),
    Font(R.font.manrope_500, FontWeight.Medium),
    Font(R.font.manrope_600, FontWeight.SemiBold),
)

val PrismeDisplay = TextStyle(
    fontFamily = manrope,
    fontWeight = FontWeight(350),
    fontSize = 46.sp,
    lineHeight = 49.sp,
    letterSpacing = (-0.8).sp,
)

private val typography = with(Typography()) {
    copy(
        displayLarge = displayLarge.copy(fontFamily = manrope),
        displayMedium = displayMedium.copy(fontFamily = manrope),
        displaySmall = displaySmall.copy(fontFamily = manrope),
        headlineLarge = headlineLarge.copy(fontFamily = manrope),
        headlineMedium = headlineMedium.copy(fontFamily = manrope),
        headlineSmall = headlineSmall.copy(fontFamily = manrope),
        titleLarge = titleLarge.copy(fontFamily = manrope),
        titleMedium = titleMedium.copy(fontFamily = manrope),
        titleSmall = titleSmall.copy(fontFamily = manrope),
        bodyLarge = bodyLarge.copy(fontFamily = manrope),
        bodyMedium = bodyMedium.copy(fontFamily = manrope),
        bodySmall = bodySmall.copy(fontFamily = manrope),
        labelLarge = labelLarge.copy(fontFamily = manrope),
        labelMedium = labelMedium.copy(fontFamily = manrope),
        labelSmall = labelSmall.copy(fontFamily = manrope),
    )
}

private val colors = darkColorScheme(
    primary = PrismeAccent,
    onPrimary = Background,
    secondary = PrismeAccent,
    background = Background,
    surface = PrismeSurface,
    onSurface = PrismeFocus,
    onBackground = PrismeFocus,
)

@Composable
fun PrismeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography) {
        // Les textes hors Surface restent lisibles sur le fond sombre, y compris au démarrage.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
            Box(Modifier.fillMaxSize().background(Background)) {
                fr.thomas.jellyfintv.ui.components.BlurredWhenMenuOpen(content)
            }
        }
    }
}
