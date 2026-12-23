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
        assertEquals(due.take(30), DailyQuota.limit(due, doneToday = 0, startOfToday = 100L))
        assertEquals(10, DailyQuota.limit(due, doneToday = 20, startOfToday = 100L).size)
    }

    @Test fun quotaAtteint_lesCartesRateesDuJourRestent() {
        val due = listOf(card(1), card(2, last = 200L))
        assertEquals(listOf("c2"), DailyQuota.limit(due, doneToday = 30, startOfToday = 100L).map { it.flashcardId })
    }
}
