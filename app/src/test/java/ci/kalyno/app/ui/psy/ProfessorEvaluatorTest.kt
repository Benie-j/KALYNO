package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProfessorEvaluatorTest {
    private val statements = listOf(
        ExamStatement("a", "Tous les élèves sont présents."),
        ExamStatement("b", "Au moins un élève est absent."),
        ExamStatement("c", "Le cours a lieu le lundi."),
        ExamStatement("d", "Le cours a lieu le mardi."),
        ExamStatement("e", "Il pleut."),
        ExamStatement("f", "Le sol est mouillé.")
    )
    private val relations = listOf(
        Relation(RelationType.NEGATION, "a", "b"),
        Relation(RelationType.EXCLUSIVE, "c", "d"),
        Relation(RelationType.IMPLICATION, "e", "f")
    )
    private fun eval(vararg answers: Boolean?) = ProfessorEvaluator.evaluate(statements, relations, answers.toList())

    @Test fun reponsesCoherentes_aucuneContradiction() {
        val e = eval(true, false, true, false, true, true)
        assertEquals(0, e.contradictions.size)
        assertEquals(3, e.checkedRelations)
    }

    @Test fun negation_vraiEtVrai() {
        val e = eval(true, true, null, null, null, null)
        assertEquals(1, e.contradictions.size)
        assertEquals(listOf("a", "b"), e.contradictions[0].statementIds)
        assertTrue(e.contradictions[0].explanation.contains("Tous les élèves sont présents."))
        assertTrue(e.contradictions[0].explanation.contains("opposées"))
    }

    @Test fun negation_fauxEtFaux() {
        assertEquals(1, eval(false, false, null, null, null, null).contradictions.size)
    }

    @Test fun negation_reponsesOpposees_estCoherent() {
        assertEquals(0, eval(true, false, null, null, null, null).contradictions.size)
        assertEquals(0, eval(false, true, null, null, null, null).contradictions.size)
    }

    @Test fun exclusion_seulementVraiEtVraiContredit() {
        assertEquals(1, eval(null, null, true, true, null, null).contradictions.size)
        assertEquals(0, eval(null, null, false, false, null, null).contradictions.size) // aucun jour : pas de contradiction
        assertEquals(0, eval(null, null, true, false, null, null).contradictions.size)
        assertEquals(0, eval(null, null, false, true, null, null).contradictions.size)
    }

    @Test fun implication_seulementVraiPuisFauxContredit() {
        val bad = eval(null, null, null, null, true, false)
        assertEquals(1, bad.contradictions.size)
        assertTrue(bad.contradictions[0].explanation.contains("entraîne"))
        assertEquals(0, eval(null, null, null, null, false, true).contradictions.size) // réciproque non imposée
        assertEquals(0, eval(null, null, null, null, false, false).contradictions.size)
        assertEquals(0, eval(null, null, null, null, true, true).contradictions.size)
    }

    @Test fun pasDeFauxPositifSurReponseManquante() {
        val e = eval(true, null, true, null, true, null)
        assertEquals(0, e.contradictions.size)
        assertEquals(0, e.checkedRelations)
    }

    @Test fun affirmationsSansLienNeSeContredisentJamais() {
        // « Il pleut » et « Le cours a lieu le lundi » : aucune relation déclarée, donc aucun signalement
        assertEquals(0, eval(null, null, true, null, false, null).contradictions.size)
    }

    @Test fun plusieursContradictionsSontToutesIdentifiees() {
        val e = eval(true, true, true, true, true, false)
        assertEquals(3, e.contradictions.size)
        assertEquals(setOf("a", "b", "c", "d", "e", "f"), e.contradictions.flatMap { it.statementIds }.toSet())
    }

    @Test fun relationEnDoubleComptePourUne() {
        val doubled = listOf(Relation(RelationType.NEGATION, "a", "b"), Relation(RelationType.NEGATION, "a", "b"))
        val e = ProfessorEvaluator.evaluate(statements, doubled, listOf(true, true, null, null, null, null))
        assertEquals(1, e.checkedRelations)
        assertEquals(1, e.contradictions.size)
    }

    @Test fun donneesInvalides_echouentFort() {
        try { ProfessorEvaluator.evaluate(statements, listOf(Relation(RelationType.NEGATION, "a", "zzz")), List(6) { null }); fail() } catch (_: IllegalArgumentException) {}
        try { ProfessorEvaluator.evaluate(statements, emptyList(), listOf(true)); fail() } catch (_: IllegalArgumentException) {}
    }
}
