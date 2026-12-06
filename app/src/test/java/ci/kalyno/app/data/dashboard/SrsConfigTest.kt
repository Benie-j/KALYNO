package ci.kalyno.app.data.dashboard

import org.junit.Assert.assertEquals
import org.junit.Test

/** Règle du retard : plus l'élève a de cartes en retard, moins on lui en donne de nouvelles. */
class SrsConfigTest {

    @Test fun peuDeRetard_quotaComplet() {
        assertEquals(SrsConfig.DAILY_NEW_CARDS, SrsConfig.newCardQuota(0))
        assertEquals(SrsConfig.DAILY_NEW_CARDS, SrsConfig.newCardQuota(SrsConfig.BACKLOG_SOFT_LIMIT))
    }

    @Test fun retardMoyen_quotaDeMoitie() {
        assertEquals(SrsConfig.DAILY_NEW_CARDS / 2, SrsConfig.newCardQuota(SrsConfig.BACKLOG_SOFT_LIMIT + 1))
        assertEquals(SrsConfig.DAILY_NEW_CARDS / 2, SrsConfig.newCardQuota(SrsConfig.BACKLOG_HARD_LIMIT))
    }

    @Test fun gros_retard_plusAucuneNouvelleCarte() {
        assertEquals(0, SrsConfig.newCardQuota(SrsConfig.BACKLOG_HARD_LIMIT + 1))
        assertEquals(0, SrsConfig.newCardQuota(1_000))
    }
}
