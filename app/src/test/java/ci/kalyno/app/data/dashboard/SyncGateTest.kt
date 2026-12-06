package ci.kalyno.app.data.dashboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncGateTest {

    private val gap = 60_000L

    @Test fun premiereSynchro_partImmediatement() {
        assertTrue(SyncGate.shouldLaunch(running = false, now = 1_000_000L, lastEndedAt = 0L, minGapMs = gap))
    }

    @Test fun synchroEnCours_neEnLancePasUneSeconde() {
        assertFalse(SyncGate.shouldLaunch(running = true, now = 1_000_000L, lastEndedAt = 0L, minGapMs = gap))
    }

    @Test fun tropTotApresLaFinDeLaPrecedente_onAttend() {
        assertFalse(SyncGate.shouldLaunch(running = false, now = 1_030_000L, lastEndedAt = 1_000_000L, minGapMs = gap))
    }

    @Test fun apresLeDelaiMinimum_onPeutRelancer() {
        assertTrue(SyncGate.shouldLaunch(running = false, now = 1_060_000L, lastEndedAt = 1_000_000L, minGapMs = gap))
    }
}
