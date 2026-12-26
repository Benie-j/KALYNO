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
        val left = (cap - doneToday).coerceAtLeast(0)
        val (retry, waiting) = due.partition { (it.lastReviewedAt ?: 0L) >= startOfToday }
        if (waiting.size <= left) return due

        // Une place sur trois va aux cartes en retard depuis le plus longtemps : sans cela, les moins
        // urgentes (petit coefficient) passent toujours après les autres et ne s'affichent jamais.
        val reserved = left / 3
        val urgent = waiting.take(left - reserved)
        val oldest = waiting.drop(urgent.size).sortedBy { it.dueDate }.take(reserved)

        // On les alterne (2 urgentes, 1 ancienne) pour qu'une session courte en contienne aussi.
        val mixed = ArrayList<CardWithContext>(left)
        var u = 0
        var o = 0
        while (u < urgent.size || o < oldest.size) {
            repeat(2) { if (u < urgent.size) mixed.add(urgent[u++]) }
            if (o < oldest.size) mixed.add(oldest[o++])
        }
        return retry + mixed
    }
}
