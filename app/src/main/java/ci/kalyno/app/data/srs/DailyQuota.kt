package ci.kalyno.app.data.srs

/**
 * Charge du jour : on n'affiche jamais tout le retard d'un bloc. Au plus [REVIEWS] cartes par jour, les plus
 * urgentes d'abord ; le reste attend les jours suivants. Les cartes déjà vues aujourd'hui et redemandées
 * (réponse ratée) restent toujours proposées.
 */
object DailyQuota {
    const val REVIEWS = 30

    /** [due] est déjà trié par urgence ; [doneToday] = cartes différentes révisées aujourd'hui. */
    fun limit(due: List<CardWithContext>, doneToday: Int, startOfToday: Long, cap: Int = REVIEWS): List<CardWithContext> {
        var left = (cap - doneToday).coerceAtLeast(0)
        return due.filter { card ->
            val retry = (card.lastReviewedAt ?: 0L) >= startOfToday
            retry || (left > 0).also { if (it) left-- }
        }
    }
}
