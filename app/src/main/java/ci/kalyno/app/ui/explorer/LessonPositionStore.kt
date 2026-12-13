package ci.kalyno.app.ui.explorer

import android.content.Context

/**
 * Garde sur le téléphone le dernier bloc lu de chaque leçon (ou séance), pour la rouvrir là où l'élève s'est arrêté.
 * On retient l'identifiant du bloc et non son rang : si la leçon est modifiée entre-temps, on retombe sur le début.
 */
class LessonPositionStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("kalyno_lesson_position", Context.MODE_PRIVATE)

    /** Identifiant de la page où l'élève s'était arrêté, ou null s'il n'a rien lu. */
    fun lastPageKey(lessonKey: String): String? = prefs.getString(lessonKey, null)

    fun save(lessonKey: String, pageKey: String) {
        if (prefs.getString(lessonKey, null) != pageKey) prefs.edit().putString(lessonKey, pageKey).apply()
    }

    companion object {
        /** Clé d'une leçon entière ou d'une de ses séances. */
        fun keyFor(chapterId: String, sessionId: String?): String = if (sessionId == null) chapterId else "$chapterId|$sessionId"
    }
}
