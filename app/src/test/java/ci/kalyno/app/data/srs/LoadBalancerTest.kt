package ci.kalyno.app.data.srs

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadBalancerTest {

    private val utc = ZoneId.of("UTC")
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L

    @Test fun lesIntervallesCourtsNeBougentJamais() {
        assertEquals(1, LoadBalancer.pick(1, cap = 365) { 99 })
        assertEquals(2, LoadBalancer.pick(2, cap = 365) { 99 })
    }

    @Test fun choisitLeJourLeMoinsCharge() {
        val loads = mapOf(4 to 9, 5 to 6, 6 to 1)
        assertEquals(6, LoadBalancer.pick(5, cap = 365) { loads[it] ?: 0 })
    }

    @Test fun chargeEgaleGardeLaCible() =
        assertEquals(5, LoadBalancer.pick(5, cap = 365) { 3 })

    @Test fun chargeEgaleEtCibleImpossibleVaAuJourLePlusProche() {
        // cible 5 chargée, 4 et 6 à égalité : on prend le plus tôt (meilleure rétention)
        val loads = mapOf(5 to 8, 4 to 2, 6 to 2)
        assertEquals(4, LoadBalancer.pick(5, cap = 365) { loads[it] ?: 0 })
    }

    @Test fun neDepasseJamaisLePlafondDExamen() {
        val loads = mapOf(4 to 5, 5 to 5, 6 to 0)
        assertEquals(5, LoadBalancer.pick(5, cap = 5) { loads[it] ?: 0 })
    }

    @Test fun neProgrammeJamaisAvantDemain() =
        assertEquals(2, LoadBalancer.pick(3, cap = 365) { if (it == 2) 0 else 5 })

    @Test fun lesFenetresGrandissentAvecLIntervalle() {
        assertEquals(1, LoadBalancer.halfWindow(3))
        assertEquals(2, LoadBalancer.halfWindow(14))
        assertEquals(3, LoadBalancer.halfWindow(30))
        assertEquals(4, LoadBalancer.halfWindow(90))
    }

    @Test fun compteLesEcheancesParDecalage() {
        val dues = listOf(t0 + 2 * day, t0 + 2 * day + 5_000, t0 + 4 * day)
        val loads = LoadBalancer.loadsByOffset(dues, t0, utc)
        assertEquals(2, loads[2])
        assertEquals(1, loads[4])
        assertEquals(null, loads[3])
    }

    @Test fun lissageReelSurUnePromotionDeCartes() {
        // 60 cartes apprises le même jour, toutes prévues à J+5 : sans répartition, 60 dues le même jour
        val loads = mutableMapOf<Int, Int>()
        repeat(60) {
            val d = LoadBalancer.pick(5, cap = 365) { loads[it] ?: 0 }
            loads[d] = (loads[d] ?: 0) + 1
        }
        assertEquals(60, loads.values.sum())
        assertTrue("pic encore trop haut : ${loads.values.max()}", loads.values.max() <= 21)
        assertTrue(loads.keys.all { it in 4..6 })
    }
}
