package ci.kalyno.app.data.srs

import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les cartes déjà programmées se rapprochent, sans jamais être repoussées ni créer d'avalanche. */
class CardReschedulerTest {

    private val utc = ZoneId.of("UTC")
    private val now = 1_797_336_000_000L // 15 décembre 2026, 12 h UTC
    private val day = 86_400_000L
    private val params = FsrsParams(desiredRetention = 0.95)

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

    private fun plan(cards: List<CardProgressEntity>, cap: Int = 365, dailyCap: Int = CardRescheduler.DAILY_CAP) =
        CardRescheduler.plan(cards, now, params, cap, utc, dailyCap)

    /** Jours entre aujourd'hui et la nouvelle échéance. */
    private fun offset(move: CardRescheduler.Move): Int = ((move.dueDate - SrsEngine.startOfDay(now, utc)) / day).toInt()

    @Test fun carteTropLoin_ramenee_a_laDateDeLaNouvelleCible() {
        val target = max(1, SrsEngine.intervalFor(30.0, params).roundToInt())
        val moves = plan(listOf(card("a", stability = 30.0, reviewedAgo = 2, dueIn = 38)))
        assertEquals(1, moves.size)
        assertEquals(target - 2, offset(moves[0]))
        assertEquals(target, moves[0].intervalDays)
    }

    @Test fun uneCarteN_est_jamaisRepoussee() {
        // Stabilité forte : la nouvelle cible tombe après l'échéance actuelle
        assertTrue(plan(listOf(card("a", stability = 100.0, reviewedAgo = 5, dueIn = 3))).isEmpty())
    }

    @Test fun carteDejaALaBonneDate_neBougePas() {
        assertTrue(plan(listOf(card("a", stability = 4.0, reviewedAgo = 1, dueIn = 1))).isEmpty())
    }

    @Test fun plafondDExamen_estRespecte() {
        val moves = plan(listOf(card("a", stability = 100.0, reviewedAgo = 5, dueIn = 60)), cap = 6)
        assertEquals(1, moves.size)
        assertEquals(6, offset(moves[0]))
    }

    @Test fun lesCartesSEtalentSansDepasserLePlafondQuotidien() {
        val cards = List(50) { card("c%02d".format(it), stability = 30.0, reviewedAgo = 2, dueIn = 38) }
        val moves = plan(cards, dailyCap = 20)
        assertEquals(50, moves.size)
        val perDay = moves.groupingBy { offset(it) }.eachCount()
        assertTrue("plus de 20 cartes un même jour : $perDay", perDay.values.all { it <= 20 })
        assertEquals(setOf(11, 12, 13), perDay.keys)
    }

    @Test fun unRetardDejaGros_reportela_carteAuLendemain() {
        val backlog = List(25) { card("o%02d".format(it), stability = 2.0, reviewedAgo = 5, dueIn = -3) }
        val late = card("z", stability = 4.0, reviewedAgo = 10, dueIn = 5)
        val moves = plan(backlog + late, dailyCap = 20)
        assertEquals(1, moves.size)
        assertEquals("z", moves[0].flashcardId)
        assertEquals(1, offset(moves[0]))
    }

    @Test fun reapprentissageEtMemoireInconnue_restentIntacts() {
        val cards = listOf(
            card("a", stability = 30.0, reviewedAgo = 2, dueIn = 38, relearn = 1),
            card("b", stability = 0.0, reviewedAgo = 2, dueIn = 38)
        )
        assertTrue(plan(cards).isEmpty())
    }

    @Test fun resultatToujoursCoherent() {
        val cards = List(120) { i ->
            card("k$i", stability = 3.0 + (i % 17) * 4.0, reviewedAgo = i % 9, dueIn = 1 + (i * 7) % 90)
        }
        val originals = cards.associate { it.flashcardId to ((it.dueDate - SrsEngine.startOfDay(now, utc)) / day).toInt() }
        for (move in plan(cards)) {
            val new = offset(move)
            assertTrue("jamais avant aujourd'hui", new >= 0)
            assertTrue("jamais repoussée : $new contre ${originals[move.flashcardId]}", new < originals.getValue(move.flashcardId))
            assertTrue(move.intervalDays >= 1)
        }
    }

    @Test fun memeEntree_memeResultat() {
        val cards = List(40) { card("m$it", stability = 20.0, reviewedAgo = 1, dueIn = 40) }
        val first = plan(cards, dailyCap = 10).map { it.flashcardId to it.dueDate }
        val second = plan(cards, dailyCap = 10).map { it.flashcardId to it.dueDate }
        assertEquals(first, second)
    }
}
