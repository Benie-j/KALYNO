package ci.kalyno.app.data.srs

import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les cartes déjà programmées sont réétalées, sans jamais être avancées ni créer d'avalanche. */
class CardReschedulerTest {

    private val utc = ZoneId.of("UTC")
    private val now = 1_797_336_000_000L // 15 décembre 2026, 12 h UTC
    private val day = 86_400_000L
    private val params = FsrsParams(desiredRetention = 0.92)

    /** Carte révisée il y a [reviewedAgo] jours, due dans [dueIn] jours (négatif : en retard). */
    private fun card(id: String, stability: Double, reviewedAgo: Int, dueIn: Int, relearn: Int = 0) = CardProgressEntity(
        studentId = "eleve",
        flashcardId = id,
        intervalDays = max(1, reviewedAgo + dueIn),
        dueDate = SrsEngine.dueDateAt(now, dueIn, utc),
        lastReviewedAt = now - reviewedAgo * day,
        stability = stability,
        relearnLeft = relearn
    )

    private fun plan(cards: List<CardProgressEntity>, cap: Int = 365, dailyCap: Int = DailyQuota.REVIEWS) =
        CardRescheduler.plan(cards, now, params, cap, utc, dailyCap)

    /** Jours entre aujourd'hui et la nouvelle échéance. */
    private fun offset(move: CardRescheduler.Move): Int = ((move.dueDate - SrsEngine.startOfDay(now, utc)) / day).toInt()

    @Test fun carteTropProche_estRepousseeALaNouvelleDate() {
        val target = max(1, SrsEngine.intervalFor(30.0, params).roundToInt())
        val moves = plan(listOf(card("a", stability = 30.0, reviewedAgo = 2, dueIn = 1)))
        assertEquals(target - 2, offset(moves.single()))
        assertEquals(target, moves.single().intervalDays)
    }

    @Test fun uneCarteN_estJamaisAvancee() {
        assertTrue(plan(listOf(card("a", stability = 4.0, reviewedAgo = 1, dueIn = 40))).isEmpty())
    }

    @Test fun unGrosRetard_estDecoupeEnJournees() {
        val cards = List(98) { card("c%02d".format(it), stability = 2.0, reviewedAgo = 5, dueIn = -3) }
        val days = cards.associate { it.flashcardId to 0 } + plan(cards, dailyCap = 30).associate { it.flashcardId to offset(it) }
        assertEquals(mapOf(0 to 30, 1 to 30, 2 to 30, 3 to 8), days.values.groupingBy { it }.eachCount())
    }

    @Test fun examenProche_rienNePasseApresLePlafond() {
        val cards = List(98) { card("c%02d".format(it), stability = 2.0, reviewedAgo = 5, dueIn = -3) }
        assertTrue(plan(cards, cap = 1, dailyCap = 30).all { offset(it) <= 1 })
    }

    @Test fun reapprentissageEtMemoireInconnue_restentIntacts() {
        val cards = listOf(
            card("a", stability = 30.0, reviewedAgo = 2, dueIn = 1, relearn = 1),
            card("b", stability = 0.0, reviewedAgo = 2, dueIn = 1)
        )
        assertTrue(plan(cards).isEmpty())
    }

    @Test fun memeEntree_memeResultat() {
        val cards = List(40) { card("m$it", stability = 20.0, reviewedAgo = 1, dueIn = 40) }
        val first = plan(cards, dailyCap = 10).map { it.flashcardId to it.dueDate }
        val second = plan(cards, dailyCap = 10).map { it.flashcardId to it.dueDate }
        assertEquals(first, second)
    }
}
