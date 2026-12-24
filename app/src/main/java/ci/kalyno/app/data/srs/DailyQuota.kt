package ci.kalyno.app.data.srs

import java.time.Instant
import java.time.ZoneId

/**
 * Charge du jour : on n'affiche jamais tout le retard d'un bloc. Au plus [REVIEWS] cartes par jour, réparties en
 * créneaux ([DaySlots]), les plus urgentes d'abord ; le reste attend. Les cartes déjà vues aujourd'hui et redemandées
 * (réponse ratée) restent toujours proposées.
 */
object DailyQuota {
    const val REVIEWS = 30

    /** La part de [due] à afficher maintenant, selon le créneau horaire. */
    suspend fun forNow(
        due: List<CardWithContext>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        reviewedSince: suspend (Long) -> Int
    ): List<CardWithContext> {
        val startOfDay = SrsEngine.startOfDay(now, zone)
        val date = SrsEngine.dateOf(now, zone)
        val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        val start = DaySlots.currentStart(hour) ?: return limit(due, 0, startOfDay, cap = 0)
        val slotStart = date.atTime(start, 0).atZone(zone).toInstant().toEpochMilli()
        return limit(due, reviewedSince(slotStart), startOfDay, cap = DaySlots.CARDS)
    }

    /** [due] est déjà trié par urgence ; [doneToday] = cartes différentes déjà révisées sur la période. */
    fun limit(due: List<CardWithContext>, doneToday: Int, startOfToday: Long, cap: Int = REVIEWS): List<CardWithContext> {
        var left = (cap - doneToday).coerceAtLeast(0)
        return due.filter { card ->
            val retry = (card.lastReviewedAt ?: 0L) >= startOfToday
            retry || (left > 0).also { if (it) left-- }
        }
    }
}
