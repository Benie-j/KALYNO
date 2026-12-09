package ci.kalyno.app.data.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakReminderTest {

    private val today = 20_000L

    @Test fun rappelLeSoirSiSerieEnCoursEtSessionPasFaite() {
        assertTrue(StreakReminder.shouldRemind(4, false, 19, -1L, today))
    }

    @Test fun pasDeRappelSiSessionDejaFaite() {
        assertFalse(StreakReminder.shouldRemind(4, true, 19, -1L, today))
    }

    @Test fun pasDeRappelSansSerie() {
        assertFalse(StreakReminder.shouldRemind(0, false, 19, -1L, today))
    }

    @Test fun pasDeRappelHorsFenetre() {
        assertFalse(StreakReminder.shouldRemind(4, false, 12, -1L, today))
        assertFalse(StreakReminder.shouldRemind(4, false, 17, -1L, today))
        assertFalse(StreakReminder.shouldRemind(4, false, 21, -1L, today))
        assertTrue(StreakReminder.shouldRemind(4, false, 18, -1L, today))
        assertTrue(StreakReminder.shouldRemind(4, false, 20, -1L, today))
    }

    @Test fun unSeulRappelParJour() {
        assertFalse(StreakReminder.shouldRemind(4, false, 19, today, today))
        assertTrue(StreakReminder.shouldRemind(4, false, 19, today - 1, today))
    }

    @Test fun messageMentionneLaSerieEtVarieSelonLeJour() {
        val texts = (0L..2L).map { StreakReminder.message(6, 0, today + it) }
        assertEquals(3, texts.toSet().size)
        texts.forEach { assertTrue(it.contains("6 jours")) }
    }

    @Test fun accordSingulierPourUnJour() {
        (0L..2L).forEach { assertTrue(StreakReminder.message(1, 0, today + it).contains("1 jour")) }
        (0L..2L).forEach { assertFalse(StreakReminder.message(1, 0, today + it).contains("1 jours")) }
    }

    @Test fun messageMentionneLeBouclierSeulementSiDisponible() {
        assertTrue(StreakReminder.message(6, 1, today).contains("bouclier"))
        assertFalse(StreakReminder.message(6, 0, today).contains("bouclier"))
    }

    @Test fun aucunEmojiDansLesMessages() {
        (0L..2L).forEach { d ->
            val t = StreakReminder.message(12, 1, today + d)
            assertTrue(t.none { it.code > 0x2FFF && !it.isLetter() })
        }
    }

    @Test fun leRappelProposeAussiUneLecon() {
        (0L..2L).forEach { d -> assertTrue(StreakReminder.message(4, 0, today + d).contains("leçon")) }
    }
}
