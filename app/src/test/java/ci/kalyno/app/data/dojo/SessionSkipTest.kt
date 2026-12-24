package ci.kalyno.app.data.dojo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSkipTest {

    @Test fun laCarteRevientCinqCartesPlusLoin() {
        assertEquals(listOf(1, 2, 3, 4, 5, 0, 6, 7), SessionSkip.postpone((0..7).toList(), 0))
    }

    @Test fun finDeSeance_siMoinsDeCinqCartesRestent() {
        assertEquals(listOf(0, 2, 3, 1), SessionSkip.postpone((0..3).toList(), 1))
    }

    @Test fun pasSurLaDerniere_niPlusDeDeuxFois() {
        assertTrue(SessionSkip.canSkip(0, 2, 1))
        assertTrue(!SessionSkip.canSkip(1, 2, 0))
        assertTrue(!SessionSkip.canSkip(0, 2, 2))
    }
}
