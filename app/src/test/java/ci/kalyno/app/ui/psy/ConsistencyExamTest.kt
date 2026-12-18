package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le contenu vient de la base : ces tests vérifient que les lignes créées par la migration forment un test cohérent et bien noté. */
class ConsistencyExamTest {
    private val d = SeedFixture.definition()

    /** Une façon cohérente de répondre : chaque lien est respecté. */
    private val coherent: List<Boolean?> = listOf(
        true, false, true, false, true, false, true, false, true, false, // 5 négations (Vrai / Faux)
        true, false, false, true,                                        // 2 exclusions
        false, true, false, true,                                        // 2 implications
        false, true                                                      // 1 négation
    )

    @Test fun contenuBienForme() {
        assertEquals(20, d.statements.size)
        assertEquals(10, d.relations.size)
        assertEquals(20, d.statements.map { it.id }.toSet().size)
        assertEquals(5400_000L, d.durationMs)
        assertEquals(90, d.durationMinutes)
        assertEquals(90, d.passPercent)
    }

    @Test fun reponsesCoherentes_valideA100() {
        val res = d.grade(coherent)
        assertEquals(100, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
    }

    @Test fun uneContradiction_donne90EtValide() {
        val a = coherent.toMutableList().also { it[1] = true } // « toujours à temps » ET « parfois en retard »
        val res = d.grade(a)
        assertEquals(90, res.ratePercent)
        assertEquals(ExamStatus.VALIDATED, res.status)
        assertEquals(listOf("s01", "s02"), res.evaluation.contradictions.single().statementIds)
    }

    @Test fun deuxContradictions_nonValide() {
        val a = coherent.toMutableList().also { it[1] = true; it[3] = true }
        val res = d.grade(a)
        assertEquals(80, res.ratePercent)
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }

    @Test fun lesTroisTypesDeLiensSontExerces() {
        assertTrue(d.relations.any { it.type == RelationType.NEGATION })
        assertTrue(d.relations.any { it.type == RelationType.EXCLUSIVE })
        assertTrue(d.relations.any { it.type == RelationType.IMPLICATION })
    }

    @Test fun testIncompletNeSeValidePas() {
        val res = d.grade(coherent.toMutableList().also { it[19] = null })
        assertEquals(ExamStatus.NOT_VALIDATED, res.status)
    }

    @Test fun unSeuilPlusBasEnBase_changeLeStatutSansToucherAuCode() {
        val lenient = ExamDefinitions.fromRows(SeedFixture.test + ("pass_percent" to 80), SeedFixture.questions, SeedFixture.relations)
        val a = coherent.toMutableList().also { it[1] = true; it[3] = true } // 80 %
        assertEquals(ExamStatus.NOT_VALIDATED, d.grade(a).status)
        assertEquals(ExamStatus.VALIDATED, lenient.grade(a).status)
    }
}
