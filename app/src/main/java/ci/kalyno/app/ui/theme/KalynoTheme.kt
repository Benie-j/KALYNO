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
val KalynoBlue: Color get() = kc(0xFFB8442B, 0xFFC04E33)
val KalynoLightBlue: Color get() = kc(0xFFD9694A, 0xFFEE8A6E)
val KalynoGreen: Color get() = kc(0xFF15966A, 0xFF22B07D)
val KalynoYellow: Color get() = kc(0xFFF59E0B, 0xFFF59E0B)
val KalynoPurple: Color get() = kc(0xFF2F3C7E, 0xFF8B97E0)
val KalynoBackground: Color get() = kc(0xFFFBF6EE, 0xFF181310)
val KalynoText: Color get() = kc(0xFF2B1B14, 0xFFF7EEE4)

private val LightColors = lightColorScheme(
    primary = Color(0xFFB8442B),
    secondary = Color(0xFF15966A),
    tertiary = Color(0xFF2F3C7E),
    background = Color(0xFFFBF6EE),
    surface = Color(0xFFFFFEFB),
    onPrimary = Color.White,
    onBackground = Color(0xFF2B1B14),
    onSurface = Color(0xFF2B1B14)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC04E33),
    secondary = Color(0xFF22B07D),
    tertiary = Color(0xFF8B97E0),
    background = Color(0xFF181310),
    surface = Color(0xFF221B16),
    surfaceVariant = Color(0xFF2C231D),
    onPrimary = Color.White,
    onBackground = Color(0xFFF7EEE4),
    onSurface = Color(0xFFF7EEE4),
    onSurfaceVariant = Color(0xFFB8A89A),
    outline = Color(0xFF3D3128)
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
