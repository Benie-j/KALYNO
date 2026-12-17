package ci.kalyno.app.ui.psy

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class PsyModelsTest {
    @Test fun sansFormatRenseigne_cEstUneAptitude() {
        assertEquals(PsyFormat.APTITUDE, PsyFormats.resolve(null, null))
        assertEquals(PsyFormat.APTITUDE, PsyFormats.resolve("", "null"))
    }

    @Test fun formatPersonnaliteReconnuAvecAccentsEtCasse() {
        assertEquals(PsyFormat.PERSONALITY, PsyFormats.parse("Personnalité"))
        assertEquals(PsyFormat.PERSONALITY, PsyFormats.parse(" PERSONALITY "))
        assertEquals(PsyFormat.PERSONALITY, PsyFormats.parse("questionnaire"))
    }

    @Test fun leTestPrimeSurLaCategorie() {
        assertEquals(PsyFormat.APTITUDE, PsyFormats.resolve("aptitude", "personality"))
        assertEquals(PsyFormat.PERSONALITY, PsyFormats.resolve(null, "personality"))
    }

    @Test fun formatInconnuNEstJamaisJoueCommeUnQcm() {
        assertEquals(PsyFormat.UNSUPPORTED, PsyFormats.resolve("entretien_oral", null))
    }

    private fun question(json: String) = PsyQuestions.personality(JSONObject(json))

    @Test fun echelleLueDansScale() {
        val q = question("""{"id":"q1","prompt":"Je termine ce que je commence.","dimension":"perseverance",
            "scale":[{"value":1,"label":"Pas du tout"},{"value":5,"label":"Tout à fait"}],"correct_index":0}""")!!
        assertEquals(listOf(1, 5), q.scale.map { it.value })
        assertEquals("perseverance", q.dimension)
    }

    @Test fun echelleRepliSurChoicesSansCorrectIndex() {
        val q = question("""{"id":"q1","prompt":"p","choices":[{"text":"Jamais"},{"text":"Parfois"},{"text":"Souvent"}],"correct_index":0}""")!!
        assertEquals(listOf(1, 2, 3), q.scale.map { it.value })
        assertEquals("Souvent", q.scale.last().label)
        assertNull(q.dimension)
    }

    @Test fun questionSansEchelleExploitableEstRefusee() {
        assertNull(question("""{"id":"q1","prompt":"p","choices":[{"text":"Seul choix"}]}"""))
        assertNull(question("""{"id":"q1","prompt":"p","choices":[{"figure_id":"x"},{"figure_id":"y"}]}"""))
        assertNull(question("""{"id":"q1","prompt":"p","scale":[{"value":1,"label":"a"},{"value":1,"label":"b"}]}"""))
    }

    private fun scale() = listOf(ScaleOption(1, "Non"), ScaleOption(2, "Peut-être"), ScaleOption(3, "Oui"))
    private fun q(dim: String?, reversed: Boolean = false) = PersonalityQuestion("id", "p", dim, reversed, scale())

    @Test fun aptitudeSuitLeBaremeDesPoints() {
        val s = PsyScoring.aptitude(listOf(1, 0, -1), listOf(1, 2, 0), listOf(2.0, 1.0, 1.0))
        assertEquals(1, s.correct)
        assertEquals(2.0, s.score, 0.0)
        assertEquals(4.0, s.max, 0.0)
        assertEquals(50, s.percent)
        assertEquals(2, PsyScoring.stars(s.percent))
    }

    @Test fun aptitudeSansPointsNeDonneJamaisDeDivisionParZero() {
        assertEquals(0, PsyScoring.aptitude(emptyList(), emptyList(), emptyList()).percent)
    }

    @Test fun bilanMoyenneParDimensionAvecInversion() {
        val p = PsyScoring.profile(listOf(q("stress"), q("stress", reversed = true), q("focus")), listOf(2, 2, 0))!!
        assertEquals(listOf("stress", "focus"), p.dimensions.map { it.name })
        assertEquals(0.5f, p.dimensions[0].ratio, 1e-6f) // (1.0 + 0.0) / 2
        assertEquals(0f, p.dimensions[1].ratio, 1e-6f)
        assertEquals(2, p.dimensions[0].items)
    }

    @Test fun pasDeBilanSiLesDonneesNeLePermettentPas() {
        assertNull(PsyScoring.profile(listOf(q(null)), listOf(1)))
        assertNull(PsyScoring.profile(listOf(q("a"), q("a")), listOf(1, -1)))
        assertNull(PsyScoring.profile(listOf(q("a")), listOf(1, 1)))
        assertNull(PsyScoring.profile(emptyList(), emptyList()))
    }

    @Test fun libellesDIntensiteSontDescriptifs() {
        assertEquals("Peu marquée", PsyScoring.intensityLabel(0.1f))
        assertEquals("Intermédiaire", PsyScoring.intensityLabel(0.5f))
        assertEquals("Très marquée", PsyScoring.intensityLabel(0.9f))
    }

    @Test fun reponsesGardeesPuisRestaurees() {
        val qs = listOf(q("a"), q("a"), q("b"))
        val saved = PsyScoring.encodeAnswers(listOf(2, -1, 0))
        assertEquals(listOf(2, -1, 0), PsyScoring.restoreAnswers(saved, qs))
    }

    @Test fun brouillonIncompatibleOuCorrompuEstIgnore() {
        val qs = listOf(q("a"), q("b"))
        val none = listOf(-1, -1)
        assertEquals(none, PsyScoring.restoreAnswers(null, qs))
        assertEquals(none, PsyScoring.restoreAnswers("1,2,3", qs))
        assertEquals(none, PsyScoring.restoreAnswers("1,x", qs))
        assertEquals(listOf(-1, 1), PsyScoring.restoreAnswers("9,1", qs))
    }

    @Test fun classificationDesPannes() {
        assertEquals(PsyFailure.OFFLINE, classifyFailure(UnknownHostException("h")))
        assertEquals(PsyFailure.OFFLINE, classifyFailure(IOException("x", SocketTimeoutException())))
        assertEquals(PsyFailure.SIGNED_OUT, classifyFailure(PsySignedOutException("Connecte-toi")))
        assertEquals(PsyFailure.OTHER, classifyFailure(IOException("Erreur 500")))
        assertTrue(failureMessage(PsyFailure.OFFLINE).contains("connexion"))
    }
}
