package ci.kalyno.app.data.dojo

import ci.kalyno.app.data.srs.ReviewRating
import kotlin.math.min

/**
 * Seconde chance dans la même séance : une carte oubliée revient quelques cartes plus loin, une seule fois.
 *
 * Se rappeler peu après avoir vu la correction ancre bien mieux la notion que de la revoir seulement demain,
 * et l'écart de quelques cartes empêche de répondre par simple écho. Pur Kotlin : testable sans Android.
 */
object SessionRetry {

    /** Nombre de cartes intercalées avant le nouvel essai (ou fin de séance s'il en reste moins). */
    const val GAP = 3

    /** Seul un oubli complet donne droit au nouvel essai ; une carte ne revient qu'une fois par séance. */
    fun shouldRetry(rating: ReviewRating, alreadyRetried: Boolean): Boolean =
        rating == ReviewRating.OUBLIE && !alreadyRetried

    /** Position d'insertion du nouvel essai dans une liste de [size] cartes dont l'index courant est [currentIndex]. */
    fun insertionIndex(currentIndex: Int, size: Int, gap: Int = GAP): Int =
        min(currentIndex + 1 + gap, size).coerceAtLeast(0)
}
