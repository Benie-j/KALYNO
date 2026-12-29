package ci.kalyno.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Jetons de design complémentaires (en plus de Palette.kt et KalynoTheme.kt).
 * Mode clair : fond crème #FFF9F0, cartes blanches, encre #14213D, soleil #F77F00.
 * Mode sombre automatique : mêmes teintes, fonds encre profonds, textes clairs.
 */

// Surfaces : cartes, champs, feuilles (blanc en clair, ardoise en sombre)
val KalynoSurface: Color get() = kc(0xFFFFFFFF, 0xFF14213D, sepia = 0xFFFBF5E6)
// Fond des cartes : blanc en clair ; en sombre, le dégradé de la carte « Rappel actif » du Dojo
val KalynoCardBrush: Brush
    get() = if (KalynoThemeState.isDark) Brush.verticalGradient(listOf(Color(0xFF1B2B52), Color(0xFF0A1224)))
    else SolidColor(KalynoSurface)

// Puces / fonds neutres (ex. #F1F5F9 en clair)
val KalynoSurfaceVariant: Color get() = kc(0xFFF6ECDC, 0xFF1B2B52, sepia = 0xFFEBDFC2)

// Accent chaleureux : flammes, séries, trophées, indices
val KalynoAmberSoft: Color get() = kc(0xFFFEF3C7, 0xFF3A2A0B)
val KalynoAmberDeep: Color get() = kc(0xFFB45309, 0xFFFBBF24)
val KalynoAmberBorder: Color get() = kc(0xFFFDE68A, 0xFF6B4E10)
val KalynoHighlight: Color get() = kc(0xFFFFF0B3, 0xFF5B4A12)

// "Oublié" : alerte subtile (jamais agressive)
val KalynoDanger: Color get() = kc(0xFFB91C1C, 0xFFF87171)
val KalynoDangerSoft: Color get() = kc(0xFFFEE2E2, 0xFF3B1618)
val KalynoDangerBorder: Color get() = kc(0xFFFECACA, 0xFF7F1D1D)

// Fonds de bulles / chips colorés
val KalynoSkySoft: Color get() = kc(0xFFE0F2FE, 0xFF0C2A3D)
val KalynoPurpleSoft: Color get() = kc(0xFFF3E4EE, 0xFF3A1F32)
val KalynoBlueChipSoft: Color get() = kc(0xFFDBEAFE, 0xFF12284A)

// Squelettes shimmer
val KalynoShimmerBase: Color get() = kc(0xFFEFE3D0, 0xFF243050)
val KalynoShimmerHighlight: Color get() = kc(0xFFF8F0E3, 0xFF2F3C5E)

// Dégradé des bannières (encre -> encre plus sombre)
val KalynoTealDark: Color get() = kc(0xFF0A1224, 0xFF3E5390)

// Ombre diffuse des cartes
val KalynoShadow: Color get() = kc(0x1F14213D, 0x66000000)

/** Fond/bordure venant du contenu admin (pensé pour fond clair) : atténué en mode sombre. */
fun adaptContentBackground(c: Color): Color =
    if (!KalynoThemeState.isDark || c.alpha < 0.05f || c.luminance() < 0.5f) c
    else lerp(KalynoSurface, c.copy(alpha = 1f), 0.22f)

/** Couleur de texte venant du contenu admin : les teintes sombres sont éclaircies en mode sombre. */
fun adaptContentText(c: Color): Color =
    if (!KalynoThemeState.isDark || c.luminance() > 0.35f) c
    else lerp(c, Color.White, 0.6f)
