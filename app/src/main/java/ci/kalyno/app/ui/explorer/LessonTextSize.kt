package ci.kalyno.app.ui.explorer

import android.content.Context

/**
 * Tailles de texte proposées dans les leçons. Le coefficient se multiplie à la taille de police du téléphone :
 * un élève qui a déjà agrandi les caractères dans les réglages Android garde son réglage, et peut encore ajuster ici.
 */
object LessonTextSize {
    val SCALES: List<Float> = listOf(0.9f, 1.0f, 1.15f, 1.3f)
    const val DEFAULT: Float = 1.0f

    /** Taille suivante dans la liste, en revenant à la plus petite après la plus grande. */
    fun next(current: Float): Float {
        val index = SCALES.indexOfFirst { kotlin.math.abs(it - current) < 0.001f }
        if (index < 0) return DEFAULT
        return SCALES[(index + 1) % SCALES.size]
    }

    /** Nom affiché pour une taille (une valeur inconnue est ramenée à « Normal »). */
    fun label(scale: Float): String = when (SCALES.indexOfFirst { kotlin.math.abs(it - scale) < 0.001f }) {
        0 -> "Petit"
        2 -> "Grand"
        3 -> "Très grand"
        else -> "Normal"
    }

    /** Une valeur enregistrée qui ne correspond à aucune taille connue redevient la taille normale. */
    fun sanitize(scale: Float): Float = if (SCALES.any { kotlin.math.abs(it - scale) < 0.001f }) scale else DEFAULT
}

/** Garde sur le téléphone la taille de texte choisie par l'élève pour ses leçons. */
class LessonTextSizeStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("kalyno_lesson_text", Context.MODE_PRIVATE)

    var scale: Float
        get() = LessonTextSize.sanitize(prefs.getFloat(KEY_SCALE, LessonTextSize.DEFAULT))
        set(value) {
            prefs.edit().putFloat(KEY_SCALE, LessonTextSize.sanitize(value)).apply()
        }

    private companion object {
        const val KEY_SCALE = "scale"
    }
}
