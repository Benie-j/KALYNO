package ci.kalyno.app.data.srs

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Réétale les cartes déjà programmées avec l'ancien rythme (très serré) : chaque carte reçoit la date que donne la
 * nouvelle rétention visée (jamais plus tôt que prévu), puis les cartes sont réparties à au plus [DailyQuota.REVIEWS]
 * par jour, les plus fragiles d'abord, sans dépasser le plafond d'examen quand il reste de la place avant.
 *
 * Kotlin pur (sans Room ni Android) : testable sur la JVM.
 */
object CardRescheduler {

    private const val DAY_MS = 24 * 60 * 60 * 1000L

    class Move(val flashcardId: String, val dueDate: Long, val intervalDays: Int)

    private class Candidate(
        val card: CardProgressEntity,
        val original: Int,
        val desired: Int,
        val lastDay: LocalDate,
        val retrievability: Double
    )

    /**
     * @param cards les cartes déjà révisées de l'élève
     * @param examCap plus grand écart autorisé depuis aujourd'hui, en jours ([SrsEngine.examIntervalCap])
     */
    fun plan(
        cards: List<CardProgressEntity>,
        now: Long,
        params: FsrsParams,
        examCap: Int,
        zone: ZoneId = ZoneId.systemDefault(),
        dailyCap: Int = DailyQuota.REVIEWS
    ): List<Move> {
        val today = SrsEngine.dateOf(now, zone)
        val loads = HashMap<Int, Int>()
        val candidates = ArrayList<Candidate>()

        for (card in cards) {
            val last = card.lastReviewedAt ?: continue
            val original = max(0, ChronoUnit.DAYS.between(today, SrsEngine.dateOf(card.dueDate, zone)).toInt())
            // Mémoire inconnue ou réapprentissage en cours : la carte garde sa date (mais occupe sa place)
            if (card.stability <= 0.0 || card.relearnLeft > 0) {
                loads[original] = (loads[original] ?: 0) + 1
                continue
            }
            val lastDay = SrsEngine.dateOf(last, zone)
            val target = max(1, SrsEngine.intervalFor(card.stability, params).roundToInt())
            val byRetention = ChronoUnit.DAYS.between(today, lastDay.plusDays(target.toLong())).toInt()
            val desired = max(original, min(byRetention, examCap))
            val elapsed = max(0L, now - last) / DAY_MS.toDouble()
            candidates += Candidate(card, original, desired, lastDay, SrsEngine.retrievability(elapsed, card.stability, params))
        }

        candidates.sortWith(compareBy<Candidate>({ it.desired }, { it.retrievability }, { it.card.flashcardId }))

        val moves = ArrayList<Move>()
        for (c in candidates) {
            var day = c.desired
            while ((loads[day] ?: 0) >= dailyCap) day++
            // Examen proche : plutôt un jour un peu plus chargé qu'une carte revue après le jour J
            if (day > examCap && c.desired <= examCap) day = (c.desired..examCap).minByOrNull { loads[it] ?: 0 } ?: day
            loads[day] = (loads[day] ?: 0) + 1
            if (day == c.original) continue
            moves += Move(
                flashcardId = c.card.flashcardId,
                dueDate = SrsEngine.dueDateAt(now, day, zone),
                intervalDays = max(1, ChronoUnit.DAYS.between(c.lastDay, today.plusDays(day.toLong())).toInt())
            )
        }
        return moves
    }
}
