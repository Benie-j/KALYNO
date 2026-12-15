package ci.kalyno.app.data.srs

/**
 * Rétention visée par FSRS pour un élève : la probabilité de se souvenir d'une carte le jour où elle revient.
 *
 * Plus elle est haute, plus les cartes reviennent tôt. FSRS propose 90 % par défaut, ce qui espace beaucoup
 * (une carte réussie 3 fois d'affilée ne revient qu'au bout de 51 jours) : trop pour préparer un examen.
 * KALYNO vise donc [BASE] = 95 % (1 à 2 jours, puis 3, 6, 13, 26 jours…).
 *
 * Concours : dans les [EXAM_WINDOW_DAYS] derniers jours avant l'examen publié, la cible de départ monte à
 * [EXAM_BASE] = 97 % (1 à 2 jours, puis 2, 3, 5, 8, 13 jours) : l'objectif est de tout savoir le jour J.
 *
 * Réglage personnel : on compare ce que le modèle prédisait ([ReviewLogEntity.retrievabilityBefore]) à ce que
 * l'élève a réellement su. S'il oublie plus que prévu, la cible monte (jusqu'à [MAX]) et les cartes reviennent
 * plus vite ; s'il retient mieux que prévu, elle reste à la cible de départ (jamais en dessous).
 */
object RetentionTuner {

    /** Cible de départ et plancher. */
    const val BASE = 0.95

    /** Cible de départ quand l'examen est proche ([EXAM_WINDOW_DAYS] jours ou moins). */
    const val EXAM_BASE = 0.97

    /** Fenêtre de préparation intensive avant l'examen. */
    const val EXAM_WINDOW_DAYS = 30

    /** Plafond : au-delà, les cartes reviendraient presque chaque jour. */
    const val MAX = 0.98

    /** Nombre de révisions espacées nécessaires avant de personnaliser (en dessous : [BASE]). */
    const val MIN_REVIEWS = 20

    /** Nombre de dernières révisions lues pour mesurer l'élève. */
    const val WINDOW = 80

    /** Part de l'écart observé (prévu - réel) ajoutée à la cible. */
    private const val GAIN = 0.5

    /**
     * Seules comptent les révisions réellement espacées : une valeur prédite de 0 est un premier passage
     * (aucune mémoire encore) et de 1 une répétition le jour même (aucun oubli possible).
     */
    private fun isSpaced(log: ReviewLogEntity): Boolean =
        log.retrievabilityBefore > 0.0 && log.retrievabilityBefore < SAME_DAY_R

    private const val SAME_DAY_R = 0.9999

    /** Cible de départ : plus haute dans le dernier mois avant l'examen ([daysToExam] null = pas de date publiée). */
    fun baseFor(daysToExam: Int?): Double =
        if (daysToExam != null && daysToExam in 0..EXAM_WINDOW_DAYS) EXAM_BASE else BASE

    fun retentionFor(recent: List<ReviewLogEntity>, daysToExam: Int? = null): Double {
        val base = baseFor(daysToExam)
        val spaced = recent.filter(::isSpaced)
        if (spaced.size < MIN_REVIEWS) return base
        val predicted = spaced.map { it.retrievabilityBefore }.average()
        val actual = spaced.count { it.rating != ReviewRating.OUBLIE }.toDouble() / spaced.size
        val gap = (predicted - actual).coerceAtLeast(0.0)
        return (base + gap * GAIN).coerceIn(base, MAX)
    }

    fun paramsFor(recent: List<ReviewLogEntity>, daysToExam: Int? = null): FsrsParams =
        FsrsParams(desiredRetention = retentionFor(recent, daysToExam))
}
