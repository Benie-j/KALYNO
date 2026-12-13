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

    /** Oublie la position d'une leçon (leçon terminée : elle se relit depuis le début). */
    fun clear(lessonKey: String) {
        if (prefs.contains(lessonKey)) prefs.edit().remove(lessonKey).apply()
    }

    /**
     * « Reprendre · bloc 3/8 » pour la leçon (ou la séance [sessionId]) que l'élève a quittée en cours de route ;
     * null s'il n'a rien lu, s'il est resté au premier bloc ou si le bloc enregistré n'existe plus.
     */
    fun resumeLabel(chapter: ExplorerChapter, sessionId: String? = null): String? =
        resumeLabelFor(chapter, sessionId, lastPageKey(keyFor(chapter.id, sessionId)))

    companion object {
        /** Clé d'une leçon entière ou d'une de ses séances. */
        fun keyFor(chapterId: String, sessionId: String?): String = if (sessionId == null) chapterId else "$chapterId|$sessionId"

        /** Cœur de [resumeLabel], sans Android : [savedKey] est l'identifiant du dernier bloc lu. */
        fun resumeLabelFor(chapter: ExplorerChapter, sessionId: String?, savedKey: String?): String? {
            if (savedKey == null) return null
            val rows = if (sessionId == null) buildLessonRows(chapter) else buildSessionRows(chapter, sessionId)
            val blocks = rows.filterIsInstance<LessonRow.Block>()
            val index = blocks.indexOfFirst { it.block.id == savedKey }
            return if (index > 0) "Reprendre · bloc ${index + 1}/${blocks.size}" else null
        }
    }
}
