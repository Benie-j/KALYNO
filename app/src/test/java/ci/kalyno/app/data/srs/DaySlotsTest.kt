package ci.kalyno.app.data.srs

import org.junit.Assert.assertEquals
import org.junit.Test

class DaySlotsTest {

    @Test fun troisCreneaux() {
        assertEquals(10, DaySlots.CARDS)
        assertEquals(null, DaySlots.currentStart(6))
        assertEquals(7, DaySlots.currentStart(10))
        assertEquals(11, DaySlots.currentStart(15))
        assertEquals(16, DaySlots.currentStart(23))
    }

    @Test fun messageDuProchainCreneau() {
        assertEquals("La suite arrive à 11 h.", DaySlots.nextMessage(8))
        assertEquals("La suite arrive demain à 7 h.", DaySlots.nextMessage(20))
    }
}
