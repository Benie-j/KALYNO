package ci.kalyno.app.data.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionBudgetTest {

    @Test fun dureeEnNombreDeCartes() {
        assertEquals(6, SessionBudget.cardsFor(5))
        assertEquals(12, SessionBudget.cardsFor(10))
        assertEquals(24, SessionBudget.cardsFor(20))
    }

    @Test fun valeurInconnueRetombeSurLaDureeParDefaut() {
        assertEquals(10, SessionBudget.normalize(7))
        assertEquals(10, SessionBudget.normalize(0))
        assertEquals(12, SessionBudget.cardsFor(-3))
    }

    @Test fun laPlusGrandeSessionFixeLaPreparationMaximale() =
        assertEquals(24, SessionBudget.MAX_CARDS)

    @Test fun pasDeRattrapageSousLeSeuil() {
        assertNull(CatchUp.plan(dueCount = 10, cardsPerDay = 12))
        assertNull(CatchUp.plan(dueCount = 0, cardsPerDay = 12))
    }

    @Test fun rattrapageEnPlusieursJours() {
        val plan = CatchUp.plan(dueCount = 34, cardsPerDay = 12)!!
        assertEquals(3, plan.days)
        assertEquals(12, plan.perDay)
        assertEquals(34, plan.overdue)
    }

    @Test fun uneSessionSuffitQuandLeRetardTientDedans() {
        assertEquals(1, CatchUp.plan(dueCount = 14, cardsPerDay = 24)!!.days)
    }

    @Test fun dureeNulleOuNegativeNeDonnePasDePlan() =
        assertNull(CatchUp.plan(dueCount = 40, cardsPerDay = 0))
}
