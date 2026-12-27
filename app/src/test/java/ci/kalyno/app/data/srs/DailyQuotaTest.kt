package ci.kalyno.app.data.srs

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyQuotaTest {

    private fun card(id: Int, last: Long? = 0L) = CardWithContext(
        flashcardId = "c$id", subjectId = "m", coefficient = 1f, dueDate = 0L,
        easeFactor = 2.5f, intervalDays = 1, repetitions = 1, lastReviewedAt = last
    )

    @Test fun grosRetard_seulesLesPlusUrgentesDuJour() {
        val due = List(98) { card(it) }
        assertEquals(30, DailyQuota.limit(due, doneToday = 0, startOfToday = 100L).size)
        assertEquals(10, DailyQuota.limit(due, doneToday = 20, startOfToday = 100L).size)
    }

    @Test fun carteAncienneEtPeuUrgente_finitParPasser() {
        // Triées par urgence : la dernière est la moins urgente mais la plus en retard.
        val due = List(40) { card(it).copy(dueDate = 50L) } + card(99).copy(dueDate = 1L)
        val shown = DailyQuota.limit(due, doneToday = 0, startOfToday = 100L, cap = 10)
        assertEquals("c99", shown[2].flashcardId)
    }

    @Test fun quotaAtteint_lesCartesRateesDuJourRestent() {
        val due = listOf(card(1), card(2, last = 200L))
        assertEquals(listOf("c2"), DailyQuota.limit(due, doneToday = 30, startOfToday = 100L).map { it.flashcardId })
    }
}
