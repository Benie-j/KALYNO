package ci.kalyno.app.ui.psy

internal object ExamRules {
    /** Seuil de repli si la base ne renseigne pas `pass_percent` pour ce test. La durée, elle, vient toujours de la base. */
    const val DEFAULT_PASS_PERCENT: Int = 90
}

/**
 * Chronomètre à échéance absolue : il repose sur l'heure de départ (sauvegardée), pas sur un compteur en mémoire.
 * Fermer l'application ne l'arrête donc pas, et la reprise retrouve le temps restant exact.
 * La durée est celle du test (psy_tests.time_limit_seconds), figée au démarrage.
 */
internal class ExamClock(val startedAtMs: Long, val durationMs: Long) {
    val deadlineMs: Long get() = startedAtMs + durationMs

    /** Temps restant, entre 0 et la durée totale. Une horloge reculée ne fait jamais gagner de temps (voir ExamSession). */
    fun remainingMs(nowMs: Long): Long = (deadlineMs - nowMs).coerceIn(0L, durationMs)

    fun isExpired(nowMs: Long): Boolean = nowMs >= deadlineMs
}
