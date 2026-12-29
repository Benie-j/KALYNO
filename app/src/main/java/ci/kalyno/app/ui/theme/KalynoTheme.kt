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
    /** Réglage du téléphone, écrit par [KalynoTheme]. */
    var systemDark by mutableStateOf(false)

    /** Thème choisi par l'élève pour le lecteur de leçon ; null = celui du téléphone. */
    var reading by mutableStateOf<ReadingTheme?>(null)
        private set
    private var readingOwner by mutableStateOf<Any?>(null)

    /** Vrai tant que le lecteur de leçon est affiché. */
    val inLesson: Boolean get() = readingOwner != null

    val isDark: Boolean get() = reading?.let { it == ReadingTheme.DARK } ?: systemDark
    val isSepia: Boolean get() = reading == ReadingTheme.SEPIA

    fun applyReading(owner: Any, theme: ReadingTheme?) {
        readingOwner = owner
        reading = theme
    }

    /** Sans effet si un autre lecteur a pris la main entre-temps (transition entre deux leçons). */
    fun releaseReading(owner: Any) {
        if (readingOwner !== owner) return
        readingOwner = null
        reading = null
    }
}

/** Thèmes de lecture proposés dans les leçons. */
enum class ReadingTheme(val label: String) { LIGHT("Clair"), DARK("Sombre"), SEPIA("Sépia") }

/** Comme [kc], avec une teinte propre au thème de lecture sépia. */
internal fun kc(light: Long, dark: Long, sepia: Long): Color =
    if (KalynoThemeState.isSepia) Color(sepia) else kc(light, dark)

/** Choisit la couleur selon le mode courant (clair, sombre). */
internal fun kc(light: Long, dark: Long): Color {
    val (l, d) = (if (KalynoThemeState.inLesson) LessonBlues[light to dark] else null) ?: (light to dark)
    return Color(if (KalynoThemeState.isDark) d else l)
}

/** Bleu du lecteur de leçon : couleur d'origine (clair, sombre) -> remplaçante. Le sépia n'est pas touché. */
private val LessonBlues = mapOf(
    (0xFF14213D to 0xFF5B72B5) to (0xFF0A47C2 to 0xFF4C86FF), // principal
    (0xFFFFF9F0 to 0xFF0A1224) to (0xFFF7F9FF to 0xFF04132E), // fond
    (0xFF14213D to 0xFFF4EFE6) to (0xFF0B1B45 to 0xFFEAF1FF), // texte
    (0xFFFFFFFF to 0xFF14213D) to (0xFFFFFFFF to 0xFF0A1F45), // cartes
    (0xFFEFE3D0 to 0xFF22304F) to (0xFFD5E0F7 to 0xFF1D3A6E), // bordures
    (0xFFE8EBF3 to 0xFF1C2744) to (0xFFE3ECFF to 0xFF12294F), // bleu doux
    (0xFFF6ECDC to 0xFF1B2B52) to (0xFFEAF0FD to 0xFF102A55), // surface secondaire
    (0xFF0A1224 to 0xFF3E5390) to (0xFF04297A to 0xFF0B2E75)  // fin du dégradé
)

// Palette de marque (clair -> sombre)
val KalynoBlue: Color get() = kc(0xFF14213D, 0xFF5B72B5)
val KalynoLightBlue: Color get() = kc(0xFFF77F00, 0xFFFF9A2E)
val KalynoGreen: Color get() = kc(0xFF15966A, 0xFF22B07D)
val KalynoYellow: Color get() = kc(0xFFF59E0B, 0xFFF59E0B)
val KalynoPurple: Color get() = kc(0xFF7A3E6B, 0xFFD98BB8)
val KalynoBackground: Color get() = kc(0xFFFFF9F0, 0xFF0A1224, sepia = 0xFFF4ECD8)
val KalynoText: Color get() = kc(0xFF14213D, 0xFFF4EFE6, sepia = 0xFF3B2F1E)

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
    background = Color(0xFF0A1224),
    surface = Color(0xFF14213D),
    surfaceVariant = Color(0xFF1B2B52),
    onPrimary = Color.White,
    onBackground = Color(0xFFF4EFE6),
    onSurface = Color(0xFFF4EFE6),
    onSurfaceVariant = Color(0xFF9AA6BF),
    outline = Color(0xFF2E3C5E)
)

/** Police de l'application (Lexend, licence OFL), embarquée pour fonctionner hors connexion. */
val KalynoFont = FontFamily(
    Font(R.font.lexend_regular, FontWeight.Normal),
    Font(R.font.lexend_regular, FontWeight.Medium),
    Font(R.font.lexend_regular, FontWeight.SemiBold),
    Font(R.font.lexend_medium, FontWeight.Bold),
    Font(R.font.lexend_semibold, FontWeight.ExtraBold)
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
    KalynoThemeState.systemDark = dark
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
