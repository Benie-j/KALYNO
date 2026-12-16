package ci.kalyno.app.data.notifications

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le Profil doit dire clairement pourquoi un rappel n'est pas arrivé. */
class ReminderStatusTest {

    private val utc = ZoneId.of("UTC")

    private fun millis(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(utc).toInstant().toEpochMilli()

    private val now = millis(16, 10, 0)

    @Test fun notificationsRefusees_ledisentEnPremier() {
        val last = ReminderDiagnostics.Last(millis(16, 7, 0), "révisions urgentes : 3")
        assertTrue(ReminderStatus.subtitle(allowed = false, last = last, now = now, zone = utc).startsWith("Désactivés dans Android"))
    }

    @Test fun aucunPassage_annonceLesHeuresPrevues() {
        val text = ReminderStatus.subtitle(allowed = true, last = null, now = now, zone = utc)
        assertTrue(text.contains("12 h 30") && text.contains("17 h 30") && text.contains("19 h 30"))
    }

    @Test fun dernierPassageAujourdHui() {
        val last = ReminderDiagnostics.Last(millis(16, 9, 5), "heures de silence : rattrapage prévu le matin")
        assertEquals(
            "Dernier passage aujourd'hui à 9 h 05 : heures de silence : rattrapage prévu le matin.",
            ReminderStatus.subtitle(allowed = true, last = last, now = now, zone = utc)
        )
    }

    @Test fun dernierPassageHier() {
        assertEquals("hier à 19 h 30", ReminderStatus.whenLabel(millis(15, 19, 30), now, utc))
    }

    @Test fun dernierPassageAncien() {
        assertEquals("le 12/12 à 12 h 31", ReminderStatus.whenLabel(millis(12, 12, 31), now, utc))
    }
}
