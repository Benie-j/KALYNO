package ci.kalyno.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import ci.kalyno.app.R

/**
 * Mode clair / sombre automatique (suit le réglage du téléphone).
 * L'état est observable : tous les jetons de couleur ci-dessous lisent [isDark],
 * donc l'interface se met à jour sans qu'aucun écran n'ait à être modifié.
 */
object KalynoThemeState {
    var isDark by mutableStateOf(false)
}

/** Choisit la couleur selon le mode courant (clair, sombre). */
internal fun kc(light: Long, dark: Long): Color =
    Color(if (KalynoThemeState.isDark) dark else light)

// Palette de marque (clair -> sombre)
val KalynoBlue: Color get() = kc(0xFF14213D, 0xFF5B72B5)
val KalynoLightBlue: Color get() = kc(0xFFF77F00, 0xFFFF9A2E)
val KalynoGreen: Color get() = kc(0xFF15966A, 0xFF22B07D)
val KalynoYellow: Color get() = kc(0xFFF59E0B, 0xFFF59E0B)
val KalynoPurple: Color get() = kc(0xFF7A3E6B, 0xFFD98BB8)
val KalynoBackground: Color get() = kc(0xFFFFF9F0, 0xFF0E1626)
val KalynoText: Color get() = kc(0xFF14213D, 0xFFF4EFE6)

private val LightColors = lightColorScheme(
    primary = Color(0xFF14213D),
    secondary = Color(0xFF15966A),
    tertiary = Color(0xFF7A3E6B),
    background = Color(0xFFFFF9F0),
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF14213D),
    onSurface = Color(0xFF14213D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5B72B5),
    secondary = Color(0xFF22B07D),
    tertiary = Color(0xFFD98BB8),
    background = Color(0xFF0E1626),
    surface = Color(0xFF17213A),
    surfaceVariant = Color(0xFF1F2B48),
    onPrimary = Color.White,
    onBackground = Color(0xFFF4EFE6),
    onSurface = Color(0xFFF4EFE6),
    onSurfaceVariant = Color(0xFF9AA6BF),
    outline = Color(0xFF2E3C5E)
)

/** Police de l'application (Lexend, licence OFL), embarquée pour fonctionner hors connexion. */
val KalynoFont = FontFamily(
    Font(R.font.lexend_regular, FontWeight.Normal),
    Font(R.font.lexend_medium, FontWeight.Medium),
    Font(R.font.lexend_semibold, FontWeight.SemiBold),
    Font(R.font.lexend_bold, FontWeight.Bold),
    Font(R.font.lexend_extrabold, FontWeight.ExtraBold)
)

private val KalynoTypography = Typography().run {
    Typography(
        displayLarge = displayLarge.copy(fontFamily = KalynoFont),
        displayMedium = displayMedium.copy(fontFamily = KalynoFont),
        displaySmall = displaySmall.copy(fontFamily = KalynoFont),
        headlineLarge = headlineLarge.copy(fontFamily = KalynoFont),
        headlineMedium = headlineMedium.copy(fontFamily = KalynoFont),
        headlineSmall = headlineSmall.copy(fontFamily = KalynoFont),
        titleLarge = titleLarge.copy(fontFamily = KalynoFont),
        titleMedium = titleMedium.copy(fontFamily = KalynoFont),
        titleSmall = titleSmall.copy(fontFamily = KalynoFont),
        bodyLarge = bodyLarge.copy(fontFamily = KalynoFont),
        bodyMedium = bodyMedium.copy(fontFamily = KalynoFont),
        bodySmall = bodySmall.copy(fontFamily = KalynoFont),
        labelLarge = labelLarge.copy(fontFamily = KalynoFont),
        labelMedium = labelMedium.copy(fontFamily = KalynoFont),
        labelSmall = labelSmall.copy(fontFamily = KalynoFont)
    )
}

/** Taille des cartes, marges et icônes (1 = taille d'origine). Le texte garde sa taille. */
private const val UI_SCALE = 0.92f

@Composable
fun KalynoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    // Écrit avant que les enfants ne lisent les jetons (même valeur = aucun effet)
    KalynoThemeState.isDark = dark
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = KalynoTypography
    ) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * UI_SCALE, density.fontScale / UI_SCALE),
            content = content
        )
    }
}
