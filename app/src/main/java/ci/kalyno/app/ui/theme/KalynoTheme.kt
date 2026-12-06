package ci.kalyno.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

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

@Composable
fun KalynoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    // Écrit avant que les enfants ne lisent les jetons (même valeur = aucun effet)
    KalynoThemeState.isDark = dark
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
