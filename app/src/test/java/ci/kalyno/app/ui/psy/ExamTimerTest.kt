package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamTimerTest {
    @Test fun lHorlogeSuitLaDureeDonnee() {
        val clock = ExamClock(startedAtMs = 0, durationMs = 90 * MIN)
        assertEquals(90 * MIN, clock.remainingMs(0))
        assertEquals(60 * MIN, clock.remainingMs(30 * MIN))
        assertEquals(1L, clock.remainingMs(90 * MIN - 1))
        assertEquals(0L, clock.remainingMs(90 * MIN))
    }

    @Test fun lEcheanceEstExactementALaFinDeLaDuree() {
        val clock = ExamClock(startedAtMs = 5_000, durationMs = 90 * MIN)
        assertFalse(clock.isExpired(5_000 + 90 * MIN - 1))
        assertTrue(clock.isExpired(5_000 + 90 * MIN))
    }

    @Test fun laDureeVientDeLaBase_pasDuCode() {
        // Un test configuré à 30 minutes expire à 30 minutes ; un test à 90 minutes à 90.
        for (minutes in listOf(30L, 45L, 90L, 120L)) {
            val now = FakeNow()
            val s = examSession(MemoryStorage(), now, testDefinition(durationMs = minutes * MIN))
            val started = s.start()
            assertEquals(minutes * MIN, started.durationMs)
            assertEquals(minutes * MIN, started.clock.remainingMs(now.ms))
            now.ms += minutes * MIN - 1
            assertFalse(s.tick()!!.isSubmitted)
            now.ms += 1
            assertTrue(s.tick()!!.isSubmitted)
        }
    }

    @Test fun uneModificationEnBase_nAffectePasUnTestEnCours() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        examSession(MemoryStorage(disk), now, testDefinition(durationMs = 90 * MIN)).start()
        now.ms += 10 * MIN
        // La base passe ensuite à 30 minutes ; l'appareil reprend le test avec sa définition figée au démarrage.
        val resumed = ExamSession.forTest(MemoryStorage(disk), "t1") { now.ms }!!
        assertEquals(90 * MIN, resumed.definition.durationMs)
        assertEquals(80 * MIN, resumed.tick()!!.clock.remainingMs(now.ms))
    }

    @Test fun repriseApresFermetureRetrouveLeTempsRestant() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        examSession(MemoryStorage(disk), now).start()
        now.ms += 25 * MIN
        val reopened = ExamSession.resumeActive(MemoryStorage(disk)) { now.ms }!!.tick()
        assertNotNull(reopened)
        assertEquals(65 * MIN, reopened!!.clock.remainingMs(now.ms))
        assertFalse(reopened.isSubmitted)
    }

    @Test fun redemarrerNeRemetPasLeChronometreAZero() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val first = examSession(MemoryStorage(disk), now).start()
        now.ms += 10 * MIN
        val second = examSession(MemoryStorage(disk), now).start()
        assertEquals(first.startedAtMs, second.startedAtMs)
    }

    @Test fun soumissionAutomatiqueAZeroApresReouverture() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val s = examSession(MemoryStorage(disk), now)
        val started = s.start()
        s.answer(0, true)
        now.ms += 200 * MIN // l'application est restée fermée bien au-delà de l'échéance
        val reopened = ExamSession.resumeActive(MemoryStorage(disk)) { now.ms }!!.tick()!!
        assertTrue(reopened.isSubmitted)
        assertTrue(reopened.autoSubmitted)
        assertEquals(started.startedAtMs + 90 * MIN, reopened.submittedAtMs)
        assertEquals(true, reopened.answers[0]) // la réponse donnée avant l'échéance est conservée
    }

    @Test fun aucuneReponseAcceptee_apresZero() {
        val now = FakeNow()
        val s = examSession(MemoryStorage(), now)
        s.start()
        s.answer(0, true)
        now.ms += 91 * MIN
        val after = s.answer(1, false)!!
        assertNull(after.answers[1])
        assertEquals(true, after.answers[0])
    }

    @Test fun reculerLHorlogeNeFaitPasGagnerDeTemps() {
        val now = FakeNow()
        val s = examSession(MemoryStorage(), now)
        s.start()
        now.ms += 80 * MIN
        s.tick()
        now.ms -= 60 * MIN // l'utilisateur recule l'heure du téléphone
        val state = s.tick()!!
        assertEquals(10 * MIN, state.clock.remainingMs(state.lastSeenMs))
        now.ms += 60 * MIN + 10 * MIN
        assertTrue(s.tick()!!.isSubmitted)
    }

    @Test fun soumissionVolontaireEstDefinitive() {
        val now = FakeNow()
        val s = examSession(MemoryStorage(), now)
        s.start()
        val done = s.submit()!!
        assertTrue(done.isSubmitted)
        assertFalse(done.autoSubmitted)
        now.ms += 5 * MIN
        assertEquals(done.submittedAtMs, s.submit()!!.submittedAtMs)
        assertEquals(null, s.answer(0, true)!!.answers[0])
    }
}
