package ci.kalyno.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakShieldTest {

    private val today = 20_000L

    @Test fun sansBouclierUnJourManqueRepartAUn() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(5, today - 2), 0, today)
        assertEquals(StreakState(1, today), r.state)
        assertFalse(r.shieldUsed)
    }

    @Test fun unBouclierSauveUnSeulJourManque() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(5, today - 2), 1, today)
        assertEquals(StreakState(6, today), r.state)
        assertEquals(0, r.shields)
        assertTrue(r.shieldUsed)
    }

    @Test fun deuxJoursManquesRepartentAUnMemeAvecBouclier() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(9, today - 3), 2, today)
        assertEquals(StreakState(1, today), r.state)
        assertEquals(2, r.shields)
        assertFalse(r.shieldUsed)
    }

    @Test fun sessionDuLendemainNeConsommeAucunBouclier() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(3, today - 1), 1, today)
        assertEquals(StreakState(4, today), r.state)
        assertEquals(1, r.shields)
    }

    @Test fun memeJourNeChangeRienNiBouclier() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(7, today), 1, today)
        assertEquals(StreakState(7, today), r.state)
        assertEquals(1, r.shields)
        assertFalse(r.shieldEarned)
    }

    @Test fun unBouclierEstOffertAuSeptiemeJour() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(6, today - 1), 0, today)
        assertEquals(7, r.state.streak)
        assertEquals(1, r.shields)
        assertTrue(r.shieldEarned)
    }

    @Test fun boucliersPlafonnes() {
        val r = StreakLogic.recordCompletionWithShield(
            StreakState(13, today - 1), StreakLogic.MAX_SHIELDS, today
        )
        assertEquals(14, r.state.streak)
        assertEquals(StreakLogic.MAX_SHIELDS, r.shields)
        assertFalse(r.shieldEarned)
    }

    @Test fun bouclierUtiliseSurUnMultipleDeSeptEnOffreUnNouveau() {
        val r = StreakLogic.recordCompletionWithShield(StreakState(6, today - 2), 1, today)
        assertEquals(7, r.state.streak)
        assertTrue(r.shieldUsed)
        assertTrue(r.shieldEarned)
        assertEquals(1, r.shields)
    }

    @Test fun affichageGardeLaSerieSiUnBouclierPeutLaSauver() {
        assertEquals(5, StreakLogic.currentWithShield(StreakState(5, today - 2), 1, today))
        assertEquals(0, StreakLogic.currentWithShield(StreakState(5, today - 2), 0, today))
        assertEquals(0, StreakLogic.currentWithShield(StreakState(5, today - 3), 2, today))
        assertEquals(5, StreakLogic.currentWithShield(StreakState(5, today - 1), 0, today))
    }

    @Test fun ancienneRegleInchangee() {
        assertEquals(StreakState(1, today), StreakLogic.recordCompletion(StreakState(9, today - 2), today))
    }
}
