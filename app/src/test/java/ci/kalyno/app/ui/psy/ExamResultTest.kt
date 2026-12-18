package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamResultTest {
    /** 10 paires opposées : 20 affirmations, 10 relations. */
    private val statements = (0 until 20).map { ExamStatement("s$it", "Affirmation $it") }
    private val relations = (0 until 10).map { Relation(RelationType.NEGATION, "s${2 * it}", "s${2 * it + 1}") }

    /** Réponses avec exactement `violations` paires contradictoires (Vrai/Vrai), les autres cohérentes. */
    private fun answers(violations: Int): List<Boolean?> = (0 until 20).map { i -> if (i % 2 == 0) true else (i / 2) < violations }

    private fun grade(a: List<Boolean?>, pass: Int = 90) = ExamGrader.grade(statements, relations, a, pass)

    @Test fun tauxEtStatut_cent() {
        val r = grade(answers(0))
        assertEquals(100, r.ratePercent)
        assertEquals(ExamStatus.VALIDATED, r.status)
        assertEquals("VALIDÉ", r.status.label)
    }

    @Test fun exactement90Pourcent_estValide() {
        val r = grade(answers(1)) // 9 relations sur 10 respectées
        assertEquals(90, r.ratePercent)
        assertEquals(ExamStatus.VALIDATED, r.status)
    }

    @Test fun enDessousDe90_nEstPasValide() {
        val r = grade(answers(2)) // 80 %
        assertEquals(80, r.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
        assertEquals("NON VALIDÉ", r.status.label)
    }

    @Test fun tauxArrondiALInferieur_89virgule9_neDonnePas90() {
        val st = (0 until 2000).map { ExamStatement("s$it", "x") }
        val rel = (0 until 1000).map { Relation(RelationType.NEGATION, "s${2 * it}", "s${2 * it + 1}") }
        val ans = (0 until 2000).map { i -> if (i % 2 == 0) true else (i / 2) < 101 } // 101 violations : 89,9 %
        val r = ExamGrader.grade(st, rel, ans, 90)
        assertEquals(89, r.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
    }

    @Test fun testIncomplet_neSeValidePasMemeAvecTauxParfait() {
        val partial = answers(0).toMutableList().also { it[19] = null }
        val r = grade(partial)
        assertEquals(100, r.ratePercent)
        assertFalse(r.complete)
        assertEquals(19, r.answered)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
    }

    @Test fun testVide_neSeValidePas() {
        val r = grade(List(20) { null })
        assertFalse(r.complete)
        assertEquals(ExamStatus.NOT_VALIDATED, r.status)
    }

    @Test fun testSansAffirmation_neSeValidePas() {
        assertEquals(ExamStatus.NOT_VALIDATED, ExamGrader.grade(emptyList(), emptyList(), emptyList(), 90).status)
    }

    @Test fun lesContradictionsRestentConsultables() {
        val r = grade(answers(2))
        assertEquals(2, r.evaluation.contradictions.size)
        assertTrue(r.evaluation.contradictions.all { it.explanation.isNotBlank() })
    }

    @Test fun leSeuilVientDuTest_pasDuCode() {
        val a = answers(2) // 80 %
        assertEquals(ExamStatus.NOT_VALIDATED, grade(a, pass = 90).status)
        assertEquals(ExamStatus.VALIDATED, grade(a, pass = 80).status)
        assertEquals(80, grade(a, pass = 80).passPercent)
        assertEquals(ExamStatus.NOT_VALIDATED, grade(answers(1), pass = 100).status) // 90 % < 100 %
        assertEquals(ExamStatus.VALIDATED, grade(answers(0), pass = 100).status)
    }
}
