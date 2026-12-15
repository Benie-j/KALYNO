package ci.kalyno.app.data.srs

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Rapproche les cartes déjà programmées quand la rétention visée monte ([RetentionTuner]).
 *
 * Une carte planifiée avec l'ancien réglage (90 %) peut revenir dans plusieurs semaines : on la ramène à la date
 * que donnerait la nouvelle cible, sans jamais la repousser, et sans dépasser le plafond d'examen. Pour ne pas
 * créer d'avalanche, chaque jour reçoit au plus [DAILY_CAP] cartes : celles qui ne trouvent pas de place avant
 * leur ancienne date restent où elles sont. Les cartes les plus fragiles passent en premier.
 *
 * Kotlin pur (sans Room ni Android) : testable sur la JVM.
 */
object CardRescheduler {

    /** Cartes dues par jour au maximum après déplacement (les cartes déjà en retard comptent aujourd'hui). */
    const val DAILY_CAP = 25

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
        dailyCap: Int = DAILY_CAP
    ): List<Move> {
        val today = SrsEngine.dateOf(now, zone)

        /** Jours d'ici l'échéance (0 = aujourd'hui, une carte en retard compte aujourd'hui). */
        fun offsetOf(dueMillis: Long): Int =
            max(0, ChronoUnit.DAYS.between(today, SrsEngine.dateOf(dueMillis, zone)).toInt())

        val loads = HashMap<Int, Int>()
        fun bump(day: Int, by: Int) {
            loads[day] = (loads[day] ?: 0) + by
        }
        for (card in cards) if (card.lastReviewedAt != null) bump(offsetOf(card.dueDate), 1)

        val candidates = ArrayList<Candidate>()
        for (card in cards) {
            val last = card.lastReviewedAt ?: continue
            // Mémoire inconnue ou réapprentissage en cours : la carte revient déjà vite, on n'y touche pas
            if (card.stability <= 0.0 || card.relearnLeft > 0) continue
            val original = offsetOf(card.dueDate)
            if (original < 1) continue
            val lastDay = SrsEngine.dateOf(last, zone)
            val target = max(1, SrsEngine.intervalFor(card.stability, params).roundToInt())
            val byRetention = ChronoUnit.DAYS.between(today, lastDay.plusDays(target.toLong())).toInt()
            val desired = max(0, min(byRetention, examCap))
            if (desired >= original) continue // jamais repoussée
            val elapsed = max(0L, now - last) / DAY_MS.toDouble()
            candidates += Candidate(card, original, desired, lastDay, SrsEngine.retrievability(elapsed, card.stability, params))
        }

        // Les plus pressées d'abord (date visée), puis les plus fragiles
        candidates.sortWith(compareBy<Candidate>({ it.desired }, { it.retrievability }, { it.card.flashcardId }))

        val moves = ArrayList<Move>()
        for (c in candidates) {
            val limit = min(c.original - 1, max(c.desired, examCap))
            var day = c.desired
            while (day <= limit && (loads[day] ?: 0) >= dailyCap) day++
            if (day > limit) continue // aucune place avant l'ancienne date : la carte reste où elle est
            bump(c.original, -1)
            bump(day, 1)
            moves += Move(
                flashcardId = c.card.flashcardId,
                dueDate = SrsEngine.dueDateAt(now, day, zone),
                intervalDays = max(1, ChronoUnit.DAYS.between(c.lastDay, today.plusDays(day.toLong())).toInt())
            )
        }
        return moves
    }
}
