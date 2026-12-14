package ci.kalyno.app.data.dashboard

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Durée de session choisie par l'élève (5, 10 ou 20 minutes) convertie en nombre de cartes.
 * Une carte demande environ 50 secondes en moyenne : lecture, réponse et lecture de la correction.
 * Pur Kotlin : testable sur JVM.
 */
object SessionBudget {
    const val SECONDS_PER_CARD = 50
    const val DEFAULT_MINUTES = 10
    val OPTIONS: List<Int> = listOf(5, 10, 20)

    /** Une valeur inconnue (ancienne préférence, donnée corrompue) retombe sur la durée par défaut. */
    fun normalize(minutes: Int): Int = if (minutes in OPTIONS) minutes else DEFAULT_MINUTES

    fun cardsFor(minutes: Int): Int =
        (normalize(minutes) * 60.0 / SECONDS_PER_CARD).roundToInt().coerceAtLeast(3)

    /** Plus grande session possible : le Repository prépare au plus ce nombre de cartes. */
    val MAX_CARDS: Int = cardsFor(OPTIONS.max())
}

/** Plan de rattrapage : combien de cartes par jour, et en combien de jours le retard est résorbé. */
data class CatchUpPlan(val overdue: Int, val perDay: Int, val days: Int)

object CatchUp {
    /**
     * Un retard déclenche le mode rattrapage au-delà de [softLimit] cartes dues : on le découpe en sessions
     * à la durée choisie plutôt que de l'afficher d'un bloc, qui décourage.
     */
    fun plan(
        dueCount: Int,
        cardsPerDay: Int,
        softLimit: Int = SrsConfig.BACKLOG_SOFT_LIMIT
    ): CatchUpPlan? {
        if (dueCount <= softLimit || cardsPerDay <= 0) return null
        return CatchUpPlan(overdue = dueCount, perDay = cardsPerDay, days = ceil(dueCount.toDouble() / cardsPerDay).toInt())
    }
}
