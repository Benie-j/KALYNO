package ci.kalyno.app.data.dojo

import ci.kalyno.app.data.srs.ReviewRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRetryTest {

    @Test fun seulUnOubliDonneUnNouvelEssai() {
        assertTrue(SessionRetry.shouldRetry(ReviewRating.OUBLIE, alreadyRetried = false))
        assertFalse(SessionRetry.shouldRetry(ReviewRating.HESITE, alreadyRetried = false))
        assertFalse(SessionRetry.shouldRetry(ReviewRating.SU, alreadyRetried = false))
        assertFalse(SessionRetry.shouldRetry(ReviewRating.TROP_FACILE, alreadyRetried = false))
    }

    @Test fun uneCarteNeRevientQuUneFoisParSeance() =
        assertFalse(SessionRetry.shouldRetry(ReviewRating.OUBLIE, alreadyRetried = true))

    @Test fun lEssaiReviendraApresQuelquesCartes() {
        // carte courante en position 2 sur 10 : insérée après 3 autres cartes (index 6)
        assertEquals(6, SessionRetry.insertionIndex(currentIndex = 2, size = 10))
    }

    @Test fun finDeSeanceLaCarteVaALaFin() {
        assertEquals(5, SessionRetry.insertionIndex(currentIndex = 4, size = 5))
        assertEquals(6, SessionRetry.insertionIndex(currentIndex = 3, size = 6))
        assertEquals(1, SessionRetry.insertionIndex(currentIndex = 0, size = 1))
    }
}
