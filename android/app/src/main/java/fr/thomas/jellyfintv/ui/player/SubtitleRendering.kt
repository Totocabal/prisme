@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package fr.thomas.jellyfintv.ui.player

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.util.TypedValue
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import fr.thomas.jellyfintv.data.SubtitleColor
import fr.thomas.jellyfintv.data.SubtitleStyle

fun SubtitleView.applyPrismeStyle(style: SubtitleStyle, previewHeightPx: Float? = null) {
    // Les styles intégrés au fichier ne doivent pas annuler le choix explicite de l'utilisateur.
    setApplyEmbeddedStyles(false)
    setApplyEmbeddedFontSizes(false)
    val edge = if (style.foreground in setOf(SubtitleColor.Black, SubtitleColor.Blue)) AndroidColor.WHITE else AndroidColor.BLACK
    setStyle(CaptionStyleCompat(style.foreground.argb, style.backgroundArgb, AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE, edge, Typeface.DEFAULT))
    if (previewHeightPx == null) setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * style.scale)
    else setFixedTextSize(TypedValue.COMPLEX_UNIT_PX, previewHeightPx * SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * style.scale)
}
