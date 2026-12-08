package ci.kalyno.app.data.dojo

import kotlin.math.min

/**
 * Une réponse incorrecte revient le jour même : quelques cartes plus loin dans la séance (deux fois au plus),
 * puis, si la séance se termine avant, dès que le délai de reprise est écoulé.
 *
 * Se rappeler peu après avoir vu la correction ancre bien mieux la notion que de la revoir seulement demain,
 * et l'écart de quelques cartes empêche de répondre par simple écho. Pur Kotlin : testable sans Android.
 */
object SessionRetry {

    /** Nombre de cartes intercalées avant le nouvel essai (ou fin de séance s'il en reste moins). */
    const val GAP = 3

    /** Nombre maximal de retours d'une même carte dans une séance. */
    const val MAX_RETRIES = 2

    /** Délai avant qu'une carte ratée soit de nouveau due (reprise plus tard dans la journée). */
    const val RETRY_DELAY_MS = 10 * 60 * 1000L

    /** Toute réponse incorrecte (oubli ou réponse partielle) revient, dans la limite de [MAX_RETRIES]. */
    fun shouldRetry(correct: Boolean, retriesDone: Int): Boolean =
        !correct && retriesDone < MAX_RETRIES

    /** Échéance d'une carte ratée : le jour même, après [RETRY_DELAY_MS]. */
    fun dueAfterFailure(now: Long): Long = now + RETRY_DELAY_MS

    /** Position d'insertion du nouvel essai dans une liste de [size] cartes dont l'index courant est [currentIndex]. */
    fun insertionIndex(currentIndex: Int, size: Int, gap: Int = GAP): Int =
        min(currentIndex + 1 + gap, size).coerceAtLeast(0)
}
