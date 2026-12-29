package ci.kalyno.app.ui.explorer

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import ci.kalyno.app.data.auth.AuthStore
import ci.kalyno.app.data.dashboard.StudentId
import ci.kalyno.app.ui.theme.ReadingTheme

/** Coefficient d'interligne dans le lecteur de leçon ; null en dehors. */
val LocalLessonLineSpacing = compositionLocalOf<Float?> { null }

/** Fond sur lequel une figure est posée (null = fond de la page). */
val LocalFigureBackdrop = compositionLocalOf<Color?> { null }

/** Interlignes proposés. */
enum class LessonLineSpacing(val factor: Float, val label: String) {
    TIGHT(0.92f, "Serré"),
    NORMAL(1.0f, "Normal"),
    AIRY(1.2f, "Aéré")
}

/** Un point d'une figure PDF (texte courant d'environ 11 pt) vaut environ 1,45 sp dans le lecteur (16 sp). */
internal const val FIGURE_SP_PER_POINT = 1.45f

/** Part maximale de la hauteur d'écran occupée par une figure. */
internal const val FIGURE_MAX_SCREEN_HEIGHT = 0.75f

/** Largeur (dp) d'une figure : sa taille « manuel », sans descendre sous 55 % de l'écran. */
internal fun figureWidth(natural: Float, screenWidth: Float): Float = natural.coerceAtLeast(screenWidth * 0.55f)

/** Identifiant sous lequel les réglages de lecture sont rangés : le compte, sinon l'élève local. */
internal fun readingLearnerKey(userId: String?, localId: String): String =
    if (userId.isNullOrBlank()) "local:$localId" else "user:$userId"

/** Réglages de lecture gardés sur le téléphone, séparément pour chaque apprenant. */
class LessonReadingPrefs(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("kalyno_lesson_text", Context.MODE_PRIVATE)
    private val learner = readingLearnerKey(AuthStore(app).userId(), StudentId.get(app))

    var scale: Float
        // « scale » sans suffixe : ancien réglage, commun à tout le téléphone
        get() = LessonTextSize.sanitize(
            prefs.getFloat("scale_$learner", prefs.getFloat("scale", LessonTextSize.DEFAULT))
        )
        set(value) {
            prefs.edit().putFloat("scale_$learner", LessonTextSize.sanitize(value)).apply()
        }

    var lineSpacing: LessonLineSpacing
        get() = LessonLineSpacing.entries.firstOrNull { it.name == prefs.getString("spacing_$learner", null) }
            ?: LessonLineSpacing.NORMAL
        set(value) {
            prefs.edit().putString("spacing_$learner", value.name).apply()
        }

    /** null tant que l'élève n'a rien choisi : le lecteur suit alors le téléphone. */
    var theme: ReadingTheme?
        get() = ReadingTheme.entries.firstOrNull { it.name == prefs.getString("theme_$learner", null) }
        set(value) {
            prefs.edit().putString("theme_$learner", value?.name).apply()
        }
}
