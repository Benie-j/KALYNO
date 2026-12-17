package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamTimerTest {
    private fun session(storage: ExamStorage, now: FakeNow, count: Int = 3) = ExamSession(storage, "t1", count) { now.ms }

    @Test fun laDureeEstDeQuatreVingtDixMinutes() {
        assertEquals(90L * 60_000L, ExamRules.DURATION_MS)
        val clock = ExamClock(startedAtMs = 0)
        assertEquals(90 * MIN, clock.remainingMs(0))
        assertEquals(60 * MIN, clock.remainingMs(30 * MIN))
        assertEquals(1L, clock.remainingMs(90 * MIN - 1))
        assertEquals(0L, clock.remainingMs(90 * MIN))
    }

    @Test fun lEcheanceEstExactementAQuatreVingtDixMinutes() {
        val clock = ExamClock(startedAtMs = 5_000)
        assertFalse(clock.isExpired(5_000 + 90 * MIN - 1))
        assertTrue(clock.isExpired(5_000 + 90 * MIN))
    }

    @Test fun repriseApresFermetureRetrouveLeTempsRestant() {
        val disk = HashMap<String, String>()
        val now = FakeNow(1_000_000L)
        session(MemoryStorage(disk), now).start()
        now.ms += 25 * MIN
        // « fermeture » : nouvelle session sur le même stockage, 25 min plus tard
        val reopened = session(MemoryStorage(disk), now).tick()
        assertNotNull(reopened)
        assertEquals(65 * MIN, reopened!!.clock.remainingMs(now.ms))
        assertFalse(reopened.isSubmitted)
    }

    @Test fun redemarrerNeRemetPasLeChronometreAZero() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val first = session(MemoryStorage(disk), now).start()
        now.ms += 10 * MIN
        val second = session(MemoryStorage(disk), now).start()
        assertEquals(first.startedAtMs, second.startedAtMs)
    }

    @Test fun soumissionAutomatiqueAZeroApresReouverture() {
        val disk = HashMap<String, String>()
        val now = FakeNow()
        val s = session(MemoryStorage(disk), now)
        val started = s.start()
        s.answer(0, true)
        now.ms += 200 * MIN // l'application est restée fermée bien au-delà de 90 minutes
        val reopened = session(MemoryStorage(disk), now).tick()!!
        assertTrue(reopened.isSubmitted)
        assertTrue(reopened.autoSubmitted)
        assertEquals(started.startedAtMs + 90 * MIN, reopened.submittedAtMs)
        assertEquals(true, reopened.answers[0]) // la réponse donnée avant l'échéance est conservée
    }

    @Test fun soumissionAutomatiquePendantLeTest() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
        s.start()
        now.ms += 90 * MIN - 1
        assertFalse(s.tick()!!.isSubmitted)
        now.ms += 1
        val end = s.tick()!!
        assertTrue(end.isSubmitted && end.autoSubmitted)
    }

    @Test fun aucuneReponseAcceptee_apresZero() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
        s.start()
        s.answer(0, true)
        now.ms += 91 * MIN
        val after = s.answer(1, false)!!
        assertNull(after.answers[1])
        assertEquals(true, after.answers[0])
    }

    @Test fun reculerLHorlogeNeFaitPasGagnerDeTemps() {
        val now = FakeNow()
        val s = session(MemoryStorage(), now)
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
        val s = session(MemoryStorage(), now)
        s.start()
        val done = s.submit()!!
        assertTrue(done.isSubmitted)
        assertFalse(done.autoSubmitted)
        now.ms += 5 * MIN
        assertEquals(done.submittedAtMs, s.submit()!!.submittedAtMs)
        assertEquals(null, s.answer(0, true)!!.answers[0])
    }
}
