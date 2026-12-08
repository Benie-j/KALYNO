package ci.kalyno.app.data.dojo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRetryTest {

    @Test fun toutesLesReponsesIncorrectesRevienent() {
        assertTrue(SessionRetry.shouldRetry(correct = false, retriesDone = 0)) // oubli ou réponse partielle
    }

    @Test fun uneBonneReponseNeRevientPas() =
        assertFalse(SessionRetry.shouldRetry(correct = true, retriesDone = 0))

    @Test fun deuxRetoursAuPlusParSeance() {
        assertTrue(SessionRetry.shouldRetry(correct = false, retriesDone = 1))
        assertFalse(SessionRetry.shouldRetry(correct = false, retriesDone = SessionRetry.MAX_RETRIES))
    }

    @Test fun lEssaiReviendraApresQuelquesCartes() {
        assertEquals(6, SessionRetry.insertionIndex(currentIndex = 2, size = 10))
    }

    @Test fun finDeSeanceLaCarteVaALaFin() {
        assertEquals(5, SessionRetry.insertionIndex(currentIndex = 4, size = 5))
        assertEquals(6, SessionRetry.insertionIndex(currentIndex = 3, size = 6))
        assertEquals(1, SessionRetry.insertionIndex(currentIndex = 0, size = 1))
    }

    @Test fun uneCarteRateeEstDueLeJourMemeApresLeDelaiDeReprise() {
        val now = 1_700_000_000_000L
        assertEquals(now + 10 * 60 * 1000L, SessionRetry.dueAfterFailure(now))
        assertTrue(SessionRetry.dueAfterFailure(now) - now < 24 * 60 * 60 * 1000L)
    }
}
