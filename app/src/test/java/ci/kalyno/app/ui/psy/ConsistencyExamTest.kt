package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsistencyExamTest {
    private val s = ConsistencyExam.statements
    private val r = ConsistencyExam.relations

    /** Une façon cohérente de répondre : chaque lien est respecté. */
    private val coherent: List<Boolean?> = listOf(
        true, false, true, false, true, false, true, false, true, false, // 5 négations (Vrai / Faux)
        true, false, false, true,                                        // 2 exclusions
        false, true, false, true,                                        // 2 implications
        false, true                                                      // 1 négation
    )

    @Test fun contenuBienForme() {
        assertEquals(20, s.size)
        assertEquals(10, r.size)
        assertEquals(20, s.map { it.id }.toSet().size)
        // toutes les relations référencent des affirmations connues (sinon l'évaluateur lève une exception)
        ProfessorEvaluator.evaluate(s, r, List(20) { null })
        assertEquals(7, ConsistencyExam.numberOf("s07"))
    }

    @Test fun reponsesCoherentes_valideA100() {
        val res = ExamGrader.grade(s, r, coherent)
        assertEquals(100, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
    }

    @Test fun uneContradiction_donne90EtValide() {
        val a = coherent.toMutableList().also { it[1] = true } // « toujours à temps » ET « parfois en retard »
        val res = ExamGrader.grade(s, r, a)
        assertEquals(90, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
        assertEquals(listOf("s01", "s02"), res.evaluation.contradictions.single().statementIds)
    }

    @Test fun deuxContradictions_nonValide() {
        val a = coherent.toMutableList().also { it[1] = true; it[3] = true }
        val res = ExamGrader.grade(s, r, a)
        assertEquals(80, res.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }

    @Test fun lesTroisTypesDeLiensSontExercesParLeContenu() {
        assertTrue(r.any { it.type == RelationType.NEGATION })
        assertTrue(r.any { it.type == RelationType.EXCLUSIVE })
        assertTrue(r.any { it.type == RelationType.IMPLICATION })
    }

    @Test fun testIncompletNeSeValidePas() {
        val res = ExamGrader.grade(s, r, coherent.toMutableList().also { it[19] = null })
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }
}
