package ci.kalyno.app.ui.psy

/** Règles du test d'évaluation de cohérence. */
internal object ExamRules {
    /** Durée totale : 90 minutes. */
    const val DURATION_MS: Long = 90L * 60_000L

    /** Seuil de validation : taux de cohérence minimal, en pourcentage. */
    const val PASS_PERCENT: Int = 90
}

/**
 * Chronomètre à échéance absolue : il repose sur l'heure de départ (sauvegardée), pas sur un compteur en mémoire.
 * Fermer l'application ne l'arrête donc pas, et la reprise retrouve le temps restant exact.
 */
internal class ExamClock(val startedAtMs: Long, val durationMs: Long = ExamRules.DURATION_MS) {
    val deadlineMs: Long get() = startedAtMs + durationMs

    /** Temps restant, entre 0 et la durée totale. Une horloge reculée ne fait jamais gagner de temps (voir ExamSession). */
    fun remainingMs(nowMs: Long): Long = (deadlineMs - nowMs).coerceIn(0L, durationMs)

    fun isExpired(nowMs: Long): Boolean = nowMs >= deadlineMs
}
