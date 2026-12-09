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

    @Test fun texteBouclierEnReserve() {
        assertEquals("1 bouclier en réserve. Il sauve un jour manqué sans casser ta série.", StreakLogic.shieldHint(9, 1))
        assertEquals("2 boucliers en réserve. Chacun sauve un jour manqué sans casser ta série.", StreakLogic.shieldHint(9, 2))
    }

    @Test fun texteProchainBouclier() {
        assertEquals("Prochain bouclier dans 4 jours de série.", StreakLogic.shieldHint(3, 0))
        assertEquals("Prochain bouclier dans 1 jour de série.", StreakLogic.shieldHint(6, 0))
        assertEquals("Prochain bouclier dans 7 jours de série.", StreakLogic.shieldHint(7, 0))
    }

    @Test fun texteSansSerie() {
        assertTrue(StreakLogic.shieldHint(0, 0).contains("tous les 7 jours"))
    }

    @Test fun evenementBouclierSelonLesResultats() {
        assertEquals(null, ShieldEvent.of(false, false))
        assertEquals(ShieldEvent.USED, ShieldEvent.of(true, false))
        assertEquals(ShieldEvent.EARNED, ShieldEvent.of(false, true))
        assertEquals(ShieldEvent.USED_AND_EARNED, ShieldEvent.of(true, true))
    }

    @Test fun evenementSeRelitDepuisSonNom() {
        ShieldEvent.entries.forEach { assertEquals(it, ShieldEvent.parse(it.name)) }
        assertEquals(null, ShieldEvent.parse("inconnu"))
        assertEquals(null, ShieldEvent.parse(null))
    }

    @Test fun messagesBouclierMentionnentLaSerieSansEmoji() {
        ShieldEvent.entries.forEach { e ->
            (0L..1L).forEach { seed ->
                val text = ShieldMessages.body(e, 7, seed)
                assertTrue(text.contains("7 jours"))
                assertTrue(text.none { it.code > 0x2FFF && !it.isLetter() })
            }
            assertTrue(ShieldMessages.title(e).isNotBlank())
        }
    }

    @Test fun messagesBouclierVarientSelonLeJour() {
        assertTrue(ShieldMessages.body(ShieldEvent.EARNED, 7, 0) != ShieldMessages.body(ShieldEvent.EARNED, 7, 1))
    }
}
