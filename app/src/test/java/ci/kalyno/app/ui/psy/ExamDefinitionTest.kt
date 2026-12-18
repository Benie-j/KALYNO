package ci.kalyno.app.ui.psy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExamDefinitionTest {
    private val test: Map<String, Any?> = mapOf("id" to "t", "title" to "Cohérence", "instructions" to "Consigne", "time_limit_seconds" to 5400, "pass_percent" to 90)
    private val qs = listOf(
        mapOf("id" to "b", "position" to 2, "prompt" to "Deuxième"),
        mapOf("id" to "a", "position" to 1, "prompt" to "Première")
    )
    private val rels = listOf(mapOf("relation_type" to "negation", "a_question_id" to "a", "b_question_id" to "b"))

    private fun rejected(block: () -> Unit) { try { block(); fail("exception attendue") } catch (_: IllegalArgumentException) {} }

    @Test fun durationVientDeTimeLimitSeconds() {
        assertEquals(5400_000L, ExamDefinitions.fromRows(test, qs, rels).durationMs)
        assertEquals(90, ExamDefinitions.fromRows(test, qs, rels).durationMinutes)
        assertEquals(30 * MIN, ExamDefinitions.fromRows(test + ("time_limit_seconds" to 1800), qs, rels).durationMs)
    }

    @Test fun seuilVientDePassPercent_etRepliSur90() {
        assertEquals(80, ExamDefinitions.fromRows(test + ("pass_percent" to 80), qs, rels).passPercent)
        assertEquals(90, ExamDefinitions.fromRows(test + ("pass_percent" to null), qs, rels).passPercent)
        assertEquals(90, ExamDefinitions.fromRows(test - "pass_percent", qs, rels).passPercent)
    }

    @Test fun affirmationsClasseesParPosition() {
        val d = ExamDefinitions.fromRows(test, qs, rels)
        assertEquals(listOf("a", "b"), d.statements.map { it.id })
        assertEquals("Première", d.statements[0].text)
    }

    @Test fun donneesInvalides_sontRefusees() {
        rejected { ExamDefinitions.fromRows(test - "time_limit_seconds", qs, rels) }
        rejected { ExamDefinitions.fromRows(test + ("pass_percent" to 0), qs, rels) }
        rejected { ExamDefinitions.fromRows(test + ("pass_percent" to 101), qs, rels) }
        rejected { ExamDefinitions.fromRows(test, emptyList(), rels) }
        rejected { ExamDefinitions.fromRows(test, qs, emptyList()) } // sans lien, la cohérence ne s'évalue pas
        rejected { ExamDefinitions.fromRows(test, qs, listOf(rels[0] + ("relation_type" to "inconnu"))) }
        rejected { ExamDefinitions.fromRows(test, qs, listOf(rels[0] + ("b_question_id" to "zzz"))) } // affirmation inconnue
        rejected { ExamDefinitions.fromRows(test, qs, listOf(rels[0] + ("b_question_id" to "a"))) } // lien d'une affirmation avec elle-même
        rejected { ExamDefinitions.fromRows(test, listOf(mapOf("id" to "a", "position" to 1, "prompt" to " ")), rels) }
    }

    @Test fun copieLocale_allerRetour() {
        val d = ExamDefinitions.fromRows(test + ("title" to "Titre | spécial é"), qs, rels)
        val back = ExamDefinitionCodec.decode(ExamDefinitionCodec.encode(d))!!
        assertEquals("Titre | spécial é", back.title)
        assertEquals("Consigne", back.instructions)
        assertEquals(d.durationMs, back.durationMs)
        assertEquals(d.passPercent, back.passPercent)
        assertEquals(d.statements.map { it.id to it.text }, back.statements.map { it.id to it.text })
        assertEquals(d.relations, back.relations)
    }

    @Test fun copieLocaleAbimee_donneNull() {
        assertNull(ExamDefinitionCodec.decode(null))
        assertNull(ExamDefinitionCodec.decode(""))
        assertNull(ExamDefinitionCodec.decode("n'importe quoi"))
        assertNull(ExamDefinitionCodec.decode(ExamDefinitionCodec.encode(ExamDefinitions.fromRows(test, qs, rels)).replace("NEGATION", "AUTRE")))
        assertNull(ExamDefinitionCodec.decode(ExamDefinitionCodec.encode(ExamDefinitions.fromRows(test, qs, rels)).substringBefore("\nS|"))) // plus d'affirmation
    }

    @Test fun uneSessionDemarreeVoitLesTextesDeLaBase() {
        val d = ExamDefinitions.fromRows(test, qs, rels)
        assertTrue(d.statements.all { it.text.isNotBlank() })
    }
}
