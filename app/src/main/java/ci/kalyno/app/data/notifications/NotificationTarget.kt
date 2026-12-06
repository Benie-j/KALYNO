package ci.kalyno.app.data.notifications

import android.content.Intent

/**
 * Écran à ouvrir quand l'élève touche une notification. Porté par l'intent de la notification, lu par
 * MainActivity, appliqué par MainScreen. Sans Compose : la logique de lecture reste testable sur la JVM.
 */
object NotificationTarget {

    enum class Kind { DOJO, LESSON, EXPLORER }

    data class Target(val kind: Kind, val lessonId: String? = null)

    private const val EXTRA_KIND = "ci.kalyno.app.NOTIF_KIND"
    private const val EXTRA_LESSON_ID = "ci.kalyno.app.NOTIF_LESSON_ID"

    fun dojo() = Target(Kind.DOJO)

    fun explorer() = Target(Kind.EXPLORER)

    /** Une leçon précise ; sans identifiant, on ouvre l'Explorer plutôt que de ne rien faire. */
    fun lesson(lessonId: String?): Target =
        if (lessonId.isNullOrBlank()) explorer() else Target(Kind.LESSON, lessonId)

    /** Relit une destination à partir des extras (valeurs inconnues ou absentes : null). */
    fun parse(kind: String?, lessonId: String?): Target? = when (kind) {
        Kind.DOJO.name -> dojo()
        Kind.EXPLORER.name -> explorer()
        Kind.LESSON.name -> lesson(lessonId)
        else -> null
    }

    fun putInto(intent: Intent, target: Target) {
        intent.putExtra(EXTRA_KIND, target.kind.name)
        target.lessonId?.let { intent.putExtra(EXTRA_LESSON_ID, it) }
    }

    /**
     * Lit puis efface la destination portée par [intent] (pour qu'elle ne se rejoue pas à la rotation).
     * Reconnaît aussi l'ancien extra « ouvrir le Dojo » des notifications déjà affichées avant la mise à jour.
     */
    fun consume(intent: Intent?): Target? {
        intent ?: return null
        val target = parse(intent.getStringExtra(EXTRA_KIND), intent.getStringExtra(EXTRA_LESSON_ID))
            ?: if (intent.getBooleanExtra(StudyReminders.EXTRA_OPEN_DOJO, false)) dojo() else null
        intent.removeExtra(EXTRA_KIND)
        intent.removeExtra(EXTRA_LESSON_ID)
        intent.removeExtra(StudyReminders.EXTRA_OPEN_DOJO)
        return target
    }
}
