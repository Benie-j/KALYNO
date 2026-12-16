package ci.kalyno.app.data.notifications

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les rappels doivent partir à heure fixe, sans dériver, et ne jamais se perdre dans les heures de silence. */
class ReminderScheduleTest {

    private val slot = LocalTime.of(19, 30)
    private val day = LocalDate.of(2026, 12, 15)

    private fun at(d: LocalDate, hour: Int, minute: Int = 0) = d.atTime(hour, minute)

    // ----- Prochaine occurrence -----

    @Test fun creneauPasEncorePasse_estAujourdHui() {
        assertEquals(at(day, 19, 30), ReminderSchedule.nextOccurrence(slot, at(day, 10)))
    }

    @Test fun creneauPile_ouPasse_estDemain() {
        assertEquals(at(day.plusDays(1), 19, 30), ReminderSchedule.nextOccurrence(slot, at(day, 19, 30)))
        assertEquals(at(day.plusDays(1), 19, 30), ReminderSchedule.nextOccurrence(slot, at(day, 22)))
    }

    @Test fun delaiJamaisNegatif() {
        assertEquals(0L, ReminderSchedule.delayMillis(at(day, 12), at(day, 11)))
        assertEquals(90 * 60 * 1000L, ReminderSchedule.delayMillis(at(day, 10), at(day, 11, 30)))
    }

    // ----- Chaîne : aucune dérive, aucun jour sauté -----

    @Test fun execution_a_lHeure_programmeLeLendemainAuCreneauExact() {
        assertEquals(at(day.plusDays(1), 19, 30), ReminderSchedule.nextAfterRun(slot, at(day, 19, 31), day))
    }

    @Test fun executionRetardee_neDecalePasLaSuite() {
        // Android a retardé l'exécution de 19 h 30 à 20 h 50 : la suivante reste à 19 h 30 demain
        assertEquals(at(day.plusDays(1), 19, 30), ReminderSchedule.nextAfterRun(slot, at(day, 20, 50), day))
    }

    @Test fun executionRetardeeApresMinuit_neSauteAucunJour() {
        assertEquals(at(day.plusDays(1), 19, 30), ReminderSchedule.nextAfterRun(slot, at(day.plusDays(1), 0, 30), day))
    }

    @Test fun executionEnAvance_nePrendJamaisLaMemeOccurrence() {
        val next = ReminderSchedule.nextAfterRun(slot, at(day, 9), day)
        assertEquals(at(day.plusDays(1), 19, 30), next)
    }

    @Test fun chaineSurUneSemaine_resteAuxMemesHeuresMalgreLesRetards() {
        var occurrence = at(day, 12, 30)
        val retards = listOf(5L, 130L, 0L, 400L, 20L, 90L, 600L) // minutes de retard d'Android, jour après jour
        val slotMidi = LocalTime.of(12, 30)
        for (retard in retards) {
            val runAt = occurrence.plusMinutes(retard)
            occurrence = ReminderSchedule.nextAfterRun(slotMidi, runAt, occurrence.toLocalDate())
            assertEquals("l'heure programmée ne dérive pas", slotMidi, occurrence.toLocalTime())
        }
        assertEquals(day.plusDays(retards.size.toLong()), occurrence.toLocalDate())
    }

    // ----- Nom unique -----

    @Test fun nomUnique_unParCreneauEtParJour() {
        assertEquals("kalyno-slot-19h30-2026-12-15", ReminderSchedule.workName("kalyno-slot", slot, day))
        assertEquals("kalyno-slot-12h05-2026-12-15", ReminderSchedule.workName("kalyno-slot", LocalTime.of(12, 5), day))
        assertTrue(
            ReminderSchedule.workName("kalyno-slot", slot, day) != ReminderSchedule.workName("kalyno-slot", slot, day.plusDays(1))
        )
    }

    // ----- Rattrapage après les heures de silence -----

    @Test fun rattrapageLeSoir_estPourLeLendemainMatin() {
        assertEquals(at(day.plusDays(1), 7, 5), ReminderSchedule.catchUpAt(at(day, 22), quietUntilHour = 7))
        assertEquals(at(day.plusDays(1), 7, 5), ReminderSchedule.catchUpAt(at(day, 21), quietUntilHour = 7))
    }

    @Test fun rattrapageLaNuit_estPourCeMatin() {
        assertEquals(at(day, 7, 5), ReminderSchedule.catchUpAt(at(day, 5), quietUntilHour = 7))
        assertEquals(at(day, 7, 5), ReminderSchedule.catchUpAt(at(day, 7, 4), quietUntilHour = 7))
    }

    @Test fun rattrapageJamaisDansLePasse() {
        val now: LocalDateTime = at(day, 7, 5)
        assertTrue(ReminderSchedule.catchUpAt(now, quietUntilHour = 7).isAfter(now))
    }
}
