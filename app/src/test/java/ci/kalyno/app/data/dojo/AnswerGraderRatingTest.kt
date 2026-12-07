package ci.kalyno.app.data.dojo

import ci.kalyno.app.data.srs.ReviewRating
import org.junit.Assert.assertEquals
import org.junit.Test

/** Un QCM se réussit aussi par reconnaissance ou au hasard : jamais « Trop facile ». */
class AnswerGraderRatingTest {

    private val fast = AnswerContext(elapsedMs = 500L, questionLength = 40)

    @Test fun qcmJusteEtRapideNeDonnePasTropFacile() {
        val v = AnswerGrader.gradeChoice(setOf(1), setOf(1), fast)
        assertEquals(true, v.correct)
        assertEquals(ReviewRating.SU, v.rating)
    }

    @Test fun qcmJusteAvecIndiceResteHesite() {
        val v = AnswerGrader.gradeChoice(setOf(1), setOf(1), fast.copy(hintUsed = true))
        assertEquals(ReviewRating.HESITE, v.rating)
    }

    @Test fun saisieLibreJusteEtRapideMeriteTropFacile() {
        val v = AnswerGrader.gradeText("thales", listOf("Thalès"), fast)
        assertEquals(ReviewRating.TROP_FACILE, v.rating)
    }

    @Test fun qcmFauxResteOublie() {
        assertEquals(ReviewRating.OUBLIE, AnswerGrader.gradeChoice(setOf(0), setOf(1), fast).rating)
    }
}
